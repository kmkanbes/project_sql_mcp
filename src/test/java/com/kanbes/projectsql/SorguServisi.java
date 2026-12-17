package com.kanbes.projectsql;

import com.kanbes.projectsql.business.IslemYurutucu;
import com.kanbes.projectsql.business.SemaAktarimServisi;
import com.kanbes.projectsql.business.SqlSorguServisi;
import com.kanbes.projectsql.business.SorguIzniServisi;
import com.kanbes.projectsql.dao.DaoFabrikasi;
import com.kanbes.projectsql.model.Ayarlar;
import java.nio.file.Path;
import java.util.Map;

/** Testler icin: Spring baslatmadan ayni business servislerini tek nesnede toplar. */
final class SorguServisi {

    final Ayarlar ayar;
    private final SqlSorguServisi sorgu;
    private final SemaAktarimServisi aktarim;

    SorguServisi(Path config) {
        this.ayar = Yardimci.ayarlar(config);
        IslemYurutucu yurutucu = new IslemYurutucu(ayar, new DaoFabrikasi(), new SorguIzniServisi(ayar));
        this.sorgu = new SqlSorguServisi(yurutucu);
        this.aktarim = new SemaAktarimServisi(yurutucu);
    }

    Map<String, Object> hedefler() { return sorgu.hedefler(); }
    Map<String, Object> baglantiKontrol(String h) { return sorgu.baglantiKontrol(h); }
    Map<String, Object> tablolar(String h, String ara) { return sorgu.tablolar(h, ara); }
    Map<String, Object> tabloYapisi(String h, String t) { return sorgu.tabloYapisi(h, t); }
    Map<String, Object> tabloDdl(String h, String t, String b, String d) { return sorgu.tabloDdl(h, t, b, d); }
    Map<String, Object> kontrol(String h, String sql) { return sorgu.kontrol(h, sql); }
    Map<String, Object> sorgula(String h, String sql, Integer n) { return sorgu.sorgula(h, sql, n); }
    Map<String, Object> semaAktar(String h, String s, String ad, boolean k) { return aktarim.semaAktar(h, s, ad, k); }

    Map<String, Object> tabloAktar(String h, String s, String t, String p, boolean k, boolean full, String ad) {
        return aktarim.tabloAktar(h, s, t, p, k, full, ad);
    }

    /** Panelden kayit: kullanicinin verdigi klasor ve elle yazilan iliski notu. */
    Map<String, Object> semaAktar(String h, String s, String ad, String klasor, String not) {
        return aktarim.semaAktar(h, s, ad, true, klasor, not);
    }

    Map<String, Object> tabloAktar(String h, String s, String t, String p, boolean full, String klasor) {
        return aktarim.tabloAktar(h, s, t, p, true, full, null, klasor);
    }
}
