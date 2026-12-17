package com.kanbes.projectsql.business.uretim;

import com.kanbes.projectsql.hata.SqlHatasi;
import com.kanbes.projectsql.model.Ayarlar;
import com.kanbes.projectsql.model.TabloTanimi;
import com.kanbes.projectsql.kural.SqlMetni;
import com.kanbes.projectsql.dao.VeritabaniDao;

import com.kanbes.projectsql.model.TabloTanimi.Eslesme;
import com.kanbes.projectsql.model.TabloTanimi.Iliski;
import com.kanbes.projectsql.model.TabloTanimi.Indeks;
import com.kanbes.projectsql.model.TabloTanimi.Tablo;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** Yalnızca katalogda doğrulanan adları kullanır. Üretilen sorguyu çalıştırmaz. */
public final class SqlUretici {
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();

    private record Dosya(Map<String,List<Iliski>> hedefler) {}
    private record Secim(String kaynak, Iliski iliski) {}

    private final VeritabaniDao db;
    private final Path dosya;

    public SqlUretici(VeritabaniDao db, Path iliskiDosyasi) {
        this.db = db;
        this.dosya = iliskiDosyasi;
    }

    public Map<String,Object> uret(String tablo, String diger, String iliskiAdi) throws SQLException {
        TabloTanimi a = oku(tablo);
        Map<String,Object> sonuc = new LinkedHashMap<>();
        List<String> alanlar = alanlar(a, "a");
        String from = " FROM " + a.tamAd(a.tablo) + " a";
        TabloTanimi b = null;
        if (diger != null && !diger.isBlank()) {
            b = oku(diger);
            Secim secim = sec(a, b, iliskiAdi);
            sonuc.put("iliskiKaynagi", secim.kaynak());
            sonuc.put("iliski", secim.iliski());
            from += " INNER JOIN " + b.tamAd(b.tablo) + " b ON " + kosul(a, b, secim.iliski());
            alanlar.addAll(alanlar(b, "b"));
        } else if (iliskiAdi != null && !iliskiAdi.isBlank()) {
            throw new SqlHatasi("ILISKI_HATASI", "iliski icin join_tablo gerekli");
        }
        boolean pg = db.hedef().tur() == Ayarlar.Tur.POSTGRESQL;
        int n = Math.min(50, db.ayar().sinirlar().varsayilanSatir());
        String sql = "SELECT " + (pg ? "" : "TOP " + n + " ") + String.join(", ", alanlar) + from;
        String son = pg ? " LIMIT " + n : "";
        List<Map<String,Object>> oneriler = new ArrayList<>();
        oner(a, "a", sql, son, oneriler);
        if (b != null) oner(b, "b", sql, son, oneriler);
        sonuc.put("ornekSelect", kontrol(sql + son));
        sonuc.put("indeksOnerileri", oneriler);
        sonuc.put("not", oneriler.isEmpty() ? "Uygun indeks bulunamadi. Sorgu calistirilmadi."
                : "JDBC sablonlari. ? degerlerini sirayla baglayin. Indeks secimi sorgu planina baglidir.");
        return sonuc;
    }

    private TabloTanimi oku(String ad) throws SQLException {
        if (ad == null || ad.isBlank()) throw new SqlHatasi("SQL_YAZIMI", "tablo gerekli");
        return (TabloTanimi) db.tabloTanimi(ad.trim(), "uretim").get("tanim");
    }

    private static List<String> alanlar(TabloTanimi t, String alias) {
        if (t.okunabilir.isEmpty()) throw new SqlHatasi("HASSAS_KOLON", "Secilebilir kolon yok");
        List<String> sonuc = new ArrayList<>();
        for (String kolon : t.okunabilir.stream().limit(10).toList()) {
            sonuc.add(alias + "." + t.yaz(kolon) + " AS " + t.yaz(alias + "_" + kolon));
        }
        return sonuc;
    }

    private String kontrol(String sql) {
        if (sql.length() > db.ayar().sinirlar().enFazlaSqlKarakter()) {
            throw new SqlHatasi("SQL_UZUN", "Uretilen SQL uzunluk sinirini asiyor");
        }
        VeritabaniDao.onKontrol(SqlMetni.ayir(sql, db.hedef().tur()), db.hedef());
        return sql;
    }

