package com.kanbes.projectsql;

import static com.kanbes.projectsql.Yardimci.red;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kanbes.projectsql.hata.SqlHatasi;
import com.kanbes.projectsql.model.Ayarlar;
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
        return Yardimci.ayarlar(Yardimci.yaz(klasor, json));
    }

    private Path ornek() throws IOException {
        return Files.copy(Path.of(System.getProperty("testKok"), "config.ornek.json"), klasor.resolve("config.ornek.json"));
    }

    /** application.yml'de uygulama ayari yok: config.json olmadan baglanilacak veritabani da yok. */
    @Test
    void applicationYmlTekBasinaHedefIcermez() throws IOException {
        Path yml = Files.copy(Path.of(System.getProperty("testKok"), "src/main/resources/application.yml"),
                klasor.resolve("application.yml"));
        assertFalse(Files.readString(yml).contains("project-sql:"));
        SqlHatasi h = red("AYAR_HATASI", () -> Yardimci.ayarlar(yml));
        assertTrue(h.getMessage().contains("config.json"), h.getMessage());
    }

    /** Projedeki config.ornek.json sablonu gecerli olmali. */
    @Test
    void ornekConfigOkunur() throws IOException {
        Ayarlar a = Yardimci.ayarlar(ornek());
        assertEquals(2, a.hedefler().size());
        assertEquals(1000, a.sinirlar().enFazlaSatir());
        assertEquals(java.util.List.of("public"), a.hedefler().get("postgre").izinliSemalar());
        assertFalse(a.hedefler().get("sybase").sorguIzni()); // varsayilan kapali
        assertFalse(a.hedefler().get("postgre").sorguIzni());
        assertFalse(a.sorguAcikHedefVar());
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
            "{\"hedefler\": {\"a\": {\"tur\": \"postgresql\", \"izinliTablo\": []}}, \"hassasKolonlar\": []}|izinlitablo",
            "{\"hedefler\": {\"a\": {\"tur\": \"oracle\"}}, \"hassasKolonlar\": []}|tur",
            "{\"hedefler\": {\"a\": {\"tur\": \"sybase\"}}}|hassasKolonlar",
            "{\"hedefler\": {\"a\": {\"tur\": \"sybase\"}}, \"hassasKolonlar\": [\"(\"]}|regex",
            "{\"hedefler\": {\"a\": {\"tur\": \"sybase\", \"port\": 70000}}, \"hassasKolonlar\": []}|port",
            "{\"hedefler\": {}, \"hassasKolonlar\": []}|hedefler",
            "{\"hedefler\": {\"a\": {\"tur\": \"sybase\"}}, \"hassasKolonlar\": [], \"sinirlar\": {\"enFazlaSatir\": 0}}|enFazlaSatir",
            "{\"hedefler\": {\"a\": {\"tur\": \"sybase\"}}, \"hassasKolonlar\": [], \"bilinmeyen\": 1}|bilinmeyen"})
    void yanlisAyarReddedilir(String json, String beklenen) {
        SqlHatasi h = red("AYAR_HATASI", () -> oku(json));
        assertTrue(h.getMessage().toLowerCase().contains(beklenen.toLowerCase()), h.getMessage());
    }

    @Test
    void parolaNesneMetnindeYok() throws IOException {
        Ayarlar a = oku("{\"hedefler\": {\"a\": {\"tur\": \"sybase\", \"parola\": \"cokgizli\"}}, \"hassasKolonlar\": []}");
        assertEquals("cokgizli", a.hedefler().get("a").parola());
        assertFalse(a.toString().contains("cokgizli"));
    }

    @Test
    void ortamDegiskeniListesindekiBosOgelerAtlanir() throws IOException {
        Ayarlar a = oku("{\"hedefler\": {\"a\": {\"tur\": \"postgresql\", \"izinliSemalar\": \"trade, ,public,\","
                + " \"sorguIzni\": false}}, \"hassasKolonlar\": []}");
        assertEquals(java.util.List.of("trade", "public"), a.hedefler().get("a").izinliSemalar());
        assertFalse(a.hedefler().get("a").sorguIzni());
        assertFalse(a.sorguAcikHedefVar());
    }

    /** 5-6 veritabani: karisik tur, her birinin kendi sorgu izni; hazir postgre/sybase ile birlikte. */
    @Test
    void altiHedefTanimlanabilir() throws IOException {
        Path ekler = Files.writeString(klasor.resolve("config.json"), """
                {"hedefler": {
                  "muhasebe": {"tur": "postgresql", "adres": "m", "veritabani": "muh", "kullanici": "k", "sema": "rapor", "sorguIzni": true},
                  "personel": {"tur": "sybase", "adres": "p", "veritabani": "per", "kullanici": "k"},
                  "stok": {"tur": "postgresql", "adres": "s", "veritabani": "stok", "kullanici": "k"},
                  "arsiv": {"tur": "sybase", "adres": "a", "veritabani": "ars", "kullanici": "k", "surucu": "jtds"}}}
                """);
        Ayarlar a = Yardimci.ayarlar(ornek(), ekler);
        assertEquals(6, a.hedefler().size());
        assertEquals(Ayarlar.Tur.SYBASE, a.hedef("personel").tur());
        assertEquals("dbo", a.hedef("arsiv").sema());
        assertEquals(5000, a.hedef("arsiv").port());
        assertEquals(java.util.List.of("rapor"), a.hedef("muhasebe").izinliSemalar());
        assertTrue(a.hedef("muhasebe").sorguIzni());
        assertFalse(a.hedef("stok").sorguIzni()); // varsayilan kapali
        assertTrue(a.sorguAcikHedefVar());
        red("BILINMEYEN_HEDEF", () -> a.hedef("muhasebe2"));
    }
}
