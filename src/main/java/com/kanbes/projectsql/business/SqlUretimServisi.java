package com.kanbes.projectsql.business;

import com.kanbes.projectsql.business.uretim.SqlUretici;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Katalogdaki tablo, indeks ve iliski bilgisinden SELECT / JOIN taslagi uretir. Sorguyu calistirmaz. */
@Service
public class SqlUretimServisi {

    private final IslemYurutucu yurutucu;

    public SqlUretimServisi(IslemYurutucu yurutucu) {
        this.yurutucu = yurutucu;
    }

    public Map<String, Object> uret(String hedef, String tablo, String joinTablo, String iliski) {
        return yurutucu.calistir("sql_uret", hedef, dao ->
                new SqlUretici(dao, yurutucu.ayar().iliskiDosyasi()).uret(tablo, joinTablo, iliski));
    }
}
