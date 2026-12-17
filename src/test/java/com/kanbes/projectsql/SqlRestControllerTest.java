package com.kanbes.projectsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kanbes.projectsql.business.TokenServisi;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

/** Gercek Spring Boot uygulamasini rastgele portta baslatir; REST, MCP HTTP, token ve hata kodlarini dener. */
@SuppressWarnings("try") // try-with-resources yalniz uygulamayi kapatmak icin
class SqlRestControllerTest {
    @TempDir Path klasor;
    private final HttpClient client = HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY).build();

    private String token;
    private int port;

    private ConfigurableApplicationContext baslat(Path config) throws Exception {
        Path tokenDosyasi = klasor.resolve("project-sql-token.txt");
        List<String> args = new ArrayList<>(List.of("--server.port=0", "--PROJECT_SQL_DATA=" + klasor.resolve("veri"),
                "--project-sql.token-dosyasi=" + tokenDosyasi,
                "--project-sql.cikti-klasoru=" + klasor.resolve("ciktilar"),
                "--project-sql.denetim.dosya=" + klasor.resolve("gunluk/denetim.jsonl")));
        if (config != null) args.add("--spring.config.additional-location=file:" + config.toAbsolutePath());
        var baglam = new SpringApplicationBuilder(ProjectSqlMcpApplication.class).run(args.toArray(String[]::new));
        port = ((WebServerApplicationContext) baglam).getWebServer().getPort();
        token = new TokenServisi(tokenDosyasi).okuVeyaOlustur();
        return baglam;
    }

    private HttpResponse<String> post(String yol, String govde, String token) throws Exception {
        var istek = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + yol))
                .header("Content-Type", "application/json").header("Authorization", "Bearer " + token)
                // MCP Streamable HTTP istemcisi ikisini de kabul ettigini bildirmeli (Spring AI yoksa 400 doner)
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(govde)).build();
        return client.send(istek, HttpResponse.BodyHandlers.ofString());
    }

    private String araclar() throws Exception {
        var liste = post("/mcp", "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\",\"params\":{}}", token);
        assertEquals(200, liste.statusCode());
        return liste.body();
    }

    @Test void tokenYenileme() throws Exception {
        try (var c = baslat(null)) {
            assertEquals(401, post("/api/token/yenile", "{}", "yanlis").statusCode());
            var yanit = post("/api/token/yenile", "{}", token);
            assertEquals(200, yanit.statusCode());
            assertEquals("{\"yenilendi\":true}", yanit.body());
            assertEquals(401, post("/api/sql/hedefleri", "{}", token).statusCode());
            var yeni = new TokenServisi(klasor.resolve("project-sql-token.txt")).okuVeyaOlustur();
            assertEquals(200, post("/api/sql/hedefleri", "{}", yeni).statusCode());
        }
    }

    @Test void erisimVeMcp() throws Exception {
        try (var c = baslat(Yardimci.testHedefleri(klasor))) {
            assertEquals(401, post("/mcp", "{}", "yanlis").statusCode());
            assertEquals(401, post("/api/sql/hedefleri", "{}", "yanlis").statusCode());
            assertEquals(400, post("/api/sql/hedefleri", "{", token).statusCode());
            var alan = post("/api/sql/tablolar", "{\"tablo_adi\":\"x\"}", token);
            assertEquals(400, alan.statusCode());
            assertTrue(alan.body().contains("GECERSIZ_ALAN"), alan.body());
            assertEquals(404, post("/api/sql/yok", "{}", token).statusCode());
            var hedefler = post("/api/sql/hedefleri", "{}", token);
            assertEquals(200, hedefler.statusCode());
            assertTrue(hedefler.body().contains("\"sorguIzni\":false"), hedefler.body()); // varsayilan kapali
            var ayarsiz = post("/api/sql/sorgula", "{\"sql\":\"select 1\",\"hedef\":\"sybase\"}", token);
            assertEquals(400, ayarsiz.statusCode());
            assertTrue(ayarsiz.body().contains("AYAR_HATASI"), ayarsiz.body());
            var liste = post("/mcp", """
                    {"jsonrpc":"2.0","id":1,"method":"tools/list","params":{}}
                    """, token);
            assertEquals(200, liste.statusCode());
            assertTrue(liste.body().contains("sql_tablolar"), liste.body());
            assertFalse(liste.body().contains("sql_sorgula"), liste.body()); // varsayilan: hicbir hedefte izin yok

            // Spring AI tasiyicisi (Streamable HTTP kurallari)
            var paramsiz = post("/mcp", "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}", token);
            assertEquals(200, paramsiz.statusCode(), paramsiz.body());
            assertTrue(paramsiz.body().contains("sql_tablolar"), paramsiz.body());
            var bildirim = post("/mcp", "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}", token);
            assertEquals(202, bildirim.statusCode());
            assertEquals(400, gonder(HttpRequest.newBuilder(uri("/mcp")).header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + token)
                    .POST(HttpRequest.BodyPublishers.ofString("{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/list\"}")))
                    .statusCode(), "Accept basligi olmadan reddedilmeli");
            assertEquals(405, gonder(HttpRequest.newBuilder(uri("/mcp")).header("Authorization", "Bearer " + token)
                    .header("Accept", "text/event-stream").GET()).statusCode());
            assertEquals(403, gonder(HttpRequest.newBuilder(uri("/mcp")).header("Authorization", "Bearer " + token)
                    .header("Origin", "http://ornek.test").header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{}"))).statusCode());
        }
    }

    private URI uri(String yol) {
        return URI.create("http://127.0.0.1:" + port + yol);
    }

    private HttpResponse<String> gonder(HttpRequest.Builder istek) throws Exception {
        return client.send(istek.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test void postgresSaltOkuma() throws Exception {
        try (var c = baslat(Yardimci.pgConfig(klasor, GeciciPostgres.al(), "okur", "", ""))) {
            for (String komut : new String[]{"DELETE FROM strateji", "UPDATE strateji SET id=5",
                    "INSERT INTO strateji(id) VALUES(7)", "DROP TABLE strateji"}) {
                var ret = post("/api/sql/sorgula", "{\"sql\":\"" + komut + "\"}", token);
                assertEquals(400, ret.statusCode(), ret.body());
                assertTrue(ret.body().contains("YALNIZ_SELECT"));
            }
            var sonuc = post("/api/sql/sorgula", """
                    {"sql":"WITH x AS (SELECT id FROM strateji) SELECT id FROM x","en_fazla_satir":1}
                    """, token);
            assertEquals(200, sonuc.statusCode(), sonuc.body());
            assertTrue(sonuc.body().contains("\"satirSayisi\":1"));
        }
    }

    /** sorgu-izni=false: kesif calisir, sql_sorgula reddedilir ve MCP listesinde gorunmez. */
    @Test void sorguIzniKapaliyken() throws Exception {
        Path config = Yardimci.pgConfig(klasor, GeciciPostgres.al(), "okur", ", \"sorguIzni\": false", "");
        try (var c = baslat(config)) {
            assertEquals(200, post("/api/sql/tablolar", "{}", token).statusCode());
            assertEquals(200, post("/api/sql/tablo-yapisi", "{\"tablo\":\"strateji\"}", token).statusCode());
            var red = post("/api/sql/sorgula", "{\"sql\":\"select id from strateji\"}", token);
            assertEquals(400, red.statusCode(), red.body());
            assertTrue(red.body().contains("SORGU_KAPALI"), red.body());
            assertFalse(araclar().contains("sql_sorgula"));

            // Calisirken acma: sorgu calisir, MCP listesinde gorunur
            var durum = post("/api/sql/sorgu-izni", "{}", token);
            assertEquals(200, durum.statusCode(), durum.body());
            assertTrue(durum.body().contains("\"pg\":false"), durum.body());
            assertEquals(401, post("/api/sql/sorgu-izni", "{\"hedef\":\"pg\",\"acik\":true}", "yanlis").statusCode());
            var ac = post("/api/sql/sorgu-izni", "{\"hedef\":\"pg\",\"acik\":true}", token);
            assertEquals(200, ac.statusCode(), ac.body());
            assertTrue(ac.body().contains("\"pg\":true") && ac.body().contains("\"kalici\":false"), ac.body());
            var tamam = post("/api/sql/sorgula", "{\"sql\":\"select id from strateji\"}", token);
            assertEquals(200, tamam.statusCode(), tamam.body());
            assertTrue(araclar().contains("sql_sorgula"));
            assertTrue(post("/api/sql/hedefleri", "{}", token).body().contains("\"sorguIzni\":true"));

            // Kapatma: yeniden reddedilir, listeden cikar
            assertEquals(200, post("/api/sql/sorgu-izni", "{\"acik\":false}", token).statusCode()); // varsayilan hedef pg
            assertTrue(post("/api/sql/sorgula", "{\"sql\":\"select 1\"}", token).body().contains("SORGU_KAPALI"));
            assertFalse(araclar().contains("sql_sorgula"));

            var bilinmeyen = post("/api/sql/sorgu-izni", "{\"hedef\":\"yok\",\"acik\":true}", token);
            assertEquals(400, bilinmeyen.statusCode());
            assertTrue(bilinmeyen.body().contains("BILINMEYEN_HEDEF"), bilinmeyen.body());
            assertEquals(400, post("/api/sql/sorgu-izni", "{\"acik\":\"belki\"}", token).statusCode());
            assertTrue(Files.readString(klasor.resolve("gunluk/denetim.jsonl")).contains("ACILDI"));
        }
    }

    private boolean sunuluyor(String ad) throws Exception {
        var liste = tools.jackson.databind.json.JsonMapper.builder().build()
                .readTree(araclar()).path("result").path("tools");
        assertTrue(liste.isArray());
        for (var tool : liste) {
            if (ad.equals(tool.path("name").stringValue())) return true;
        }
        return false;
    }

    private HttpResponse<String> panel(String yol, String veri) throws Exception {
        return gonder(HttpRequest.newBuilder(uri(yol)).header("Authorization", "Bearer " + token)
                .header("Origin", uri("").toString()).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(veri)));
    }

    @Test void yonetimPaneli() throws Exception {
        Path bos = null;
        String bilgi = """
                {"ad":"ofis","tur":"SYBASE","adres":"localhost","port":5000,"veritabani":"demo",
                "sema":"test","kullanici":"okur","parola":"gizliKELIME123"}
                """;
        try (var c = baslat(bos)) {
            assertTrue(gonder(HttpRequest.newBuilder(uri("/"))).body().contains("Bağlantı yönetimi"));
            assertEquals(200, gonder(HttpRequest.newBuilder(uri("/baglantilar.js"))).statusCode());
            assertEquals(401, gonder(HttpRequest.newBuilder(uri("/api/baglantilar"))).statusCode());
            assertEquals(403, gonder(HttpRequest.newBuilder(uri("/api/baglantilar"))
                    .header("Authorization","Bearer " + token).header("Origin","https://ornek.test")
                    .POST(HttpRequest.BodyPublishers.ofString(bilgi))).statusCode());
            assertTrue(post("/api/sql/hedefleri","{}",token).body().contains("\"hedefler\":[]"));
            assertEquals(400, panel("/api/baglantilar",bilgi.replace("localhost","bad?url")).statusCode());
            var yanit = panel("/api/baglantilar", bilgi);
            assertEquals(200,yanit.statusCode(),yanit.body());
            assertFalse(yanit.body().contains("gizliKELIME123"));
            assertTrue(yanit.body().contains("\"sorguIzni\":false"));
            assertEquals(400,panel("/api/baglantilar",bilgi).statusCode());
            // Incele ve aktar sekmesi: sayfa kaynagindan kabul edilir, klasor tam yol olmali; yabanci kaynak reddedilir
            var goreli = panel("/api/sql/sema-aktar","{\"hedef\":\"ofis\",\"sema\":\"test\",\"kaydet\":true,"
                    + "\"klasor\":\"goreli\",\"iliski_notu\":\"- a → b\"}");
            assertEquals(400,goreli.statusCode(),goreli.body());
            assertTrue(goreli.body().contains("DOSYA_YOLU"),goreli.body());
            assertEquals(403,gonder(HttpRequest.newBuilder(uri("/api/sql/tablolar")).header("Authorization","Bearer " + token)
                    .header("Origin","https://ornek.test").header("Content-Type","application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"hedef\":\"ofis\"}"))).statusCode());
            assertEquals(200,panel("/api/baglantilar",bilgi.replace("ofis","ikinci").replace("SYBASE","POSTGRESQL")).statusCode());
            assertFalse(araclar().contains("sql_sorgula"));
            assertEquals(200,panel("/api/sql/sorgu-izni","{\"hedef\":\"ofis\",\"acik\":true}").statusCode());
            assertTrue(araclar().contains("sql_sorgula"));
            for (String ad : List.of("sql_sorgula","sql_hedefleri")) {
                assertEquals(200,panel("/api/mcp-araclari","{\"ad\":\""+ad+"\",\"acik\":false}").statusCode());
                assertFalse(sunuluyor(ad), ad);
            }
            var ret = post("/mcp", """
                    {"jsonrpc":"2.0","id":8,"method":"tools/call","params":{"name":"sql_hedefleri","arguments":{}}}
                    """,token);
            assertFalse(ret.body().contains("ofis"));
            assertTrue(ret.body().contains("error") || ret.body().contains("\"isError\":true"),ret.body());
            assertEquals(400,panel("/api/mcp-araclari","{\"ad\":\"sql_sil\",\"acik\":true}").statusCode());
        }
        assertFalse(new String(Files.readAllBytes(klasor.resolve("veri/baglantilar.sqlite")),
                java.nio.charset.StandardCharsets.ISO_8859_1).contains("gizliKELIME123"));
        try (var c = baslat(bos)) {
            String liste = post("/api/sql/hedefleri","{}",token).body();
            assertTrue(liste.contains("ofis") && liste.contains("ikinci"),liste);
            assertFalse(liste.contains("\"sorguIzni\":true"));
            assertFalse(sunuluyor("sql_hedefleri"));
            assertEquals(200,panel("/api/mcp-araclari","{\"ad\":\"sql_hedefleri\",\"acik\":true}").statusCode());
            assertTrue(sunuluyor("sql_hedefleri"));
            var tumu = c.getBean(com.kanbes.projectsql.mcp.McpAraclari.class).durum();
            for (var arac : tumu) {
                assertEquals(200, panel("/api/mcp-araclari",
                        "{\"ad\":\"" + arac.ad() + "\",\"acik\":false}").statusCode());
            }
            assertFalse(sunuluyor("sql_hedefleri"));
        }
        try (var c = baslat(bos)) {
            assertFalse(sunuluyor("sql_hedefleri"));
            assertEquals(200, panel("/api/mcp-araclari","{\"ad\":\"sql_tablolar\",\"acik\":true}").statusCode());
            assertTrue(sunuluyor("sql_tablolar"));
        }
    }

    private HttpResponse<String> guncelle(String veri) throws Exception {
        return gonder(HttpRequest.newBuilder(uri("/api/baglantilar")).header("Authorization", "Bearer " + token)
                .header("Origin", uri("").toString()).header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(veri)));
    }

    @Test void baglantiDuzenleme() throws Exception {
        Path config = Yardimci.yaz(klasor, """
                {"hedefler":{"pg":{"tur":"postgresql","adres":"localhost","veritabani":"demo",
                  "kullanici":"okur","parola":"gizliTest","yasakTablolar":["ozel"],"sorguIzni":true},
                  "sybase":{"tur":"sybase"}},"hassasKolonlar":["parola"]}
                """);
        String bilgi = """
                {"ad":"pg","tur":"POSTGRESQL","adres":"localhost","port":5432,"veritabani":"yeni",
                "sema":"public","kullanici":"okur","parola":"","surucu":"otomatik"}
                """;
        try (var c = baslat(config)) {
            var liste = gonder(HttpRequest.newBuilder(uri("/api/baglantilar")).header("Authorization","Bearer " + token));
            assertTrue(liste.body().contains("localhost") && liste.body().contains("okur"),liste.body());
            assertFalse(liste.body().contains("gizliTest"));
            assertFalse(post("/api/sql/hedefleri","{}",token).body().contains("localhost"));
            assertEquals(400,guncelle(bilgi.replace("localhost","baska")).statusCode());
            assertEquals(200,guncelle(bilgi).statusCode());
            var ayar = c.getBean(com.kanbes.projectsql.model.Ayarlar.class);
            assertEquals("gizliTest",ayar.hedef("pg").parola());
            assertFalse(c.getBean(com.kanbes.projectsql.business.SorguIzniServisi.class).acikMi("pg"));
            var sonuc = guncelle(bilgi.replace("\"parola\":\"\"","\"parola\":\"degisti\""));
            assertEquals(200,sonuc.statusCode());
            assertFalse(sonuc.body().contains("degisti"));
            assertEquals(200,guncelle(bilgi.replace("\"pg\"","\"sybase\"").replace("POSTGRESQL","SYBASE")).statusCode());
        }
        try (var c = baslat(config)) {
            var ayar = c.getBean(com.kanbes.projectsql.model.Ayarlar.class);
            assertEquals("degisti",ayar.hedef("pg").parola());
            assertEquals("yeni",ayar.hedef("pg").veritabani());
            assertEquals(List.of("ozel"),ayar.hedef("pg").yasakTablolar());
            assertTrue(ayar.hedef("sybase").dolu());
            assertTrue(Files.readString(config).contains("gizliTest"));
        }
    }
}
