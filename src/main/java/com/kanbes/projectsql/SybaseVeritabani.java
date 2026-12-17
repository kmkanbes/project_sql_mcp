package com.kanbes.projectsql;

import com.kanbes.projectsql.Ayarlar.Hedef;
import com.kanbes.projectsql.SqlKurallari.Tablo;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Sybase (ASE). Sunucu duzeyinde salt okunur oturum olmadigi icin karar {@link SqlKurallari} icindedir: yasak sozcukler,
 * fonksiyon izin listesi ve tablo cikarimi baglanti acilmadan uygulanir. Ek olarak sorgu bir islem icinde calisir ve
 * her zaman geri alinir. Asil guvence yalniz SELECT yetkili bir veritabani kullanicisidir.
 */
final class SybaseVeritabani extends Veritabani {

    private static final List<String> JCONNECT = List.of("com.sybase.jdbc42.jdbc.SybDriver", "com.sybase.jdbc4.jdbc.SybDriver",
            "com.sybase.jdbc3.jdbc.SybDriver");

    /** sysobjects, syslogins, sysusers... ; alt cizgili is tablolari (sys_parametre) bu desene girmez */
    private static final Pattern SISTEM_TABLOSU = Pattern.compile("sys[a-z]+|mon[A-Z]\\w*|spt_\\w+", Pattern.UNICODE_CASE);

    private static final Pattern DUZ_AD = Pattern.compile("[\\p{L}_][\\p{L}\\p{N}_$]*");

    SybaseVeritabani(Ayarlar ayar, Hedef hedef) {
        super(ayar, hedef, () -> baglan(ayar, hedef));
    }

    private static Connection baglan(Ayarlar ayar, Hedef h) throws SQLException {
        int sure = ayar.sinirlar().zamanAsimiSaniye();
        int baglanti = ayar.sinirlar().baglantiZamanAsimiSaniye();
        Driver jconnect = h.surucu().equals("jtds") ? null : jconnect();
        if (jconnect == null && h.surucu().equals("jconnect")) {
            throw new SqlHatasi("SURUCU_YOK", "jConnect surucusu bulunamadi. jar dosyasini libs klasorune koyup "
                    + "build.gradle icindeki jconn4 satirinin yorumunu kaldir ve yeniden derle.");
        }
        Properties p = new Properties();
        String url = h.url();
        Driver surucu;
        if (url.isEmpty()) {
            surucu = jconnect != null ? jconnect : new net.sourceforge.jtds.jdbc.Driver();
            url = (jconnect != null ? "jdbc:sybase:Tds:" : "jdbc:jtds:sybase://") + h.adres() + ":" + h.port() + "/" + h.veritabani();
        } else if (url.startsWith("jdbc:jtds:")) {
            surucu = new net.sourceforge.jtds.jdbc.Driver();
        } else if (url.startsWith("jdbc:sybase:") && jconnect != null) {
            surucu = jconnect;
        } else {
            surucu = DriverManager.getDriver(url);
        }
        if (url.startsWith("jdbc:jtds:")) {
            p.setProperty("appName", "project_sql_mcp");
            p.setProperty("loginTimeout", String.valueOf(baglanti));
            p.setProperty("socketTimeout", String.valueOf(sure + 10));
            p.setProperty("useLOBs", "false");
        } else if (url.startsWith("jdbc:sybase:")) {
            p.setProperty("APPLICATIONNAME", "project_sql_mcp");
        }
        p.putAll(h.ozellikler());
        if (!h.kullanici().isEmpty()) {
            p.setProperty("user", h.kullanici());
        }
        if (!h.parola().isEmpty()) {
            p.setProperty("password", h.parola());
        }
        Connection c = surucu.connect(url, p);
        if (c == null) {
            throw new SqlHatasi("AYAR_HATASI", "config.json: url bu surucuye uygun degil");
        }
        return c;
    }

