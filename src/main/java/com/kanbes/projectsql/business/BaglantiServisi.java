package com.kanbes.projectsql.business;

import com.kanbes.projectsql.dao.BaglantiDeposu;
import com.kanbes.projectsql.hata.SqlHatasi;
import com.kanbes.projectsql.model.Ayarlar;
import com.kanbes.projectsql.model.Baglanti;
import java.io.IOException;
import java.util.Map;
import java.util.Locale;
import java.security.GeneralSecurityException;
import java.sql.SQLException;
import org.springframework.stereotype.Service;

@Service
public class BaglantiServisi {
    private final Ayarlar ayar;
    private final BaglantiDeposu depo;
    private final SorguIzniServisi izin;

    public BaglantiServisi(Ayarlar ayar, BaglantiDeposu depo, SorguIzniServisi izin) {
        this.ayar = ayar;
        this.depo = depo;
        this.izin = izin;
    }

    public record Ozet(String hedef, String tur, String adres, int port, String veritabani, String sema,
                       String kullanici, String surucu, boolean parolaVar, boolean ozelUrl,
                       boolean ayarlandi, boolean sorguIzni) {}

    public synchronized Map<String, Object> liste() {
        var liste = ayar.hedefler().values().stream().map(h -> new Ozet(
                h.ad(), h.tur().name(), h.adres(), h.port(), h.veritabani(), h.sema(),
                h.kullanici(), h.surucu(), !h.parola().isEmpty(), !h.url().isEmpty(),
                h.dolu(), izin.acikMi(h.ad()))).toList();
        return Map.of("varsayilanHedef", ayar.varsayilanHedef(), "hedefler", liste);
    }

    public synchronized void guncelle(Baglanti bilgi) {
        String ad = bilgi.ad() == null ? "" : bilgi.ad().trim().toLowerCase(Locale.ROOT);
        var eski = ayar.hedefler().get(ad);
        if (eski == null) throw new SqlHatasi("BILINMEYEN_HEDEF", "Bağlantı bulunamadı.");
        boolean ayniSunucu = eski.url().isEmpty() && eski.adres().equalsIgnoreCase(bilgi.adres())
                && eski.port() == bilgi.port() && eski.tur() == bilgi.tur()
                && eski.kullanici().equals(bilgi.kullanici()) && eski.surucu().equals(bilgi.surucu());
        if (!ayniSunucu && !eski.ozellikler().isEmpty()) {
            throw new SqlHatasi("OZEL_AYAR", "Özel JDBC özellikleri olan hedefin sunucusu panelden değiştirilemez.");
        }
        if (bilgi.parola() == null || bilgi.parola().isEmpty()) {
            if (!ayniSunucu && !eski.parola().isEmpty()) {
                throw new SqlHatasi("PAROLA_GEREKLI", "Sunucu, sürücü veya kullanıcı değiştiğinde parolayı yeniden girin.");
            }
            bilgi = bilgi.parolaIle(eski.parola());
        }
        var hedef = bilgi.birlestir(eski);
        kaydet(ad, bilgi, true);
        if (izin.acikMi(ad)) izin.ayarla(ad, false);
        ayar.hedefGuncelle(hedef);
    }

    public synchronized void ekle(Baglanti bilgi) {
        var hedef = bilgi.hedef();
        if (ayar.hedefler().containsKey(hedef.ad())) {
            throw new SqlHatasi("HEDEF_MEVCUT", "Bu bağlantı adı zaten kullanımda.");
        }
        kaydet(hedef.ad(), bilgi, false);
        ayar.hedefEkle(hedef);
        izin.hedefEklendi(hedef.ad());
    }

    private void kaydet(String ad, Baglanti bilgi, boolean guncelle) {
        try {
            depo.kaydet(ad, bilgi, guncelle);
        } catch (SQLException | IOException | GeneralSecurityException e) {
            throw new SqlHatasi("DEPO_HATASI", "Bağlantı kaydedilemedi. Yerel dosya izinlerini kontrol edin.");
        }
    }
}
