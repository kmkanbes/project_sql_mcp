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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Gercek Sybase yok: hedef turu sybase, altindaki veritabani T-SQL yazimini taniyan H2.
 * Kontrollerin ve akisin calistigini gosterir, Sybase sunucusunun davranisini KANITLAMAZ.
 */
class SybaseAkisTest {

    private static final String H2 = "jdbc:h2:mem:sahte;MODE=MSSQLServer;DATABASE_TO_UPPER=FALSE;CASE_INSENSITIVE_IDENTIFIERS=TRUE";

    @TempDir
    Path klasor;
    Connection acik;
    SorguServisi servis;

    @BeforeEach
    void kur() throws Exception {
        acik = DriverManager.getConnection(H2);
        try (Statement st = acik.createStatement()) {
            st.execute("""
                create schema dbo; create schema ozel;
                create table dbo.musteri (id int primary key, ad varchar(50), sifre varchar(50), tutar decimal(10,2));
                insert into dbo.musteri values (1, 'ayşe', 'SIZINTI', 12.50), (2, 'ali', 'SIZINTI', null);
                create table dbo.siparis (id int primary key, mid int references dbo.musteri(id));
                insert into dbo.siparis values (10, 1);
                create table ozel.x (id int);
                """);
        }
        servis = new SorguServisi(config("\"url\": \"" + H2 + ";SCHEMA=dbo\""));
    }

    private Path config(String baglanti) throws Exception {
        return Yardimci.yaz(klasor, """
            {"hedefler": {"syb": {"tur": "sybase", "sema": "dbo", "sorguIzni": true, %s}}, "hassasKolonlar": ["sifre"],
             "sinirlar": {"baglantiZamanAsimiSaniye": 2}}""".formatted(baglanti));
    }

    @AfterEach
    void kapat() throws Exception {
        try (Statement st = acik.createStatement()) {
            st.execute("shutdown");
        }
    }

    @Test
    void semaPaketi() throws Exception {
        red("SEMA_IZNI", () -> servis.semaAktar(null,"ozel","demo",true));
        red("SEMA_IZNI", () -> servis.semaAktar(null,"dbo","../demo",true));
        assertEquals(2, servis.semaAktar(null,"dbo",null,false).get("tabloSayisi"));
        assertTrue(servis.tabloAktar(null,"dbo","siparis",null,false,false,null).containsKey("kolonlar"));
        assertEquals(2, servis.tabloAktar(null,"dbo",null,null,false,true,null).get("tabloSayisi"));
        assertFalse(Files.exists(klasor.resolve("ciktilar")));
        var rapor = servis.semaAktar(null,"dbo","sybase_demo",true);
        Path dizin = Path.of(rapor.get("dizin").toString());
        assertTrue(dizin.endsWith(Path.of("sybase_demo","dbo")));
        var katalog = new tools.jackson.databind.json.JsonMapper().readTree(dizin.resolve("tablolar.json").toFile());
        assertEquals("dbo", katalog.get("sema").asString());
        assertEquals(2, katalog.get("tabloSayisi").asInt());
        for (var kayit : katalog.get("tablolar")) {
            assertEquals(kayit.get("tablo").asString(), kayit.get("klasor").asString());
            assertFalse(Files.exists(dizin.resolve(kayit.get("klasor").asString())));
        }
        String id = rapor.get("paket").toString();
        red("PAKET", () -> servis.tabloAktar(null,"dbo","siparis","../x",true,false,null));
        red("TABLO_ADI", () -> servis.tabloAktar(null,"dbo","eksik",id,true,false,null));
        servis.tabloAktar(null,"dbo","siparis",id,true,false,null);
        assertFalse(Files.exists(dizin.resolve("musteri")));
        var full = servis.tabloAktar(null,"dbo",null,id,true,true,null);
        assertEquals(1, full.get("atlanan"));
        assertEquals(1, full.get("tabloSayisi"));
        assertEquals(2, servis.tabloAktar(null,"dbo",null,null,true,true,"sybase_demo").get("tabloSayisi"));
        assertTrue(Files.readString(dizin.resolve("iliskiler.md")).contains("musteri"));
        assertTrue(Files.readString(dizin.resolve("siparis/siparis.json")).contains("kolonlar"));
        for (String tablo : java.util.List.of("siparis", "musteri")) {
            Path klasor = dizin.resolve(tablo);
            for (String uzanti : java.util.List.of(".md", ".json", ".parquet", ".sql")) {
                assertTrue(Files.size(klasor.resolve(tablo + uzanti)) > 0);
            }
            for (String ad : java.util.List.of("indeksler.json", "indeksler.parquet", "kolonlar.parquet")) {
                assertTrue(Files.size(klasor.resolve(ad)) > 0);
            }
            String icerik = Files.readString(klasor.resolve("kolonlar.parquet"), java.nio.charset.StandardCharsets.ISO_8859_1);
            assertTrue(icerik.startsWith("PAR1") && icerik.endsWith("PAR1") && icerik.contains(tablo));
            assertFalse(icerik.contains(tablo.equals("siparis") ? "musteri" : "siparis"));
        }
        assertTrue(Files.exists(Path.of(rapor.get("rapor").toString())));
        assertFalse(Files.exists(dizin.resolve("aktarim-raporu.json")));
        assertTrue(Files.readString(dizin.resolve("iliskiler.json")).contains("siparis"));
        assertTrue(Files.readString(dizin.resolve("siparis/siparis.md")).contains("../iliskiler.md"));
        assertFalse(Files.exists(dizin.resolve("siparis/iliskiler.json")));
        assertFalse(Files.exists(dizin.resolve("notlar")));
        assertFalse(dizin.toString().equals(servis.semaAktar(null,"dbo","sybase_demo",true).get("dizin")));
    }

