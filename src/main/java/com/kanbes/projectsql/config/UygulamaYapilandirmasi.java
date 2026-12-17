package com.kanbes.projectsql.config;

import com.kanbes.projectsql.model.Ayarlar;
import com.kanbes.projectsql.dao.BaglantiDeposu;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.json.McpJsonMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Ortak bean'ler: dogrulanmis ayarlar ve MCP JSON donusturucusu. */
@Configuration(proxyBeanMethods = false)
public class UygulamaYapilandirmasi {

    /** Goreli yollar (cikti, denetim, iliski dosyasi) uygulama dizinine gore cozulur (bkz. {@link UygulamaDizini}). */
    @Bean
    public Ayarlar ayarlar(ProjectSqlProperties properties, BaglantiDeposu depo)
            throws java.io.IOException, java.sql.SQLException, java.security.GeneralSecurityException {
        Ayarlar ayar = AyarlarDonusturucu.donustur(properties, UygulamaDizini.kok());
        var eskiHedefler = ayar.hedefler();
        for (var bilgi : depo.oku()) {
            var eski = eskiHedefler.get(bilgi.hedef().ad());
            ayar.hedefGuncelle(bilgi.birlestir(eski));
        }
        return ayar;
    }

    @Bean
    public McpJsonMapper mcpJsonMapper() {
        return McpJsonDefaults.getMapper();
    }
}
