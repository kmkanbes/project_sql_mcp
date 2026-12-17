package com.kanbes.projectsql.business;

import com.kanbes.projectsql.business.aktarim.SemaAktarimi;
import com.kanbes.projectsql.hata.SqlHatasi;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Sema katalogu ve tablo detaylarini JSON olarak dondurur veya paket olarak yazar.
 * Paket varsayilan olarak cikti klasorune, klasor verilirse o klasore yazilir.
 */
@Service
public class SemaAktarimServisi {

    private final IslemYurutucu yurutucu;

    public SemaAktarimServisi(IslemYurutucu yurutucu) {
        this.yurutucu = yurutucu;
    }

    public Map<String, Object> semaAktar(String hedef, String sema, String takmaAd, boolean kaydet) {
        return semaAktar(hedef, sema, takmaAd, kaydet, null);
    }

    public Map<String, Object> semaAktar(String hedef, String sema, String takmaAd, boolean kaydet, String klasor) {
        return semaAktar(hedef, sema, takmaAd, kaydet, klasor, null);
    }

    /** iliskiNotu: elle yazilan Markdown, iliskiler.md'ye "Elle girilen iliskiler" bolumu olarak eklenir. */
    public Map<String, Object> semaAktar(String hedef, String sema, String takmaAd, boolean kaydet, String klasor,
                                         String iliskiNotu) {
        Path kok = kok(klasor);
        return yurutucu.calistir("sql_sema_aktar", hedef, dao ->
                new SemaAktarimi().sema(dao, kok, sema, takmaAd, kaydet, iliskiNotu));
    }

    public Map<String, Object> tabloAktar(String hedef, String sema, String tablo, String paket, boolean kaydet,
                                          boolean full, String takmaAd) {
        return tabloAktar(hedef, sema, tablo, paket, kaydet, full, takmaAd, null);
    }

    public Map<String, Object> tabloAktar(String hedef, String sema, String tablo, String paket, boolean kaydet,
                                          boolean full, String takmaAd, String klasor) {
        Path kok = kok(klasor);
        return yurutucu.calistir("sql_tablo_aktar", hedef, dao ->
                new SemaAktarimi().tablo(dao, kok, sema, tablo, paket, kaydet, full, takmaAd));
    }

    /** Bos ise ayarlardaki cikti klasoru; degilse tam (mutlak) yol olmali. Klasor yoksa olusturulur. */
    Path kok(String klasor) {
        if (klasor == null || klasor.isBlank()) {
            return yurutucu.ayar().ciktiKlasoru();
        }
        try {
            Path yol = Path.of(klasor.trim());
            if (!yol.isAbsolute() || yol.getParent() == null) {
                throw new SqlHatasi("DOSYA_YOLU", "Tam klasor yolu girin (ornek: D:\\aktarim). Surucu koku kullanilamaz.");
            }
            return yol.normalize();
        } catch (InvalidPathException e) {
            throw new SqlHatasi("DOSYA_YOLU", "Klasor yolu gecersiz karakter iceriyor");
        }
    }
}
