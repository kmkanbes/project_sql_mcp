package com.kanbes.projectsql.business.aktarim;

import com.kanbes.projectsql.hata.SqlHatasi;
import com.kanbes.projectsql.model.Ayarlar;
import com.kanbes.projectsql.model.TabloTanimi;
import com.kanbes.projectsql.dao.VeritabaniDao;
import com.kanbes.projectsql.business.CiktiKlasoru;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.*;
import tools.jackson.databind.json.JsonMapper;

import static java.nio.file.StandardOpenOption.CREATE_NEW;

/** Sema/tablo bilgisini JSON, Markdown ve Parquet dosyalarina aktarir. Her cagri icin yeni nesne kullanilir. */
public final class SemaAktarimi {
    private final ParquetYazici tablolar = new ParquetYazici("sema", "tablo", "aciklama");
    private final ParquetYazici iliskiler = new ParquetYazici("ad", "kaynakSema", "kaynakTablo", "kolon",
            "hedefSema", "hedefTablo", "referansKolon");
    private final Set<TabloTanimi.Iliski> fk = new LinkedHashSet<>();
    private final JsonMapper json = new JsonMapper();

    private static boolean uygun(String ad) {
        return ad != null && ad.matches("[\\p{L}\\p{N}_-]{1,128}")
                && !ad.matches("(?i)CON|NUL|AUX|PRN|COM[1-9]|LPT[1-9]");
    }

    private record Kayit(String tablo, String aciklama, String klasor) {}
    private record Paket(String hedef, String sema, String takmaAd, List<Kayit> tablolar, List<String> uyarilar) {}

    private static void semaKontrol(VeritabaniDao db, String sema) {
        if (!uygun(sema) || !db.hedef().izinliSemalar().contains(sema)) {
            throw new SqlHatasi("SEMA_IZNI", "Izinli sema gerekli");
        }
    }

    /** kok: cikti klasoru (project-sql.cikti-klasoru). */
    private static Path cikti(Path kok) throws IOException {
        return CiktiKlasoru.hazirla(kok);
    }

    private List<Kayit> liste(VeritabaniDao db, String sema, boolean baglantilar, List<String> uyarilar) throws SQLException {
        var liste = new ArrayList<Kayit>();
        var adlar = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        var gorulen = new HashSet<String>();
        for (var t : db.tablolar("", Integer.MAX_VALUE)) {
            String tam = t.get("tablo").toString();
            if (!tam.startsWith(sema + ".") || !Set.of("tablo","bolumlu tablo").contains(t.get("tur"))
                    || !gorulen.add(tam)) continue;
            String tablo = tam.substring(sema.length()+1);
            String aciklama = Objects.toString(t.get("aciklama"), "");
            String dosya = tablo;
            if (!uygun(dosya) || !adlar.add(dosya)) {
                do { dosya = "tablo-" + UUID.randomUUID(); } while (!adlar.add(dosya));
            }
            liste.add(new Kayit(tablo, aciklama, dosya));
            if (baglantilar) {
                var tanim = new TabloTanimi(sema, tablo, db.hedef().tur() == Ayarlar.Tur.POSTGRESQL);
                db.iliskileriOku(tanim);
                fk.addAll(tanim.iliskiler);
                for (String uyari : tanim.uyarilar) uyarilar.add(tam + ": " + uyari);
            }
        }
        return liste;
    }

    public Map<String,Object> sema(VeritabaniDao db, Path kok, String sema, String takmaAd, boolean yaz) throws SQLException {
        return sema(db, kok, sema, takmaAd, yaz, null);
    }