    private static Driver jconnect() {
        for (String sinif : JCONNECT) {
            try {
                return (Driver) Class.forName(sinif).getDeclaredConstructor().newInstance();
            } catch (ClassNotFoundException e) {
                // sonraki surum denenir
            } catch (ReflectiveOperationException | LinkageError e) {
                throw new SqlHatasi("SURUCU_YOK", "jConnect surucusu yuklenemedi: " + e.getClass().getSimpleName());
            }
        }
        return null;
    }

    /** Baglanti acilmadan: sorgudaki butun tablolar izinli mi? */
    static List<Tablo> tabloYetkisi(SqlMetni m, Hedef hedef) {
        List<Tablo> tablolar = SqlKurallari.sybaseTablolari(m);
        for (Tablo t : tablolar) {
            if (!t.veritabani().isEmpty() && !t.veritabani().equalsIgnoreCase(hedef.veritabani())) {
                throw SqlKurallari.tabloHatasi(t.ham(), "baska veritabani");
            }
            String engel = engel(hedef, t.sahip().isEmpty() ? hedef.sema() : t.sahip(), t.ad());
            if (engel != null) {
                throw SqlKurallari.tabloHatasi(t.ham(), engel);
            }
        }
        return tablolar;
    }

    private static String engel(Hedef hedef, String sema, String tablo) {
        boolean sistem = SISTEM_TABLOSU.matcher(tablo).matches() || SISTEM_TABLOSU.matcher(tablo.toLowerCase(Locale.ROOT)).matches();
        if (sistem && !SqlKurallari.listede(hedef.izinliTablolar(), sema, tablo)) {
            return "sistem tablosu";
        }
        return SqlKurallari.tabloEngeli(hedef, sema, tablo);
    }

    @Override
    protected void hazirla() {
        try {
            calistir("set lock wait 5");
        } catch (SQLException e) {
            // ASE disinda bu komut yoktur; genel zaman asimi yine isler
        }
        try {
            baglanti.setReadOnly(true);
        } catch (SQLException e) {
            // yalniz surucuye ipucudur
        }
    }

    @Override
    Kontrol denetle(SqlMetni m) throws SQLException {
        List<String> adlar = new ArrayList<>();
        Set<String> hassas = new HashSet<>();
        for (Tablo t : tabloYetkisi(m, hedef)) {
            if (adlar.contains(t.ham())) {
                continue;
            }
            adlar.add(t.ham());
            for (Map<String, Object> k : bosSorguKolonlari(t.ham())) {
                if (ayar.hassasMi((String) k.get("ad"))) {
                    hassas.add(((String) k.get("ad")).toLowerCase(Locale.ROOT));
                }
            }
        }
        if (!hassas.isEmpty()) {
            SqlKurallari.hassas(m, ad -> hassas.contains(ad.toLowerCase(Locale.ROOT)));
        }
        // Metadata yordamlari zincirli islemde calismaz; islem sorgudan hemen once acilir ve close() ile geri alinir.
        baglanti.setAutoCommit(false);
        return new Kontrol(adlar, null, null);
    }

    /** jConnect'in metadata yordamlari sunucuda kurulu olmasa da calisir. */
    private List<Map<String, Object>> bosSorguKolonlari(String hamAd) throws SQLException {
        List<Map<String, Object>> sonuc = new ArrayList<>();
        try (Statement st = ifade(); ResultSet rs = st.executeQuery("select * from " + hamAd + " where 1 = 0")) {
            ResultSetMetaData md = rs.getMetaData();
            for (int i = 1; i <= md.getColumnCount(); i++) {
                sonuc.add(kolon(md.getColumnName(i), md.getColumnTypeName(i), md.getPrecision(i), md.getScale(i),
                        md.isNullable(i) != ResultSetMetaData.columnNoNulls));
            }
        }
        return sonuc;
    }

