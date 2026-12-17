package com.kanbes.projectsql.business;

import com.kanbes.projectsql.config.AyarDosyasi;
import com.kanbes.projectsql.config.ProjectSqlProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

/** HTTP (REST ve MCP) icin Bearer anahtari. Deger yalniz yerel dosyada, sahibine ozel izinle tutulur. */
@Service
public class TokenServisi {

    private final Path dosya;

    @Autowired
    public TokenServisi(ProjectSqlProperties ayarlar, Environment ortam) {
        this(AyarDosyasi.kok(ortam).resolve(ayarlar.tokenDosyasi())); // goreli yol: config.json'un klasoru
    }

    public TokenServisi(Path dosya) {
        this.dosya = dosya.toAbsolutePath().normalize();
    }

    public Path dosya() {
        return dosya;
    }

    public synchronized String okuVeyaOlustur() throws IOException {
        if (Files.notExists(dosya, LinkOption.NOFOLLOW_LINKS)) {
            olustur(false);
        }
        return oku();
    }

    public synchronized void yenile() throws IOException {
        if (Files.exists(dosya, LinkOption.NOFOLLOW_LINKS) && !Files.isRegularFile(dosya, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Gecersiz dosya");
        }
        olustur(true);
    }

    /** Authorization basligi dogruysa true; yenile=true ise ardindan yeni anahtar uretilir. */
    public synchronized boolean yetkili(String auth, boolean yenile) throws IOException {
        if (auth == null) {
            return false;
        }
        byte[] beklenen = ("Bearer " + oku()).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(beklenen, auth.getBytes(StandardCharsets.UTF_8))) {
            return false;
        }
        if (yenile) {
            yenile();
        }
        return true;
    }

    private String oku() throws IOException {
        if (!Files.isRegularFile(dosya, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Gecersiz dosya");
        }
        try (var girdi = Files.newInputStream(dosya, LinkOption.NOFOLLOW_LINKS)) {
            String token = new String(girdi.readNBytes(65), StandardCharsets.US_ASCII);
            if (!token.matches("[0-9a-f]{64}")) {
                throw new IOException("Gecersiz token bicimi");
            }
            return token;
        }
    }

    private void olustur(boolean yenile) throws IOException {
        if (!yenile && Files.exists(dosya, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        Files.createDirectories(dosya.getParent());
        Path gecici = Files.createTempFile(dosya.getParent(), ".project-sql-token-", ".tmp");
        try {
            // Icerik yazilmadan once yalniz dosya sahibine erisim ver.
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
                Files.move(gecici, dosya, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                return;
            }
            try {
                Files.move(gecici, dosya);
            } catch (FileAlreadyExistsException e) {
                // Baska surec once olusturdu; ayni dosya okunur.
            }
        } finally {
            Files.deleteIfExists(gecici);
        }
    }
}
