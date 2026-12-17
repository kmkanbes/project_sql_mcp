package com.kanbes.projectsql.business;

import com.kanbes.projectsql.dao.VeritabaniDao.Kontrol;
import com.kanbes.projectsql.dao.VeritabaniDao.Sonuc;
import com.kanbes.projectsql.hata.SqlHatasi;
import com.kanbes.projectsql.model.Ayarlar;
import com.kanbes.projectsql.model.Ayarlar.Hedef;
import com.kanbes.projectsql.model.Ayarlar.Tur;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/** Hedef listesi, baglanti kontrolu, tablo bilgisi, DDL, SQL kontrolu ve salt okunur sorgu. */
@Service
public class SqlSorguServisi {

    private static final int EN_FAZLA_TABLO = 300;

    private final IslemYurutucu yurutucu;
    private final Ayarlar ayar;

    public SqlSorguServisi(IslemYurutucu yurutucu) {
        this.yurutucu = yurutucu;
        this.ayar = yurutucu.ayar();
    }

    /** Baglanti acmaz. */
    public Map<String, Object> hedefler() {
        List<Map<String, Object>> liste = new ArrayList<>();
        for (Hedef h : ayar.hedefler().values()) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("hedef", h.ad());
            o.put("tur", h.tur() == Tur.POSTGRESQL ? "PostgreSQL" : "Sybase");
            o.put("sema", h.sema());
            o.put("izinliSemalar", h.izinliSemalar());
            o.put("ayarlandi", h.dolu());
            o.put("sorguIzni", yurutucu.sorguIzni().acikMi(h.ad()));
            liste.add(o);
        }
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("varsayilanHedef", ayar.varsayilanHedef());
        s.put("hedefler", liste);
        s.put("varsayilanSatir", ayar.sinirlar().varsayilanSatir());
        s.put("enFazlaSatir", ayar.sinirlar().enFazlaSatir());
        s.put("zamanAsimiSaniye", ayar.sinirlar().zamanAsimiSaniye());
        return s;
    }

    public Map<String, Object> baglantiKontrol(String hedef) {
        return yurutucu.calistir("sql_baglanti_kontrol", hedef, dao -> dao.durum());
    }

    public Map<String, Object> tablolar(String hedef, String ara) {
        return yurutucu.calistir("sql_tablolar", hedef, dao -> {
            List<Map<String, Object>> t = dao.tablolar(ara == null ? "" : ara.trim(), EN_FAZLA_TABLO);
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("tabloSayisi", t.size());
            if (t.size() == EN_FAZLA_TABLO) {
                s.put("uyari", "Liste " + EN_FAZLA_TABLO + " tabloda kesildi; 'ara' ile daralt");
            }
            s.put("tablolar", t);
            return s;
        });
    }

    public Map<String, Object> tabloYapisi(String hedef, String tablo) {
        if (tablo == null || tablo.isBlank()) {
            throw new SqlHatasi("SQL_YAZIMI", "tablo bos olamaz");
        }
        return yurutucu.calistir("sql_tablo_yapisi", hedef, dao -> dao.tabloYapisi(tablo.trim()));
    }

    public Map<String, Object> tabloDdl(String hedef, String tablo, String bolum, String dosya) {
        if (tablo == null || tablo.isBlank()) {
            throw new SqlHatasi("SQL_YAZIMI", "tablo bos olamaz");
        }
        String secim = bolum == null ? "hepsi" : bolum;
        if (!List.of("ddl", "indeksler", "iliskiler", "hepsi").contains(secim)) {
            throw new SqlHatasi("SQL_YAZIMI", "bolum: ddl, indeksler, iliskiler veya hepsi");
        }
        if (dosya != null && (!dosya.matches("[a-zA-Z0-9_-]{1,100}\\.(json|sql)")
                || (dosya.endsWith(".sql") && !secim.equals("ddl")))) {
            throw new SqlHatasi("DOSYA_ADI", "Basit bir .json dosya adi verin. .sql yalniz bolum=ddl ile kullanilir.");
        }
        return yurutucu.calistir("sql_tablo_ddl", hedef, dao -> {
            var rapor = dao.tabloTanimi(tablo.trim(), secim);
            if (dosya == null) {
                return rapor;
            }
            rapor.put("hedef", dao.hedef().ad());
            rapor.put("tur", dao.hedef().tur().name());
            Path klasor = CiktiKlasoru.hazirla(ayar.ciktiKlasoru());
            Path yol = klasor.resolve(dosya);
            try {
                String icerik = dosya.endsWith(".sql") ? rapor.get("ddl").toString()
                        : new JsonMapper().writerWithDefaultPrettyPrinter().writeValueAsString(rapor);
                Files.writeString(yol, icerik + "\n", StandardOpenOption.CREATE_NEW);
            } catch (FileAlreadyExistsException e) {
                throw new SqlHatasi("DOSYA_VAR", "Dosya zaten var. Farkli bir ad secin.");
            } catch (IOException e) {
                throw new SqlHatasi("DOSYA_HATASI", "Cikti yazilamadi. Klasor izinlerini kontrol edin.");
            }
            return Map.of("dosya", yol.toString(), "tablo", rapor.get("tablo"), "uyarilar", rapor.get("uyarilar"));
        });
    }

    public Map<String, Object> kontrol(String hedef, String sql) {
        return yurutucu.calistir("sql_kontrol", hedef, sql, (dao, m) -> {
            Kontrol k = dao.denetle(m);
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("izinli", true);
            s.put("tablolar", k.tablolar());
            if (k.plan() != null) {
                s.put("tahminiMaliyet", k.maliyet());
                s.put("plan", k.plan());
            } else {
                s.put("not", "Sybase hedefinde calisma plani verilmez; kontroller uygulandi, sorgu calistirilmadi");
            }
            return s;
        });
    }

    public Map<String, Object> sorgula(String hedef, String sql, Integer enFazlaSatir) {
        if (enFazlaSatir != null && enFazlaSatir < 1) {
            throw new SqlHatasi("SQL_YAZIMI", "en_fazla_satir 1 veya daha buyuk olmali");
        }
        return yurutucu.veriOku("sql_sorgula", hedef, sql, (dao, m) -> {
            Ayarlar.Sinirlar sinir = ayar.sinirlar();
            dao.denetle(m);
            Sonuc r = dao.oku(m, Math.min(enFazlaSatir == null ? sinir.varsayilanSatir() : enFazlaSatir, sinir.enFazlaSatir()));
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("sema", dao.hedef().sema());
            s.put("satirSayisi", r.satirlar().size());
            s.put("kesildi", r.kesilme() != null);
            if (r.kesilme() != null) {
                s.put("kesilmeNedeni", r.kesilme());
            }
            s.put("kolonlar", r.kolonlar());
            s.put("satirlar", r.satirlar());
            return s;
        });
    }
}