    /** Panel akisi: kullanicinin verdigi klasore paket, elle yazilan iliskiler iliskiler.md'ye. */
    @Test
    void secilenKlasoreVeElleIliski() throws Exception {
        red("DOSYA_YOLU", () -> servis.semaAktar(null, "dbo", null, "goreli/klasor", null));
        red("DOSYA_YOLU", () -> servis.semaAktar(null, "dbo", null, klasor.getRoot().toString(), null));
        Path hedef = klasor.resolve("benim klasorum").resolve("alt");
        String not = "- siparis.mid → musteri.id (uygulama kurali)\r\n- fatura.no → siparis.id";
        var paket = servis.semaAktar(null, "dbo", null, hedef.toString(), not);
        Path dizin = Path.of(paket.get("dizin").toString());
        assertTrue(dizin.startsWith(hedef.toRealPath()), dizin.toString());
        assertFalse(Files.exists(klasor.resolve("ciktilar")));
        String md = Files.readString(dizin.resolve("iliskiler.md"));
        assertTrue(md.contains("# Fiziksel ilişkiler") && md.contains("musteri"), md);
        assertTrue(md.contains("## Elle girilen ilişkiler\n\n- siparis.mid → musteri.id (uygulama kurali)\n- fatura.no"), md);
        String id = paket.get("paket").toString();
        // Paket baska klasorde aranmaz
        red("DOSYA_HATASI", () -> servis.tabloAktar(null, "dbo", "siparis", id, false, null));
        servis.tabloAktar(null, "dbo", "siparis", id, false, hedef.toString());
        assertTrue(Files.exists(dizin.resolve("siparis/siparis.json")));
        assertFalse(Files.exists(dizin.resolve("musteri")));
        var full = servis.tabloAktar(null, "dbo", null, id, true, hedef.toString());
        assertEquals(1, full.get("tabloSayisi"));
        assertEquals(1, full.get("atlanan"));
        assertTrue(Files.exists(dizin.resolve("musteri/musteri.parquet")));
        var bosNot = servis.semaAktar(null, "dbo", null, hedef.toString(), "   ");
        assertFalse(Files.readString(Path.of(bosNot.get("dizin").toString()).resolve("iliskiler.md")).contains("Elle girilen"));
    }

    @Test
    void ddlVeDosya() throws Exception {
        try (Statement st = acik.createStatement()) {
            st.execute("create index ix_mid on dbo.siparis(mid desc, id)");
        }
        var r = servis.tabloDdl(null,"siparis",null,null);
        String ddl = r.get("ddl").toString();
        assertTrue(ddl.contains("CREATE TABLE [dbo].[siparis]"), ddl);
        assertTrue(ddl.contains("[mid] DESC, [id]") && ddl.contains("REFERENCES [dbo].[musteri]"), ddl);
        assertEquals(r.get("iliskiler"), servis.tabloDdl(null,"musteri","iliskiler",null).get("iliskiler"));
        assertFalse(servis.tabloDdl(null,"siparis","indeksler",null).containsKey("ddl"));
        assertFalse(Files.exists(klasor.resolve("ciktilar")));
        red("DOSYA_ADI", () -> servis.tabloDdl(null,"siparis",null,"../config.json"));
        red("TABLO_YASAK", () -> servis.tabloDdl(null,"ozel.x",null,"x.json"));
        servis.tabloDdl(null,"siparis","ddl","siparis.sql");
        assertEquals(ddl, Files.readString(klasor.resolve("ciktilar/siparis.sql")).strip());
        red("DOSYA_VAR", () -> servis.tabloDdl(null,"siparis","ddl","siparis.sql"));
    }

