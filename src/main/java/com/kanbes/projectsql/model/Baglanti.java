package com.kanbes.projectsql.model;

import com.kanbes.projectsql.hata.SqlHatasi;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Ekrandan JDBC URL veya serbest sürücü parametresi kabul edilmez. */
public record Baglanti(String ad, Ayarlar.Tur tur, String adres, int port, String veritabani,
                       String kullanici, String parola, String sema, String surucu) {
    public Ayarlar.Hedef hedef() {
        String adim = alan(ad, "[A-Za-z0-9_-]{1,64}").toLowerCase(Locale.ROOT);
        String sunucu = alan(adres, "[A-Za-z0-9.-]{1,253}");
        String vt = alan(veritabani, "[\\p{L}0-9_$.-]{1,128}");
        String sahip = alan(sema, "[\\p{L}0-9_$-]{1,128}");
        if (tur == null || port < 1 || port > 65535 || kullanici == null || kullanici.isBlank()
                || kullanici.length() > 256 || parola == null || parola.length() > 4096) {
            throw gecersiz();
        }
        String driver = surucu == null ? "otomatik" : surucu;
        if (!List.of("otomatik", "jconnect", "jtds").contains(driver)
                || tur == Ayarlar.Tur.POSTGRESQL && !driver.equals("otomatik")) throw gecersiz();
        return new Ayarlar.Hedef(adim, tur, "", sunucu, port, vt, kullanici.trim(), parola, sahip,
                List.of(sahip), List.of(), List.of(), List.of(), false, "otomatik", driver, Map.of(), false);
    }

    public Baglanti parolaIle(String yeni) {
        return new Baglanti(ad, tur, adres, port, veritabani, kullanici, yeni, sema, surucu);
    }

    /** Panelde değiştirilemeyen tablo ve işlev kısıtlarını koru. */
    public Ayarlar.Hedef birlestir(Ayarlar.Hedef eski) {
        var h = hedef();
        if (eski == null) return h;
        var semalar = eski.izinliSemalar();
        if (semalar.equals(List.of(eski.sema()))) semalar = List.of(h.sema());
        else if (!semalar.contains(h.sema()) && !semalar.contains("*")) {
            throw new SqlHatasi("SEMA_YASAK", "Şema izin verilen şemalar arasında değil.");
        }
        return new Ayarlar.Hedef(h.ad(), h.tur(), "", h.adres(), h.port(), h.veritabani(), h.kullanici(),
                h.parola(), h.sema(), semalar, eski.izinliTablolar(), eski.yasakTablolar(), eski.izinliFonksiyonlar(),
                eski.disTablolar(), eski.rol(), h.surucu(), eski.ozellikler(), false);
    }

    private static String alan(String deger, String desen) {
        if (deger == null || !deger.trim().matches(desen)) throw gecersiz();
        return deger.trim();
    }

    private static SqlHatasi gecersiz() {
        return new SqlHatasi("GECERSIZ_BAGLANTI", "Bağlantı adı, sunucu, port, veritabanı, şema ve kullanıcıyı kontrol edin.");
    }

    @Override public String toString() { return "Baglanti[***]"; }
}
