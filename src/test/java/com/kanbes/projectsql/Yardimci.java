package com.kanbes.projectsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.kanbes.projectsql.config.AyarlarDonusturucu;
import com.kanbes.projectsql.config.ProjectSqlProperties;
import com.kanbes.projectsql.hata.SqlHatasi;
import com.kanbes.projectsql.model.Ayarlar;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.function.Executable;
import org.springframework.boot.context.properties.bind.BindException;
import org.springframework.boot.context.properties.bind.BindHandler;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.handler.NoUnboundElementsBindHandler;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.FileSystemResource;

final class Yardimci {

    static Path testHedefleri(Path klasor) throws IOException {
        return yaz(klasor, """
                {"varsayilanHedef":"postgre","hedefler":{"postgre":{"tur":"postgresql"},"sybase":{"tur":"sybase"}},
                 "hassasKolonlar":["parola","api_?key","tckn","(^|_)token$","iban"]}
                """);
    }

    private Yardimci() {
    }

    static SqlHatasi red(String kod, Executable is) {
        SqlHatasi h = assertThrows(SqlHatasi.class, is);
        assertEquals(kod, h.kod(), h.getMessage());
        return h;
    }

    /**
     * project-sql ayarlarini JSON metniyle yazar (YAML, JSON'un ust kumesidir): {"project-sql": json}.
     * Ayni dosya hem {@link #ayarlar(Path)} ile hem de --spring.config.additional-location ile okunabilir.
     */
    static Path yaz(Path klasor, String json) throws IOException {
        return Files.writeString(klasor.resolve("config.yml"), "{\"project-sql\": " + json + "}\n");
    }

    /** hedefEk: hedef nesnesine, kokEk: project-sql kokune eklenen ham JSON (basinda virgulle). */
    static Path pgConfig(Path klasor, GeciciPostgres pg, String kullanici, String hedefEk, String kokEk) throws IOException {
        return yaz(klasor, """
            {"varsayilanHedef": "pg", "hedefler": {"pg": {"tur": "postgresql", "adres": "127.0.0.1", "port": %d,
             "veritabani": "postgres", "kullanici": "%s", "parola": "%s", "sema": "trade", "yasakTablolar": ["yasak*"] %s}},
             "hassasKolonlar": ["parola", "sifre", "api_?key"] %s}
            """.formatted(pg.port, kullanici, GeciciPostgres.PAROLA,
                hedefEk.contains("sorguIzni") ? hedefEk : hedefEk + ", \"sorguIzni\": true", kokEk));
    }

    /** Uygulamanin yaptigi gibi baglar (bilinmeyen anahtar hata) ve dogrular. Goreli yollar dosyanin klasorune gore. */
    /** Dosyalar sirayla katmanlanir: sonraki oncekinin ustune yazar. */
    static Ayarlar ayarlar(Path yml, Path... ustteki) {
        try {
            var ortam = new StandardEnvironment();
            int no = 0;
            for (Path dosya : java.util.stream.Stream.concat(java.util.stream.Stream.of(yml), java.util.Arrays.stream(ustteki)).toList()) {
                var yukleyici = dosya.toString().endsWith(".json")
                        ? new com.kanbes.projectsql.config.JsonAyarYukleyici() : new YamlPropertySourceLoader();
                for (var kaynak : yukleyici.load("test" + no++, new FileSystemResource(dosya))) {
                    ortam.getPropertySources().addFirst(kaynak);
                }
            }
            ProjectSqlProperties p = Binder.get(ortam).bindOrCreate("project-sql",
                    Bindable.of(ProjectSqlProperties.class), new NoUnboundElementsBindHandler(BindHandler.DEFAULT));
            return AyarlarDonusturucu.donustur(p, yml.toAbsolutePath().getParent());
        } catch (BindException e) {
            throw new SqlHatasi("AYAR_HATASI", e.getMessage() + " " + e.getCause());
        } catch (IOException e) {
            throw new SqlHatasi("AYAR_HATASI", "okunamadi: " + e.getMessage());
        }
    }
}
