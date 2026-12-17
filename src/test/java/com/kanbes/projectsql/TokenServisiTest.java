package com.kanbes.projectsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kanbes.projectsql.business.TokenServisi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TokenServisiTest {
    @TempDir Path klasor;

    @Test void ilkAcilisVeYenidenBaslatma() throws IOException {
        Path yol = klasor.resolve("project-sql-token.txt");
        TokenServisi servis = new TokenServisi(yol);
        String ilk = servis.okuVeyaOlustur();
        assertTrue(ilk.matches("[0-9a-f]{64}"));
        assertEquals(ilk, Files.readString(yol));
        assertEquals(ilk, servis.okuVeyaOlustur());
        assertTrue(servis.yetkili("Bearer " + ilk, false));
        assertFalse(servis.yetkili("Bearer yanlis", false));
        Files.delete(yol);
        assertFalse(ilk.equals(servis.okuVeyaOlustur()));
    }

    @Test void bozukDosyayiDegistirmez() throws IOException {
        Path yol = Files.writeString(klasor.resolve("project-sql-token.txt"), "bozuk");
        assertThrows(IOException.class, () -> new TokenServisi(yol).okuVeyaOlustur());
        assertEquals("bozuk", Files.readString(yol));
    }
}
