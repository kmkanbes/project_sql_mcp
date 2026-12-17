package com.kanbes.projectsql.business;

import com.kanbes.projectsql.business.aktarim.SemaAktarimi;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Sema katalogu ve tablo detaylarini JSON olarak dondurur veya cikti klasorune paket olarak yazar. */
@Service
public class SemaAktarimServisi {

    private final IslemYurutucu yurutucu;

    public SemaAktarimServisi(IslemYurutucu yurutucu) {
        this.yurutucu = yurutucu;
    }

    public Map<String, Object> semaAktar(String hedef, String sema, String takmaAd, boolean kaydet) {
        return yurutucu.calistir("sql_sema_aktar", hedef, dao ->
                new SemaAktarimi().sema(dao, yurutucu.ayar().ciktiKlasoru(), sema, takmaAd, kaydet));
    }

    public Map<String, Object> tabloAktar(String hedef, String sema, String tablo, String paket, boolean kaydet,
                                          boolean full, String takmaAd) {
        return yurutucu.calistir("sql_tablo_aktar", hedef, dao ->
                new SemaAktarimi().tablo(dao, yurutucu.ayar().ciktiKlasoru(), sema, tablo, paket, kaydet, full, takmaAd));
    }
}
