package com.kanbes.projectsql.dao;

import com.kanbes.projectsql.business.TokenServisi;
import com.kanbes.projectsql.hata.SqlHatasi;
import com.kanbes.projectsql.model.Baglanti;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/** Sadece yerel ayar deposu. Hedef JDBC bağlantılarından tamamen ayrıdır. */
@Repository
public class BaglantiDeposu {
    private final Path klasor;
    private final Path dosya;
    private final JsonMapper json = JsonMapper.builder().build();
    private final SecureRandom rastgele = new SecureRandom();

    public BaglantiDeposu(TokenServisi token, Environment ortam) {
        klasor = Path.of(ortam.getProperty("PROJECT_SQL_DATA",
                token.dosya().getParent().resolve(".project-sql").toString())).toAbsolutePath().normalize();
        dosya = klasor.resolve("baglantilar.sqlite");
    }

    private Connection ac() throws SQLException {
        return DriverManager.getConnection("jdbc:sqlite:" + dosya);
    }

    private void hazirla() throws SQLException, IOException {
        Files.createDirectories(klasor);
        try (var db = ac(); var st = db.createStatement()) {
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS baglantilar (
                        id INTEGER PRIMARY KEY, ad TEXT NOT NULL UNIQUE, iv BLOB NOT NULL, veri BLOB NOT NULL)
                    """);
            st.executeUpdate("CREATE TABLE IF NOT EXISTS mcp_araclari (ad TEXT PRIMARY KEY, acik INTEGER NOT NULL)");
        }
    }

    public java.util.Set<String> kapaliAraclar() throws IOException, SQLException {
        if (Files.notExists(dosya)) return java.util.Set.of();
        hazirla();
        var sonuc = new java.util.HashSet<String>();
        try (var db = ac(); var st = db.createStatement();
             var rs = st.executeQuery("SELECT ad FROM mcp_araclari WHERE acik = 0")) {
            while (rs.next()) sonuc.add(rs.getString(1));
        }
        return sonuc;
    }

    public void aracAyarla(String ad, boolean acik) throws IOException, SQLException {
        hazirla();
        try (var db = ac(); var st = db.prepareStatement(
                "INSERT INTO mcp_araclari(ad, acik) VALUES(?, ?) ON CONFLICT(ad) DO UPDATE SET acik=excluded.acik")) {
            st.setString(1, ad);
            st.setBoolean(2, acik);
            st.executeUpdate();
        }
    }

    private Cipher sifre(int mod, String ad, byte[] iv) throws GeneralSecurityException, IOException {
        Path anahtar = klasor.resolve("baglantilar.key");
        if (mod == Cipher.DECRYPT_MODE && Files.notExists(anahtar)) {
            throw new IOException("Bağlantı anahtarı bulunamadı.");
        }
        String hex = new TokenServisi(anahtar).okuVeyaOlustur();
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mod, new SecretKeySpec(HexFormat.of().parseHex(hex), "AES"), new GCMParameterSpec(128, iv));
        c.updateAAD(ad.getBytes(StandardCharsets.UTF_8));
        return c;
    }

    public List<Baglanti> oku() throws SQLException, IOException, GeneralSecurityException {
        if (Files.notExists(dosya)) return List.of();
        List<Baglanti> sonuc = new ArrayList<>();
        try (var db = ac(); var st = db.createStatement();
             var rs = st.executeQuery("SELECT ad, iv, veri FROM baglantilar ORDER BY id")) {
            while (rs.next()) {
                Cipher c = sifre(Cipher.DECRYPT_MODE, rs.getString(1), rs.getBytes(2));
                sonuc.add(json.readValue(c.doFinal(rs.getBytes(3)), Baglanti.class));
            }
        }
        return sonuc;
    }

    public void kaydet(String ad, Baglanti bilgi, boolean guncelle) throws IOException, SQLException, GeneralSecurityException {
        hazirla();
        byte[] iv = new byte[12];
        rastgele.nextBytes(iv);
        byte[] veri = sifre(Cipher.ENCRYPT_MODE, ad, iv).doFinal(json.writeValueAsBytes(bilgi));
        String sql = "INSERT INTO baglantilar(ad, iv, veri) VALUES(?, ?, ?) ON CONFLICT(ad) "
                + (guncelle ? "DO UPDATE SET iv=excluded.iv, veri=excluded.veri" : "DO NOTHING");
        try (var db = ac(); var ekle = db.prepareStatement(sql)) {
            ekle.setString(1, ad);
            ekle.setBytes(2, iv);
            ekle.setBytes(3, veri);
            if (ekle.executeUpdate() != 1) throw new SqlHatasi("HEDEF_MEVCUT", "Bağlantı adı kullanılıyor.");
        }
    }
}