    private Map<String, Object> kolon(String ad, String tip, int boyut, int olcek, boolean bosOlabilir) {
        Map<String, Object> k = new LinkedHashMap<>();
        k.put("ad", ad);
        k.put("tip", tip);
        if (boyut > 0) {
            k.put("boyut", olcek > 0 ? boyut + "," + olcek : String.valueOf(boyut));
        }
        k.put("bosOlabilir", bosOlabilir);
        if (ayar.hassasMi(ad)) {
            k.put("hassas", true);
        }
        return k;
    }

    @Override
    protected String kokenKolon(ResultSetMetaData md, int i) throws SQLException {
        return md.getColumnName(i);
    }

    @Override
    protected Object jsonDegeri(String metin) {
        return null;
    }

    @Override
    Map<String, Object> durum() throws SQLException {
        Map<String, Object> d = new LinkedHashMap<>();
        DatabaseMetaData md = baglanti.getMetaData();
        d.put("surum", md.getDatabaseProductName() + " " + String.valueOf(md.getDatabaseProductVersion()).lines().findFirst().orElse(""));
        d.put("surucu", md.getDriverName() + " " + md.getDriverVersion());
        d.put("saltOkunurOturum", false);
        List<String> uyari = new ArrayList<>();
        uyari.add("Sybase'de sunucu duzeyinde salt okunur oturum yok; yalniz SELECT yetkili bir kullanici kullanilmali.");
        try (Statement st = ifade(); ResultSet rs = st.executeQuery("select show_role()")) {
            if (rs.next() && String.valueOf(rs.getString(1)).contains("sa_role")) {
                uyari.add("Baglanti kullanicisi sa_role yetkisine sahip!");
            }
        } catch (SQLException e) {
            // ASE disinda show_role yoktur
        }
        d.put("uyarilar", uyari);
        return d;
    }

    @Override
    List<Map<String, Object>> tablolar(String ara, int enCok) throws SQLException {
        List<Map<String, Object>> sonuc = new ArrayList<>();
        try {
            for (String sema : hedef.izinliSemalar()) {
                try (ResultSet rs = baglanti.getMetaData().getTables(katalog(), sema, "%", null)) {
                    while (rs.next()) {
                        tabloEkle(sonuc, rs.getString("TABLE_SCHEM"), rs.getString("TABLE_NAME"),
                                String.valueOf(rs.getString("TABLE_TYPE")).contains("VIEW"), ara, enCok);
                    }
                }
            }
        } catch (SQLException e) {
            sonuc.clear();
            try (Statement st = ifade(); ResultSet rs = st.executeQuery(
                    "select user_name(uid), name, type from sysobjects where type in ('U', 'V') order by name")) {
                while (rs.next()) {
                    tabloEkle(sonuc, rs.getString(1), rs.getString(2), rs.getString(3).startsWith("V"), ara, enCok);
                }
            }
        }
        return sonuc;
    }

    private void tabloEkle(List<Map<String, Object>> sonuc, String sema, String ad, boolean gorunum, String ara, int enCok) {
        if (sonuc.size() < enCok && sema != null && ad.toLowerCase(Locale.ROOT).contains(ara.toLowerCase(Locale.ROOT))
                && engel(hedef, sema, ad) == null) {
            Map<String, Object> t = new LinkedHashMap<>();
            t.put("tablo", sema + "." + ad);
            t.put("tur", gorunum ? "gorunum" : "tablo");
            sonuc.add(t);
        }
    }

    @Override
    void iliskileriOku(TabloTanimi tablo) throws SQLException {
        tablo.baglantilar(baglanti.getMetaData(), katalog(), (s, a) -> engel(hedef, s, a) == null);
    }

    private String katalog() {
        return hedef.veritabani().isEmpty() ? null : hedef.veritabani();
    }

    @Override
    Map<String, Object> tabloYapisi(String tablo) throws SQLException {
        return tabloTanimi(tablo, null);
    }

