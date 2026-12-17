package com.kanbes.projectsql.config;

import com.kanbes.projectsql.config.ProjectSqlProperties.HedefAyari;
import com.kanbes.projectsql.hata.SqlHatasi;
import com.kanbes.projectsql.model.Ayarlar;
import com.kanbes.projectsql.model.Ayarlar.Hedef;
import com.kanbes.projectsql.model.Ayarlar.Sinirlar;
import com.kanbes.projectsql.model.Ayarlar.Tur;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Collectors;

/** {@link ProjectSqlProperties} degerlerini dogrular ve degismez {@link Ayarlar} nesnesine cevirir. */
public final class AyarlarDonusturucu {

    private static final List<String> VARSAYILAN_MASKELER = List.of(
            "parola",
            "sifre",
            "passw",
            "(^|_)pwd($|_)",
            "secret",
            "api_?key",
            "private_?key",
            "(^|_)token$",
            "access_?token",
            "credential",
            "tckn",
            "tc_?(kimlik|no)",
            "kimlik_?no",
            "iban",
            "kart_?no",
            "card_?n(o|umber)",
            "cvv");

    private AyarlarDonusturucu() {
    }

    /** kok: goreli dosya yollarinin (cikti, denetim, iliski) cozuldugu klasor; normalde calisma klasoru. */
    public static Ayarlar donustur(ProjectSqlProperties p, Path kok) {
        Map<String, Hedef> hedefler = new LinkedHashMap<>();
        if (p.hedefler() != null) {
            p.hedefler().forEach((anahtar, deger) -> {
                String ad = anahtar.trim().toLowerCase(Locale.ROOT);
                hedefler.put(ad, hedef(ad, deger));
            });
        }

        String varsayilan = hedefler.isEmpty() ? "" : bos(p.varsayilanHedef()) ? hedefler.keySet().iterator().next()
                : p.varsayilanHedef().trim().toLowerCase(Locale.ROOT);
        if (!hedefler.isEmpty() && !hedefler.containsKey(varsayilan)) {
            throw hata("project-sql.varsayilan-hedef '" + varsayilan + "' hedefler icinde yok");
        }

        var s = p.sinirlar();
        aralik("enFazlaSatir", s.enFazlaSatir(), 1, 100_000);
        aralik("varsayilanSatir", s.varsayilanSatir(), 1, 100_000);
        aralik("enFazlaKarakter", s.enFazlaKarakter(), 1_000, 5_000_000);
        aralik("enFazlaHucreKarakter", s.enFazlaHucreKarakter(), 10, 1_000_000);
        aralik("enFazlaSqlKarakter", s.enFazlaSqlKarakter(), 100, 1_000_000);
        aralik("zamanAsimiSaniye", s.zamanAsimiSaniye(), 1, 3_600);
        aralik("baglantiZamanAsimiSaniye", s.baglantiZamanAsimiSaniye(), 1, 300);
        if (s.enFazlaPlanMaliyeti() < 0) {
            throw hata("project-sql.sinirlar.enFazlaPlanMaliyeti 0 veya daha buyuk olmali");
        }
        Sinirlar sinirlar = new Sinirlar(Math.min(s.varsayilanSatir(), s.enFazlaSatir()), s.enFazlaSatir(),
                s.enFazlaKarakter(), s.enFazlaHucreKarakter(), s.enFazlaSqlKarakter(), s.zamanAsimiSaniye(),
                s.baglantiZamanAsimiSaniye(), s.enFazlaPlanMaliyeti());

        if (!hedefler.isEmpty() && p.hassasKolonlar() == null) {
            throw hata("Spring icinde hassasKolonlar yok. Maskeleme istenmiyorsa bos liste ([]) yaz.");
        }
        List<Pattern> hassas = new ArrayList<>();
        for (String desen : temiz(p.hassasKolonlar() == null ? VARSAYILAN_MASKELER : p.hassasKolonlar(), "hassas-kolonlar")) {
            try {
                hassas.add(Pattern.compile(desen, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
            } catch (PatternSyntaxException e) {
                throw hata("project-sql.hassas-kolonlar icindeki regex gecersiz: " + desen);
            }
        }
        Set<String> haric = temiz(p.hassasOlmayanKolonlar(), "hassas-olmayan-kolonlar").stream()
                .map(x -> x.toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());

        Path anaKlasor = kok.toAbsolutePath().normalize();
        return new Ayarlar(varsayilan, Map.copyOf(hedefler), sinirlar, List.copyOf(hassas), haric,
                p.denetim().acik(), anaKlasor.resolve(p.denetim().dosya()).normalize(),
                anaKlasor.resolve(p.ciktiKlasoru()).normalize());
    }

    private static Hedef hedef(String ad, HedefAyari d) {
        String yer = "project-sql.hedefler." + ad + ".";
        if (d == null) {
            throw hata(yer + " bos");
        }
        Tur tur = switch (bos(d.tur()) ? "" : d.tur().trim().toLowerCase(Locale.ROOT)) {
            case "postgresql", "postgre", "postgres" -> Tur.POSTGRESQL;
            case "sybase" -> Tur.SYBASE;
            default -> throw hata(yer + "tur 'postgresql' veya 'sybase' olmali");
        };
        String sema = bos(d.sema()) ? (tur == Tur.POSTGRESQL ? "public" : "dbo") : d.sema().trim();
        String surucu = d.surucu().trim().toLowerCase(Locale.ROOT);
        if (!Set.of("otomatik", "jconnect", "jtds").contains(surucu)) {
            throw hata(yer + "surucu 'otomatik', 'jconnect' veya 'jtds' olmali");
        }
        int port = d.port() == null ? (tur == Tur.POSTGRESQL ? 5432 : 5000) : d.port();
        aralik(yer + "port", port, 1, 65_535);
        List<String> izinliSemalar = temiz(d.izinliSemalar(), yer + "izinli-semalar");
        return new Hedef(ad, tur, d.url().trim(), d.adres().trim(), port, d.veritabani().trim(),
                d.kullanici().trim(), d.parola(), sema, izinliSemalar.isEmpty() ? List.of(sema) : izinliSemalar,
                temiz(d.izinliTablolar(), yer + "izinli-tablolar"), temiz(d.yasakTablolar(), yer + "yasak-tablolar"),
                temiz(d.izinliFonksiyonlar(), yer + "izinli-fonksiyonlar"), d.disTablolar(), d.rol().trim(),
                surucu, d.ozellikler() == null ? Map.of() : Map.copyOf(d.ozellikler()), d.sorguIzni());
    }

    /** Ortam degiskeninden gelen "a, b," gibi listelerde bos ogeler atlanir. */
    private static List<String> temiz(List<String> liste, String yer) {
        if (liste == null) {
            return List.of();
        }
        List<String> sonuc = new ArrayList<>();
        for (String s : liste) {
            if (s != null && !s.isBlank()) {
                sonuc.add(s.trim());
            }
        }
        return List.copyOf(sonuc);
    }

    private static void aralik(String ad, int deger, int enAz, int enCok) {
        if (deger < enAz || deger > enCok) {
            throw hata((ad.startsWith("project-sql") ? "" : "project-sql.sinirlar.") + ad + " " + enAz + " ile "
                    + enCok + " arasinda bir tam sayi olmali");
        }
    }

    private static boolean bos(String s) {
        return s == null || s.isBlank();
    }

    private static SqlHatasi hata(String mesaj) {
        return new SqlHatasi("AYAR_HATASI", mesaj);
    }
}