    @Test
    void sorguVeMaskeleme() {
        Map<String, Object> s = servis.sorgula(null, "select top 5 * from musteri m, siparis s where s.mid = m.id", null);
        assertEquals(1, s.get("satirSayisi"));
        String satir = s.get("satirlar").toString();
        assertTrue(satir.contains("sifre=***") && satir.contains("12.50") && satir.contains("id_2=10"), satir);
        assertFalse(s.toString().contains("SIZINTI"));
        s = servis.sorgula(null, "select id from dbo.musteri", 1);
        assertEquals(1, s.get("satirSayisi"));
        assertEquals(true, s.get("kesildi"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "HASSAS_KOLON|select sifre from musteri",
            "HASSAS_KOLON|select id from musteri where SIFRE like 'S%'",
            "HASSAS_KOLON|select upper([sifre]) x from musteri",
            "HASSAS_KOLON|select c from (select 1 a, '' b, '' c, 1 d union all select * from musteri) x",
            "TABLO_YASAK|select * from ozel.x",
            "YAZMA_YASAK|select 1 delete from musteri",
            "SQL_HATASI|select * from olmayan"})
    void reddeder(String kodVeSql) {
        String kod = kodVeSql.substring(0, kodVeSql.indexOf('|'));
        String sql = kodVeSql.substring(kod.length() + 1);
        red(kod, () -> servis.sorgula(null, sql, null));
    }

    @Test
    void denetimAsilsaBileGeriAlinir() throws Exception {
        Ayarlar ayar = Yardimci.ayarlar(klasor.resolve("config.yml"));
        try (VeritabaniDao db = new DaoFabrikasi().ac(ayar, ayar.hedef(null))) {
            db.denetle(SqlMetni.ayir("select 1", Ayarlar.Tur.SYBASE));
            DaoTestErisimi.calistir(db, "delete from siparis");
        }
        try (Statement st = acik.createStatement(); ResultSet rs = st.executeQuery("select count(*) from dbo.siparis")) {
            rs.next();
            assertEquals(1, rs.getInt(1));
        }
    }

    @Test
    void kesif() {
        String t = servis.tablolar(null, "").toString();
        assertTrue(t.contains("dbo.musteri") && !t.contains("ozel"), t);
        Map<String, Object> y = servis.tabloYapisi(null, "siparis");
        assertEquals(List.of("id"), y.get("birincilAnahtar"), y.toString());
        assertTrue(y.get("yabanciAnahtarlar").toString().contains("mid -> musteri.id"), y.toString());
        red("TABLO_YASAK", () -> servis.tabloYapisi(null, "ozel.x"));
        red("SQL_YAZIMI", () -> servis.tabloYapisi(null, "musteri where 1=1 delete"));
        assertEquals(true, servis.kontrol(null, "select * from musteri").get("izinli"));
        assertTrue(servis.baglantiKontrol(null).get("uyarilar").toString().contains("salt okunur oturum yok"));
    }

    /** jTDS gercekten yuklenir ve baglanmayi dener; cevap vermeyen sunucuda asili kalmaz. */
    @Test
    void jtdsCevapsizSunucudaZamanAsiminaUgrar() throws Exception {
        try (ServerSocket sessiz = new ServerSocket(0, 5, InetAddress.getLoopbackAddress())) {
            String b = "\"adres\": \"127.0.0.1\", \"port\": " + sessiz.getLocalPort()
                    + ", \"veritabani\": \"d\", \"kullanici\": \"k\", \"parola\": \"cokgizli\", \"surucu\": \"jtds\"";
            long bas = System.nanoTime();
            SqlHatasi h = red("BAGLANTI_HATASI", () -> new SorguServisi(config(b)).sorgula(null, "select 1", null));
            assertTrue(System.nanoTime() - bas < 6_000_000_000L);
            assertFalse(h.getMessage().contains("cokgizli"));
        }
    }
}