    /** iliskiNotu: kullanicinin elle yazdigi Markdown; bos degilse iliskiler.md sonuna eklenir. */
    public Map<String,Object> sema(VeritabaniDao db, Path kok, String sema, String takmaAd, boolean yaz,
                                   String iliskiNotu) throws SQLException {
        semaKontrol(db, sema);
        String vt = db.hedef().veritabani();
        String ad = takmaAd == null ? (vt == null || vt.isBlank() ? db.hedef().ad() : vt) : takmaAd;
        if (yaz && !uygun(ad)) throw new SqlHatasi("SEMA_IZNI", "Gecerli klasor adi gerekli");
        var uyarilar = new ArrayList<String>();
        var katalog = liste(db, sema, true, uyarilar);
        var bilgi = Map.<String,Object>of("veritabani", ad, "sema", sema, "tabloSayisi", katalog.size(), "tablolar", katalog);
        if (!yaz) {
            var sonuc = new LinkedHashMap<>(bilgi);
            sonuc.put("iliskiler", fk);
            sonuc.put("uyarilar", uyarilar);
            return sonuc;
        }
        try {
            Path paket = Files.createTempDirectory(cikti(kok), "aktarim-");
            Path dizin = Files.createDirectories(paket.resolve(ad).resolve(sema));
            kaydet(dizin.resolve("tablolar.json"), bilgi);
            for (Kayit k : katalog) tablolar.ekle(sema, k.tablo(), k.aciklama());
            semaDosyalari(dizin, iliskiNotu);
            Path rapor = paket.resolve("aktarim-raporu.json");
            kaydet(rapor, new Paket(db.hedef().ad(), sema, ad, katalog, uyarilar));
            return Map.of("paket", paket.getFileName().toString(), "dizin", dizin.toString(), "rapor", rapor.toString(),
                    "sema", sema, "tabloSayisi", katalog.size(), "iliskiSayisi", fk.size(), "uyariSayisi", uyarilar.size());
        } catch (IOException e) {
            throw new SqlHatasi("DOSYA_HATASI", "Sema yazilamadi. Raporu olmayan paketi kullanmayin.");
        }
    }

    private static void tabloKontrol(String ad) {
        if (ad == null || ad.isBlank() || ad.contains("\"") || ad.contains(".")) {
            throw new SqlHatasi("TABLO_ADI", "Semasiz tek tablo adi gerekli");
        }
    }

    public Map<String,Object> tablo(VeritabaniDao db, Path kok, String sema, String tablo, String id, boolean yaz,
                              boolean full, String takmaAd) throws SQLException {
        semaKontrol(db, sema);
        if (full && tablo != null) throw new SqlHatasi("GECERSIZ_ALAN", "full ile tablo birlikte kullanilamaz");
        if (!full) tabloKontrol(tablo);
        if (!yaz && !full) return db.tabloTanimi(sema+"."+tablo, "aktarim");
        if (yaz && id == null) {
            if (!full) throw new SqlHatasi("PAKET", "Once /api/sql/sema-aktar ile paket olusturun");
            id = sema(db, kok, sema, takmaAd, true).get("paket").toString();
        }
        try {
            if (!yaz) return detaylar(db, sema, liste(db, sema, false, new ArrayList<>()), null, null, true);
            if (!id.matches("aktarim-[0-9]+")) throw new SqlHatasi("PAKET", "Gecersiz paket");
            Path paket = cikti(kok).resolve(id);
            Path rapor = paket.resolve("aktarim-raporu.json");
            if (!rapor.toRealPath().equals(rapor)) throw new SqlHatasi("PAKET", "Yonlendirme reddedildi");
            Paket kayit = json.readValue(rapor.toFile(), Paket.class);
            if (!db.hedef().ad().equals(kayit.hedef()) || !sema.equals(kayit.sema()) || !uygun(kayit.takmaAd())
                    || (takmaAd != null && !takmaAd.equals(kayit.takmaAd()))) {
                throw new SqlHatasi("PAKET", "Hedef veya sema uyusmuyor");
            }
            Path dizin = paket.resolve(kayit.takmaAd()).resolve(sema);
            if (!dizin.toRealPath().equals(dizin)) throw new SqlHatasi("PAKET", "Yonlendirme reddedildi");
            List<Kayit> secim = kayit.tablolar();
            if (!full) {
                secim = secim.stream().filter(k -> tablo.equals(k.tablo())).toList();
                if (secim.size()!=1) throw new SqlHatasi("TABLO_ADI", "Tablo katalogda yok");
            }
            return detaylar(db, sema, secim, dizin, id, full);
        } catch (IOException | tools.jackson.core.JacksonException e) {
            throw new SqlHatasi("DOSYA_HATASI", "Paket okunamadi veya detay yazilamadi");
        }
    }

