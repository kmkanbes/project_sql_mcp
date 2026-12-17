package com.kanbes.projectsql;

import io.modelcontextprotocol.json.McpJsonDefaults;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class SqlRestControllerTest {
    @TempDir Path klasor;
    private final HttpClient client = HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY).build();

    private String token;

    private SqlRestController baslat(Path config) throws Exception {
        var araclar = Ana.araclar(new SorguServisi(config), McpJsonDefaults.getMapper());
        Path yerel = klasor.resolve("test.json");
        java.nio.file.Files.writeString(yerel, "{}");
        token = HttpTokenServisi.okuVeyaOlustur(yerel);
        var controller = new SqlRestController(0, yerel, araclar, "test");
        controller.baslat();
        return controller;
    }

    private HttpResponse<String> post(SqlRestController c, String yol, String govde, String token) throws Exception {
        var istek = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + c.port() + yol))
                .header("Content-Type", "application/json").header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofString(govde)).build();
        return client.send(istek, HttpResponse.BodyHandlers.ofString());
    }

    @Test void tokenYenileme() throws Exception {
        try (var c = baslat(Path.of(System.getProperty("projectsql.kok"), "config.ornek.json"))) {
            assertEquals(401, post(c, "/api/token/yenile", "{}", "yanlis").statusCode());
            var yanit = post(c, "/api/token/yenile", "{}", token);
            assertEquals(200, yanit.statusCode());
            assertEquals("{\"yenilendi\":true}", yanit.body());
            assertEquals(401, post(c, "/api/sql/hedefleri", "{}", token).statusCode());
            var yeni = HttpTokenServisi.okuVeyaOlustur(klasor.resolve("test.json"));
            assertEquals(200, post(c, "/api/sql/hedefleri", "{}", yeni).statusCode());
        }
    }

    @Test void erisimVeMcp() throws Exception {
        try (var c = baslat(Path.of(System.getProperty("projectsql.kok"), "config.ornek.json"))) {
            assertEquals(401, post(c, "/mcp", "{}", "yanlis").statusCode());
            assertEquals(401, post(c, "/api/sql/hedefleri", "{}", "yanlis").statusCode());
            assertEquals(400, post(c, "/api/sql/hedefleri", "{", token).statusCode());
            assertEquals(200, post(c, "/api/sql/hedefleri", "{}", token).statusCode());
            var liste = post(c, "/mcp", """
                    {"jsonrpc":"2.0","id":1,"method":"tools/list","params":{}}
                    """, token);
            assertEquals(200, liste.statusCode());
            assertTrue(liste.body().contains("sql_sorgula"));
        }
    }

    @Test void postgresSaltOkuma() throws Exception {
        try (var c = baslat(Yardimci.pgConfig(klasor, GeciciPostgres.al(), "okur", "", ""))) {
            for (String komut : new String[]{"DELETE FROM strateji", "UPDATE strateji SET id=5",
                    "INSERT INTO strateji(id) VALUES(7)", "DROP TABLE strateji"}) {
                var ret = post(c, "/api/sql/sorgula", "{\"sql\":\"" + komut + "\"}", token);
                assertEquals(400, ret.statusCode(), ret.body());
                assertTrue(ret.body().contains("YALNIZ_SELECT"));
            }
            var sonuc = post(c, "/api/sql/sorgula", """
                    {"sql":"WITH x AS (SELECT id FROM strateji) SELECT id FROM x","en_fazla_satir":1}
                    """, token);
            assertEquals(200, sonuc.statusCode(), sonuc.body());
            assertTrue(sonuc.body().contains("\"satirSayisi\":1"));
        }
    }
}
