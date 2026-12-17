package com.kanbes.projectsql;

import static com.kanbes.projectsql.Yardimci.red;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AyarlarTest {

    @TempDir
    Path klasor;

    private Ayarlar oku(String json) throws IOException {
        return Ayarlar.oku(Files.writeString(klasor.resolve("c.json"), json));
    }

    @Test
    void ornekDosyaOkunur() {
        Ayarlar a = Ayarlar.oku(Path.of(System.getProperty("projectsql.kok"), "config.ornek.json"));
        assertEquals(2, a.hedefler().size());
        assertEquals(1000, a.sinirlar().enFazlaSatir());
        red("AYAR_HATASI", () -> a.hedef("sybase")); // henuz doldurulmadi
        red("BILINMEYEN_HEDEF", () -> a.hedef("yok"));
        for (String k : new String[] {"parola_hash", "apiKey", "API_KEY", "tckn", "refresh_token", "iban"}) {
            assertTrue(a.hassasMi(k), k);
        }
        for (String k : new String[] {"id", "token_symbol", "aciklama", "tutar"}) {
            assertFalse(a.hassasMi(k), k);
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "{\"hedefler\": {\"a\": {\"tur\": \"postgresql\", \"izinliTablo\": []}}, \"hassasKolonlar\": []}|izinliTablo",
            "{\"hedefler\": {\"a\": {\"tur\": \"oracle\"}}, \"hassasKolonlar\": []}|tur",
            "{\"hedefler\": {\"a\": {\"tur\": \"sybase\"}}}|hassasKolonlar",
            "{\"hedefler\": {\"a\": {\"tur\": \"sybase\"}}, \"hassasKolonlar\": [\"(\"]}|regex",
            "{\"hedefler\": {\"a\": {\"tur\": \"sybase\", \"port\": \"5000\"}}, \"hassasKolonlar\": []}|port",
            "{\"hedefler\": {}, \"hassasKolonlar\": []}|hedefler",
            "{\"hedefler\": {\"a\": {\"tur\": \"sybase\"}}, \"hassasKolonlar\": [], \"sinirlar\": {\"enFazlaSatir\": 0}}|enFazlaSatir"})
    void yanlisAyarReddedilir(String json, String beklenen) {
        SqlHatasi h = red("AYAR_HATASI", () -> oku(json));
        assertTrue(h.getMessage().contains(beklenen), h.getMessage());
    }

    @Test
    void bozukJsonParolayiGostermez() {
        SqlHatasi h = red("AYAR_HATASI", () -> oku("{\"hedefler\": {\"a\": {\"parola\": \"cokgizli\\q\"}}}"));
        assertFalse(h.getMessage().contains("cokgizli"));
        assertTrue(h.getMessage().contains("satir 1"), h.getMessage());
    }

    @Test
    void parolaNesneMetnindeYok() throws IOException {
        Ayarlar a = oku("{\"hedefler\": {\"a\": {\"tur\": \"sybase\", \"parola\": \"cokgizli\"}}, \"hassasKolonlar\": []}");
        assertEquals("cokgizli", a.hedefler().get("a").parola());
        assertFalse(a.toString().contains("cokgizli"));
    }
}
