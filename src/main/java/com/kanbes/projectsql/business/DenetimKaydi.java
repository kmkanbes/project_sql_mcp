package com.kanbes.projectsql.business;

import com.kanbes.projectsql.hata.SqlHatasi;
import com.kanbes.projectsql.model.Ayarlar;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/** Her cagri icin bir JSON satiri. SQL'deki sabitler '?' yazilir; sonuc verisi, parola ve adres yazilmaz. */
final class DenetimKaydi {

    private static final long EN_FAZLA_BAYT = 10L * 1024 * 1024;
    private static final JsonMapper JSON = new JsonMapper();

    private DenetimKaydi() {
    }

    /** Kayit tutulamiyorsa sorgu da calismaz. */
    static void hazirla(Ayarlar ayar) {
        if (ayar.denetimAcik()) {
            ekle(ayar.denetimDosyasi(), "");
        }
    }

    static void yaz(Ayarlar ayar, String arac, String hedef, String sonuc, String sql, Integer satir, long ms) {
        if (!ayar.denetimAcik()) {
            return;
        }
        Map<String, Object> k = new LinkedHashMap<>();
        k.put("zaman", OffsetDateTime.now().truncatedTo(ChronoUnit.MILLIS).toString());
        k.put("arac", arac);
        k.put("hedef", hedef);
        k.put("sonuc", sonuc);
        if (sql != null) {
            k.put("sql", sql);
        }
        if (satir != null) {
            k.put("satir", satir);
        }
        k.put("ms", ms);
        ekle(ayar.denetimDosyasi(), JSON.writeValueAsString(k) + "\n");
    }

    private static synchronized void ekle(Path dosya, String metin) {
        try {
            Files.createDirectories(dosya.getParent());
            if (Files.exists(dosya) && Files.size(dosya) > EN_FAZLA_BAYT) {
                Files.move(dosya, dosya.resolveSibling(dosya.getFileName() + ".1"), StandardCopyOption.REPLACE_EXISTING);
            }
            Files.writeString(dosya, metin, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new SqlHatasi("DENETIM_YAZILAMADI", "Denetim kaydi yazilamadi: " + dosya.getFileName()
                    + ". Kullanici application.yml project-sql.denetim ayarini kontrol etmeli.");
        }
    }
}
