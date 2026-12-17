package com.kanbes.projectsql.jdbc;

import com.kanbes.projectsql.model.Ayarlar;
import com.kanbes.projectsql.model.Ayarlar.Hedef;
import java.sql.Connection;
import java.sql.SQLException;

/** Bir hedef icin ham JDBC baglantisi acar. Zaman asimi {@link BaglantiKurucu} tarafindan uygulanir. */
@FunctionalInterface
public interface BaglantiAcici {
    Connection ac(Ayarlar ayar, Hedef hedef) throws SQLException;
}
