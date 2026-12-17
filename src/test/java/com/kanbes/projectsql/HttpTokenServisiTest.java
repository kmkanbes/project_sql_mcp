package com.kanbes.projectsql;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class HttpTokenServisiTest {
    @TempDir Path klasor;

    @Test void ilkAcilisVeYenidenBaslatma() throws IOException {
        Path config = Files.writeString(klasor.resolve("config.json"), "{}");
        String ilk = HttpTokenServisi.okuVeyaOlustur(config);
        Path yol = klasor.resolve("project-sql-token.txt");
        assertTrue(ilk.matches("[0-9a-f]{64}"));
        assertTrue(ilk.equals(Files.readString(yol)));
        assertTrue(ilk.equals(HttpTokenServisi.okuVeyaOlustur(config)));
        Files.delete(yol);
        assertFalse(ilk.equals(HttpTokenServisi.okuVeyaOlustur(config)));
    }

    @Test void bozukDosyayiDegistirmez() throws IOException {
        Path config = Files.writeString(klasor.resolve("config.json"), "{}");
        Path yol = Files.writeString(klasor.resolve("project-sql-token.txt"), "bozuk");
        assertThrows(IOException.class, () -> HttpTokenServisi.okuVeyaOlustur(config));
        assertEquals("bozuk", Files.readString(yol));
    }
}
