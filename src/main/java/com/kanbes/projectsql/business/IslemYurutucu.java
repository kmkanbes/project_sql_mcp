package com.kanbes.projectsql.business;

import com.kanbes.projectsql.dao.DaoFabrikasi;
import com.kanbes.projectsql.dao.VeritabaniDao;
import com.kanbes.projectsql.hata.SqlHatasi;
import com.kanbes.projectsql.kural.SqlMetni;
import com.kanbes.projectsql.model.Ayarlar;
import com.kanbes.projectsql.model.Ayarlar.Hedef;
import jakarta.annotation.PreDestroy;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/**
 * Butun veritabani islemlerinin ortak akisi: denetim kaydi, SQL on kontrolu, es zamanlilik siniri,
 * DAO acma/kapama ve JDBC hatasinin cevrilmesi. Servisler yalniz kendi isini {@link Is} olarak verir.
 */
@Component
public class IslemYurutucu {

    static final int ES_ZAMANLI = 2;

    private final Ayarlar ayar;
    private final DaoFabrikasi fabrika;
    private final SorguIzniServisi sorguIzni;
    private final Semaphore izin = new Semaphore(ES_ZAMANLI, true);

    public IslemYurutucu(Ayarlar ayar, DaoFabrikasi fabrika, SorguIzniServisi sorguIzni) {
        this.ayar = ayar;
        this.fabrika = fabrika;
        this.sorguIzni = sorguIzni;
    }

    @FunctionalInterface
    public interface Is {
        Map<String, Object> yap(VeritabaniDao dao) throws SQLException;
    }

    /** SQL'li isler icin: on kontrolden gecmis metin. */
    @FunctionalInterface
    public interface SqlIsi {
        Map<String, Object> yap(VeritabaniDao dao, SqlMetni sql) throws SQLException;
    }

    public Ayarlar ayar() {
        return ayar;
    }

    public SorguIzniServisi sorguIzni() {
        return sorguIzni;
    }

    public Map<String, Object> calistir(String arac, String hedefAdi, Is is) {
        return yurut(arac, hedefAdi, null, false, (dao, m) -> is.yap(dao));
    }

    /** SQL'i yalniz denetler (veri okumaz). */
    public Map<String, Object> calistir(String arac, String hedefAdi, String sql, SqlIsi is) {
        return yurut(arac, hedefAdi, sql == null ? "" : sql, false, is);
    }

    /** SQL'i calistirip veri okur: hedefin sorgu-izni kapaliysa baglanti acilmadan reddedilir. */
    public Map<String, Object> veriOku(String arac, String hedefAdi, String sql, SqlIsi is) {
        return yurut(arac, hedefAdi, sql == null ? "" : sql, true, is);
    }

    private Map<String, Object> yurut(String arac, String hedefAdi, String sql, boolean veriOkur, SqlIsi is) {
        long bas = System.nanoTime();
        DenetimKaydi.hazirla(ayar);
        String sonuc = "BEKLENMEYEN_HATA";
        String kayitHedefi = hedefAdi == null || hedefAdi.isBlank() ? ayar.varsayilanHedef() : hedefAdi.trim();
        String kayitSql = null;
        Integer satir = null;
        boolean alindi = false;
        try {
            Hedef hedef = ayar.hedef(hedefAdi);
            if (veriOkur && !sorguIzni.acikMi(hedef.ad())) {
                throw new SqlHatasi("SORGU_KAPALI", "'" + hedef.ad() + "' hedefinde sorgu calistirma kapali; yalniz tablo "
                        + "kesfi yapilabilir (sql_tablolar, sql_tablo_yapisi, sql_tablo_ddl, sql_uret). Sorgu iznini yalniz "
                        + "kullanici acabilir.");
            }
            SqlMetni metin = null;
            if (sql != null) {
                kayitSql = "<ayristirilamadi, " + sql.length() + " karakter>";
                if (sql.length() > ayar.sinirlar().enFazlaSqlKarakter()) {
                    throw new SqlHatasi("SQL_UZUN", "SQL en fazla " + ayar.sinirlar().enFazlaSqlKarakter() + " karakter olabilir");
                }
                metin = SqlMetni.ayir(sql, hedef.tur());
                kayitSql = metin.maskeli();
                VeritabaniDao.onKontrol(metin, hedef);
            }
            alindi = izin.tryAcquire(5, TimeUnit.SECONDS);
            if (!alindi) {
                throw new SqlHatasi("MESGUL", "Ayni anda en fazla " + ES_ZAMANLI + " sorgu calisir; biraz sonra yeniden dene");
            }
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("hedef", hedef.ad());
            try (VeritabaniDao dao = fabrika.ac(ayar, hedef)) {
                try {
                    s.putAll(is.yap(dao, metin));
                } catch (SQLException e) {
                    throw dao.cevir(e);
                }
            }
            s.put("sureMs", (System.nanoTime() - bas) / 1_000_000);
            satir = (Integer) s.get("satirSayisi");
            sonuc = "TAMAM";
            return s;
        } catch (SqlHatasi e) {
            sonuc = e.kod();
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SqlHatasi("MESGUL", "Istek kesildi");
        } finally {
            if (alindi) {
                izin.release();
            }
            DenetimKaydi.yaz(ayar, arac, kayitHedefi, sonuc, kayitSql, satir, (System.nanoTime() - bas) / 1_000_000);
        }
    }

    /** Kapanista suren sorgularin bitmesini kisa sure bekler. */
    @PreDestroy
    public void bekle() {
        try {
            if (izin.tryAcquire(ES_ZAMANLI, 5, TimeUnit.SECONDS)) {
                izin.release(ES_ZAMANLI);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
