package com.kanbes.projectsql.dao;

import com.kanbes.projectsql.hata.SqlHatasi;
import com.kanbes.projectsql.jdbc.BaglantiAcici;
import com.kanbes.projectsql.jdbc.BaglantiKurucu;
import com.kanbes.projectsql.jdbc.SorguBekcisi;
import com.kanbes.projectsql.kural.SqlKurallari;
import com.kanbes.projectsql.kural.SqlMetni;
import com.kanbes.projectsql.model.Ayarlar;
import com.kanbes.projectsql.model.Ayarlar.Hedef;
import com.kanbes.projectsql.model.Ayarlar.Tur;
import com.kanbes.projectsql.model.TabloTanimi;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tek cagrilik veritabani erisimi: baglanti {@link DaoFabrikasi} ile acilir, sorgu denetlenip okunur,
 * kapanista her durumda geri alinip kapatilir. Alt siniflar PostgreSQL ve Sybase'e ozgu SQL'i tasir.
 */
public abstract class VeritabaniDao implements AutoCloseable {

    /** plan ve maliyet yalniz PostgreSQL'de doludur. */
    public record Kontrol(List<String> tablolar, Double maliyet, Object plan) {
    }

    public record Sonuc(List<Map<String, Object>> kolonlar, List<Map<String, Object>> satirlar, String kesilme) {
    }

    public static final String MASKE = "***";

    protected final Ayarlar ayar;
    protected final Hedef hedef;
    protected final Connection baglanti;
    private final SorguBekcisi bekci;

    protected VeritabaniDao(Ayarlar ayar, Hedef hedef, BaglantiAcici acici) {
        this.ayar = ayar;
        this.hedef = hedef;
        this.baglanti = BaglantiKurucu.kur(ayar, hedef, acici);
        this.bekci = new SorguBekcisi(baglanti, ayar.sinirlar().zamanAsimiSaniye());
    }

    public Ayarlar ayar() {
        return ayar;
    }

    public Hedef hedef() {
        return hedef;
    }

    /** Baglanti kurmadan yapilabilen kontroller. */
    public static void onKontrol(SqlMetni m, Hedef hedef) {
        SqlKurallari.ortak(m);
        if (hedef.tur() == Tur.SYBASE) {
            SqlKurallari.sybaseFonksiyonlari(m, hedef);
            SybaseDao.tabloYetkisi(m, hedef);
        }
    }

    /** Oturum ayarlari (salt okunur, sema, zaman asimlari). {@link DaoFabrikasi} acilista cagirir. */
    protected abstract void hazirla() throws SQLException;

    /** Veritabani gerektiren kontroller. Donduyse sorgu ayni oturumda okunabilir. */
    public abstract Kontrol denetle(SqlMetni m) throws SQLException;

    /** Sonuc kolonunun geldigi tablo kolonunun adi; bilinmiyorsa null. */
    protected abstract String kokenKolon(ResultSetMetaData md, int i) throws SQLException;

    protected abstract Object jsonDegeri(String metin);

    public abstract Map<String, Object> durum() throws SQLException;

    public abstract List<Map<String, Object>> tablolar(String ara, int enCok) throws SQLException;

    public abstract void iliskileriOku(TabloTanimi tablo) throws SQLException;

    public abstract Map<String, Object> tabloYapisi(String tablo) throws SQLException;

    public abstract Map<String, Object> tabloTanimi(String tablo, String bolum) throws SQLException;

    public Sonuc oku(SqlMetni m, int enFazlaSatir) throws SQLException {
        try (Statement st = ifade()) {
            st.setMaxRows(enFazlaSatir + 1);
            st.setFetchSize(Math.min(enFazlaSatir + 1, 200));
            try (ResultSet rs = st.executeQuery(m.temiz())) {
                ResultSetMetaData md = rs.getMetaData();
                int n = md.getColumnCount();
                String[] adlar = new String[n + 1];
                boolean[] maskeli = new boolean[n + 1];
                List<Map<String, Object>> kolonlar = new ArrayList<>();
                for (int i = 1; i <= n; i++) {
                    String etiket = md.getColumnLabel(i);
                    String ad = etiket == null || etiket.isBlank() ? "kolon" + i : etiket;
                    adlar[i] = ad;
                    for (int ek = 2; Arrays.asList(adlar).subList(1, i).contains(adlar[i]); ek++) {
                        adlar[i] = ad + "_" + ek; // ayni adli iki kolondan biri kaybolmasin
                    }
                    maskeli[i] = ayar.hassasMi(etiket) || ayar.hassasMi(kokenKolon(md, i));
                    Map<String, Object> k = new LinkedHashMap<>();
                    k.put("ad", adlar[i]);
                    k.put("tip", md.getColumnTypeName(i));
                    if (maskeli[i]) {
                        k.put("maskeli", true);
                    }
                    kolonlar.add(k);
                }
                List<Map<String, Object>> satirlar = new ArrayList<>();
                long karakter = 0;
                String kesilme = null;
                while (rs.next()) {
                    if (bekci.sureDoldu()) {
                        throw zamanAsimi();
                    }
                    if (satirlar.size() >= enFazlaSatir) {
                        kesilme = "satir siniri (" + enFazlaSatir + ")";
                        break;
                    }
                    Map<String, Object> satir = new LinkedHashMap<>();
                    for (int i = 1; i <= n; i++) {
                        Object deger = deger(rs, md, i);
                        satir.put(adlar[i], maskeli[i] && deger != null ? MASKE : deger);
                    }
                    karakter += satir.toString().length();
                    if (karakter > ayar.sinirlar().enFazlaKarakter()) {
                        kesilme = "cikti boyutu siniri (" + ayar.sinirlar().enFazlaKarakter() + " karakter)";
                        break;
                    }
                    satirlar.add(satir);
                }
                return new Sonuc(kolonlar, satirlar, kesilme);
            }
        }
    }

