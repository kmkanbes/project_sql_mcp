package com.kanbes.projectsql;

import com.kanbes.projectsql.cli.CalismaModu;
import com.kanbes.projectsql.config.AyarDosyasi;
import com.kanbes.projectsql.mcp.StdioMcpSunucusu;
import java.io.PrintStream;
import java.util.HashMap;
import java.util.Map;
import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * PostgreSQL ve Sybase icin salt okunur SQL MCP sunucusu.
 * Katmanlar: controller (REST, MCP HTTP) -> business (is kurallari) -> dao (sorgular) -> jdbc (baglanti, zaman asimi).
 * Calisma modlari icin bkz. {@link CalismaModu}.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class ProjectSqlMcpApplication {

    public static void main(String[] args) {
        CalismaModu calisma;
        try {
            calisma = CalismaModu.coz(args);
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.exit(2);
            return;
        }
        SpringApplication uygulama = new SpringApplication(ProjectSqlMcpApplication.class);
        Map<String, Object> varsayilanlar = new HashMap<>(Map.of(
                "calisma.mod", calisma.mod().name(),
                "calisma.kontrol-hedefi", calisma.kontrolHedefi()));
        // Spring AI MCP sunucusu (application.yml -> spring.ai.mcp.server): HTTP'de durumsuz /mcp, stdio'da stdin/stdout,
        // diger komutlarda (--kontrol, --token-*) hic kurulmaz.
        switch (calisma.mod()) {
            case HTTP -> { }
            case STDIO -> {
                varsayilanlar.put("calisma.mcp-stdio", "true");
                varsayilanlar.put("calisma.mcp-protokol", "STREAMABLE");
            }
            default -> varsayilanlar.put("calisma.mcp-acik", "false");
        }
        // config.json calisma klasorunde, jar'in yaninda veya proje kokunde (jar build/libs altindaysa) aranir;
        // PROJECT_SQL_CONFIG (ortam degiskeni / --PROJECT_SQL_CONFIG=) verilmisse o ustun gelir.
        AyarDosyasi.bul().ifPresent(dosya ->
                varsayilanlar.put(AyarDosyasi.DEGISKEN, dosya.toString().replace('\\', '/')));
        uygulama.setDefaultProperties(varsayilanlar);
        if (calisma.mod() == CalismaModu.Mod.STDIO) {
            // stdout yalniz MCP iletilerine aittir; Spring gunlukleri ve kutuphane ciktilari stderr'e gider.
            PrintStream mcpCikisi = System.out;
            System.setOut(System.err);
            StdioMcpSunucusu.cikisAyarla(mcpCikisi);
            uygulama.setBannerMode(Banner.Mode.OFF);
        }
        if (!calisma.web()) {
            uygulama.setWebApplicationType(WebApplicationType.NONE);
            uygulama.setLogStartupInfo(false); // komut ciktisi Spring acilis satirlariyla karismasin
        }
        ConfigurableApplicationContext baglam = uygulama.run(calisma.springArgumanlari());
        if (!calisma.web()) {
            System.exit(SpringApplication.exit(baglam));
        }
    }
}
