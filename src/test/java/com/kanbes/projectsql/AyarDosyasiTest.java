package com.kanbes.projectsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kanbes.projectsql.config.AyarDosyasi;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** config.json ek parametre olmadan bulunur: calisma klasoru, jar'in yani, jar build/libs altindaysa proje koku. */
class AyarDosyasiTest {

    @TempDir
    Path klasor;

    @Test
    void adaySirasi() throws Exception {
        Path proje = klasor.resolve("proje");
        Path libs = proje.resolve("build/libs");
        Path baska = klasor.resolve("baska");
        assertEquals(List.of(baska.resolve("config.json"), libs.resolve("config.json"), proje.resolve("config.json")),
                invokeAdaylar(baska, libs));
        // jar build/libs altinda degilse proje koku denenmez
        assertEquals(List.of(baska.resolve("config.json"), proje.resolve("config.json")), invokeAdaylar(baska, proje));
    }

    @SuppressWarnings("unchecked")
    private static List<Path> invokeAdaylar(Path calisma, Path jar) throws Exception {
        var m = AyarDosyasi.class.getDeclaredMethod("adaylar", Path.class, Path.class);
        m.setAccessible(true);
        return (List<Path>) m.invoke(null, calisma, jar);
    }

    /** OpenCode gibi: Java baska klasorde baslar, yalniz jar yolu verilir; config.json proje kokunden okunur. */
    @Test
    void jarKonumundanBulunur() throws Exception {
        Path proje = Files.createDirectories(klasor.resolve("proje"));
        Path libs = Files.createDirectories(proje.resolve("build/libs"));
        Path jar = Files.copy(Path.of(System.getProperty("testJar")), libs.resolve("project-sql-mcp.jar"));
        Files.writeString(proje.resolve("config.json"), """
            {
              // yorum serbest
              "hedefler": {"pg": {"tur": "postgresql", "adres": "127.0.0.1", "port": 1, "veritabani": "x",
                                  "kullanici": "x", "parola": "x"}},
              "hassasKolonlar": []
            }
            """);
        Path baska = Files.createDirectories(klasor.resolve("baska"));

        Process surec = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", jar.toString(), "--token-olustur")
                .directory(baska.toFile()).redirectErrorStream(true).start();
        surec.getOutputStream().close();
        String cikti = new String(surec.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(surec.waitFor(60, TimeUnit.SECONDS));
        assertEquals(0, surec.exitValue(), cikti);
        // goreli tokenDosyasi config.json'un klasorune yazilir, Java'nin calisma klasorune degil
        assertTrue(Files.exists(proje.resolve("project-sql-token.txt")), cikti);
        assertFalse(Files.exists(baska.resolve("project-sql-token.txt")), cikti);
    }
}
