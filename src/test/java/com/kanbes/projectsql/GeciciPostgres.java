package com.kanbes.projectsql;

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Assumptions;

/** build altinda sifirdan kurulan, yalniz 127.0.0.1'de rastgele portta calisan ve sonunda silinen PostgreSQL. */
final class GeciciPostgres {

    static final String PAROLA = "gizli-" + UUID.randomUUID();
    private static GeciciPostgres tek;

    final int port;
    private final Path klasor;
    private final Path bin;

    static synchronized GeciciPostgres al() throws Exception {
        if (tek == null) {
            Path bin = binBul();
            Assumptions.assumeTrue(bin != null, "PostgreSQL ikilileri yok (PROJECT_SQL_TEST_PG_BIN ile verilebilir)");
            tek = new GeciciPostgres(bin);
        }
        return tek;
    }

    private static Path binBul() {
        List<String> adaylar = new ArrayList<>();
        if (System.getenv("PROJECT_SQL_TEST_PG_BIN") != null) {
            adaylar.add(System.getenv("PROJECT_SQL_TEST_PG_BIN"));
        }
        adaylar.addAll(List.of(System.getenv().getOrDefault("PATH", "").split(File.pathSeparator)));
        return adaylar.stream().filter(a -> !a.isBlank()).map(a -> Path.of(a.replace("\"", "")))
                .filter(p -> Files.exists(p.resolve("initdb.exe")) || Files.exists(p.resolve("initdb")))
                .findFirst().orElse(null);
    }

    private GeciciPostgres(Path bin) throws Exception {
        this.bin = bin;
        klasor = Files.createDirectories(Path.of(System.getProperty("projectsql.kok"), "build", "gecici-pg-" + UUID.randomUUID()));
        try (ServerSocket s = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            port = s.getLocalPort();
        }
        Path parola = Files.writeString(klasor.resolve("parola"), PAROLA);
        calistir("initdb", "-D", klasor.resolve("veri").toString(), "-U", "sahip", "-A", "scram-sha-256",
                "--pwfile=" + parola, "-E", "UTF8", "--locale=C");
        Files.delete(parola);
        Runtime.getRuntime().addShutdownHook(new Thread(this::durdur));
        calistir("pg_ctl", "-D", klasor.resolve("veri").toString(), "-w", "-l", klasor.resolve("sunucu.log").toString(),
                "-o", "-p " + port + " -h 127.0.0.1", "start");
        try (Connection c = sahip(); Statement st = c.createStatement()) {
            st.execute("""
                CREATE SCHEMA trade; CREATE SCHEMA gizli;
                CREATE TABLE trade.strateji (id int PRIMARY KEY, ad text NOT NULL, tutar numeric(20,8), acildi timestamptz, "update" int);
                COMMENT ON TABLE trade.strateji IS 'Strateji listesi';
                INSERT INTO trade.strateji SELECT g, 'strateji ğüşİ ' || g, g * 1.10000001, '2026-01-02 12:04:05+00', g
                  FROM generate_series(1, 2000) g;
                CREATE TABLE trade.kullanici (id int PRIMARY KEY, ad text, parola_hash text, ek jsonb,
                  strateji_id int REFERENCES trade.strateji);
                INSERT INTO trade.kullanici VALUES
                  (1, 'ayse', 'SIZINTI', '{"api_key": "SIZINTI", "renk": "mavi", "ic": [{"sifre": "SIZINTI"}]}', 1),
                  (2, 'ali', 'SIZINTI', NULL, 2);
                CREATE VIEW trade.kullanici_gorunum AS SELECT id, ad, parola_hash FROM trade.kullanici;
                CREATE TABLE gizli.kasa (id int, tutar int); INSERT INTO gizli.kasa VALUES (1, 999);
                CREATE VIEW trade.kasa_gorunum AS SELECT * FROM gizli.kasa;
                CREATE TABLE trade.yasakli (id int);
                CREATE TABLE trade.bolumlu (id int, t date) PARTITION BY RANGE (t);
                CREATE TABLE trade.bolumlu_2026 PARTITION OF trade.bolumlu FOR VALUES FROM ('2026-01-01') TO ('2027-01-01');
                INSERT INTO trade.bolumlu VALUES (1, '2026-05-05');
                CREATE TABLE trade.tipler (a int[], b bytea, c bool, d date, e double precision, f uuid, g text, h bigint);
                INSERT INTO trade.tipler VALUES ('{1,2}', decode('0102', 'hex'), true, 'infinity', 'NaN',
                  '00000000-0000-0000-0000-000000000001', repeat('x', 5000), 9223372036854775807);
                CREATE FUNCTION trade.sayac(int) RETURNS int LANGUAGE sql IMMUTABLE AS 'SELECT tutar FROM gizli.kasa LIMIT 1';
                CREATE FUNCTION trade.satir_sizdir(trade.strateji) RETURNS int LANGUAGE plpgsql STABLE
                  AS 'BEGIN RETURN (SELECT tutar FROM gizli.kasa LIMIT 1); END';
                CREATE ROLE okur LOGIN PASSWORD '%1$s'; GRANT USAGE ON SCHEMA trade, gizli TO okur;
                GRANT SELECT ON ALL TABLES IN SCHEMA trade, gizli TO okur;
                CREATE ROLE yazar LOGIN PASSWORD '%1$s'; GRANT USAGE ON SCHEMA trade, gizli TO yazar;
                GRANT ALL ON ALL TABLES IN SCHEMA trade, gizli TO yazar;
                ANALYZE trade.strateji;
                """.formatted(PAROLA));
        }
    }

    Connection sahip() throws Exception {
        return DriverManager.getConnection("jdbc:postgresql://127.0.0.1:" + port + "/postgres", "sahip", PAROLA);
    }

    private void calistir(String program, String... arg) throws IOException, InterruptedException {
        List<String> komut = new ArrayList<>(List.of(bin.resolve(program).toString()));
        komut.addAll(List.of(arg));
        // Cikti dosyaya gider: pg_ctl'in baslattigi sunucu boruyu acik tutup beklemeyi kilitlemesin
        File cikti = klasor.resolve(program + ".log").toFile();
        Process p = new ProcessBuilder(komut).redirectErrorStream(true).redirectOutput(cikti).start();
        if (!p.waitFor(120, TimeUnit.SECONDS) || p.exitValue() != 0) {
            throw new IOException(program + " basarisiz: " + Files.readString(cikti.toPath()));
        }
    }

    private void durdur() {
        try {
            calistir("pg_ctl", "-D", klasor.resolve("veri").toString(), "-m", "immediate", "-w", "stop");
            try (var yollar = Files.walk(klasor)) {
                yollar.sorted(Comparator.reverseOrder()).forEach(y -> y.toFile().delete());
            }
        } catch (IOException | InterruptedException e) {
            System.err.println("Gecici PostgreSQL durdurulamadi: " + e.getMessage());
        }
    }
}
