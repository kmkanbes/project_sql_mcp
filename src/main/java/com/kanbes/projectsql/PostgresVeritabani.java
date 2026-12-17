package com.kanbes.projectsql;

import com.kanbes.projectsql.Ayarlar.Hedef;
import com.kanbes.projectsql.SqlKurallari.Cagri;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;
import org.postgresql.PGResultSetMetaData;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * PostgreSQL. Tablo yetkisi SQL metninden tahmin edilmez: sorgu once EXPLAIN ile (calistirilmadan) sunucuya
 * cozumletilir ve sunucunun gercekten kilitledigi tablolar (gorunumlerin altindakiler dahil) denetlenir.
 */
final class PostgresVeritabani extends Veritabani {

    private static final JsonMapper JSON = new JsonMapper();

    /** volatile oldugu halde yan etkisi olmayanlar */
    private static final Set<String> GUVENLI_VOLATILE = Set.of("random", "random_normal", "clock_timestamp", "timeofday",
            "gen_random_uuid", "uuidv4", "uuidv7");

    private static final Set<String> GUVENLI_PG = Set.of("pg_typeof", "pg_size_pretty", "pg_size_bytes", "pg_column_size",
            "pg_relation_size", "pg_table_size", "pg_indexes_size", "pg_total_relation_size");

    /** Tablo adini metin olarak alip okuyan veya sunucu ayarini gosteren fonksiyonlar */
    private static final Pattern YASAK_FONKSIYON = Pattern.compile("(table|schema|database|query|cursor)_to_xml.*|current_setting|lo_.*");

    /** pg_catalog izinli olsa bile okunmayanlar: parola ozetleri, baskalarinin sorgulari, kolon istatistigindeki degerler */
    private static final Pattern GIZLI_KATALOG = Pattern.compile("pg_authid|pg_shadow|pg_statistic.*|pg_stats.*|pg_stat_activity"
            + "|pg_stat_statements.*|pg_user_mapping.*|pg_largeobject|pg_subscription|pg_db_role_setting|pg_settings"
            + "|pg_file_settings|pg_hba_file_rules|pg_ident_file_mappings|pg_prepared_statements|pg_cursors");

    PostgresVeritabani(Ayarlar ayar, Hedef hedef) {
        super(ayar, hedef, () -> baglan(ayar, hedef));
    }

    private static Connection baglan(Ayarlar ayar, Hedef h) throws SQLException {
        Properties p = new Properties();
        p.putAll(h.ozellikler());
        if (!h.kullanici().isEmpty()) {
            p.setProperty("user", h.kullanici());
        }
        if (!h.parola().isEmpty()) {
            p.setProperty("password", h.parola());
        }
        int sure = ayar.sinirlar().zamanAsimiSaniye();
        p.setProperty("ApplicationName", "project_sql_mcp");
        p.setProperty("readOnly", "true");
        p.setProperty("connectTimeout", String.valueOf(ayar.sinirlar().baglantiZamanAsimiSaniye()));
        p.setProperty("loginTimeout", String.valueOf(ayar.sinirlar().baglantiZamanAsimiSaniye()));
        p.setProperty("socketTimeout", String.valueOf(sure + 10));
        p.setProperty("maxResultBuffer", "64M");
        String url = h.url().isEmpty() ? "jdbc:postgresql://" + h.adres() + ":" + h.port() + "/" + h.veritabani() : h.url();
        Connection c = new org.postgresql.Driver().connect(url, p);
        if (c == null) {
            throw new SqlHatasi("AYAR_HATASI", "config.json: url PostgreSQL JDBC adresi degil");
        }
        return c;
    }

    @Override
    protected void hazirla() throws SQLException {
        int sure = ayar.sinirlar().zamanAsimiSaniye();
        calistir("SET SESSION CHARACTERISTICS AS TRANSACTION READ ONLY");
        calistir("SET standard_conforming_strings = on");
        calistir("SET search_path = " + adYaz(hedef.sema()));
        calistir("SET statement_timeout = '" + sure + "s'");
        calistir("SET lock_timeout = '5s'");
        calistir("SET idle_in_transaction_session_timeout = '" + (sure + 10) + "s'");
        rolDusur();
        baglanti.setAutoCommit(false);
        if (!"on".equals(tekMetin("SHOW transaction_read_only"))) {
            throw new SqlHatasi("SALT_OKUNUR_DEGIL", "Oturum salt okunur yapilamadi; sorgu calistirilmadi");
        }
    }

