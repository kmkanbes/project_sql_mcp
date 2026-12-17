package com.kanbes.projectsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kanbes.projectsql.config.JsonAyarYukleyici;
import com.kanbes.projectsql.model.Ayarlar;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.FileSystemResource;

/** config.json: yorumlu JSON, eski config.json bicimi, application.yml'nin ustune yazma. */
class JsonAyarYukleyiciTest {

    @TempDir
    Path klasor;
    Path yml;

    @BeforeEach
    void hazirla() throws IOException {
        yml = Files.copy(Path.of(System.getProperty("testKok"), "src/main/resources/application.yml"),
                klasor.resolve("application.yml"));
    }

    private Path json(String metin) throws IOException {
        return Files.writeString(klasor.resolve("config.json"), metin);
    }

    @Test
    void eskiBicimYorumlarVeEkHedefler() throws IOException {
        Ayarlar a = Yardimci.ayarlar(yml, json("""
                {
                  // yorum
                  "varsayilanHedef": "muhasebe",
                  "hedefler": {
                    "postgre": {"adres": "localhost", "veritabani": "postgres", "kullanici": "k", "parola": "p",
                                "izinliSemalar": ["public", "trade"], "sorguIzni": true},
                    /* ek veritabanlari */
                    "muhasebe": {"tur": "postgresql", "adres": "m", "veritabani": "muh", "kullanici": "k"},
                    "personel": {"tur": "sybase", "adres": "p", "veritabani": "per", "kullanici": "k", "surucu": "jtds"},
                  },
                  "sinirlar": {"varsayilanSatir": 50},
                }
                """));
        assertEquals("muhasebe", a.varsayilanHedef());
        assertEquals(4, a.hedefler().size());
        assertEquals(List.of("public", "trade"), a.hedef("postgre").izinliSemalar());
        assertTrue(a.hedef("postgre").sorguIzni());
        assertEquals("p", a.hedef("postgre").parola());
        assertEquals(5432, a.hedef("postgre").port()); // application.yml'den
        assertFalse(a.hedef("muhasebe").sorguIzni());
        assertEquals(Ayarlar.Tur.SYBASE, a.hedef("personel").tur());
        assertEquals(50, a.sinirlar().varsayilanSatir());
        assertEquals(1000, a.sinirlar().enFazlaSatir()); // degistirilmeyen alan korunur
    }

    @Test
    void projectSqlSarmalayicisiDaKabulEdilir() throws IOException {
        Ayarlar a = Yardimci.ayarlar(yml, json("""
                {"project-sql": {"hedefler": {"sybase": {"adres": "s", "veritabani": "v", "kullanici": "k"}}}}
                """));
        assertEquals("s", a.hedef("sybase").adres());
    }

    @Test
    void bosListeVarsayilaniEzer() throws IOException {
        Ayarlar a = Yardimci.ayarlar(yml, json("{\"hassasOlmayanKolonlar\": [], \"hassasKolonlar\": [\"gizli\"]}"));
        assertTrue(a.hassasMi("gizli_alan"));
        assertFalse(a.hassasMi("parola")); // varsayilan liste yerine yalniz "gizli"
    }

    @Test
    void yanlisAlanAdiReddedilir() throws IOException {
        Yardimci.red("AYAR_HATASI", () -> Yardimci.ayarlar(yml, json("{\"hedefler\": {\"postgre\": {\"adress\": \"x\"}}}")));
    }

    @Test
    void bozukJsonParolaGostermeden() throws IOException {
        Path f = json("{\n \"hedefler\": {\"postgre\": {\"parola\": \"cokgizli\" \"x\": 1}}\n}");
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> new JsonAyarYukleyici().load("t", new FileSystemResource(f)));
        assertTrue(e.getMessage().contains("satir 2"), e.getMessage());
        assertFalse(e.getMessage().contains("cokgizli"), e.getMessage());
    }
}