    private Object deger(ResultSet rs, ResultSetMetaData md, int i) throws SQLException {
        Object deger = switch (md.getColumnType(i)) {
            case Types.TINYINT, Types.SMALLINT, Types.INTEGER, Types.BIGINT -> rs.getLong(i);
            case Types.BOOLEAN, Types.BIT -> "bit".equals(md.getColumnTypeName(i)) && hedef.tur() == Tur.POSTGRESQL
                    ? rs.getString(i) : (Object) rs.getBoolean(i);
            case Types.REAL, Types.FLOAT, Types.DOUBLE -> {
                double d = rs.getDouble(i);
                yield Double.isFinite(d) ? (Object) d : String.valueOf(d);
            }
            case Types.BINARY, Types.VARBINARY, Types.LONGVARBINARY, Types.BLOB -> {
                byte[] b = rs.getBytes(i);
                yield b == null ? null : "<ikili veri, " + b.length + " bayt>";
            }
            // numeric/decimal ve tarihler metin doner: hassasiyet kaybolmaz, saat dilimi degismez
            default -> {
                String s = rs.getString(i);
                Object json = s != null && md.getColumnTypeName(i).startsWith("json") ? jsonDegeri(s) : null;
                yield json != null ? json : kisalt(s);
            }
        };
        return rs.wasNull() ? null : deger;
    }

    private String kisalt(String s) {
        int sinir = ayar.sinirlar().enFazlaHucreKarakter();
        return s == null || s.length() <= sinir ? s : s.substring(0, sinir) + "...[+" + (s.length() - sinir) + " karakter]";
    }

    protected Statement ifade() throws SQLException {
        return bekci.ifade();
    }

    protected void calistir(String sql) throws SQLException {
        try (Statement st = ifade()) {
            st.execute(sql);
        }
    }

    /** JDBC hatasini istemciye gosterilebilir, parola icermeyen hataya cevirir. */
    public SqlHatasi cevir(SQLException e) {
        String durum = e.getSQLState() == null ? "" : e.getSQLState();
        if (bekci.sureDoldu() || durum.equals("57014")) {
            return zamanAsimi();
        }
        String mesaj = BaglantiKurucu.parolaGizle(hedef, String.valueOf(e.getMessage()))
                .replaceAll("\\s*(Position|Konum): \\d+", "");
        return switch (durum) {
            case "25006" -> new SqlHatasi("YAZMA_YASAK", "Oturum salt okunur: " + mesaj);
            case "42501" -> new SqlHatasi("YETKI_YOK", mesaj);
            case "55P03" -> new SqlHatasi("KILIT_BEKLEME", "Tablo kilitli, sure icinde okunamadi");
            default -> new SqlHatasi("SQL_HATASI", mesaj);
        };
    }

    private SqlHatasi zamanAsimi() {
        return new SqlHatasi("ZAMAN_ASIMI", "Sorgu " + ayar.sinirlar().zamanAsimiSaniye()
                + " saniyede bitmedi ve iptal edildi; filtre ekle veya sorguyu kucult");
    }

    @Override
    public void close() {
        bekci.close();
        try {
            if (!baglanti.isClosed() && !baglanti.getAutoCommit()) {
                baglanti.rollback();
            }
        } catch (SQLException | RuntimeException e) {
            // kapatmak da islemi geri alir
        }
        try {
            baglanti.close();
        } catch (SQLException | RuntimeException e) {
            // baglanti zaten kopmus
        }
    }
}
