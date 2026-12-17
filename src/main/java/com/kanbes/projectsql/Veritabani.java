package com.kanbes.projectsql;

import com.kanbes.projectsql.Ayarlar.Hedef;
import com.kanbes.projectsql.Ayarlar.Tur;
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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Tek cagrilik baglanti: acilir, sorgu denetlenip okunur, her durumda geri alinip kapatilir. */
abstract class Veritabani implements AutoCloseable {

    /** plan ve maliyet yalniz PostgreSQL'de doludur. */
    record Kontrol(List<String> tablolar, Double maliyet, Object plan) {
    }

    record Sonuc(List<Map<String, Object>> kolonlar, List<Map<String, Object>> satirlar, String kesilme) {
    }

    interface BaglantiAcici {
        Connection ac() throws SQLException;
    }

    static final String MASKE = "***";

    private static final ScheduledExecutorService BEKCI = Executors.newSingleThreadScheduledExecutor(is -> {
        Thread t = new Thread(is, "sql-zaman-asimi");
        t.setDaemon(true);
        return t;
    });

    protected final Ayarlar ayar;
    protected final Hedef hedef;
    protected final Connection baglanti;
    private final List<ScheduledFuture<?>> gorevler = new ArrayList<>();
    private volatile Statement etkin;
    private volatile boolean sureDoldu;

    protected Veritabani(Ayarlar ayar, Hedef hedef, BaglantiAcici acici) {
        this.ayar = ayar;
        this.hedef = hedef;
        this.baglanti = baglan(acici);
        int sure = ayar.sinirlar().zamanAsimiSaniye();
        gorevler.add(BEKCI.schedule(this::iptalEt, sure, TimeUnit.SECONDS));
        gorevler.add(BEKCI.schedule(this::kopar, sure + 3L, TimeUnit.SECONDS));
    }

    static Veritabani ac(Ayarlar ayar, Hedef hedef) {
        Veritabani db = hedef.tur() == Tur.POSTGRESQL ? new PostgresVeritabani(ayar, hedef) : new SybaseVeritabani(ayar, hedef);
        try {
            db.hazirla();
            return db;
        } catch (SQLException e) {
            SqlHatasi hata = db.cevir(e);
            db.close();
            throw hata;
        } catch (RuntimeException e) {
            db.close();
            throw e;
        }
    }

    /** Baglanti kurmadan yapilabilen kontroller. */
    static void onKontrol(SqlMetni m, Hedef hedef) {
        SqlKurallari.ortak(m);
        if (hedef.tur() == Tur.SYBASE) {
            SqlKurallari.sybaseFonksiyonlari(m, hedef);
            SybaseVeritabani.tabloYetkisi(m, hedef);
        }
    }

    protected abstract void hazirla() throws SQLException;

    /** Veritabani gerektiren kontroller. Donduyse sorgu ayni oturumda okunabilir. */
    abstract Kontrol denetle(SqlMetni m) throws SQLException;

    /** Sonuc kolonunun geldigi tablo kolonunun adi; bilinmiyorsa null. */
    protected abstract String kokenKolon(ResultSetMetaData md, int i) throws SQLException;

    protected abstract Object jsonDegeri(String metin);

    abstract Map<String, Object> durum() throws SQLException;

    abstract List<Map<String, Object>> tablolar(String ara, int enCok) throws SQLException;

    abstract void iliskileriOku(TabloTanimi tablo) throws SQLException;

    abstract Map<String, Object> tabloYapisi(String tablo) throws SQLException;

    abstract Map<String, Object> tabloTanimi(String tablo, String bolum) throws SQLException;

    Sonuc oku(SqlMetni m, int enFazlaSatir) throws SQLException {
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
                    if (sureDoldu) {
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
        if (sureDoldu) {
            throw zamanAsimi();
        }
        Statement st = baglanti.createStatement(ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY);
        st.setEscapeProcessing(false);
        try {
            st.setQueryTimeout(ayar.sinirlar().zamanAsimiSaniye());
        } catch (SQLException e) {
            // desteklemeyen surucude bekci is parcacigi yeterlidir
        }
        etkin = st;
        return st;
    }

    protected void calistir(String sql) throws SQLException {
        try (Statement st = ifade()) {
            st.execute(sql);
        }
    }

    private void iptalEt() {
        sureDoldu = true;
        Statement st = etkin;
        if (st != null) {
            try {
                st.cancel();
            } catch (SQLException | RuntimeException | AbstractMethodError e) {
                // kopar() devreye girer
            }
        }
    }

    private void kopar() {
        Thread.ofPlatform().daemon().start(() -> {
            try {
                baglanti.abort(Runnable::run);
            } catch (SQLException | RuntimeException | AbstractMethodError e) {
                try {
                    baglanti.close();
                } catch (SQLException | RuntimeException e2) {
                    // yapacak bir sey kalmadi; surucunun soket zaman asimi isler
                }
            }
        });
    }

    private Connection baglan(BaglantiAcici acici) {
        CompletableFuture<Connection> gelecek = new CompletableFuture<>();
        Thread.ofPlatform().daemon().name("sql-baglanti").start(() -> {
            try {
                Connection c = acici.ac();
                if (!gelecek.complete(c)) {
                    c.close(); // gec kalan baglanti acik kalmasin
                }
            } catch (Throwable t) {
                gelecek.completeExceptionally(t);
            }
        });
        try {
            return gelecek.get(ayar.sinirlar().baglantiZamanAsimiSaniye() + 2L, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            gelecek.cancel(false);
            throw new SqlHatasi("BAGLANTI_HATASI", "'" + hedef.ad() + "' hedefine baglanti zaman asimina ugradi");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SqlHatasi("BAGLANTI_HATASI", "Baglanti kesildi");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof SqlHatasi h) {
                throw h;
            }
            // Adres ve kullanici iceren ayrinti modele degil, yalniz sunucunun hata akisina gider.
            System.err.println("[project-sql] " + hedef.ad() + " baglanti hatasi: " + temizle(String.valueOf(e.getCause())));
            String durum = e.getCause() instanceof SQLException s && s.getSQLState() != null ? " (SQLState " + s.getSQLState() + ")" : "";
            throw new SqlHatasi("BAGLANTI_HATASI", "'" + hedef.ad() + "' hedefine baglanilamadi" + durum
                    + ". Kullanici config.json bilgilerini ve sunucunun acik oldugunu kontrol etmeli.");
        }
    }

    SqlHatasi cevir(SQLException e) {
        String durum = e.getSQLState() == null ? "" : e.getSQLState();
        if (sureDoldu || durum.equals("57014")) {
            return zamanAsimi();
        }
        String mesaj = temizle(String.valueOf(e.getMessage())).replaceAll("\\s*(Position|Konum): \\d+", "");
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

    private String temizle(String s) {
        return hedef.parola().isEmpty() ? s : s.replace(hedef.parola(), MASKE);
    }

    @Override
    public void close() {
        gorevler.forEach(g -> g.cancel(false));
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
