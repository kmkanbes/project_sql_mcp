package com.kanbes.projectsql;

import com.kanbes.projectsql.dao.DaoFabrikasi;
import com.kanbes.projectsql.dao.DaoTestErisimi;
import com.kanbes.projectsql.dao.VeritabaniDao;
import com.kanbes.projectsql.hata.SqlHatasi;
import com.kanbes.projectsql.kural.SqlKurallari;
import com.kanbes.projectsql.kural.SqlMetni;
import com.kanbes.projectsql.model.Ayarlar;

import static com.kanbes.projectsql.Yardimci.red;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.kanbes.projectsql.model.Ayarlar.Hedef;
import com.kanbes.projectsql.model.Ayarlar.Tur;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SqlKurallariTest {

    private static final Hedef SYBASE = hedef(List.of());

    private static Hedef hedef(List<String> izinliTablolar) {
        return new Hedef("s", Tur.SYBASE, "", "h", 5000, "anadb", "k", "p", "dbo", List.of("dbo", "rapor"), izinliTablolar,
                List.of("maas*"), List.of("dbo.temiz_fn"), false, "otomatik", "otomatik", Map.of(), true);
    }

    private static void pg(String sql) {
        SqlKurallari.ortak(SqlMetni.ayir(sql, Tur.POSTGRESQL));
    }

    private static void sybase(String sql) {
        VeritabaniDao.onKontrol(SqlMetni.ayir(sql, Tur.SYBASE), SYBASE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select * from trade_strategy", "select 1;", "  -- not\n select 1 ; ; ",
            "with x as (select 1 as id) select * from x", "(select 1) union (select 2)",
            "select 'drop table x; delete' as t", "select $$; delete from t$$", "select $a$ $$ ; $a$",
            "select e'\\'; delete from t --'", "select \"delete\", t.update from t",
            "select /* ; /* ic */ delete */ 1", "select set, comment, \"into\" from t"})
    void postgresIzinVerir(String sql) {
        pg(sql);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "TEK_IFADE|select 1; select 2",
            "TEK_IFADE|select 1; delete from t",
            "TEK_IFADE|select '\\'; delete from t --'",
            "TEK_IFADE|select $a$ $b$ $a$; delete from t",
            "TEK_IFADE|select /* /* */ */ 1; commit",
            "YALNIZ_SELECT|update t set a=1",
            "YALNIZ_SELECT|explain analyze delete from t",
            "YALNIZ_SELECT|copy t to program 'x'",
            "YALNIZ_SELECT|set role x",
            "YALNIZ_SELECT|do $$ begin end $$",
            "YALNIZ_SELECT|-- select\n drop table t",
            "YAZMA_YASAK|with x as (delete from t returning *) select * from x",
            "YAZMA_YASAK|with x as (select 1) insert into t select 1",
            "YAZMA_YASAK|with x as (select 1) delete from t",
            "YAZMA_YASAK|select * into yeni from t",
            "YAZMA_YASAK|select 1into yeni",
            "KILIT_YASAK|select * from t for update",
            "KILIT_YASAK|select * from t for no key update",
            "KILIT_YASAK|select 1 for/**/share",
            "SQL_YAZIMI|select $1",
            "SQL_YAZIMI|select 'a",
            "SQL_YAZIMI|select (1",
            "SQL_YAZIMI|select 1)",
            "SQL_YAZIMI|-- yalniz yorum",
            "SQL_YAZIMI|select {fn now()}",
            "SQL_YAZIMI|select U&'0041'",
            "SQL_YAZIMI|select e'a'\n'b\\'; delete from t --'"})
    void postgresReddeder(String kodVeSql) {
        String kod = kodVeSql.substring(0, kodVeSql.indexOf('|'));
        String sql = kodVeSql.substring(kod.length() + 1);
        red(kod, () -> pg(sql));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select top 10 * from musteri",
            "select m.ad, count(*) from dbo.musteri m, rapor.siparis s where m.id = s.mid group by m.ad",
            "select * from anadb..musteri (index ix1) holdlock",
            "select [delete], \"update\" from [musteri]",
            "select a.id from musteri a left join siparis b on a.id = b.mid and b.tip in (1, 2), urun c",
            "select * from (select id from musteri) x, (siparis s join urun u on s.uid = u.id)",
            "select convert(varchar(20), tarih, 104), isnull(ad, '') from musteri order by 1, 2",
            "select * from musteri where exists (select 1 from siparis where mid = 3)",
            "select @@version",
            "with x as (select id from musteri), y as (select id from x) select * from y, x",
            "select dbo.temiz_fn(ad) from musteri",
            "select case when a = 1 then 2 else 3 end from t where ad like '%delete%'",
            "select t.close from t",
            "select 1 union select 2 from t"})
    void sybaseIzinVerir(String sql) {
        sybase(sql);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            // T-SQL'de noktali virgulsuz ikinci ifade
            "YAZMA_YASAK|select 1 delete from musteri",
            "YAZMA_YASAK|select 1 exec sp_who",
            "YAZMA_YASAK|select 1\nupdate musteri set a = 1",
            "YAZMA_YASAK|select * into #t from musteri",
            "YAZMA_YASAK|select 1 waitfor delay '1:00'",
            "YAZMA_YASAK|select @x = 1",
            "YAZMA_YASAK|select 1 commit",
            "YAZMA_YASAK|select 1 shutdown",
            "YAZMA_YASAK|select 1 truncate table t",
            "YAZMA_YASAK|select 1 install java from 'x'",
            "YAZMA_YASAK|select * from #gecici",
            "YALNIZ_SELECT|sp_who",
            "YALNIZ_SELECT|exec sp_password",
            "TEK_IFADE|select 1; select 2",
            "SQL_YAZIMI|select /* /* */ */ 1",
            "SQL_YAZIMI|select 1 // ' \n delete from t --'",
            "SQL_YAZIMI|select {d '2020-01-01'}",
            // tablo cikarimi
            "TABLO_YASAK|select * from sysobjects",
            "TABLO_YASAK|select * from dbo.SYSLOGINS",
            "TABLO_YASAK|select * from master..syslogins",
            "TABLO_YASAK|select * from baskadb.dbo.musteri",
            "TABLO_YASAK|select * from uzak.anadb.dbo.musteri",
            "TABLO_YASAK|select * from ozel.musteri",
            "TABLO_YASAK|select * from musteri, maaslar",
            "TABLO_YASAK|select * from musteri m join ozel.x on 1=1, t",
            "TABLO_YASAK|select * from musteri m join t on m.a = t.a, ozel.x",
            "TABLO_YASAK|select (select max(a) from ozel.x) from t",
            "TABLO_YASAK|select * from ((t join ozel.x on 1=1) join u on 1=1)",
            "TABLO_YASAK|select 1 select * from ozel.x",
            "TABLO_YASAK|select * from [ozel] . [x]",
            "TABLO_YASAK|select * from \"ozel\".\"x\"",
            "TABLO_YASAK|select * from t where a in (select b from t2, ozel.x)",
            "TABLO_YASAK|with sysusers as (select * from sysusers) select * from sysusers",
            "TABLO_ANLASILMADI|select * from 'x'",
            "TABLO_ANLASILMADI|select 1 from",
            // fonksiyon izin listesi
            "FONKSIYON_YASAK|select xp_cmdshell('dir')",
            "FONKSIYON_YASAK|select dbo.kotu(1)",
            "FONKSIYON_YASAK|select * from sp_prosedur(1)",
            "FONKSIYON_YASAK|select xp_read_file('x')"})
    void sybaseReddeder(String kodVeSql) {
        String kod = kodVeSql.substring(0, kodVeSql.indexOf('|'));
        String sql = kodVeSql.substring(kod.length() + 1);
        red(kod, () -> sybase(sql));
    }

    @Test
    void bosSqlReddedilir() {
        red("SQL_YAZIMI", () -> pg("  "));
        red("SQL_YAZIMI", () -> pg("select 1" + (char) 0));
    }

    @Test
    void cteAdiIzinsizTabloyuOrtmez() {
        Hedef h = hedef(List.of("acik"));
        // ilk govdedeki 'b' henuz CTE degil, gercek tablodur
        red("TABLO_YASAK", () -> VeritabaniDao.onKontrol(
                SqlMetni.ayir("with a as (select * from b), b as (select 1 x) select * from a", Tur.SYBASE), h));
        VeritabaniDao.onKontrol(SqlMetni.ayir("with b as (select * from acik) select * from b", Tur.SYBASE), h);
    }

    @Test
    void izinliVeYasakTabloListeleri() {
        Hedef h = hedef(List.of("acik*", "rapor.ozet", "sysobjects"));
        for (String sql : List.of("select * from acik_1", "select * from rapor.ozet", "select * from sysobjects")) {
            VeritabaniDao.onKontrol(SqlMetni.ayir(sql, Tur.SYBASE), h);
        }
        red("TABLO_YASAK", () -> VeritabaniDao.onKontrol(SqlMetni.ayir("select * from kapali", Tur.SYBASE), h));
        red("TABLO_YASAK", () -> VeritabaniDao.onKontrol(SqlMetni.ayir("select * from dbo.ozet", Tur.SYBASE), h));
    }

    @Test
    void yorumlarVeSabitler() {
        SqlMetni m = SqlMetni.ayir("select /* gizli */ 'tckn 123', 45 -- son\n from t;", Tur.POSTGRESQL);
        assertFalse(m.temiz().contains("gizli") || m.temiz().contains("son"), m.temiz());
        assertEquals("select ? , ? from t", m.maskeli());
    }
}
