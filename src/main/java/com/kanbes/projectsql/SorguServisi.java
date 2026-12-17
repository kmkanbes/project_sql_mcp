package com.kanbes.projectsql;

import com.kanbes.projectsql.Ayarlar.Hedef;
import com.kanbes.projectsql.Ayarlar.Tur;
import com.kanbes.projectsql.Veritabani.Kontrol;
import com.kanbes.projectsql.Veritabani.Sonuc;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.io.IOException;
import tools.jackson.databind.json.JsonMapper;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/** Araclarin is mantigi. Ayarlar her cagrida yeniden okunur. */
public final class SorguServisi {

    private static final int ES_ZAMANLI = 2;
    private static final int EN_FAZLA_TABLO = 300;

    private final Path config;
    private final Semaphore izin = new Semaphore(ES_ZAMANLI, true);

    public SorguServisi(Path config) {
        this.config = config;
    }

    private interface Is {
        Map<String, Object> yap(Veritabani db) throws SQLException;
    }

    public Map<String, Object> hedefler() {
        Ayarlar ayar = Ayarlar.oku(config);
        List<Map<String, Object>> liste = new ArrayList<>();
        for (Hedef h : ayar.hedefler().values()) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("hedef", h.ad());
            o.put("tur", h.tur() == Tur.POSTGRESQL ? "PostgreSQL" : "Sybase");
            o.put("sema", h.sema());
            o.put("izinliSemalar", h.izinliSemalar());
            o.put("ayarlandi", h.dolu());
            liste.add(o);
        }
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("varsayilanHedef", ayar.varsayilanHedef());
        s.put("hedefler", liste);
        s.put("varsayilanSatir", ayar.sinirlar().varsayilanSatir());
        s.put("enFazlaSatir", ayar.sinirlar().enFazlaSatir());
        s.put("zamanAsimiSaniye", ayar.sinirlar().zamanAsimiSaniye());
        return s;
    }

    public Map<String, Object> baglantiKontrol(String hedef) {
        return calistir("sql_baglanti_kontrol", hedef, null, Veritabani::durum);
    }

    public Map<String, Object> tablolar(String hedef, String ara) {
        return calistir("sql_tablolar", hedef, null, db -> {
            List<Map<String, Object>> t = db.tablolar(ara == null ? "" : ara.trim(), EN_FAZLA_TABLO);
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("tabloSayisi", t.size());
            if (t.size() == EN_FAZLA_TABLO) {
                s.put("uyari", "Liste " + EN_FAZLA_TABLO + " tabloda kesildi; 'ara' ile daralt");
            }
            s.put("tablolar", t);
            return s;
        });
    }

    public Map<String, Object> tabloYapisi(String hedef, String tablo) {
        if (tablo == null || tablo.isBlank()) {
            throw new SqlHatasi("SQL_YAZIMI", "tablo bos olamaz");
        }
        return calistir("sql_tablo_yapisi", hedef, null, db -> db.tabloYapisi(tablo.trim()));
    }

    public Map<String,Object> tabloDdl(String hedef, String tablo, String bolum, String dosya) {
        if (tablo == null || tablo.isBlank()) throw new SqlHatasi("SQL_YAZIMI", "tablo bos olamaz");
        String secim = bolum == null ? "hepsi" : bolum;
        if (!List.of("ddl", "indeksler", "iliskiler", "hepsi").contains(secim)) {
            throw new SqlHatasi("SQL_YAZIMI", "bolum: ddl, indeksler, iliskiler veya hepsi");
        }
        if (dosya != null && (!dosya.matches("[a-zA-Z0-9_-]{1,100}\\.(json|sql)")
                || (dosya.endsWith(".sql") && !secim.equals("ddl")))) {
            throw new SqlHatasi("DOSYA_ADI", "Basit bir .json dosya adi verin. .sql yalniz bolum=ddl ile kullanilir.");
        }
        return calistir("sql_tablo_ddl", hedef, null, db -> {
            var rapor = db.tabloTanimi(tablo.trim(), secim);
            if (dosya == null) return rapor;
            rapor.put("hedef", db.hedef.ad());
            rapor.put("tur", db.hedef.tur().name());
            Path klasor = config.toAbsolutePath().getParent().resolve("ciktilar");
            Path yol = klasor.resolve(dosya);
            try {
                Files.createDirectories(klasor);
                if (!klasor.toRealPath().equals(klasor.getParent().toRealPath().resolve("ciktilar"))) {
                    throw new SqlHatasi("DOSYA_YOLU", "Cikti klasoru yonlendirilemez");
                }
                String icerik = dosya.endsWith(".sql") ? rapor.get("ddl").toString()
                        : new JsonMapper().writerWithDefaultPrettyPrinter().writeValueAsString(rapor);
                Files.writeString(yol, icerik + "\n", StandardOpenOption.CREATE_NEW);
            } catch (java.nio.file.FileAlreadyExistsException e) {
                throw new SqlHatasi("DOSYA_VAR", "Dosya zaten var. Farkli bir ad secin.");
            } catch (IOException e) {
                throw new SqlHatasi("DOSYA_HATASI", "Cikti yazilamadi. Klasor izinlerini kontrol edin.");
            }
            return Map.of("dosya", yol.toString(), "tablo", rapor.get("tablo"), "uyarilar", rapor.get("uyarilar"));
        });
    }

    public Map<String,Object> semaAktar(String hedef, String sema, String takmaAd, boolean kaydet) {
        return calistir("sql_sema_aktar", hedef, null, db ->
                new SemaAktarimi().sema(db, config.toAbsolutePath().getParent(), sema, takmaAd, kaydet));
    }

    public Map<String,Object> tabloAktar(String hedef, String sema, String tablo, String paket, boolean kaydet, boolean full, String takmaAd) {
        return calistir("sql_tablo_aktar", hedef, null, db ->
                new SemaAktarimi().tablo(db, config.toAbsolutePath().getParent(), sema, tablo, paket, kaydet, full, takmaAd));
    }

    public Map<String,Object> uret(String hedef, String tablo, String joinTablo, String iliski) {
        return calistir("sql_uret", hedef, null, db -> new SqlUretici(db, config).uret(tablo, joinTablo, iliski));
    }

    public Map<String, Object> kontrol(String hedef, String sql) {
        SqlMetni[] m = new SqlMetni[1];
        return calistir("sql_kontrol", hedef, new Sorgu(sql, m), db -> {
            Kontrol k = db.denetle(m[0]);
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("izinli", true);
            s.put("tablolar", k.tablolar());
            if (k.plan() != null) {
                s.put("tahminiMaliyet", k.maliyet());
                s.put("plan", k.plan());
            } else {
                s.put("not", "Sybase hedefinde calisma plani verilmez; kontroller uygulandi, sorgu calistirilmadi");
            }
            return s;
        });
    }

    public Map<String, Object> sorgula(String hedef, String sql, Integer enFazlaSatir) {
        if (enFazlaSatir != null && enFazlaSatir < 1) {
            throw new SqlHatasi("SQL_YAZIMI", "en_fazla_satir 1 veya daha buyuk olmali");
        }
        SqlMetni[] m = new SqlMetni[1];
        return calistir("sql_sorgula", hedef, new Sorgu(sql, m), db -> {
            Ayarlar.Sinirlar sinir = db.ayar.sinirlar();
            db.denetle(m[0]);
            Sonuc r = db.oku(m[0], Math.min(enFazlaSatir == null ? sinir.varsayilanSatir() : enFazlaSatir, sinir.enFazlaSatir()));
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("sema", db.hedef.sema());
            s.put("satirSayisi", r.satirlar().size());
            s.put("kesildi", r.kesilme() != null);
            if (r.kesilme() != null) {
                s.put("kesilmeNedeni", r.kesilme());
            }
            s.put("kolonlar", r.kolonlar());
            s.put("satirlar", r.satirlar());
            return s;
        });
    }

    private record Sorgu(String sql, SqlMetni[] cikti) {
    }

    private Map<String, Object> calistir(String arac, String hedefAdi, Sorgu sorgu, Is is) {
        long bas = System.nanoTime();
        Ayarlar ayar = Ayarlar.oku(config);
        DenetimKaydi.hazirla(ayar);
        String sonuc = "BEKLENMEYEN_HATA";
        String kayitHedefi = hedefAdi == null || hedefAdi.isBlank() ? ayar.varsayilanHedef() : hedefAdi.trim();
        String kayitSql = null;
        Integer satir = null;
        boolean alindi = false;
        try {
            Hedef hedef = ayar.hedef(hedefAdi);
            if (sorgu != null) {
                String sql = sorgu.sql() == null ? "" : sorgu.sql();
                kayitSql = "<ayristirilamadi, " + sql.length() + " karakter>";
                if (sql.length() > ayar.sinirlar().enFazlaSqlKarakter()) {
                    throw new SqlHatasi("SQL_UZUN", "SQL en fazla " + ayar.sinirlar().enFazlaSqlKarakter() + " karakter olabilir");
                }
                SqlMetni m = SqlMetni.ayir(sql, hedef.tur());
                kayitSql = m.maskeli();
                Veritabani.onKontrol(m, hedef);
                sorgu.cikti()[0] = m;
            }
            alindi = izin.tryAcquire(5, TimeUnit.SECONDS);
            if (!alindi) {
                throw new SqlHatasi("MESGUL", "Ayni anda en fazla " + ES_ZAMANLI + " sorgu calisir; biraz sonra yeniden dene");
            }
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("hedef", hedef.ad());
            try (Veritabani db = Veritabani.ac(ayar, hedef)) {
                try {
                    s.putAll(is.yap(db));
                } catch (SQLException e) {
                    throw db.cevir(e);
                }
            }
            s.put("sureMs", (System.nanoTime() - bas) / 1_000_000);
            satir = (Integer) s.get("satirSayisi");
            sonuc = "TAMAM";
            return s;
        } catch (SqlHatasi e) {
            sonuc = e.kod();
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SqlHatasi("MESGUL", "Istek kesildi");
        } finally {
            if (alindi) {
                izin.release();
            }
            DenetimKaydi.yaz(ayar, arac, kayitHedefi, sonuc, kayitSql, satir, (System.nanoTime() - bas) / 1_000_000);
        }
    }

    /** Kapanista suren sorgularin bitmesini kisa sure bekler. */
    void bekle() {
        try {
            if (izin.tryAcquire(ES_ZAMANLI, 5, TimeUnit.SECONDS)) {
                izin.release(ES_ZAMANLI);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
