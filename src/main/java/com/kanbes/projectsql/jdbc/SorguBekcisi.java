package com.kanbes.projectsql.jdbc;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Tek cagrilik sure bekcisi. Sure dolunca etkin ifade iptal edilir; 3 sn icinde bitmezse baglanti koparilir.
 * Surucunun kendi zaman asimina ek guvencedir.
 */
public final class SorguBekcisi implements AutoCloseable {

    private static final ScheduledExecutorService ZAMANLAYICI = Executors.newSingleThreadScheduledExecutor(is -> {
        Thread t = new Thread(is, "sql-zaman-asimi");
        t.setDaemon(true);
        return t;
    });

    private final Connection baglanti;
    private final int sureSaniye;
    private final List<ScheduledFuture<?>> gorevler;
    private volatile Statement etkin;
    private volatile boolean sureDoldu;

    public SorguBekcisi(Connection baglanti, int sureSaniye) {
        this.baglanti = baglanti;
        this.sureSaniye = sureSaniye;
        this.gorevler = List.of(ZAMANLAYICI.schedule(this::iptalEt, sureSaniye, TimeUnit.SECONDS),
                ZAMANLAYICI.schedule(this::kopar, sureSaniye + 3L, TimeUnit.SECONDS));
    }

    public boolean sureDoldu() {
        return sureDoldu;
    }

    /** Salt okunur, ileri yonlu, kacis isleme kapali ve zaman asimli yeni ifade. Sure dolduysa null degil hata. */
    public Statement ifade() throws SQLException {
        if (sureDoldu) {
            throw new SureDolduException();
        }
        Statement st = baglanti.createStatement(ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY);
        st.setEscapeProcessing(false);
        try {
            st.setQueryTimeout(sureSaniye);
        } catch (SQLException e) {
            // desteklemeyen surucude bekci is parcacigi yeterlidir
        }
        etkin = st;
        return st;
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

    @Override
    public void close() {
        gorevler.forEach(g -> g.cancel(false));
    }

    /** Sure dolduktan sonra yeni ifade istendi. DAO bunu ZAMAN_ASIMI hatasina cevirir. */
    public static final class SureDolduException extends SQLException {
        public SureDolduException() {
            super("Sure doldu", "57014");
        }
    }
}
