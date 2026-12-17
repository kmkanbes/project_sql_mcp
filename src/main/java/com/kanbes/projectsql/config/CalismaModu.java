package com.kanbes.projectsql.config;

import java.util.ArrayList;
import java.util.Set;

/** HTTP varsayılandır. Yalnız açıkça seçilirse stdio taşıyıcısı kullanılır. */
public record CalismaModu(Mod mod, String[] springArgumanlari) {
    public enum Mod { HTTP, STDIO }

    private static final Set<String> ESKI = Set.of("--config", "--http", "--port", "--kontrol",
            "--token-olustur", "--token-yenile");

    public static CalismaModu coz(String[] args) {
        Mod mod = Mod.HTTP;
        var kalan = new ArrayList<String>();
        for (String arg : args) {
            if (ESKI.contains(arg.split("=", 2)[0])) {
                throw new IllegalArgumentException("Bu seçenek artik kullanilmiyor. HTTP panelini açın.");
            }
            if ("--stdio".equals(arg)) {
                if (mod == Mod.STDIO) throw new IllegalArgumentException("Tek taşıyıcı seçin.");
                mod = Mod.STDIO;
            } else {
                kalan.add(arg);
            }
        }
        return new CalismaModu(mod, kalan.toArray(String[]::new));
    }

    public boolean web() { return mod == Mod.HTTP; }
}