    /** Superuser ile baglanilsa bile sorgu yalniz okuma yetkili pg_read_all_data rolyle calisir. */
    private void rolDusur() throws SQLException {
        String rol = hedef.rol();
        if (rol.equalsIgnoreCase("yok")) {
            return;
        }
        if (rol.equalsIgnoreCase("otomatik")) {
            if (!"t".equals(tekMetin("SELECT rolsuper FROM pg_catalog.pg_roles WHERE rolname = session_user"))
                    || baglanti.getMetaData().getDatabaseMajorVersion() < 14) {
                return;
            }
            rol = "pg_read_all_data";
            // Satir guvenligi olan tablo sessizce eksik satir donmesin, hata versin
            calistir("SET row_security = off");
        }
        calistir("SET ROLE " + adYaz(rol));
    }

    @Override
    Kontrol denetle(SqlMetni m) throws SQLException {
        List<String> supheli = fonksiyonlar(m);
        // Kendi katalog sorgularimizin kilitleri asagidaki listeye karismasin
        baglanti.rollback();

        String planMetni;
        try (Statement st = ifade(); ResultSet rs = st.executeQuery("EXPLAIN (VERBOSE, FORMAT JSON) " + m.temiz())) {
            rs.next();
            planMetni = rs.getString(1);
        }
        JsonNode plan = JSON.readTree(planMetni).path(0).path("Plan");

        Map<Long, String> kilitler = new LinkedHashMap<>();
        try (Statement st = ifade(); ResultSet rs = st.executeQuery("SELECT relation::int8, mode FROM pg_catalog.pg_lock_status()"
                + " WHERE locktype = 'relation' AND pid = pg_catalog.pg_backend_pid()")) {
            while (rs.next()) {
                kilitler.merge(rs.getLong(1), rs.getString(2), (a, b) -> a.equals("AccessShareLock") ? b : a);
            }
        }
        List<String> tablolar = new ArrayList<>();
        Set<String> kolonlar = new HashSet<>();
        try (PreparedStatement ps = baglanti.prepareStatement("""
                SELECT c.oid::int8, n.nspname, c.relname, c.relkind::text,
                       ARRAY(SELECT a.attname::text FROM pg_catalog.pg_attribute a
                             WHERE a.attrelid = c.oid AND a.attnum > 0 AND NOT a.attisdropped)
                FROM pg_catalog.pg_class c JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
                WHERE c.oid = ANY (?) AND c.relkind IN ('r', 'p', 'v', 'm', 'f', 'S') ORDER BY 2, 3""")) {
            ps.setArray(1, baglanti.createArrayOf("int8", kilitler.keySet().toArray()));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String sema = rs.getString(2);
                    String tablo = rs.getString(3);
                    String tam = sema + "." + tablo;
                    String engel = engel(sema, tablo, rs.getString(4));
                    if (engel != null) {
                        throw SqlKurallari.tabloHatasi(tam, engel);
                    }
                    if (!kilitler.get(rs.getLong(1)).equals("AccessShareLock")) {
                        throw new SqlHatasi("YAZMA_YASAK", "Sorgu '" + tam + "' tablosunda okuma disinda kilit istiyor");
                    }
                    tablolar.add(tam);
                    kolonlar.addAll(List.of((String[]) rs.getArray(5).getArray()));
                }
            }
        }
        for (String ad : supheli) {
            if (!kolonlar.contains(ad)) {
                throw SqlKurallari.fonksiyonHatasi(ad, "nokta yazimiyla cagrilan fonksiyon");
            }
        }
        Set<String> hassas = new HashSet<>(kolonlar);
        hassas.removeIf(k -> !ayar.hassasMi(k));
        if (!hassas.isEmpty()) {
            SqlKurallari.hassas(m, hassas::contains);
            butunSatir(plan, hassas);
        }
        double maliyet = plan.path("Total Cost").asDouble();
        double sinir = ayar.sinirlar().enFazlaPlanMaliyeti();
        if (sinir > 0 && maliyet > sinir) {
            throw new SqlHatasi("MALIYET_SINIRI", "Sorgunun tahmini maliyeti " + Math.round(maliyet) + ", sinir "
                    + Math.round(sinir) + ". Indeksli kolonla filtrele veya sorguyu daralt.");
        }
        return new Kontrol(tablolar, maliyet, plan);
    }

    private String engel(String sema, String tablo, String cins) {
        if (sema.equals("pg_catalog") && GIZLI_KATALOG.matcher(tablo).matches()) {
            return "gizli sistem tablosu";
        }
        if (cins.equals("f") && !hedef.disTablolar()) {
            return "dis tablo (foreign table); kullanici config.json disTablolar ile acabilir";
        }
        return SqlKurallari.tabloEngeli(hedef, sema, tablo);
    }

    /**
     * Cagrilan fonksiyonlari katalogdan denetler. Donen liste: nokta yazimiyla (satir.f) cagrilmis olabilecek yasak
     * fonksiyonlar; ayni adda kolon yoksa reddedilir.
     */
    private List<String> fonksiyonlar(SqlMetni m) throws SQLException {
        for (Cagri c : SqlKurallari.cagrilar(m)) {
            String neden = fonksiyonEngeli(c, false);
            if (neden != null) {
                throw SqlKurallari.fonksiyonHatasi(c.tam(), neden);
            }
        }
        List<String> supheli = new ArrayList<>();
        for (String ad : new HashSet<>(SqlKurallari.noktaliAdlar(m))) {
            if (fonksiyonEngeli(new Cagri("", ad), true) != null) {
                supheli.add(ad);
            }
        }
        return supheli;
    }

    private String fonksiyonEngeli(Cagri c, boolean tekParametreli) throws SQLException {
        try (PreparedStatement ps = baglanti.prepareStatement("""
                SELECT DISTINCT n.nspname, p.provolatile::text
                FROM pg_catalog.pg_proc p JOIN pg_catalog.pg_namespace n ON n.oid = p.pronamespace
                WHERE p.proname = ? AND (n.nspname = ? OR (? = '' AND (n.nspname = 'pg_catalog'
                      OR pg_catalog.pg_function_is_visible(p.oid))))
                  AND (NOT ? OR p.pronargs - p.pronargdefaults <= 1)""")) {
            ps.setString(1, c.ad());
            ps.setString(2, c.sema());
            ps.setString(3, c.sema());
            ps.setBoolean(4, tekParametreli);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String sema = rs.getString(1);
                    if (!sema.equals("pg_catalog")) {
                        if (rs.getString(2).equals("v")) return "yan etkili fonksiyonlara izin verilmez";
                        if (!SqlKurallari.fonksiyonIzinli(hedef, sema + "." + c.ad())) {
                            return "yerlesik degil (" + sema + " semasinda tanimli)";
                        }
                    } else if (GUVENLI_PG.contains(c.ad())) {
                        continue;
                    } else if (YASAK_FONKSIYON.matcher(c.ad()).matches()
                            || c.ad().startsWith("pg_")) {
                        return "sunucu bilgisine veya izinsiz tabloya erisebilir";
                    } else if (rs.getString(2).equals("v") && !GUVENLI_VOLATILE.contains(c.ad())) {
                        return "yan etkisi olabilir (volatile)";
                    }
                }
            }
        }
        return null;
    }

    /** to_jsonb(t), t::text gibi butun satiri tasiyan ifadeler hassas kolonu adini anmadan sizdirir; planda gorunurler. */
    private static void butunSatir(JsonNode plan, Set<String> hassas) {
        for (JsonNode d : plan) {
            if (d.isContainer()) {
                butunSatir(d, hassas);
            } else if (d.isString()) {
                String ifade = d.asString().replaceAll("'(?:[^']|'')*'", "''");
                if (ifade.contains(".*") || (ifade.contains("ROW(") && hassas.stream().anyMatch(ifade::contains))) {
                    throw new SqlHatasi("HASSAS_KOLON", "Sorgudaki tablolardan biri hassas kolon iceriyor; satirin tamami "
                            + "bir ifadede kullanilamaz. Gereken kolonlari adlariyla yaz.");
                }
            }
        }
    }

    @Override
    protected String kokenKolon(ResultSetMetaData md, int i) throws SQLException {
        return md.unwrap(PGResultSetMetaData.class).getBaseColumnName(i);
    }

    @Override
    protected Object jsonDegeri(String metin) {
        if (metin.length() > ayar.sinirlar().enFazlaHucreKarakter()) {
            // Kesilmis JSON ayristirilip maskelenemez
            return "<json, " + metin.length() + " karakter; gereken alani ->> ile sec>";
        }
        try {
            JsonNode n = JSON.readTree(metin);
            maskele(n);
            return n.isNull() ? "null" : n;
        } catch (JacksonException e) {
            return null;
        }
    }

    private void maskele(JsonNode n) {
        if (n instanceof ObjectNode o) {
            for (String ad : new ArrayList<>(o.propertyNames())) {
                if (ayar.hassasMi(ad)) {
                    o.put(ad, MASKE);
                } else {
                    maskele(o.get(ad));
                }
            }
        } else if (n instanceof ArrayNode a) {
            a.forEach(this::maskele);
        }
    }

    @Override
    Map<String, Object> durum() throws SQLException {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("surum", "PostgreSQL " + tekMetin("SHOW server_version"));
        d.put("saltOkunurOturum", "on".equals(tekMetin("SHOW transaction_read_only")));
        d.put("semaVar", "t".equals(tekMetin("SELECT pg_catalog.to_regnamespace(" + metinYaz(adYaz(hedef.sema())) + ") IS NOT NULL")));
        List<String> uyari = new ArrayList<>();
        if ("t".equals(tekMetin("SELECT rolsuper FROM pg_catalog.pg_roles WHERE rolname = session_user"))) {
            uyari.add("Baglanti kullanicisi superuser. Yalniz SELECT yetkili ayri bir kullanici onerilir."
                    + ("t".equals(tekMetin("SELECT rolsuper FROM pg_catalog.pg_roles WHERE rolname = current_user"))
                    ? " Yetki dusurulemedi!" : " Sorgular pg_read_all_data rolyle calistiriliyor."));
        } else if (!"0".equals(tekMetin("""
                SELECT count(*) FROM pg_catalog.pg_class c WHERE c.relkind IN ('r', 'p')
                AND c.relnamespace::regnamespace::text <> ALL ('{pg_catalog,information_schema,pg_toast}')
                AND pg_catalog.has_table_privilege(session_user, c.oid, 'INSERT, UPDATE, DELETE, TRUNCATE')"""))) {
            uyari.add("Baglanti kullanicisinin yazma yetkisi var. Yalniz SELECT yetkili ayri bir kullanici onerilir.");
        }
        d.put("uyarilar", uyari);
        return d;
    }

    @Override
    List<Map<String, Object>> tablolar(String ara, int enCok) throws SQLException {
        List<Map<String, Object>> sonuc = new ArrayList<>();
        try (PreparedStatement ps = baglanti.prepareStatement("""
                SELECT n.nspname, c.relname, c.relkind::text, c.reltuples::int8, pg_catalog.obj_description(c.oid, 'pg_class')
                FROM pg_catalog.pg_class c JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname = ANY (?) AND c.relkind IN ('r', 'p', 'v', 'm', 'f') AND NOT c.relispartition
                  AND pg_catalog.strpos(pg_catalog.lower(c.relname), pg_catalog.lower(?)) > 0
                ORDER BY 1, 2""")) {
            ps.setArray(1, baglanti.createArrayOf("text", hedef.izinliSemalar().toArray()));
            ps.setString(2, ara);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next() && sonuc.size() < enCok) {
                    if (engel(rs.getString(1), rs.getString(2), rs.getString(3)) != null) {
                        continue;
                    }
                    Map<String, Object> t = new LinkedHashMap<>();
                    t.put("tablo", rs.getString(1) + "." + rs.getString(2));
                    t.put("tur", cins(rs.getString(3)));
                    if (rs.getLong(4) >= 0 && !rs.getString(3).equals("v")) {
                        t.put("tahminiSatir", rs.getLong(4));
                    }
                    if (rs.getString(5) != null) {
                        t.put("aciklama", rs.getString(5));
                    }
                    sonuc.add(t);
                }
            }
        }
        return sonuc;
    }

    @Override
    Map<String, Object> tabloYapisi(String tablo) throws SQLException {
        return tabloTanimi(tablo, null);
    }

    @Override
    Map<String, Object> tabloTanimi(String tablo, String bolum) throws SQLException {
        int nokta = tablo.indexOf('.');
        String sema = nokta < 0 ? hedef.sema() : tablo.substring(0, nokta).replace("\"", "");
        String ad = tablo.substring(nokta + 1).replace("\"", "");
        long oid;
        String cins;
        try (PreparedStatement ps = baglanti.prepareStatement("""
                SELECT c.oid::int8, c.relkind::text, n.nspname, c.relname FROM pg_catalog.pg_class c
                JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname IN (?, pg_catalog.lower(?)) AND c.relname IN (?, pg_catalog.lower(?))
                  AND c.relkind IN ('r', 'p', 'v', 'm', 'f')
                ORDER BY (n.nspname = ?) DESC, (c.relname = ?) DESC LIMIT 1""")) {
            ps.setString(1, sema);
            ps.setString(2, sema);
            ps.setString(3, ad);
            ps.setString(4, ad);
            ps.setString(5, sema);
            ps.setString(6, ad);
            try (ResultSet rs = ps.executeQuery()) {
                boolean var = rs.next();
                if (var) {
                    sema = rs.getString(3);
                    ad = rs.getString(4);
                }
                String engel = engel(sema, ad, var ? rs.getString(2) : "r");
                if (engel != null) {
                    throw SqlKurallari.tabloHatasi(sema + "." + ad, engel);
                }
                if (!var) {
                    throw new SqlHatasi("TABLO_YOK", "Tablo bulunamadi: " + sema + "." + ad + ". sql_tablolar ile ara.");
                }
                oid = rs.getLong(1);
                cins = rs.getString(2);
            }
        }
        Map<String, Object> sonuc = new LinkedHashMap<>();
        sonuc.put("tablo", sema + "." + ad);
        sonuc.put("tur", cins(cins));
        TabloTanimi tanim = new TabloTanimi(sema, ad, true);
        if (bolum != null && !cins.equals("r") && !cins.equals("p")) {
            throw new SqlHatasi("TABLO_TURU", "DDL yalniz normal ve bolumlu tablolar icindir");
        }
        List<Map<String, Object>> kolonlar = new ArrayList<>();
        try (Statement st = ifade(); ResultSet rs = st.executeQuery("""
                SELECT a.attname, pg_catalog.format_type(a.atttypid, a.atttypmod), a.attnotnull,
                       pg_catalog.pg_get_expr(d.adbin, d.adrelid), pg_catalog.col_description(a.attrelid, a.attnum),
                       a.attidentity, pg_catalog.to_jsonb(a)->>'attgenerated'
                FROM pg_catalog.pg_attribute a
                LEFT JOIN pg_catalog.pg_attrdef d ON d.adrelid = a.attrelid AND d.adnum = a.attnum
                WHERE a.attnum > 0 AND NOT a.attisdropped AND a.attrelid = %d
                ORDER BY a.attnum""".formatted(oid))) {
            while (rs.next()) {
                Map<String, Object> k = new LinkedHashMap<>();
                boolean hassas = ayar.hassasMi(rs.getString(1));
                k.put("ad", rs.getString(1));
                k.put("tip", rs.getString(2));
                k.put("bosOlabilir", !rs.getBoolean(3));
                if (rs.getString(4) != null && !hassas) {
                    k.put("varsayilan", rs.getString(4));
                }
                if (rs.getString(5) != null) {
                    k.put("aciklama", rs.getString(5));
                }
                if (hassas) {
                    k.put("hassas", true);
                }
                kolonlar.add(k);
                if (bolum != null) {
                    if (!hassas) tanim.okunabilir.add(rs.getString(1));
                    String alan = adYaz(rs.getString(1)) + " " + rs.getString(2);
                    String kimlik = rs.getString(6);
                    String ifade = rs.getString(4);
                    if ("a".equals(kimlik) || "d".equals(kimlik)) {
                        alan += " GENERATED " + ("a".equals(kimlik) ? "ALWAYS" : "BY DEFAULT") + " AS IDENTITY";
                    } else if (ifade != null && hassas) {
                        tanim.uyarilar.add("Hassas kolon ifadesi atlandi.");
                    } else if (ifade != null && ("s".equals(rs.getString(7)) || "v".equals(rs.getString(7)))) {
                        alan += " GENERATED ALWAYS AS (" + ifade + ")" + ("s".equals(rs.getString(7)) ? " STORED" : " VIRTUAL");
                    } else if (ifade != null) {
                        alan += " DEFAULT " + ifade;
                    }
                    tanim.alanlar.add(alan + (rs.getBoolean(3) ? " NOT NULL" : ""));
                }
            }
        }
        sonuc.put("kolonlar", kolonlar);
        if (bolum != null) {
            iliskileriOku(tanim);
            tanim.uyarilar.add("Yapisal DDL: CHECK, trigger, sequence tanimi, yetkiler ve fiziksel ayarlar dahil degil.");
            if (cins.equals("p")) tanim.uyarilar.add("Bolumleme tanimi dahil degil.");
            try (Statement st = ifade(); ResultSet rs = st.executeQuery("""
                    SELECT k.conname, pg_catalog.pg_get_constraintdef(k.oid), n.nspname, r.relname
                    FROM pg_catalog.pg_constraint k
                    LEFT JOIN pg_catalog.pg_class r ON r.oid=k.confrelid
                    LEFT JOIN pg_catalog.pg_namespace n ON n.oid=r.relnamespace
                    WHERE k.conrelid=%d AND k.contype IN ('p','u','f') ORDER BY k.conname""".formatted(oid))) {
                while (rs.next()) {
                    if (rs.getString(3) != null && engel(rs.getString(3), rs.getString(4), "r") != null) continue;
                    tanim.alanlar.add("CONSTRAINT " + adYaz(rs.getString(1)) + " " + rs.getString(2));
                }
            }
            try (Statement st = ifade(); ResultSet rs = st.executeQuery("""
                    SELECT c.relname, i.indisunique, pg_catalog.pg_get_indexdef(i.indexrelid),
                        EXISTS (SELECT 1 FROM pg_catalog.pg_constraint k WHERE k.conindid=i.indexrelid
                                AND k.contype IN ('p','u')),
                        CASE WHEN i.indisvalid AND i.indisready AND i.indpred IS NULL
                                  AND i.indexprs IS NULL AND am.amname IN ('btree','hash')
                             THEN ARRAY(SELECT a.attname::text
                                        FROM pg_catalog.unnest(i.indkey) WITH ORDINALITY AS x(num,pos)
                                        JOIN pg_catalog.pg_attribute a ON a.attrelid=i.indrelid AND a.attnum=x.num
                                        WHERE x.pos <= i.indnkeyatts ORDER BY x.pos)
                             ELSE ARRAY[]::text[] END
                    FROM pg_catalog.pg_index i JOIN pg_catalog.pg_class c ON c.oid=i.indexrelid
                    JOIN pg_catalog.pg_am am ON am.oid=c.relam
                    WHERE i.indrelid=%d ORDER BY c.relname""".formatted(oid))) {
                while (rs.next()) {
                    tanim.indeksler.add(new TabloTanimi.Indeks(rs.getString(1), rs.getBoolean(2),
                            rs.getString(3), rs.getBoolean(4), List.of((String[]) rs.getArray(5).getArray())));
                }
            }
            if ("aktarim".equals(bolum)) return tanim.aktarim(kolonlar);
            return tanim.rapor(bolum);
        }
        // CHECK kisitlari veri icerebildiginden yalniz anahtarlar verilir
        sonuc.put("anahtarlar", metinler("SELECT pg_catalog.pg_get_constraintdef(oid) FROM pg_catalog.pg_constraint"
                + " WHERE contype IN ('p', 'u', 'f') AND conrelid = " + oid + " ORDER BY contype DESC, conname"));
        sonuc.put("indeksler", metinler("SELECT pg_catalog.pg_get_indexdef(indexrelid) FROM pg_catalog.pg_index"
                + " WHERE NOT indisprimary AND indrelid = " + oid + " ORDER BY 1"));
        return sonuc;
    }

    @Override
    void iliskileriOku(TabloTanimi tablo) throws SQLException {
        tablo.baglantilar(baglanti.getMetaData(), baglanti.getCatalog(), (s, t) -> engel(s, t, "r") == null);
    }

    private static String cins(String relkind) {
        return switch (relkind) {
            case "v" -> "gorunum";
            case "m" -> "materyalize gorunum";
            case "f" -> "dis tablo";
            case "p" -> "bolumlu tablo";
            default -> "tablo";
        };
    }

    private List<String> metinler(String sql) throws SQLException {
        List<String> sonuc = new ArrayList<>();
        try (Statement st = ifade(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                sonuc.add(rs.getString(1));
            }
        }
        return sonuc;
    }

    private String tekMetin(String sql) throws SQLException {
        try (Statement st = ifade(); ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    private static String adYaz(String ad) {
        return "\"" + ad.replace("\"", "\"\"") + "\"";
    }

    private static String metinYaz(String s) {
        return "'" + s.replace("'", "''") + "'";
    }
}
