package com.kanbes.projectsql.dao;

import java.sql.SQLException;

/** Yalniz testler: denetimi atlayip SQL'i dogrudan calistirir (oturumun tek basina yazmayi engelledigini gormek icin). */
public final class DaoTestErisimi {

    private DaoTestErisimi() {
    }

    public static void calistir(VeritabaniDao dao, String sql) throws SQLException {
        dao.calistir(sql);
    }
}
