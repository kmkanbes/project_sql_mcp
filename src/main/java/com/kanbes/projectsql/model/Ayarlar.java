package com.kanbes.projectsql.model;

import com.kanbes.projectsql.hata.SqlHatasi;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Dogrulanmis calisma ayarlari. Spring (project-sql.*) degerlerinden
 * {@link com.kanbes.projectsql.config.AyarlarDonusturucu} uretir; yerel hedefler calisma sirasinda eklenebilir.
 */
public record Ayarlar(String varsayilanHedef, Map<String, Hedef> hedefler, Sinirlar sinirlar,
                      List<Pattern> hassasKolonlar, Set<String> hassasOlmayanKolonlar,
                      boolean denetimAcik, Path denetimDosyasi, Path ciktiKlasoru) {

    public Ayarlar {
        hedefler = new java.util.LinkedHashMap<>(hedefler);
    }

    public synchronized Map<String, Hedef> hedefler() {
        return Map.copyOf(hedefler);
    }

    public synchronized String varsayilanHedef() {
        Hedef secili = hedefler.get(varsayilanHedef);
        if (secili != null) return varsayilanHedef;
        return hedefler.values().stream().filter(Hedef::dolu).map(Hedef::ad).findFirst().orElse(varsayilanHedef);
    }

    public synchronized void hedefEkle(Hedef hedef) {
        if (hedefler.putIfAbsent(hedef.ad(), hedef) != null) {
            throw new SqlHatasi("HEDEF_MEVCUT", "Bu bağlantı adı zaten kullanımda.");
        }
    }

    public synchronized void hedefGuncelle(Hedef hedef) {
        hedefler.put(hedef.ad(), hedef);
    }

    public enum Tur { POSTGRESQL, SYBASE }

    /**
     * Bir veritabani baglantisi. sorguIzni=false ise yalniz tablo kesfi (liste, yapi, DDL, aktarim, SQL taslagi)
     * yapilir; sql_sorgula veri okumaz.
     */
    public record Hedef(String ad, Tur tur, String url, String adres, int port, String veritabani,
                        String kullanici, String parola, String sema, List<String> izinliSemalar,
                        List<String> izinliTablolar, List<String> yasakTablolar, List<String> izinliFonksiyonlar,
                        boolean disTablolar, String rol, String surucu, Map<String, String> ozellikler,
                        boolean sorguIzni) {

        public boolean dolu() {
            return !url.isEmpty() || (!adres.isEmpty() && !veritabani.isEmpty() && !kullanici.isEmpty());
        }

        /** Parola hicbir kayitta veya mesajda gorunmesin. */
        @Override
        public String toString() {
            return "Hedef[" + ad + ", " + tur + "]";
        }
    }

    public record Sinirlar(int varsayilanSatir, int enFazlaSatir, int enFazlaKarakter, int enFazlaHucreKarakter,
                           int enFazlaSqlKarakter, int zamanAsimiSaniye, int baglantiZamanAsimiSaniye,
                           double enFazlaPlanMaliyeti) {
    }

    public synchronized Hedef hedef(String istenen) {
        String ad = istenen == null || istenen.isBlank() ? varsayilanHedef() : istenen.trim().toLowerCase(Locale.ROOT);
        Hedef hedef = hedefler.get(ad);
        if (hedef == null) {
            throw new SqlHatasi("BILINMEYEN_HEDEF",
                    "Bilinmeyen hedef: " + ad + ". Tanimli hedefler: " + hedefler.keySet());
        }
        if (!hedef.dolu()) {
            throw new SqlHatasi("AYAR_HATASI", "'" + ad + "' hedefinin baglanti bilgileri bos. Panelde baglanti bilgilerini tamamlayin.");
        }
        return hedef;
    }

    /** En az bir hedefte sorgu calistirma izni var mi? Yoksa sql_sorgula araci hic sunulmaz. */
    public synchronized boolean sorguAcikHedefVar() {
        return hedefler.values().stream().anyMatch(Hedef::sorguIzni);
    }

    public boolean hassasMi(String kolon) {
        return kolon != null && !hassasOlmayanKolonlar.contains(kolon.toLowerCase(Locale.ROOT))
                && hassasKolonlar.stream().anyMatch(d -> d.matcher(kolon).find());
    }
}
