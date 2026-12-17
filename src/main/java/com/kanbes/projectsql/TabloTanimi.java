package com.kanbes.projectsql;

import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiPredicate;
import java.util.stream.Collectors;

/** Yalnız şema bilgisi. FK yönü daima referans veren tablodan ana tabloya doğrudur. */
final class TabloTanimi {
    record Tablo(String sema, String ad) {}
    record Eslesme(String kolon, String referansKolon) {}
    record Iliski(String ad, Tablo kaynak, Tablo referans, List<Eslesme> kolonlar) {}
    record Indeks(String ad, boolean benzersiz, String ddl, boolean kisitIndeksi, List<String> filtreKolonlari) {}

    final Tablo tablo;
    final List<String> okunabilir = new ArrayList<>();
    final List<String> alanlar = new ArrayList<>();
    final List<Indeks> indeksler = new ArrayList<>();
    final List<Iliski> iliskiler = new ArrayList<>();
    final List<String> uyarilar = new ArrayList<>();
    private final boolean pg;

    TabloTanimi(String sema, String ad, boolean pg) {
        this.tablo = new Tablo(sema, ad);
        this.pg = pg;
    }

    String yaz(String ad) {
        return pg ? "\"" + ad.replace("\"", "\"\"") + "\"" : "[" + ad.replace("]", "]]") + "]";
    }

    String tamAd(Tablo t) {
        return yaz(t.sema()) + "." + yaz(t.ad());
    }

    String sutunlar(List<String> adlar) {
        return adlar.stream().map(this::yaz).collect(Collectors.joining(", ", "(", ")"));
    }

    private record Anahtar(String ad, Tablo kaynak, Tablo referans) {}

    void baglantilar(DatabaseMetaData md, String katalog, BiPredicate<String,String> izinli) {
        for (boolean giden : List.of(true, false)) {
            Map<Anahtar, TreeMap<Integer, Eslesme>> gruplar = new LinkedHashMap<>();
            try (ResultSet rs = giden ? md.getImportedKeys(katalog, tablo.sema(), tablo.ad())
                                      : md.getExportedKeys(katalog, tablo.sema(), tablo.ad())) {
                while (rs.next()) {
                    Tablo fk = new Tablo(rs.getString("FKTABLE_SCHEM"), rs.getString("FKTABLE_NAME"));
                    Tablo pk = new Tablo(rs.getString("PKTABLE_SCHEM"), rs.getString("PKTABLE_NAME"));
                    if (fk.sema() == null || pk.sema() == null || !izinli.test(fk.sema(), fk.ad())
                            || !izinli.test(pk.sema(), pk.ad())) continue;
                    if (!giden && fk.equals(pk)) continue;
                    String ad = rs.getString("FK_NAME");
                    Eslesme cift = new Eslesme(rs.getString("FKCOLUMN_NAME"), rs.getString("PKCOLUMN_NAME"));
                    if (ad == null) {
                        uyarilar.add("Adsiz FK kolonlari tek tek gosterildi.");
                        iliskiler.add(new Iliski(null, fk, pk, List.of(cift)));
                    } else {
                        gruplar.computeIfAbsent(new Anahtar(ad, fk, pk), k -> new TreeMap<>())
                                .put(rs.getInt("KEY_SEQ"), cift);
                    }
                }
            } catch (SQLException e) {
                uyarilar.add((giden ? "Giden" : "Gelen") + " FK bilgisi surucuden alinamadi.");
                continue;
            }
            gruplar.forEach((k, v) -> iliskiler.add(new Iliski(k.ad(), k.kaynak(), k.referans(), List.copyOf(v.values()))));
        }
    }

    Map<String,Object> aktarim(List<Map<String,Object>> kolonlar) {
        var sonuc = rapor("hepsi");
        sonuc.put("kolonlar", kolonlar);
        return sonuc;
    }

    Map<String, Object> rapor(String bolum) {
        if ("uretim".equals(bolum)) return Map.of("tanim", this);
        Map<String,Object> r = new LinkedHashMap<>();
        r.put("tablo", tablo);
        if (bolum.equals("hepsi") || bolum.equals("ddl")) {
            String ddl = "CREATE TABLE " + tamAd(tablo) + " (\n  " + String.join(",\n  ", alanlar) + "\n);";
            for (Indeks i : indeksler) {
                if (!i.kisitIndeksi()) ddl += "\n" + i.ddl() + ";";
            }
            r.put("ddl", ddl);
        }
        if (bolum.equals("hepsi") || bolum.equals("indeksler")) r.put("indeksler", indeksler);
        if (bolum.equals("hepsi") || bolum.equals("iliskiler")) r.put("iliskiler", iliskiler);
        r.put("uyarilar", uyarilar);
        return r;
    }
}
