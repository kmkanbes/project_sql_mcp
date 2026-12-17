package com.kanbes.projectsql.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.boot.system.ApplicationHome;
import org.springframework.core.env.Environment;

/**
 * config.json'un yeri. Istemci (OpenCode, Claude Code) Java'yi kendi klasorunde baslatsa da ek parametre gerekmesin
 * diye sirayla bakilir:
 * <ol>
 *   <li>{@code PROJECT_SQL_CONFIG} (ortam degiskeni veya {@code --PROJECT_SQL_CONFIG=...}) verilmisse o dosya,</li>
 *   <li>calisma klasorundeki config.json (IntelliJ / terminal),</li>
 *   <li>jar'in yanindaki config.json,</li>
 *   <li>jar {@code build/libs} altindaysa proje kokundeki config.json.</li>
 * </ol>
 * Goreli dosya yollari (cikti, denetim, iliski, token) bulunan config.json'un klasorune gore cozulur.
 */
public final class AyarDosyasi {

    public static final String DEGISKEN = "PROJECT_SQL_CONFIG";
    private static final String AD = "config.json";

    private AyarDosyasi() {
    }

    /** Aday sirasiyla ilk var olan config.json; hicbiri yoksa bos. */
    public static Optional<Path> bul() {
        return adaylar(Path.of(""), jarKlasoru()).stream().filter(Files::isRegularFile).findFirst();
    }

    static List<Path> adaylar(Path calismaKlasoru, Path jarKlasoru) {
        List<Path> adaylar = new ArrayList<>();
        adaylar.add(calismaKlasoru.toAbsolutePath().resolve(AD).normalize());
        if (jarKlasoru != null) {
            Path jar = jarKlasoru.toAbsolutePath().normalize();
            adaylar.add(jar.resolve(AD));
            Path ust = jar.getParent();
            if (jar.getFileName() != null && jar.getFileName().toString().equals("libs") && ust != null
                    && ust.getFileName() != null && ust.getFileName().toString().equals("build")
                    && ust.getParent() != null) {
                adaylar.add(ust.getParent().resolve(AD));
            }
        }
        return adaylar.stream().distinct().toList();
    }

    /** Goreli yollarin koku: kullanilan config.json'un klasoru; dosya yoksa calisma klasoru. */
    public static Path kok(Environment ortam) {
        String yol = ortam.getProperty(DEGISKEN);
        if (yol != null && !yol.isBlank()) {
            Path dosya = Path.of(yol).toAbsolutePath().normalize();
            if (Files.isRegularFile(dosya) && dosya.getParent() != null) {
                return dosya.getParent();
            }
        }
        return Path.of("").toAbsolutePath();
    }

    private static Path jarKlasoru() {
        try {
            ApplicationHome ev = new ApplicationHome(AyarDosyasi.class);
            return ev.getSource() != null ? ev.getDir().toPath() : null; // IDE'den calisirken jar yok
        } catch (RuntimeException e) {
            return null;
        }
    }
}
