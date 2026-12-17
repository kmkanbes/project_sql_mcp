package com.kanbes.projectsql.config;

import com.kanbes.projectsql.model.Ayarlar;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.json.McpJsonMapper;
import java.nio.file.Path;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Ortak bean'ler: dogrulanmis ayarlar ve MCP JSON donusturucusu. */
@Configuration(proxyBeanMethods = false)
public class UygulamaYapilandirmasi {

    /** Goreli yollar (cikti, denetim, iliski dosyasi) calisma klasorune gore cozulur. IntelliJ'de: $PROJECT_DIR$. */
    @Bean
    public Ayarlar ayarlar(ProjectSqlProperties properties) {
        return AyarlarDonusturucu.donustur(properties, Path.of(""));
    }

    @Bean
    public McpJsonMapper mcpJsonMapper() {
        return McpJsonDefaults.getMapper();
    }
}
