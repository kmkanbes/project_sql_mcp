package com.kanbes.projectsql.jdbc;

import com.kanbes.projectsql.hata.SqlHatasi;
import com.kanbes.projectsql.model.Ayarlar;
import com.kanbes.projectsql.model.Ayarlar.Hedef;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.Properties;

/**
 * Sybase JDBC baglantisi. libs klasorunde jConnect jar'i varsa o kullanilir, yoksa acik kaynak jTDS.
 * surucu ayari (otomatik, jconnect, jtds) secimi sabitler.
 */
public final class SybaseBaglantiAcici {

    private static final List<String> JCONNECT = List.of("com.sybase.jdbc42.jdbc.SybDriver", "com.sybase.jdbc4.jdbc.SybDriver",
            "com.sybase.jdbc3.jdbc.SybDriver");

    private SybaseBaglantiAcici() {
    }

    public static Connection ac(Ayarlar ayar, Hedef h) throws SQLException {
        int sure = ayar.sinirlar().zamanAsimiSaniye();
        int baglanti = ayar.sinirlar().baglantiZamanAsimiSaniye();
        Driver jconnect = h.surucu().equals("jtds") ? null : jconnect();
        if (jconnect == null && h.surucu().equals("jconnect")) {
            throw new SqlHatasi("SURUCU_YOK", "jConnect surucusu bulunamadi. jar dosyasini libs klasorune koyup "
                    + "Gradle projesini yenile (IntelliJ: Reload Gradle Project) veya gradlew bootJar calistir.");
        }
        Properties p = new Properties();
        String url = h.url();
        Driver surucu;
        if (url.isEmpty()) {
            surucu = jconnect != null ? jconnect : new net.sourceforge.jtds.jdbc.Driver();
            url = (jconnect != null ? "jdbc:sybase:Tds:" : "jdbc:jtds:sybase://") + h.adres() + ":" + h.port() + "/" + h.veritabani();
        } else if (url.startsWith("jdbc:jtds:")) {
            surucu = new net.sourceforge.jtds.jdbc.Driver();
        } else if (url.startsWith("jdbc:sybase:") && jconnect != null) {
            surucu = jconnect;
        } else {
            surucu = DriverManager.getDriver(url);
        }
        if (url.startsWith("jdbc:jtds:")) {
            p.setProperty("appName", "project_sql_mcp");
            p.setProperty("loginTimeout", String.valueOf(baglanti));
            p.setProperty("socketTimeout", String.valueOf(sure + 10));
            p.setProperty("useLOBs", "false");
        } else if (url.startsWith("jdbc:sybase:")) {
            p.setProperty("APPLICATIONNAME", "project_sql_mcp");
        }
        p.putAll(h.ozellikler());
        if (!h.kullanici().isEmpty()) {
            p.setProperty("user", h.kullanici());
        }
        if (!h.parola().isEmpty()) {
            p.setProperty("password", h.parola());
        }
        Connection c = surucu.connect(url, p);
        if (c == null) {
            throw new SqlHatasi("AYAR_HATASI", "url bu surucuye uygun degil (project-sql.hedefler.*.url)");
        }
        return c;
    }

    private static Driver jconnect() {
        for (String sinif : JCONNECT) {
            try {
                return (Driver) Class.forName(sinif).getDeclaredConstructor().newInstance();
            } catch (ClassNotFoundException e) {
                // sonraki surum denenir
            } catch (ReflectiveOperationException | LinkageError e) {
                throw new SqlHatasi("SURUCU_YOK", "jConnect surucusu yuklenemedi: " + e.getClass().getSimpleName());
            }
        }
        return null;
    }
}
