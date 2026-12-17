package com.kanbes.projectsql;

import com.kanbes.projectsql.dao.DaoFabrikasi;
import com.kanbes.projectsql.dao.DaoTestErisimi;
import com.kanbes.projectsql.dao.VeritabaniDao;
import com.kanbes.projectsql.hata.SqlHatasi;
import com.kanbes.projectsql.kural.SqlKurallari;
import com.kanbes.projectsql.kural.SqlMetni;
import com.kanbes.projectsql.model.Ayarlar;
import com.kanbes.projectsql.model.TabloTanimi;

import static com.kanbes.projectsql.Yardimci.red;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PostgresTest {

    @TempDir
    Path klasor;
    GeciciPostgres pg;
    SorguServisi servis;

    @BeforeEach
    void kur() throws Exception {
        pg = GeciciPostgres.al();
        servis = servis("okur", "", "");
    }

    private SorguServisi servis(String kullanici, String hedefEk, String kokEk) throws Exception {
        return new SorguServisi(Yardimci.pgConfig(klasor, pg, kullanici, hedefEk, kokEk));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> satirlar(Map<String, Object> s) {
        return (List<Map<String, Object>>) s.get("satirlar");
    }

    private Object tek(String sql) {
        return satirlar(servis.sorgula(null, sql, null)).getFirst().values().iterator().next();
    }

    /** Eskiden MCP uctan uca testindeydi; araclar MCP'den cikinca servis uzerinden denetlenir. */
    @Test
    void semaVeTabloAktarimi() throws Exception {
        var paket = servis.semaAktar(null, "trade", "postgre_demo", true);
        var dizin = Path.of((String) paket.get("dizin"));
        assertFalse(Files.exists(dizin.resolve("strateji")));
        servis.tabloAktar(null, "trade", "strateji", (String) paket.get("paket"), true, false, null);
        assertFalse(Files.exists(dizin.resolve("kullanici")));
        assertTrue(Files.readString(dizin.resolve("strateji/strateji.md")).contains("| id |"));
        assertTrue(Files.readString(dizin.resolve("iliskiler.md")).contains("strateji"));
        assertFalse(Files.exists(dizin.resolve("yasak")));
        assertFalse(Files.exists(dizin.resolve("kolonlar.parquet")));
        assertFalse(Files.exists(dizin.resolve("indeksler.parquet")));
        for (String ad : List.of("tablolar", "strateji/strateji", "strateji/kolonlar", "strateji/indeksler", "iliskiler")) {
            assertTrue(Files.size(dizin.resolve(ad + ".parquet")) > 12);
        }
    }

    @Test
    void ddlVeBirlesikIliski() throws Exception {
        try (var c = pg.sahip(); var st = c.createStatement()) {
            st.execute("""
                CREATE TABLE trade.depo (bolge int, kod int, PRIMARY KEY(bolge,kod));
                CREATE TABLE trade.stok (id int GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                    bolge int, depo_kodu int, miktar numeric(8,2) DEFAULT 0 NOT NULL,
                    sifre text DEFAULT 'gizli_deger', UNIQUE(bolge,depo_kodu),
                    CONSTRAINT fk_depo FOREIGN KEY(bolge,depo_kodu) REFERENCES trade.depo(bolge,kod));
                CREATE INDEX ix_miktar ON trade.stok(miktar DESC, bolge) WHERE miktar > 0;
                CREATE TABLE trade.yasak_detay (stok_id int REFERENCES trade.stok);
                GRANT SELECT ON trade.depo, trade.stok TO okur;
                """);
        }
        var r = servis.tabloDdl(null, "trade.stok", null, null);
        String ddl = r.get("ddl").toString();
        assertTrue(ddl.contains("AS IDENTITY") && ddl.contains("numeric(8,2)") && ddl.contains("ix_miktar"), ddl);
        assertTrue(ddl.contains("FOREIGN KEY") && ddl.contains("DESC") && ddl.contains("WHERE"), ddl);
        assertFalse(ddl.contains("CREATE UNIQUE INDEX") || r.toString().contains("gizli_deger"));
        assertEquals(3, ((List<?>) r.get("indeksler")).size());
        var iliskiler = (List<?>) r.get("iliskiler");
        assertEquals(1, iliskiler.size(), r.toString());
        assertEquals(List.of(new TabloTanimi.Eslesme("bolge","bolge"), new TabloTanimi.Eslesme("depo_kodu","kod")),
                ((TabloTanimi.Iliski) iliskiler.getFirst()).kolonlar());
        assertEquals(iliskiler, servis.tabloDdl(null,"depo","iliskiler",null).get("iliskiler"));
        red("TABLO_YASAK", () -> servis.tabloDdl(null,"yasak_detay",null,null));
        var uretilen = servis.uret(null, "stok", "depo", null);
        String sql = (String) uretilen.get("ornekSelect");
        assertTrue(sql.contains("INNER JOIN") && sql.contains(" AND ") && sql.contains(" LIMIT "), sql);
        assertFalse(uretilen.toString().contains("sifre") || uretilen.toString().contains("ix_miktar"));
        assertEquals("FK", uretilen.get("iliskiKaynagi"));
        assertEquals(0, servis.sorgula(null, sql, null).get("satirSayisi"));
        assertTrue(uretilen.get("indeksOnerileri").toString().contains("parametreler=[bolge, depo_kodu]"));
        red("TABLO_YASAK", () -> servis.uret(null, "stok", "yasak_detay", null));
    }

    @Test
    void dogrudanSqlVeUretim() {
        String sql = "WITH x AS (SELECT id FROM strateji) SELECT x.id FROM x JOIN strateji s ON x.id=s.id";
        assertEquals(1, servis.sorgula(null, sql, 1).get("satirSayisi"));
        for (String komut : List.of("UPDATE strateji SET ad='x'", "INSERT INTO strateji(id) VALUES (6)",
                "DELETE FROM strateji", "DROP TABLE strateji")) {
            red("YALNIZ_SELECT", () -> servis.sorgula(null,komut,null));
            red("YAZMA_YASAK", () -> servis.kontrol(null,"WITH x AS (SELECT 1) " + komut));
            red("YAZMA_YASAK", () -> servis.sorgula(null,"WITH x AS (" + komut + " RETURNING *) SELECT * FROM x",null));
        }
        red("YALNIZ_SELECT", () -> servis.kontrol(null, "WITH x AS (SELECT 1) TABLE x"));
        red("FONKSIYON_YASAK", () -> servis.kontrol(null,"SELECT nextval('test')"));
        assertTrue(((List<?>)servis.uret(null,"tipler",null,null).get("indeksOnerileri")).isEmpty());
    }

    @Test
    void sorguCalisir() {
        Map<String, Object> s = servis.sorgula("PG", "select id, ad, tutar, acildi from strateji where id <= 2 order by id; -- son", 10);
        assertEquals(2, s.get("satirSayisi"));
        assertEquals(false, s.get("kesildi"));
        Map<String, Object> ilk = satirlar(s).getFirst();
        assertEquals(1L, ilk.get("id"));
        assertEquals("strateji ğüşİ 1", ilk.get("ad"));
        assertEquals("1.10000001", ilk.get("tutar"));
        assertTrue(ilk.get("acildi").toString().startsWith("2026-01-02"));
    }

    @Test
    void tiplerVeAyniAdliKolonlar() {
        Map<String, Object> r = satirlar(servis.sorgula(null, "select t.*, 1 as a, null as bos from tipler t", null)).getFirst();
        assertEquals("{1,2}", r.get("a"));
        assertEquals(1L, r.get("a_2"));
        assertEquals("<ikili veri, 2 bayt>", r.get("b"));
        assertEquals(true, r.get("c"));
        assertEquals("infinity", r.get("d"));
        assertEquals("NaN", r.get("e"));
        assertTrue(r.get("g").toString().endsWith("[+3000 karakter]"));
        assertEquals(Long.MAX_VALUE, r.get("h"));
        assertNull(r.get("bos"));
    }

    @Test
    void satirVeBoyutSiniri() throws Exception {
        Map<String, Object> s = servis.sorgula(null, "select id from strateji", null);
        assertEquals(100, s.get("satirSayisi"));
        assertEquals(true, s.get("kesildi"));
        assertEquals(1000, servis.sorgula(null, "select id from strateji", 999999).get("satirSayisi"));
        assertEquals(false, servis.sorgula(null, "select id from strateji where id <= 100", 100).get("kesildi"));
        red("SQL_YAZIMI", () -> servis.sorgula(null, "select 1", 0));
        s = servis("okur", "", ", \"sinirlar\": {\"enFazlaKarakter\": 1000}")
                .sorgula(null, "select repeat('y', 200) g from strateji", 50);
        assertTrue((int) s.get("satirSayisi") < 6 && s.get("kesilmeNedeni").toString().contains("boyut"), s.toString());
    }

    @Test
    void zamanAsimi() throws Exception {
        SorguServisi hizli = servis("okur", "", ", \"sinirlar\": {\"zamanAsimiSaniye\": 1}");
        long bas = System.nanoTime();
        red("ZAMAN_ASIMI", () -> hizli.sorgula(null, "select count(*) from strateji a, strateji b, strateji c", null));
        assertTrue(System.nanoTime() - bas < 5_000_000_000L);
    }

    @Test
    void maliyetSiniri() throws Exception {
        SorguServisi s = servis("okur", "", ", \"sinirlar\": {\"enFazlaPlanMaliyeti\": 1000}");
        s.sorgula(null, "select * from strateji where id = 1", null);
        red("MALIYET_SINIRI", () -> s.sorgula(null, "select * from strateji a, strateji b", null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            // tablo yetkisi: sema, gorunum arkasi, sistem kataloglari, yasak liste
            "TABLO_YASAK|select * from gizli.kasa",
            "TABLO_YASAK|select * from kasa_gorunum",
            "TABLO_YASAK|select * from yasakli",
            "TABLO_YASAK|select 1 where exists (select 1 from \"gizli\" . kasa)",
            "TABLO_YASAK|select * from pg_catalog.pg_class",
            "TABLO_YASAK|select * from pg_stats",
            "TABLO_YASAK|select * from information_schema.tables",
            "TABLO_YASAK|with kasa as (select 1 a) select * from kasa, gizli.kasa k",
            // fonksiyonlar: salt okunur islemin engellemedikleri
            "FONKSIYON_YASAK|select pg_read_file('postgresql.conf')",
            "FONKSIYON_YASAK|select pg_terminate_backend(1)",
            "FONKSIYON_YASAK|select pg_sleep(1)",
            "FONKSIYON_YASAK|select pg_advisory_lock(1)",
            "FONKSIYON_YASAK|select \"pg_sleep\" (1)",
            "FONKSIYON_YASAK|select pg_catalog.pg_sleep(1)",
            "FONKSIYON_YASAK|select set_config('search_path', 'gizli', false)",
            "FONKSIYON_YASAK|select query_to_xml('select * from gizli.kasa', true, true, '')",
            "FONKSIYON_YASAK|select table_to_xml('gizli.kasa', true, true, '')",
            "FONKSIYON_YASAK|select current_setting('data_directory')",
            "FONKSIYON_YASAK|select nextval('x')",
            "FONKSIYON_YASAK|select lo_import('x')",
            "FONKSIYON_YASAK|select sayac(1)",
            "FONKSIYON_YASAK|select trade.sayac(1)",
            "FONKSIYON_YASAK|select * from pg_ls_dir('.')",
            "FONKSIYON_YASAK|select s.satir_sizdir from strateji s",
            // hassas kolon: adiyla, ifadede, butun satirla, yeniden adlandirarak
            "HASSAS_KOLON|select parola_hash from kullanici",
            "HASSAS_KOLON|select md5(\"parola_hash\") x from kullanici",
            "HASSAS_KOLON|select id from kullanici where parola_hash like 'S%'",
            "HASSAS_KOLON|select k from kullanici k",
            "HASSAS_KOLON|select to_jsonb(k) - 'id' from kullanici k",
            "HASSAS_KOLON|select k::text from kullanici k",
            "HASSAS_KOLON|select v::text from kullanici_gorunum v",
            "HASSAS_KOLON|select row_to_json(x) from (select * from kullanici) x",
            "HASSAS_KOLON|select x.c || '' from kullanici x(a, b, c)",
            "HASSAS_KOLON|select c || '' from (select * from kullanici_gorunum) as x(a, b, c)",
            "HASSAS_KOLON|with x(a, b, c) as (select * from kullanici_gorunum) select c || '' from x",
            "HASSAS_KOLON|select c || '' from (select 1 a, '' b, '' c where false union all select * from kullanici_gorunum) x",
            "HASSAS_KOLON|select c || '' from (select 1 a, '' b, '' c where false union all table kullanici_gorunum) x",
            "HASSAS_KOLON|select id from kullanici k order by k::text",
            "HASSAS_KOLON|select count(*) from kullanici k where k::text like '%S%'",
            "SQL_HATASI|select yok from strateji",
            "YAZMA_YASAK|with x as (delete from strateji returning 1) select * from x"})
    void reddeder(String kodVeSql) {
        String kod = kodVeSql.substring(0, kodVeSql.indexOf('|'));
        String sql = kodVeSql.substring(kod.length() + 1);
        SqlHatasi h = red(kod, () -> servis.sorgula(null, sql, null));
        assertFalse(h.getMessage().contains("SIZINTI"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select lower(ad), count(*), coalesce(sum(tutar), 0) from strateji group by 1",
            "select now(), random(), gen_random_uuid()",
            "select g.i from generate_series(1, 3) as g(i)",
            "select \"update\", s.update from strateji s",
            "select * from bolumlu",
            "select extract(year from acildi), ad ilike '%x%' from strateji",
            "select (select max(id) from strateji) m",
            "select row_number() over (partition by ad order by id) from strateji",
            "select pg_size_pretty(pg_relation_size('strateji'))",
            "select count(*) from kullanici",
            "select count(*) from (select * from kullanici) x",
            "select k.id, s.ad from kullanici k join strateji s on s.id = k.strateji_id",
            "select ek->>'renk' from kullanici",
            "select cast(tutar as numeric(10, 2)) from strateji",
            "select * from strateji union all select * from strateji"})
    void izinVerir(String sql) {
        servis.sorgula(null, sql, null);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select * from kullanici", "select k.* from kullanici k order by id", "select * from (select * from kullanici) x",
            "with x as (select * from kullanici) select * from x", "select * from kullanici_gorunum", "select ek from kullanici"})
    void hassasKolonMaskelenir(String sql) {
        Map<String, Object> s = servis.sorgula(null, sql, null);
        assertFalse(satirlar(s).toString().contains("SIZINTI"), s.toString());
        assertTrue(satirlar(s).toString().contains("***"), s.toString());
    }

    /** Metin kontrolleri asilsa bile oturum yazmaya izin vermemeli: denetim atlanip dogrudan calistirilir. */
    @Test
    void oturumTekBasinaDaYazmayiEngeller() throws Exception {
        for (String kullanici : List.of("yazar", "sahip")) {
            Ayarlar ayar = Yardimci.ayarlar(Yardimci.pgConfig(klasor, pg, kullanici, "", ""));
            for (String sql : List.of("delete from strateji", "insert into strateji values (-1, 'x')", "drop table strateji",
                    "commit; delete from strateji", "create table trade.yeni (id int)",
                    "select set_config('transaction_read_only', 'off', false); delete from strateji")) {
                try (VeritabaniDao db = new DaoFabrikasi().ac(ayar, ayar.hedef(null))) {
                    assertThrows(SQLException.class, () -> DaoTestErisimi.calistir(db, sql), sql);
                }
            }
        }
        try (Connection c = pg.sahip(); Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("select count(*) from trade.strateji")) {
            rs.next();
            assertEquals(2000, rs.getInt(1));
        }
    }

    @Test
    void superuserYetkisiDusurulur() throws Exception {
        servis = servis("sahip", "", "");
        assertEquals("pg_read_all_data", tek("select current_user"));
        assertTrue(servis.baglantiKontrol(null).get("uyarilar").toString().contains("superuser"));
        servis = servis("sahip", ", \"rol\": \"yok\"", "");
        assertEquals("sahip", tek("select current_user"));
        assertTrue(servis("yazar", "", "").baglantiKontrol(null).get("uyarilar").toString().contains("yazma yetkisi"));
        Map<String, Object> d = servis("okur", "", "").baglantiKontrol(null);
        assertEquals("[]", d.get("uyarilar").toString());
        assertEquals(true, d.get("saltOkunurOturum"));
        assertEquals(true, d.get("semaVar"));
    }

    /** Superuser yetkisi dusurulmese bile tehlikeli fonksiyonlar acik kalmamali; nokta yazimi dahil. */
    @Test
    void superuserIleFonksiyonYasaklari() throws Exception {
        servis = servis("sahip", ", \"rol\": \"yok\"", "");
        for (String sql : List.of("select ('.'::text).pg_ls_dir", "select ('PG_VERSION'::text).pg_read_file",
                "select pg_read_file('PG_VERSION')", "select pg_stat_get_activity(null)")) {
            red("FONKSIYON_YASAK", () -> servis.sorgula(null, sql, null));
        }
    }

    @Test
    void ayarlaGenisletilebilir() throws Exception {
        servis = servis("okur", ", \"izinliSemalar\": [\"trade\", \"gizli\"], \"izinliFonksiyonlar\": [\"trade.sayac\"]", "");
        assertEquals(999L, tek("select tutar from gizli.kasa"));
        assertEquals(999L, tek("select sayac(1)"));
        servis = servis("okur", ", \"izinliSemalar\": [\"trade\", \"pg_catalog\"]", "");
        servis.sorgula(null, "select relname from pg_class", 5);
        red("TABLO_YASAK", () -> servis.sorgula(null, "select * from pg_stats", 5));
        red("TABLO_YASAK", () -> servis.sorgula(null, "select * from pg_stat_activity", 5));
        servis = servis("okur", ", \"izinliTablolar\": [\"trade.strat*\"]", "");
        servis.sorgula(null, "select * from strateji", 5);
        red("TABLO_YASAK", () -> servis.sorgula(null, "select * from kullanici", 5));
    }

    @Test
    void kesifAraclari() {
        String t = servis.tablolar(null, "").toString();
        assertTrue(t.contains("trade.strateji") && t.contains("Strateji listesi") && t.contains("tahminiSatir=2000"), t);
        assertFalse(t.contains("yasakli") || t.contains("gizli.kasa") || t.contains("bolumlu_2026"), t);
        assertEquals(1, servis.tablolar(null, "STRAT").get("tabloSayisi"));
        String y = servis.tabloYapisi(null, "KULLANICI").toString();
        assertTrue(y.contains("FOREIGN KEY (strateji_id) REFERENCES") && y.contains("PRIMARY KEY") && y.contains("hassas=true"), y);
        red("TABLO_YASAK", () -> servis.tabloYapisi(null, "gizli.kasa"));
        red("TABLO_YOK", () -> servis.tabloYapisi(null, "olmayan"));
        Map<String, Object> k = servis.kontrol(null, "select * from strateji where id = 5");
        assertEquals(List.of("trade.strateji"), k.get("tablolar"));
        assertTrue(k.get("plan").toString().contains("Index Scan"), k.toString());
    }

    @Test
    void parolaVeVeriKayitlaraGirmez() throws Exception {
        servis.sorgula(null, "select * from kullanici where ad = 'ayse'", null);
        red("YAZMA_YASAK", () -> servis.sorgula(null, "with x as (delete from t where a='ozel') select 1", null));
        List<String> satir = Files.readAllLines(klasor.resolve("gunluk/denetim.jsonl"));
        assertEquals(2, satir.size());
        assertTrue(satir.get(0).contains("\"sonuc\":\"TAMAM\"") && satir.get(0).contains("where ad = ?")
                && satir.get(0).contains("\"satir\":1"), satir.get(0));
        assertTrue(satir.get(1).contains("YAZMA_YASAK"), satir.get(1));
        String hepsi = String.join("", satir);
        assertFalse(hepsi.contains("ayse") || hepsi.contains("ozel") || hepsi.contains(GeciciPostgres.PAROLA)
                || hepsi.contains("127.0.0.1"));
    }

    @Test
    void baglantiHatasiAyrintiSizdirmaz() throws Exception {
        Path c = Yardimci.pgConfig(klasor, pg, "okur", "", "");
        Files.writeString(c, Files.readString(c).replace(GeciciPostgres.PAROLA, "yanlis-parola"));
        SqlHatasi h = red("BAGLANTI_HATASI", () -> new SorguServisi(c).sorgula(null, "select 1", null));
        assertFalse(h.getMessage().contains("yanlis-parola") || h.getMessage().contains("127.0.0.1")
                || h.getMessage().contains("okur"), h.getMessage());
    }

    @Test
    void denetimYazilamazsaSorguCalismaz() throws Exception {
        Files.writeString(klasor.resolve("engel"), "dosya");
        SorguServisi s = servis("okur", "", ", \"denetim\": {\"dosya\": \"engel/denetim.jsonl\"}");
        red("DENETIM_YAZILAMADI", () -> s.sorgula(null, "select 1", null));
    }
}
