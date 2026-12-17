package com.kanbes.projectsql.cli;

import java.util.ArrayList;
import java.util.List;

/**
 * Komut satirindan calisma modu. Spring'e ait argumanlar (--server.port=..., --spring.profiles.active=...) aynen
 * Spring'e gecer; yalniz asagidaki bayraklar burada ayiklanir.
 *
 * <pre>
 *   (bayraksiz)        HTTP: REST /api/sql/* ve MCP /mcp (varsayilan, IntelliJ calistirma ayari)
 *   --stdio            MCP stdio (OpenCode gibi istemciler sureci kendisi baslatir)
 *   --kontrol [hedef]  baglantiyi dener, sonucu yazar ve cikar
 *   --token-olustur    HTTP token dosyasini (yoksa) olusturur ve cikar
 *   --token-yenile     HTTP token dosyasini yeniler ve cikar
 * </pre>
 */
public record CalismaModu(Mod mod, String kontrolHedefi, String[] springArgumanlari) {

    public enum Mod { HTTP, STDIO, KONTROL, TOKEN_OLUSTUR, TOKEN_YENILE }

    public static final String KULLANIM = "Kullanim: java -jar project-sql-mcp.jar "
            + "[--stdio | --kontrol [hedef] | --token-olustur | --token-yenile] [--server.port=8091] [Spring ayarlari]";

    public static CalismaModu coz(String[] args) {
        Mod mod = Mod.HTTP;
        String hedef = "";
        List<String> kalan = new ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--config") || args[i].startsWith("--config=") || args[i].equals("--http")
                    || args[i].equals("--port")) {
                // Eski (0.1) surumun bayraklari: sessizce HTTP moduna dusmesin, istemci ayari guncellensin.
                throw new IllegalArgumentException("'" + args[i] + "' artik kullanilmiyor. Ayar dosyasi icin "
                        + "--spring.config.additional-location=file:<config.json> (proje klasorundeki config.json zaten "
                        + "okunur), stdio icin --stdio, port icin --server.port=8091. " + KULLANIM);
            }
            Mod yeni = switch (args[i]) {
                case "--stdio" -> Mod.STDIO;
                case "--kontrol" -> Mod.KONTROL;
                case "--token-olustur" -> Mod.TOKEN_OLUSTUR;
                case "--token-yenile" -> Mod.TOKEN_YENILE;
                default -> null;
            };
            if (yeni == null) {
                kalan.add(args[i]);
                continue;
            }
            if (mod != Mod.HTTP) {
                throw new IllegalArgumentException("Tek mod verin. " + KULLANIM);
            }
            mod = yeni;
            if (yeni == Mod.KONTROL && i + 1 < args.length && !args[i + 1].startsWith("--")) {
                hedef = args[++i];
            }
        }
        return new CalismaModu(mod, hedef, kalan.toArray(String[]::new));
    }

    public boolean web() {
        return mod == Mod.HTTP;
    }
}
