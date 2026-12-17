package com.kanbes.projectsql;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;

/** HTTP ve REST için ortak anahtar. Token değeri yalnızca yerel dosyada tutulur. */
final class HttpTokenServisi {
    private static final String DOSYA = "project-sql-token.txt";

    private HttpTokenServisi() {}

    static Path dosya(Path config) {
        return config.toAbsolutePath().resolveSibling(DOSYA);
    }

    static synchronized void yenile(Path config) throws IOException {
        if (!Files.isRegularFile(config)) throw new IOException("Ayar dosyasi bulunamadi");
        Path yol = dosya(config);
        if (Files.exists(yol, LinkOption.NOFOLLOW_LINKS) && !Files.isRegularFile(yol, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Gecersiz dosya");
        }
        olustur(yol, true);
    }

    static synchronized boolean yetkili(Path config, String auth, boolean yenile) throws IOException {
        if (auth == null) return false;
        byte[] beklenen = ("Bearer " + oku(dosya(config))).getBytes(StandardCharsets.UTF_8);
        if (!java.security.MessageDigest.isEqual(beklenen, auth.getBytes(StandardCharsets.UTF_8))) return false;
        if (yenile) yenile(config);
        return true;
    }

    static String okuVeyaOlustur(Path config) throws IOException {
        if (!Files.isRegularFile(config)) throw new IOException("Ayar dosyasi bulunamadi");
        Path yol = dosya(config);
        if (Files.notExists(yol, LinkOption.NOFOLLOW_LINKS)) olustur(yol, false);
        return oku(yol);
    }

    private static String oku(Path yol) throws IOException {
        if (!Files.isRegularFile(yol, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Gecersiz dosya");
        try (var girdi = Files.newInputStream(yol, LinkOption.NOFOLLOW_LINKS)) {
            String token = new String(girdi.readNBytes(65), StandardCharsets.US_ASCII);
            if (!token.matches("[0-9a-f]{64}")) throw new IOException("Gecersiz token bicimi");
            return token;
        }
    }

    private static synchronized void olustur(Path yol, boolean yenile) throws IOException {
        if (!yenile && Files.exists(yol, LinkOption.NOFOLLOW_LINKS)) return;
        Path gecici = Files.createTempFile(yol.getParent(), ".project-sql-token-", ".tmp");
        try {
            // İçerik yazılmadan önce yalnızca dosya sahibine erişim ver.
            var acl = Files.getFileAttributeView(gecici, AclFileAttributeView.class);
            if (acl != null) {
                var sahip = AclEntry.newBuilder().setType(AclEntryType.ALLOW)
                        .setPrincipal(acl.getOwner()).setPermissions(AclEntryPermission.values()).build();
                acl.setAcl(List.of(sahip));
            } else {
                Files.setPosixFilePermissions(gecici, PosixFilePermissions.fromString("rw-------"));
            }
            byte[] anahtar = new byte[32];
            new SecureRandom().nextBytes(anahtar);
            Files.writeString(gecici, HexFormat.of().formatHex(anahtar), StandardCharsets.US_ASCII,
                    StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
            if (yenile) {
                Files.move(gecici, yol, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                return;
            }
            try {
                Files.move(gecici, yol);
            } catch (FileAlreadyExistsException e) {
                // Başka süreç önce oluşturdu. Aynı dosyayı okuyacağız.
            }
        } finally {
            Files.deleteIfExists(gecici);
        }
    }
}