    private Map<String,Object> detaylar(VeritabaniDao db, String sema, List<Kayit> secim, Path dizin,
                                        String id, boolean full) throws SQLException, IOException {
        var hatalar = new LinkedHashMap<String,String>();
        var detay = new ArrayList<Map<String,Object>>();
        int atlanan = 0;
        int sayi = 0;
        for (Kayit k : secim) {
            try {
                tabloKontrol(k.tablo());
                if (!uygun(k.klasor())) throw new SqlHatasi("DOSYA_ADI", "Gecersiz klasor");
                if (dizin != null && Files.exists(dizin.resolve(k.klasor()), java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                    atlanan++;
                    continue;
                }
                var veri = db.tabloTanimi(sema+"."+k.tablo(), "aktarim");
                if (dizin == null) detay.add(veri);
                else tabloYaz(dizin, k.klasor(), sema, k.tablo(), k.aciklama(), veri);
                sayi++;
            } catch (SqlHatasi e) {
                if (!full) throw e;
                hatalar.put(k.tablo(), e.kod());
            } catch (SQLException e) {
                if (!full) throw e;
                hatalar.put(k.tablo(), "METADATA_HATASI");
            }
        }
        var sonuc = new LinkedHashMap<String,Object>();
        sonuc.put("sema", sema);
        sonuc.put("tabloSayisi", sayi);
        sonuc.put("atlanan", atlanan);
        sonuc.put("hataSayisi", hatalar.size());
        if (dizin == null) {
            sonuc.put("tablolar", detay);
            sonuc.put("hatalar", hatalar);
        } else {
            sonuc.put("paket", id);
            sonuc.put("dizin", (full ? dizin : dizin.resolve(secim.getFirst().klasor())).toString());
            if (!hatalar.isEmpty()) {
                Path yol = dizin.getParent().getParent().resolve("hatalar-" + UUID.randomUUID() + ".json");
                kaydet(yol, hatalar);
                sonuc.put("hatalar", yol.toString());
            }
        }
        return sonuc;
    }

    private void semaDosyalari(Path dizin, String iliskiNotu) throws IOException {
        var metin = new StringBuilder("# Fiziksel ilişkiler\n\n");
        if (fk.isEmpty()) metin.append("Okunabilen bir yabancı anahtar bulunamadı.\n");
        for (var bag : fk) {
            for (var c : bag.kolonlar()) {
                metin.append("- ").append(md(bag.kaynak().sema()+"."+bag.kaynak().ad()+"."+c.kolon()))
                        .append(" → ").append(md(bag.referans().sema()+"."+bag.referans().ad()+"."+c.referansKolon())).append("\n");
                iliskiler.ekle(Objects.toString(bag.ad(), ""), bag.kaynak().sema(), bag.kaynak().ad(), c.kolon(),
                        bag.referans().sema(), bag.referans().ad(), c.referansKolon());
            }
        }
        if (iliskiNotu != null && !iliskiNotu.isBlank()) {
            metin.append("\n## Elle girilen ilişkiler\n\n").append(iliskiNotu.strip().replace("\r\n", "\n")).append('\n');
        }
        Files.writeString(dizin.resolve("iliskiler.md"), metin, CREATE_NEW);
        tablolar.yaz(dizin.resolve("tablolar.parquet"));
        iliskiler.yaz(dizin.resolve("iliskiler.parquet"));
        kaydet(dizin.resolve("iliskiler.json"), fk);
    }

    private void kaydet(Path yol, Object veri) throws IOException {
        Files.writeString(yol, json.writerWithDefaultPrettyPrinter().writeValueAsString(veri), CREATE_NEW);
    }

    private static String md(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("|", "&#124;").replaceAll("\\R", " ");
    }

    @SuppressWarnings("unchecked")
    private void tabloYaz(Path dizin, String dosya, String sema, String tablo, String aciklama,
                          Map<String,Object> veri) throws IOException {
        var metin = new StringBuilder("# ").append(md(sema + "." + tablo)).append("\n\n");
        if (!aciklama.isBlank()) metin.append(md(aciklama)).append("\n\n");
        Path klasor = Files.createTempDirectory(dizin.getParent().getParent(), "hazirlaniyor-");
        var ozet = new ParquetYazici("sema", "tablo", "aciklama");
        var kolonlar = new ParquetYazici("sema", "tablo", "kolon", "tip", "bosOlabilir", "aciklama");
        var indeksler = new ParquetYazici("sema", "tablo", "indeks", "benzersiz", "ddl");
        ozet.ekle(sema, tablo, aciklama);
        metin.append("## Kolonlar\n\n| Ad | Tip | NULL olabilir | Açıklama |\n|---|---|---|---|\n");
        for (var k : (List<Map<String,Object>>) veri.get("kolonlar")) {
            String isim = k.get("ad").toString();
            String tip = k.get("tip") + (k.containsKey("boyut") ? "(" + k.get("boyut") + ")" : "");
            String bos = Objects.toString(k.get("bosOlabilir"), "");
            String not = Objects.toString(k.get("aciklama"), "");
            kolonlar.ekle(sema, tablo, isim, tip, bos, not);
            metin.append("| ").append(md(isim)).append(" | ").append(md(tip)).append(" | ")
                    .append(bos.equals("true") ? "Evet" : bos.equals("false") ? "Hayır" : "Bilinmiyor")
                    .append(" | ").append(md(not)).append(" |\n");
        }
        metin.append("\n## İndeksler\n\n");
        var idx = (List<TabloTanimi.Indeks>) veri.get("indeksler");
        if (idx.isEmpty()) metin.append("İndeks bilgisi bulunamadı.\n");
        for (var i : idx) {
            indeksler.ekle(sema, tablo, i.ad(), Boolean.toString(i.benzersiz()), Objects.toString(i.ddl(), ""));
            metin.append("- ").append(md(i.ad())).append(i.benzersiz() ? " (benzersiz)" : "").append("\n");
        }
        veri.remove("iliskiler");
        veri.put("iliskiDosyasi", "../iliskiler.json");
        metin.append("\n[Şemadaki fiziksel ilişkiler](../iliskiler.md)\n");
        for (var u : (List<String>) veri.get("uyarilar")) metin.append("\n> ").append(md(u)).append("\n");
        veri.put("aciklama", aciklama);
        // Sabit dosya adlarıyla çakışan gerçek tablo adlarını koru.
        String kok = dosya.equalsIgnoreCase("indeksler") || dosya.equalsIgnoreCase("kolonlar")
                ? dosya + ".tablo" : dosya;
        kaydet(klasor.resolve(kok + ".json"), veri);
        kaydet(klasor.resolve("indeksler.json"), idx);
        Files.writeString(klasor.resolve(kok + ".md"), metin, CREATE_NEW);
        Files.writeString(klasor.resolve(kok + ".sql"), veri.get("ddl").toString(), CREATE_NEW);
        ozet.yaz(klasor.resolve(kok + ".parquet"));
        kolonlar.yaz(klasor.resolve("kolonlar.parquet"));
        indeksler.yaz(klasor.resolve("indeksler.parquet"));
        Files.move(klasor, dizin.resolve(dosya));
    }
}
