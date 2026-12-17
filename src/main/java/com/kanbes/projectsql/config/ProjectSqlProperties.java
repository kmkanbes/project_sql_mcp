package com.kanbes.projectsql.config;

import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * config.json icindeki uygulama ayarlari ({@code project-sql.*} olarak baglanir; application.yml'de bu ayar yoktur). Bilinmeyen anahtar baslangicta hata verir:
 * yazim yanlisi yuzunden bir kontrol sessizce devre disi kalmasin.
 * Degerler {@link AyarlarDonusturucu} ile dogrulanip {@link com.kanbes.projectsql.model.Ayarlar} olur.
 */
@ConfigurationProperties(prefix = "project-sql", ignoreUnknownFields = false)
public record ProjectSqlProperties(
        String varsayilanHedef,
        Map<String, HedefAyari> hedefler,
        @DefaultValue Sinirlar sinirlar,
        List<String> hassasKolonlar,
        List<String> hassasOlmayanKolonlar,
        @DefaultValue Denetim denetim,
        @DefaultValue("ciktilar") String ciktiKlasoru,
        @DefaultValue("iliskiler.json") String iliskiDosyasi,
        @DefaultValue("project-sql-token.txt") String tokenDosyasi) {

    public record HedefAyari(
            String tur,
            @DefaultValue("") String url,
            @DefaultValue("") String adres,
            Integer port,
            @DefaultValue("") String veritabani,
            @DefaultValue("") String kullanici,
            @DefaultValue("") String parola,
            String sema,
            List<String> izinliSemalar,
            List<String> izinliTablolar,
            List<String> yasakTablolar,
            List<String> izinliFonksiyonlar,
            @DefaultValue("false") boolean disTablolar,
            @DefaultValue("otomatik") String rol,
            @DefaultValue("otomatik") String surucu,
            Map<String, String> ozellikler,
            @DefaultValue("false") boolean sorguIzni) {
    }

    public record Sinirlar(
            @DefaultValue("100") int varsayilanSatir,
            @DefaultValue("1000") int enFazlaSatir,
            @DefaultValue("40000") int enFazlaKarakter,
            @DefaultValue("2000") int enFazlaHucreKarakter,
            @DefaultValue("20000") int enFazlaSqlKarakter,
            @DefaultValue("30") int zamanAsimiSaniye,
            @DefaultValue("10") int baglantiZamanAsimiSaniye,
            @DefaultValue("0") double enFazlaPlanMaliyeti) {
    }

    public record Denetim(
            @DefaultValue("true") boolean acik,
            @DefaultValue("gunluk/denetim.jsonl") String dosya) {
    }
}
