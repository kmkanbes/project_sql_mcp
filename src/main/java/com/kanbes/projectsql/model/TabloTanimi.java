package com.kanbes.projectsql.model;


import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Tablo tanimi modeli (yalniz sema bilgisi, JDBC icermez). FK yönü daima referans veren tablodan ana tabloya doğrudur. */
public final class TabloTanimi {
    public record Tablo(String sema, String ad) {}
    public record Eslesme(String kolon, String referansKolon) {}
    public record Iliski(String ad, Tablo kaynak, Tablo referans, List<Eslesme> kolonlar) {}
    public record Indeks(String ad, boolean benzersiz, String ddl, boolean kisitIndeksi, List<String> filtreKolonlari) {}

    public final Tablo tablo;
    public final List<String> okunabilir = new ArrayList<>();
    public final List<String> alanlar = new ArrayList<>();
    public final List<Indeks> indeksler = new ArrayList<>();
    public final List<Iliski> iliskiler = new ArrayList<>();
    public final List<String> uyarilar = new ArrayList<>();
    private final boolean pg;

    public TabloTanimi(String sema, String ad, boolean pg) {
        this.tablo = new Tablo(sema, ad);
        this.pg = pg;
    }

    public String yaz(String ad) {
        return pg ? "\"" + ad.replace("\"", "\"\"") + "\"" : "[" + ad.replace("]", "]]") + "]";
    }

    public String tamAd(Tablo t) {
        return yaz(t.sema()) + "." + yaz(t.ad());
    }

    public String sutunlar(List<String> adlar) {
        return adlar.stream().map(this::yaz).collect(Collectors.joining(", ", "(", ")"));
    }

    public Map<String,Object> aktarim(List<Map<String,Object>> kolonlar) {
        var sonuc = rapor("hepsi");
        sonuc.put("kolonlar", kolonlar);
        return sonuc;
    }

    public Map<String, Object> rapor(String bolum) {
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