    @Override
    Map<String, Object> tabloTanimi(String tablo, String bolum) throws SQLException {
        String[] parca = tablo.split("\\.", -1);
        String ad = parca[parca.length - 1];
        String sema = parca.length > 1 ? parca[parca.length - 2] : hedef.sema();
        if (parca.length > 2 || !DUZ_AD.matcher(ad).matches() || !DUZ_AD.matcher(sema).matches()) {
            throw new SqlHatasi("SQL_YAZIMI", "Tablo adi 'tablo' veya 'sema.tablo' biciminde olmali");
        }
        String engel = engel(hedef, sema, ad);
        if (engel != null) {
            throw SqlKurallari.tabloHatasi(sema + "." + ad, engel);
        }
        Map<String, Object> sonuc = new LinkedHashMap<>();
        sonuc.put("tablo", sema + "." + ad);
        var kolonlar = bosSorguKolonlari(sema + "." + ad);
        if ("aktarim".equals(bolum)) return tanim(sema, ad, kolonlar).aktarim(kolonlar);
        if (bolum != null) return tanim(sema, ad, kolonlar).rapor(bolum);
        sonuc.put("kolonlar", kolonlar);
        // Anahtar ve indeks bilgisi surucunun metadata yordamlarina baglidir; yoksa kolonlar yine doner.
        try {
            DatabaseMetaData md = baglanti.getMetaData();
            Map<Integer, String> birincil = new TreeMap<>();
            try (ResultSet rs = md.getPrimaryKeys(katalog(), sema, ad)) {
                while (rs.next()) {
                    birincil.put(rs.getInt("KEY_SEQ"), rs.getString("COLUMN_NAME"));
                }
            }
            sonuc.put("birincilAnahtar", new ArrayList<>(birincil.values()));
            List<String> yabanci = new ArrayList<>();
            try (ResultSet rs = md.getImportedKeys(katalog(), sema, ad)) {
                while (rs.next()) {
                    yabanci.add(rs.getString("FKCOLUMN_NAME") + " -> " + rs.getString("PKTABLE_NAME") + "." + rs.getString("PKCOLUMN_NAME"));
                }
            }
            sonuc.put("yabanciAnahtarlar", yabanci);
            Map<String, List<String>> indeksler = new LinkedHashMap<>();
            try (ResultSet rs = md.getIndexInfo(katalog(), sema, ad, false, true)) {
                while (rs.next()) {
                    if (rs.getString("INDEX_NAME") != null && rs.getString("COLUMN_NAME") != null) {
                        indeksler.computeIfAbsent(rs.getString("INDEX_NAME"), x -> new ArrayList<>()).add(rs.getString("COLUMN_NAME"));
                    }
                }
            }
            sonuc.put("indeksler", indeksler);
        } catch (SQLException e) {
            sonuc.put("not", "Anahtar ve indeks bilgisi surucuden alinamadi");
        }
        return sonuc;
    }