    private void oner(TabloTanimi t, String alias, String sql, String son, List<Map<String,Object>> sonuc) {
        var adaylar = t.indeksler.stream().sorted(Comparator.comparing(Indeks::benzersiz).reversed()
                .thenComparing(Indeks::ad)).toList();
        int adet = 0;
        for (Indeks i : adaylar) {
            var kolonlar = i.filtreKolonlari().stream().takeWhile(t.okunabilir::contains).toList();
            if (kolonlar.isEmpty()) continue;
            var kosullar = kolonlar.stream().map(k -> alias + "." + t.yaz(k) + " = ?").toList();
            sonuc.add(Map.of("indeks", i.ad(), "tablo", t.tablo, "parametreler", kolonlar,
                    "sql", kontrol(sql + " WHERE " + String.join(" AND ", kosullar) + son)));
            if (++adet == 3) break;
        }
    }

    private List<Iliski> tanimlar() {
        if (Files.notExists(dosya)) return List.of();
        try {
            if (Files.size(dosya) > 1048576) throw new IOException();
            String metin = Files.readString(dosya);
            if (metin.isBlank()) return List.of();
            Dosya d = JSON.readValue(metin, Dosya.class);
            if (d == null || d.hedefler() == null) throw new IOException();
            var liste = d.hedefler().getOrDefault(db.hedef().ad(), List.of());
            if (liste == null) throw new IOException();
            for (Iliski i : liste) {
                if (i == null || i.ad() == null || i.ad().isBlank() || !gecerli(i.kaynak()) || !gecerli(i.referans())
                        || i.kolonlar() == null || i.kolonlar().isEmpty() || i.kolonlar().stream()
                        .anyMatch(e -> e == null || e.kolon() == null || e.referansKolon() == null)) throw new IOException();
            }
            return liste;
        } catch (IOException | JacksonException e) {
            throw new SqlHatasi("ILISKI_HATASI", "iliskiler.json okunamadi veya gecersiz. Ornek dosyayi kontrol edin.");
        }
    }

    private static boolean gecerli(Tablo t) {
        return t != null && t.sema() != null && !t.sema().isBlank() && t.ad() != null && !t.ad().isBlank();
    }

    private Secim sec(TabloTanimi a, TabloTanimi b, String ad) {
        var adaylar = eslesenler(tanimlar(), a.tablo, b.tablo);
        String kaynak = "iliskiler.json";
        if (adaylar.isEmpty()) {
            adaylar = eslesenler(a.iliskiler, a.tablo, b.tablo);
            kaynak = "FK";
        }
        if (ad != null && !ad.isBlank()) adaylar = adaylar.stream().filter(i -> ad.equals(i.ad())).toList();
        if (adaylar.isEmpty()) throw new SqlHatasi("ILISKI_YOK", "Dogrulanmis iliski bulunamadi");
        if (adaylar.size() != 1) throw new SqlHatasi("ILISKI_BELIRSIZ",
                "iliski adi secin: " + adaylar.stream().map(Iliski::ad).toList());
        return new Secim(kaynak, adaylar.getFirst());
    }

    private static List<Iliski> eslesenler(List<Iliski> liste, Tablo a, Tablo b) {
        return liste.stream().filter(i -> i.ad() != null && ((i.kaynak().equals(a) && i.referans().equals(b))
                || (i.kaynak().equals(b) && i.referans().equals(a)))).toList();
    }

    private static String kosul(TabloTanimi a, TabloTanimi b, Iliski i) {
        boolean ileri = i.kaynak().equals(a.tablo);
        List<String> kosullar = new ArrayList<>();
        for (Eslesme e : i.kolonlar()) {
            String x = ileri ? e.kolon() : e.referansKolon();
            String y = ileri ? e.referansKolon() : e.kolon();
            if (!a.okunabilir.contains(x) || !b.okunabilir.contains(y)) {
                throw new SqlHatasi("ILISKI_HATASI", "Iliski kolonu bulunamadi veya hassas");
            }
            kosullar.add("a." + a.yaz(x) + " = b." + b.yaz(y));
        }
        return String.join(" AND ", kosullar);
    }
}
