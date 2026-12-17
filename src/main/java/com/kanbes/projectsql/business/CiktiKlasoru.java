package com.kanbes.projectsql.business;

import com.kanbes.projectsql.hata.SqlHatasi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Dosya ciktilarinin yazildigi klasor. Baglanti (symlink/junction) ile baska yere yonlendirilemez. */
public final class CiktiKlasoru {

    private CiktiKlasoru() {
    }

    public static Path hazirla(Path klasor) {
        try {
            Files.createDirectories(klasor);
            Path gercek = klasor.toRealPath();
            if (!gercek.equals(klasor.getParent().toRealPath().resolve(klasor.getFileName()))) {
                throw new SqlHatasi("DOSYA_YOLU", "Cikti klasoru yonlendirilemez");
            }
            return gercek;
        } catch (IOException e) {
            throw new SqlHatasi("DOSYA_HATASI", "Cikti klasoru hazirlanamadi. Klasor izinlerini kontrol edin.");
        }
    }
}
