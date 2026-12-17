package com.kanbes.projectsql.config;

import com.kanbes.projectsql.model.Ayarlar;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.json.McpJsonMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/** Ortak bean'ler: dogrulanmis ayarlar ve MCP JSON donusturucusu. */
@Configuration(proxyBeanMethods = false)
public class UygulamaYapilandirmasi {

    /** Goreli yollar (cikti, denetim, iliski dosyasi) config.json'un klasorune gore cozulur (bkz. {@link AyarDosyasi}). */
    @Bean
    public Ayarlar ayarlar(ProjectSqlProperties properties, Environment ortam) {
        return AyarlarDonusturucu.donustur(properties, AyarDosyasi.kok(ortam));
    }

    @Bean
    public McpJsonMapper mcpJsonMapper() {
        return McpJsonDefaults.getMapper();
    }
}
