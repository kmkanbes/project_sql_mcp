package com.kanbes.projectsql.jdbc;

import com.kanbes.projectsql.hata.SqlHatasi;
import com.kanbes.projectsql.model.Ayarlar;
import com.kanbes.projectsql.model.Ayarlar.Hedef;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;

/** PostgreSQL JDBC baglantisi: surucu duzeyinde salt okunur ve zaman asimli. */
public final class PostgresBaglantiAcici {

    private PostgresBaglantiAcici() {
    }

    public static Connection ac(Ayarlar ayar, Hedef h) throws SQLException {
        Properties p = new Properties();
        p.putAll(h.ozellikler());
        if (!h.kullanici().isEmpty()) {
            p.setProperty("user", h.kullanici());
        }
        if (!h.parola().isEmpty()) {
            p.setProperty("password", h.parola());
        }
        int sure = ayar.sinirlar().zamanAsimiSaniye();
        p.setProperty("ApplicationName", "project_sql_mcp");
        p.setProperty("readOnly", "true");
        p.setProperty("connectTimeout", String.valueOf(ayar.sinirlar().baglantiZamanAsimiSaniye()));
        p.setProperty("loginTimeout", String.valueOf(ayar.sinirlar().baglantiZamanAsimiSaniye()));
        p.setProperty("socketTimeout", String.valueOf(sure + 10));
        p.setProperty("maxResultBuffer", "64M");
        String url = h.url().isEmpty() ? "jdbc:postgresql://" + h.adres() + ":" + h.port() + "/" + h.veritabani() : h.url();
        Connection c = new org.postgresql.Driver().connect(url, p);
        if (c == null) {
            throw new SqlHatasi("AYAR_HATASI", "url PostgreSQL JDBC adresi degil (project-sql.hedefler.*.url)");
        }
        return c;
    }
}
