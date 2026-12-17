package com.kanbes.projectsql.dao;

import com.kanbes.projectsql.hata.SqlHatasi;
import com.kanbes.projectsql.model.Ayarlar;
import com.kanbes.projectsql.model.Ayarlar.Hedef;
import com.kanbes.projectsql.model.Ayarlar.Tur;
import java.sql.SQLException;
import org.springframework.stereotype.Component;

/** Hedefin turune gore DAO acar ve oturumu hazirlar. Her cagri kendi baglantisini kullanir (havuz yok). */
@Component
public class DaoFabrikasi {

    public VeritabaniDao ac(Ayarlar ayar, Hedef hedef) {
        VeritabaniDao dao = hedef.tur() == Tur.POSTGRESQL ? new PostgresDao(ayar, hedef) : new SybaseDao(ayar, hedef);
        try {
            dao.hazirla();
            return dao;
        } catch (SQLException e) {
            SqlHatasi hata = dao.cevir(e);
            dao.close();
            throw hata;
        } catch (RuntimeException e) {
            dao.close();
            throw e;
        }
    }
}
