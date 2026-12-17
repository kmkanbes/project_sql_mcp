package com.kanbes.projectsql.controller;

import com.kanbes.projectsql.business.SorguIzniServisi;
import com.kanbes.projectsql.controller.dto.SqlIstekleri.SorguIzniIstegi;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sorgu (veri okuma) iznini calisirken acar/kapatir. Yalniz REST: bilerek MCP araci degildir, model kendi iznini
 * acamasin. Token filtresinin arkasindadir. Degisiklik bellektedir; yeniden baslatinca ayardaki degere doner.
 *
 * <pre>
 *   {"hedef":"postgre","acik":true}   ac
 *   {"hedef":"postgre","acik":false}  kapat
 *   {}                                yalniz durumu goster
 * </pre>
 */
@RestController
@ConditionalOnWebApplication
public class SorguIzniController {

    private final SorguIzniServisi servis;

    public SorguIzniController(SorguIzniServisi servis) {
        this.servis = servis;
    }

    @PostMapping(path = "/api/sql/sorgu-izni", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> sorguIzni(@RequestBody(required = false) SorguIzniIstegi istek) {
        if (istek == null || istek.acik() == null) {
            return servis.durum();
        }
        return servis.ayarla(istek.hedef(), istek.acik());
    }
}
