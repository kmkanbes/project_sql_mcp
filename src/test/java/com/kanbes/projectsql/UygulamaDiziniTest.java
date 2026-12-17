package com.kanbes.projectsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UygulamaDiziniTest {
    @TempDir Path klasor;

    @Test
    void jarDigerKlasordenAcildigindaProjeKokunuKullanir() throws Exception {
        Path proje = Files.createDirectories(klasor.resolve("proje"));
        Path libs = Files.createDirectories(proje.resolve("build/libs"));
        Path jar = Files.copy(Path.of(System.getProperty("testJar")), libs.resolve("project-sql-mcp.jar"));
        Files.writeString(proje.resolve("config.json"), "geçersiz eski dosya");
        Path baska = Files.createDirectories(klasor.resolve("baska"));

        Process surec = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", jar.toString(), "--server.port=0")
                .directory(baska.toFile()).redirectErrorStream(true)
                .redirectOutput(klasor.resolve("http.log").toFile()).start();
        try {
            Path token = proje.resolve("project-sql-token.txt");
            for (int i = 0; i < 300 && surec.isAlive() && !Files.exists(token); i++) {
                Thread.sleep(100);
            }
            assertTrue(Files.exists(token), () -> "HTTP token oluşturulmadı");
            assertFalse(Files.exists(baska.resolve("project-sql-token.txt")));
        } finally {
            surec.destroy();
            if (!surec.waitFor(5, TimeUnit.SECONDS)) surec.destroyForcibly();
        }
    }
}
