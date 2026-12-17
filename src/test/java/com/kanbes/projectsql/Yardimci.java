package com.kanbes.projectsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.function.Executable;

final class Yardimci {

    private Yardimci() {
    }

    static SqlHatasi red(String kod, Executable is) {
        SqlHatasi h = assertThrows(SqlHatasi.class, is);
        assertEquals(kod, h.kod(), h.getMessage());
        return h;
    }

    /** hedefEk: hedef nesnesine, kokEk: dosya kokune eklenen ham JSON (basinda virgulle). */
    static Path pgConfig(Path klasor, GeciciPostgres pg, String kullanici, String hedefEk, String kokEk) throws IOException {
        return Files.writeString(klasor.resolve("config.json"), """
            {"varsayilanHedef": "pg", "hedefler": {"pg": {"tur": "postgresql", "adres": "127.0.0.1", "port": %d,
             "veritabani": "postgres", "kullanici": "%s", "parola": "%s", "sema": "trade", "yasakTablolar": ["yasak*"] %s}},
             "hassasKolonlar": ["parola", "sifre", "api_?key"] %s}
            """.formatted(pg.port, kullanici, GeciciPostgres.PAROLA, hedefEk, kokEk));
    }
}
