package com.kanbes.projectsql.controller.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * REST istek govdeleri. Alan adlari MCP arac argumanlariyla aynidir. Bilinmeyen alan 400 GECERSIZ_ALAN doner
 * (spring.jackson.deserialization.fail-on-unknown-properties=true).
 */
public final class SqlIstekleri {

    private SqlIstekleri() {
    }

    public record HedefIstegi(String hedef) {
    }

    public record TablolarIstegi(String ara, String hedef) {
    }

    public record TabloIstegi(String tablo, String hedef) {
    }

    public record TabloDdlIstegi(String tablo, String hedef, String bolum, String dosya) {
    }

    /**
     * klasor: paketin yazilacagi tam yol; bos ise ayarlardaki cikti klasoru.
     * iliski_notu: elle yazilan Markdown; iliskiler.md'ye eklenir.
     */
    public record SemaAktarIstegi(String hedef, String sema, Boolean kaydet,
                                  @JsonProperty("takma_ad") String takmaAd, String klasor,
                                  @JsonProperty("iliski_notu") String iliskiNotu) {
    }

    /** klasor: paketin bulundugu/yazilacagi tam yol; paket verilmisse sema-aktar ile ayni olmali. */
    public record TabloAktarIstegi(String hedef, String sema, String tablo, Boolean kaydet, Boolean full,
                                   @JsonProperty("takma_ad") String takmaAd, String paket, String klasor) {
    }

    public record KontrolIstegi(String sql, String hedef) {
    }

    public record SorgulaIstegi(String sql, String hedef, @JsonProperty("en_fazla_satir") Integer enFazlaSatir) {
    }

    /** acik bos ise yalniz durumu dondurur. hedef bos ise varsayilan hedef. */
    public record SorguIzniIstegi(String hedef, Boolean acik) {
    }

    /** Hata yaniti: sabit kod ve parola/adres icermeyen mesaj. */
    public record HataYaniti(String kod, String mesaj) {
    }
}
