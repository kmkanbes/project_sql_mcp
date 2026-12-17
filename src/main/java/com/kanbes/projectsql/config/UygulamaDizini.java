package com.kanbes.projectsql.config;

import java.nio.file.Path;
import org.springframework.boot.system.ApplicationHome;

/** IDE çalışma klasörü, dağıtımda JAR dizini, Gradle çıktısında proje kökü. */
public final class UygulamaDizini {
    private UygulamaDizini() {}

    public static Path kok() {
        var kaynak = new ApplicationHome(UygulamaDizini.class).getSource();
        if (kaynak == null || !kaynak.isFile()) return Path.of("").toAbsolutePath();
        return jarKoku(kaynak.toPath().toAbsolutePath().getParent());
    }

    static Path jarKoku(Path dizin) {
        Path ust = dizin.getParent();
        if (ust != null && ust.getParent() != null && "libs".equals(dizin.getFileName().toString())
                && "build".equals(ust.getFileName().toString())) return ust.getParent();
        return dizin;
    }
}
