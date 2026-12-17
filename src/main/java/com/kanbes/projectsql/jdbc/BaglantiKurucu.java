package com.kanbes.projectsql.jdbc;

import com.kanbes.projectsql.hata.SqlHatasi;
import com.kanbes.projectsql.model.Ayarlar;
import com.kanbes.projectsql.model.Ayarlar.Hedef;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Baglantiyi ayri bir is parcaciginda acar; surucu yanit vermezse baglantiZamanAsimiSaniye + 2 sn sonra vazgecer.
 * Adres, kullanici ve parola iceren ayrinti istemciye degil yalniz sunucu gunlugune yazilir.
 */
public final class BaglantiKurucu {

    private static final Logger LOG = LoggerFactory.getLogger(BaglantiKurucu.class);

    private BaglantiKurucu() {
    }

    public static Connection kur(Ayarlar ayar, Hedef hedef, BaglantiAcici acici) {
        CompletableFuture<Connection> gelecek = new CompletableFuture<>();
        Thread.ofPlatform().daemon().name("sql-baglanti").start(() -> {
            try {
                Connection c = acici.ac(ayar, hedef);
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
            LOG.warn("{} baglanti hatasi: {}", hedef.ad(), parolaGizle(hedef, String.valueOf(e.getCause())));
            String durum = e.getCause() instanceof SQLException s && s.getSQLState() != null
                    ? " (SQLState " + s.getSQLState() + ")" : "";
            throw new SqlHatasi("BAGLANTI_HATASI", "'" + hedef.ad() + "' hedefine baglanilamadi" + durum
                    + ". Kullanici baglanti ayarlarini (ortam degiskenleri / application.yml) ve sunucunun acik "
                    + "oldugunu kontrol etmeli.");
        }
    }

    public static String parolaGizle(Hedef hedef, String s) {
        return hedef.parola().isEmpty() ? s : s.replace(hedef.parola(), "***");
    }
}
