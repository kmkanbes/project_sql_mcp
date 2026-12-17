package com.kanbes.projectsql.dao;

import com.kanbes.projectsql.model.TabloTanimi;
import com.kanbes.projectsql.model.TabloTanimi.Eslesme;
import com.kanbes.projectsql.model.TabloTanimi.Iliski;
import com.kanbes.projectsql.model.TabloTanimi.Tablo;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiPredicate;

/** JDBC DatabaseMetaData ile gelen/giden yabanci anahtarlari okur. FK yonu daima referans veren tablodan ana tabloya. */
final class IliskiOkuyucu {

    private IliskiOkuyucu() {
    }

    private record Anahtar(String ad, Tablo kaynak, Tablo referans) {}

    static void oku(TabloTanimi t, DatabaseMetaData md, String katalog, BiPredicate<String,String> izinli) {
        for (boolean giden : List.of(true, false)) {
            Map<Anahtar, TreeMap<Integer, Eslesme>> gruplar = new LinkedHashMap<>();
            try (ResultSet rs = giden ? md.getImportedKeys(katalog, t.tablo.sema(), t.tablo.ad())
                                      : md.getExportedKeys(katalog, t.tablo.sema(), t.tablo.ad())) {
                while (rs.next()) {
                    Tablo fk = new Tablo(rs.getString("FKTABLE_SCHEM"), rs.getString("FKTABLE_NAME"));
                    Tablo pk = new Tablo(rs.getString("PKTABLE_SCHEM"), rs.getString("PKTABLE_NAME"));
                    if (fk.sema() == null || pk.sema() == null || !izinli.test(fk.sema(), fk.ad())
                            || !izinli.test(pk.sema(), pk.ad())) continue;
                    if (!giden && fk.equals(pk)) continue;
                    String ad = rs.getString("FK_NAME");
                    Eslesme cift = new Eslesme(rs.getString("FKCOLUMN_NAME"), rs.getString("PKCOLUMN_NAME"));
                    if (ad == null) {
                        t.uyarilar.add("Adsiz FK kolonlari tek tek gosterildi.");
                        t.iliskiler.add(new Iliski(null, fk, pk, List.of(cift)));
                    } else {
                        gruplar.computeIfAbsent(new Anahtar(ad, fk, pk), k -> new TreeMap<>())
                                .put(rs.getInt("KEY_SEQ"), cift);
                    }
                }
            } catch (SQLException e) {
                t.uyarilar.add((giden ? "Giden" : "Gelen") + " FK bilgisi surucuden alinamadi.");
                continue;
            }
            gruplar.forEach((k, v) -> t.iliskiler.add(new Iliski(k.ad(), k.kaynak(), k.referans(), List.copyOf(v.values()))));
        }
    }

}
