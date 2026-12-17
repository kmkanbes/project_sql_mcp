package com.kanbes.projectsql.business;

import com.kanbes.projectsql.hata.SqlHatasi;
import com.kanbes.projectsql.model.Ayarlar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Hedef bazinda sorgu (veri okuma) izni. Baslangic degeri ayardan ({@code sorgu-izni}, varsayilan false) gelir;
 * HTTP modunda {@code POST /api/sql/sorgu-izni} ile calisirken acilip kapatilabilir. Degisiklik yalniz bellektedir:
 * uygulama yeniden baslayinca ayardaki degere doner. MCP araci olarak sunulmaz; model kendi iznini acamaz.
 */
@Component
public class SorguIzniServisi {

    private static final Logger LOG = LoggerFactory.getLogger(SorguIzniServisi.class);

    private final Ayarlar ayar;
    private final Map<String, Boolean> durum = new ConcurrentHashMap<>();
    private final List<Runnable> dinleyiciler = new CopyOnWriteArrayList<>();

    public SorguIzniServisi(Ayarlar ayar) {
        this.ayar = ayar;
        ayar.hedefler().forEach((ad, h) -> durum.put(ad, h.sorguIzni()));
    }

    void hedefEklendi(String ad) {
        durum.putIfAbsent(ad, false);
    }

    public boolean acikMi(String hedefAdi) {
        return durum.getOrDefault(ad(hedefAdi), false);
    }

    public boolean herhangiAcik() {
        return durum.containsValue(Boolean.TRUE);
    }

    /** Izni degistirir, denetim kaydina yazar ve (degistiyse) dinleyicileri (MCP arac listesi) haberdar eder. */
    public synchronized Map<String, Object> ayarla(String hedefAdi, boolean acik) {
        String ad = ad(hedefAdi);
        if (!durum.containsKey(ad)) {
            throw new SqlHatasi("BILINMEYEN_HEDEF", "Bilinmeyen hedef: " + ad + ". Tanimli hedefler: " + durum.keySet());
        }
        boolean onceki = durum.put(ad, acik);
        DenetimKaydi.hazirla(ayar);
        DenetimKaydi.yaz(ayar, "sorgu_izni", ad, acik ? "ACILDI" : "KAPATILDI", null, null, 0);
        LOG.warn("'{}' hedefinde sorgu izni {} (yeniden baslatinca ayardaki degere doner)", ad, acik ? "ACILDI" : "KAPATILDI");
        if (onceki != acik) {
            dinleyiciler.forEach(Runnable::run);
        }
        return durum();
    }

    public Map<String, Object> durum() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("hedefler", new TreeMap<>(durum));
        m.put("kalici", false);
        m.put("not", "Degisiklik bellektedir; uygulama yeniden baslayinca sorgu-izni ayarindaki degere doner.");
        return m;
    }

    public void dinle(Runnable dinleyici) {
        dinleyiciler.add(dinleyici);
    }

    private String ad(String hedefAdi) {
        return hedefAdi == null || hedefAdi.isBlank() ? ayar.varsayilanHedef() : hedefAdi.trim().toLowerCase(Locale.ROOT);
    }
}
