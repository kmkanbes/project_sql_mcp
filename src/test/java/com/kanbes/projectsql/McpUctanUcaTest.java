package com.kanbes.projectsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Derlenen jar'i ayri bir surec olarak baslatir ve resmi MCP istemcisiyle stdio uzerinden konusur. */
class McpUctanUcaTest {

    @TempDir
    Path klasor;

    @Test
    void gercekIstemciyle() throws Exception {
        Path config = Yardimci.pgConfig(klasor, GeciciPostgres.al(), "okur", "", "");
        ServerParameters p = ServerParameters.builder(Path.of(System.getProperty("java.home"), "bin", "java").toString())
                .args("-jar", System.getProperty("testJar"), "--stdio", "--PROJECT_SQL_CONFIG=" + klasor.resolve("config-yok.json"),
                        "--spring.config.additional-location=file:" + config.toAbsolutePath(),
                        "--project-sql.cikti-klasoru=" + klasor.resolve("ciktilar"),
                        "--project-sql.denetim.dosya=" + klasor.resolve("gunluk/denetim.jsonl"),
                        "--project-sql.iliski-dosyasi=" + klasor.resolve("iliskiler.json")).build();
        try (McpSyncClient istemci = McpClient.sync(new StdioClientTransport(p, McpJsonDefaults.getMapper()))
                .requestTimeout(Duration.ofSeconds(60)).build()) {
            assertEquals("project-sql", istemci.initialize().serverInfo().name());
            // Sema/tablo aktarimi bilerek MCP'de yok (yalniz REST); PostgresTest.semaVeTabloAktarimi kapsar.
            assertEquals(List.of("sql_baglanti_kontrol", "sql_hedefleri", "sql_kontrol", "sql_sorgula", "sql_tablo_ddl", "sql_tablo_yapisi",
                    "sql_tablolar", "sql_uret"), istemci.listTools().tools().stream().map(Tool::name).sorted().toList());
            var oner = cagir(istemci, "sql_uret", Map.of("tablo","kullanici","join_tablo","strateji"));
            assertFalse(oner.isError(), metin(oner));
            assertTrue(metin(oner).contains("INNER JOIN") && metin(oner).contains("indeksOnerileri"));

            CallToolResult r = cagir(istemci, "sql_sorgula",
                    Map.of("sql", "select id, ad from strateji order by id", "en_fazla_satir", "2"));
            assertTrue(!r.isError() && metin(r).contains("strateji ğüşİ 2") && metin(r).contains("\"satirSayisi\":2"), metin(r));
            r = cagir(istemci, "sql_sorgula", Map.of("sql", "delete from strateji"));
            assertTrue(r.isError() && metin(r).startsWith("YALNIZ_SELECT"), metin(r));
            r = cagir(istemci, "sql_sorgula", Map.of("sql", "select * from kullanici"));
            assertTrue(metin(r).contains("\"parola_hash\":\"***\"") && metin(r).contains("\"renk\":\"mavi\""), metin(r));
            assertFalse(metin(r).contains("SIZINTI"), metin(r));
            assertTrue(cagir(istemci, "sql_sorgula", Map.of()).isError());
            for (String ad : List.of("sql_hedefleri", "sql_baglanti_kontrol", "sql_tablolar")) {
                r = cagir(istemci, ad, Map.of());
                assertFalse(r.isError(), metin(r));
                assertFalse(metin(r).contains(GeciciPostgres.PAROLA) || metin(r).contains("127.0.0.1"), metin(r));
            }
            assertFalse(cagir(istemci, "sql_tablo_yapisi", Map.of("tablo", "strateji")).isError());
            r = cagir(istemci, "sql_tablo_ddl", Map.of("tablo", "kullanici"));
            assertFalse(r.isError(), metin(r));
            assertTrue(metin(r).contains("CREATE TABLE") && metin(r).contains("referansKolon"), metin(r));
            r = cagir(istemci, "sql_tablo_ddl", Map.of("tablo", "kullanici", "dosya", "rapor.json"));
            assertFalse(r.isError(), metin(r));
            assertFalse(metin(r).contains("CREATE TABLE"));
            assertTrue(java.nio.file.Files.readString(klasor.resolve("ciktilar/rapor.json")).contains("CREATE TABLE"));
            assertTrue(metin(cagir(istemci, "sql_kontrol", Map.of("sql", "select 1"))).contains("\"izinli\":true"));
        }
    }

    private static CallToolResult cagir(McpSyncClient istemci, String ad, Map<String, Object> arg) {
        return istemci.callTool(CallToolRequest.builder(ad).arguments(arg).build());
    }

    private static String metin(CallToolResult r) {
        return ((TextContent) r.content().getFirst()).text();
    }
}