    private TabloTanimi tanim(String sema, String ad, List<Map<String,Object>> kolonlar) throws SQLException {
        var t = new TabloTanimi(sema, ad, false);
        var md = baglanti.getMetaData();
        t.uyarilar.add("JDBC tabanli tahmini DDL. Varsayilanlar, identity, CHECK, FK eylemleri ve fiziksel ayarlar dahil degil.");
        try (ResultSet rs = md.getTables(katalog(), sema, ad, null)) {
            while (rs.next()) {
                if (ad.equalsIgnoreCase(rs.getString("TABLE_NAME")) && sema.equalsIgnoreCase(rs.getString("TABLE_SCHEM"))
                        && rs.getString("TABLE_TYPE").contains("VIEW")) {
                    throw new SqlHatasi("TABLO_TURU", "Gorunum icin CREATE TABLE uretilemez");
                }
            }
        } catch (SQLException e) {
            t.uyarilar.add("Tablo turu dogrulanamadi.");
        }
        for (var k : kolonlar) {
            if (!Boolean.TRUE.equals(k.get("hassas"))) t.okunabilir.add((String) k.get("ad"));
            String tip = k.get("tip").toString();
            if (k.containsKey("boyut") && tip.toLowerCase(Locale.ROOT).matches(
                    "(n|uni)?(var)?char|character varying|character|(var)?binary|decimal|numeric")) {
                tip += "(" + k.get("boyut") + ")";
            }
            t.alanlar.add(t.yaz((String) k.get("ad")) + " " + tip + (Boolean.TRUE.equals(k.get("bosOlabilir")) ? " NULL" : " NOT NULL"));
        }
        Map<Integer,String> pk = new TreeMap<>();
        String pkAdi = null;
        try (ResultSet rs = md.getPrimaryKeys(katalog(), sema, ad)) {
            while (rs.next()) {
                pk.put(rs.getInt("KEY_SEQ"), rs.getString("COLUMN_NAME"));
                pkAdi = rs.getString("PK_NAME");
            }
        } catch (SQLException e) {
            pk.clear();
            t.uyarilar.add("Birincil anahtar alinamadi.");
        }
        if (!pk.isEmpty()) t.alanlar.add("PRIMARY KEY " + t.sutunlar(List.copyOf(pk.values())));
        t.baglantilar(md, katalog(), (s, a) -> engel(hedef, s, a) == null);
        for (var fk : t.iliskiler) {
            if (!fk.kaynak().equals(t.tablo) || fk.ad() == null) continue;
            var kaynak = fk.kolonlar().stream().map(TabloTanimi.Eslesme::kolon).toList();
            var ref = fk.kolonlar().stream().map(TabloTanimi.Eslesme::referansKolon).toList();
            t.alanlar.add("CONSTRAINT " + t.yaz(fk.ad()) + " FOREIGN KEY " + t.sutunlar(kaynak)
                    + " REFERENCES " + t.tamAd(fk.referans()) + " " + t.sutunlar(ref));
        }
        record Alan(String ad, boolean ters) {}
        record Dizin(boolean tekil, Map<Integer,Alan> alanlar) {}
        Map<String,Dizin> liste = new LinkedHashMap<>();
        try (ResultSet rs = md.getIndexInfo(katalog(), sema, ad, false, true)) {
            while (rs.next()) {
                String isim = rs.getString("INDEX_NAME");
                String kolon = rs.getString("COLUMN_NAME");
                if (isim == null || kolon == null) continue;
                boolean tekil = !rs.getBoolean("NON_UNIQUE") && !rs.wasNull();
                liste.computeIfAbsent(isim, x -> new Dizin(tekil, new TreeMap<>())).alanlar()
                        .put(rs.getInt("ORDINAL_POSITION"), new Alan(kolon, "D".equals(rs.getString("ASC_OR_DESC"))));
            }
        } catch (SQLException e) {
            liste.clear();
            t.uyarilar.add("Indeksler alinamadi.");
        }
        for (var entry : liste.entrySet()) {
            Dizin d = entry.getValue();
            var alanlar = d.alanlar().values();
            String sql = "CREATE " + (d.tekil() ? "UNIQUE " : "") + "INDEX " + t.yaz(entry.getKey())
                    + " ON " + t.tamAd(t.tablo) + " (" + String.join(", ", alanlar.stream()
                    .map(a -> t.yaz(a.ad()) + (a.ters() ? " DESC" : "")).toList()) + ")";
            boolean ana = entry.getKey().equals(pkAdi) || (d.tekil() && alanlar.stream()
                    .map(Alan::ad).toList().equals(List.copyOf(pk.values())));
            t.indeksler.add(new TabloTanimi.Indeks(entry.getKey(), d.tekil(), sql, ana,
                    alanlar.stream().map(Alan::ad).toList()));
        }
        return t;
    }
}
