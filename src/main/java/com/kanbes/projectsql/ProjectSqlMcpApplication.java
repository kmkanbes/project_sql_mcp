package com.kanbes.projectsql;

import com.kanbes.projectsql.config.CalismaModu;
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
        Map<String, Object> varsayilanlar = new HashMap<>();
        varsayilanlar.put("calisma.mod", calisma.mod().name());
        varsayilanlar.put("calisma.mcp-stdio", !calisma.web());
        varsayilanlar.put("calisma.mcp-protokol", calisma.web() ? "STATELESS" : "STREAMABLE");
        uygulama.setDefaultProperties(varsayilanlar);
        if (calisma.mod() == CalismaModu.Mod.STDIO) {
            // stdout yalniz MCP iletilerine aittir; Spring gunlukleri ve kutuphane ciktilari stderr'e gider.
            PrintStream mcpCikisi = System.out;
            System.setOut(System.err);
            StdioMcpSunucusu.cikisAyarla(mcpCikisi);
            uygulama.setBannerMode(Banner.Mode.OFF);
            uygulama.setWebApplicationType(WebApplicationType.NONE);
            uygulama.setLogStartupInfo(false); // komut ciktisi Spring acilis satirlariyla karismasin
        }
        ConfigurableApplicationContext baglam = uygulama.run(calisma.springArgumanlari());
        if (!calisma.web()) {
            System.exit(SpringApplication.exit(baglam));
        }
    }
}
