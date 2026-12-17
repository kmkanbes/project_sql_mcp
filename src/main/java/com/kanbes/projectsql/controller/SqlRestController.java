package com.kanbes.projectsql.controller;

import com.kanbes.projectsql.business.SemaAktarimServisi;
import com.kanbes.projectsql.business.SqlSorguServisi;
import com.kanbes.projectsql.business.SqlUretimServisi;
import com.kanbes.projectsql.controller.dto.SqlIstekleri.HedefIstegi;
import com.kanbes.projectsql.controller.dto.SqlIstekleri.KontrolIstegi;
import com.kanbes.projectsql.controller.dto.SqlIstekleri.SemaAktarIstegi;
import com.kanbes.projectsql.controller.dto.SqlIstekleri.SorgulaIstegi;
import com.kanbes.projectsql.controller.dto.SqlIstekleri.TabloAktarIstegi;
import com.kanbes.projectsql.controller.dto.SqlIstekleri.TabloDdlIstegi;
import com.kanbes.projectsql.controller.dto.SqlIstekleri.TabloIstegi;
import com.kanbes.projectsql.controller.dto.SqlIstekleri.TablolarIstegi;
import com.kanbes.projectsql.controller.dto.SqlIstekleri.UretIstegi;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** MCP araclarinin REST karsiliklari: /api/sql/{arac-adi}. Hepsi POST ve JSON govde alir. */
@RestController
@ConditionalOnWebApplication
@RequestMapping(path = "/api/sql", consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE)
public class SqlRestController {

    private final SqlSorguServisi sorgu;
    private final SemaAktarimServisi aktarim;
    private final SqlUretimServisi uretim;

    public SqlRestController(SqlSorguServisi sorgu, SemaAktarimServisi aktarim, SqlUretimServisi uretim) {
        this.sorgu = sorgu;
        this.aktarim = aktarim;
        this.uretim = uretim;
    }

    @PostMapping("/hedefleri")
    public Map<String, Object> hedefleri(@RequestBody(required = false) HedefIstegi istek) {
        return sorgu.hedefler();
    }

    @PostMapping("/baglanti-kontrol")
    public Map<String, Object> baglantiKontrol(@RequestBody HedefIstegi istek) {
        return sorgu.baglantiKontrol(istek.hedef());
    }

    @PostMapping("/tablolar")
    public Map<String, Object> tablolar(@RequestBody TablolarIstegi istek) {
        return sorgu.tablolar(istek.hedef(), istek.ara());
    }

    @PostMapping("/tablo-yapisi")
    public Map<String, Object> tabloYapisi(@RequestBody TabloIstegi istek) {
        return sorgu.tabloYapisi(istek.hedef(), istek.tablo());
    }

    @PostMapping("/tablo-ddl")
    public Map<String, Object> tabloDdl(@RequestBody TabloDdlIstegi istek) {
        return sorgu.tabloDdl(istek.hedef(), istek.tablo(), istek.bolum(), istek.dosya());
    }

    @PostMapping("/sema-aktar")
    public Map<String, Object> semaAktar(@RequestBody SemaAktarIstegi istek) {
        return aktarim.semaAktar(istek.hedef(), istek.sema(), istek.takmaAd(), Boolean.TRUE.equals(istek.kaydet()));
    }

    @PostMapping("/tablo-aktar")
    public Map<String, Object> tabloAktar(@RequestBody TabloAktarIstegi istek) {
        return aktarim.tabloAktar(istek.hedef(), istek.sema(), istek.tablo(), istek.paket(),
                Boolean.TRUE.equals(istek.kaydet()), Boolean.TRUE.equals(istek.full()), istek.takmaAd());
    }

    @PostMapping("/uret")
    public Map<String, Object> uret(@RequestBody UretIstegi istek) {
        return uretim.uret(istek.hedef(), istek.tablo(), istek.joinTablo(), istek.iliski());
    }

    @PostMapping("/kontrol")
    public Map<String, Object> kontrol(@RequestBody KontrolIstegi istek) {
        return sorgu.kontrol(istek.hedef(), istek.sql());
    }

    @PostMapping("/sorgula")
    public Map<String, Object> sorgula(@RequestBody SorgulaIstegi istek) {
        return sorgu.sorgula(istek.hedef(), istek.sql(), istek.enFazlaSatir());
    }
}
