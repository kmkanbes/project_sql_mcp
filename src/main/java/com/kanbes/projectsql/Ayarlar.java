package com.kanbes.projectsql;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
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
import tools.jackson.core.JacksonException;
import tools.jackson.core.json.JsonReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** config.json icerigi. Bilinmeyen anahtar hatadir: yazim yanlisi yuzunden bir kontrol sessizce dusmesin. */
public record Ayarlar(String varsayilanHedef, Map<String, Hedef> hedefler, Sinirlar sinirlar,
                      List<Pattern> hassasKolonlar, Set<String> hassasOlmayanKolonlar,
                      boolean denetimAcik, Path denetimDosyasi) {

    public enum Tur { POSTGRESQL, SYBASE }

    public record Hedef(String ad, Tur tur, String url, String adres, int port, String veritabani,
                        String kullanici, String parola, String sema, List<String> izinliSemalar,
                        List<String> izinliTablolar, List<String> yasakTablolar, List<String> izinliFonksiyonlar,
                        boolean disTablolar, String rol, String surucu, Map<String, String> ozellikler) {

        public boolean dolu() {
            return !url.isEmpty() || (!adres.isEmpty() && !veritabani.isEmpty() && !kullanici.isEmpty());
        }

        /** Parola hicbir kayitta veya mesajda gorunmesin. */
        @Override
        public String toString() {
            return "Hedef[" + ad + ", " + tur + "]";
        }
    }

    public record Sinirlar(int varsayilanSatir, int enFazlaSatir, int enFazlaKarakter, int enFazlaHucreKarakter,
                           int enFazlaSqlKarakter, int zamanAsimiSaniye, int baglantiZamanAsimiSaniye,
                           double enFazlaPlanMaliyeti) {
    }

    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(JsonReadFeature.ALLOW_JAVA_COMMENTS)
            .enable(JsonReadFeature.ALLOW_TRAILING_COMMA)
            .build();

    /** Sira: --config, PROJECT_SQL_CONFIG, jar'in klasoru ve iki ustu (build/libs icinden proje koku), calisma klasoru. */
    public static Path dosyaBul(String verilen) {
        String yol = verilen != null ? verilen : System.getenv("PROJECT_SQL_CONFIG");
        if (yol != null && !yol.isBlank()) {
            return Path.of(yol).toAbsolutePath().normalize();
        }
        List<Path> adaylar = new ArrayList<>();
        try {
            Path klasor = Path.of(Ayarlar.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParent();
            for (int i = 0; i < 3 && klasor != null; i++, klasor = klasor.getParent()) {
                adaylar.add(klasor.resolve("config.json"));
            }
        } catch (URISyntaxException | RuntimeException e) {
            // jar konumu okunamazsa yalniz calisma klasorune bakilir
        }
        adaylar.add(Path.of("config.json").toAbsolutePath());
        return adaylar.stream().filter(Files::isRegularFile).findFirst().orElse(adaylar.getFirst());
    }

    public static Ayarlar oku(Path dosya) {
        JsonNode kok;
        try {
            kok = JSON.readTree(Files.readAllBytes(dosya));
        } catch (IOException e) {
            throw hata("config.json okunamadi: " + dosya
                    + ". config.ornek.json dosyasini config.json adiyla kopyalayip doldur.");
        } catch (JacksonException e) {
            // Ayristirici mesaji dosyadan parca (parola) tasiyabilir; yalniz konum verilir.
            var konum = e.getLocation();
            throw hata("config.json gecerli JSON degil" + (konum == null ? "" : " (satir " + konum.getLineNr()
                    + ", sutun " + konum.getColumnNr() + ")") + ". Yol ve parolada \\ yerine \\\\ yazilir.");
        }
        nesne(kok, "config.json", Set.of("varsayilanHedef", "hedefler", "sinirlar", "hassasKolonlar",
                "hassasOlmayanKolonlar", "denetim"));

        Map<String, Hedef> hedefler = new LinkedHashMap<>();
        JsonNode hedefDugumu = kok.path("hedefler");
        if (!hedefDugumu.isObject() || hedefDugumu.isEmpty()) {
            throw hata("config.json: 'hedefler' bos");
        }
        hedefDugumu.properties().forEach(e -> {
            String ad = e.getKey().trim().toLowerCase(Locale.ROOT);
            hedefler.put(ad, hedef(ad, e.getValue()));
        });

        String varsayilan = metin(kok, "varsayilanHedef", hedefler.keySet().iterator().next(), "")
                .toLowerCase(Locale.ROOT);
        if (!hedefler.containsKey(varsayilan)) {
            throw hata("config.json: varsayilanHedef '" + varsayilan + "' hedefler icinde yok");
        }

        JsonNode s = kok.path("sinirlar");
        if (!s.isMissingNode()) {
            nesne(s, "sinirlar", Set.of("varsayilanSatir", "enFazlaSatir", "enFazlaKarakter", "enFazlaHucreKarakter",
                    "enFazlaSqlKarakter", "zamanAsimiSaniye", "baglantiZamanAsimiSaniye", "enFazlaPlanMaliyeti"));
        }
        JsonNode maliyet = s.path("enFazlaPlanMaliyeti");
        if (!maliyet.isMissingNode() && (!maliyet.isNumber() || maliyet.asDouble() < 0)) {
            throw hata("config.json: enFazlaPlanMaliyeti 0 veya daha buyuk bir sayi olmali");
        }
        int enFazlaSatir = sayi(s, "enFazlaSatir", 1000, 1, 100_000);
        Sinirlar sinirlar = new Sinirlar(
                Math.min(sayi(s, "varsayilanSatir", 100, 1, 100_000), enFazlaSatir), enFazlaSatir,
                sayi(s, "enFazlaKarakter", 40_000, 1_000, 5_000_000),
                sayi(s, "enFazlaHucreKarakter", 2_000, 10, 1_000_000),
                sayi(s, "enFazlaSqlKarakter", 20_000, 100, 1_000_000),
                sayi(s, "zamanAsimiSaniye", 30, 1, 3_600),
                sayi(s, "baglantiZamanAsimiSaniye", 10, 1, 300),
                maliyet.isMissingNode() ? 0 : maliyet.asDouble());

        if (kok.path("hassasKolonlar").isMissingNode()) {
            throw hata("config.json: 'hassasKolonlar' yok. Maskeleme istenmiyorsa bos liste ([]) yaz.");
        }
        List<Pattern> hassas = new ArrayList<>();
        for (String desen : liste(kok, "hassasKolonlar", List.of(), "")) {
            try {
                hassas.add(Pattern.compile(desen, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
            } catch (PatternSyntaxException e) {
                throw hata("config.json: hassasKolonlar icindeki regex gecersiz: " + desen);
            }
        }
        Set<String> haric = liste(kok, "hassasOlmayanKolonlar", List.of(), "").stream()
                .map(x -> x.toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());

        JsonNode denetim = kok.path("denetim");
        if (!denetim.isMissingNode()) {
            nesne(denetim, "denetim", Set.of("acik", "dosya"));
        }
        Path kayit = dosya.toAbsolutePath().getParent()
                .resolve(metin(denetim, "dosya", "gunluk/denetim.jsonl", "denetim."));
        return new Ayarlar(varsayilan, hedefler, sinirlar, hassas, haric,
                mantik(denetim, "acik", true, "denetim."), kayit.normalize());
    }

    public Hedef hedef(String istenen) {
        String ad = istenen == null || istenen.isBlank() ? varsayilanHedef : istenen.trim().toLowerCase(Locale.ROOT);
        Hedef hedef = hedefler.get(ad);
        if (hedef == null) {
            throw new SqlHatasi("BILINMEYEN_HEDEF",
                    "Bilinmeyen hedef: " + ad + ". Tanimli hedefler: " + hedefler.keySet());
        }
        if (!hedef.dolu()) {
            throw hata("'" + ad + "' hedefinin baglanti bilgileri bos. "
                    + "Kullanici config.json icinde adres, veritabani, kullanici ve parola alanlarini doldurmali.");
        }
        return hedef;
    }

    public boolean hassasMi(String kolon) {
        return kolon != null && !hassasOlmayanKolonlar.contains(kolon.toLowerCase(Locale.ROOT))
                && hassasKolonlar.stream().anyMatch(d -> d.matcher(kolon).find());
    }

    private static Hedef hedef(String ad, JsonNode d) {
        String yer = "hedefler." + ad + ".";
        nesne(d, "hedefler." + ad, Set.of("tur", "url", "adres", "port", "veritabani", "kullanici", "parola",
                "parolaOrtam", "sema", "izinliSemalar", "izinliTablolar", "yasakTablolar", "izinliFonksiyonlar",
                "disTablolar", "rol", "surucu", "ozellikler"));
        Tur tur = switch (metin(d, "tur", "", yer).toLowerCase(Locale.ROOT)) {
            case "postgresql", "postgre", "postgres" -> Tur.POSTGRESQL;
            case "sybase" -> Tur.SYBASE;
            default -> throw hata("config.json: " + yer + "tur 'postgresql' veya 'sybase' olmali");
        };
        JsonNode parolaDugumu = d.path("parola");
        if (!parolaDugumu.isMissingNode() && !parolaDugumu.isString()) {
            throw hata("config.json: " + yer + "parola tirnak icinde bir metin olmali");
        }
        String parola = parolaDugumu.isMissingNode() ? "" : parolaDugumu.asString();
        String ortam = metin(d, "parolaOrtam", "", yer);
        if (parola.isEmpty() && !ortam.isEmpty()) {
            parola = System.getenv().getOrDefault(ortam, "");
            if (parola.isEmpty()) {
                throw hata("config.json: " + yer + "parolaOrtam ile verilen ortam degiskeni tanimli degil: " + ortam);
            }
        }
        String sema = metin(d, "sema", tur == Tur.POSTGRESQL ? "public" : "dbo", yer);
        String surucu = metin(d, "surucu", "otomatik", yer).toLowerCase(Locale.ROOT);
        if (!Set.of("otomatik", "jconnect", "jtds").contains(surucu)) {
            throw hata("config.json: " + yer + "surucu 'otomatik', 'jconnect' veya 'jtds' olmali");
        }
        Map<String, String> ozellikler = new LinkedHashMap<>();
        JsonNode ozellikDugumu = d.path("ozellikler");
        if (!ozellikDugumu.isMissingNode()) {
            nesne(ozellikDugumu, yer + "ozellikler", null);
            ozellikDugumu.properties().forEach(e -> ozellikler.put(e.getKey(), e.getValue().asString()));
        }
        return new Hedef(ad, tur, metin(d, "url", "", yer), metin(d, "adres", "", yer),
                sayi(d, "port", tur == Tur.POSTGRESQL ? 5432 : 5000, 1, 65_535), metin(d, "veritabani", "", yer),
                metin(d, "kullanici", "", yer), parola, sema, liste(d, "izinliSemalar", List.of(sema), yer),
                liste(d, "izinliTablolar", List.of(), yer), liste(d, "yasakTablolar", List.of(), yer),
                liste(d, "izinliFonksiyonlar", List.of(), yer), mantik(d, "disTablolar", false, yer),
                metin(d, "rol", "otomatik", yer), surucu, ozellikler);
    }

    private static void nesne(JsonNode d, String yer, Set<String> izinli) {
        if (!d.isObject()) {
            throw hata("config.json: " + yer + " bir nesne ({...}) olmali");
        }
        if (izinli != null) {
            d.properties().forEach(e -> {
                if (!izinli.contains(e.getKey())) {
                    throw hata("config.json: " + yer + " icinde bilinmeyen ayar '" + e.getKey() + "'");
                }
            });
        }
    }

    private static String metin(JsonNode d, String ad, String varsayilan, String yer) {
        JsonNode n = d.path(ad);
        if (n.isMissingNode() || n.isNull()) {
            return varsayilan;
        }
        if (!n.isString()) {
            throw hata("config.json: " + yer + ad + " tirnak icinde bir metin olmali");
        }
        return n.asString().trim();
    }

    private static int sayi(JsonNode d, String ad, int varsayilan, int enAz, int enCok) {
        JsonNode n = d.path(ad);
        if (n.isMissingNode()) {
            return varsayilan;
        }
        if (!n.isInt() || n.asInt() < enAz || n.asInt() > enCok) {
            throw hata("config.json: " + ad + " " + enAz + " ile " + enCok + " arasinda bir tam sayi olmali");
        }
        return n.asInt();
    }

    private static boolean mantik(JsonNode d, String ad, boolean varsayilan, String yer) {
        JsonNode n = d.path(ad);
        if (n.isMissingNode()) {
            return varsayilan;
        }
        if (!n.isBoolean()) {
            throw hata("config.json: " + yer + ad + " true veya false olmali");
        }
        return n.asBoolean();
    }

    private static List<String> liste(JsonNode d, String ad, List<String> varsayilan, String yer) {
        JsonNode n = d.path(ad);
        if (n.isMissingNode()) {
            return varsayilan;
        }
        if (!n.isArray()) {
            throw hata("config.json: " + yer + ad + " bir liste ([...]) olmali");
        }
        List<String> sonuc = new ArrayList<>();
        for (JsonNode e : n) {
            if (!e.isString() || e.asString().isBlank()) {
                throw hata("config.json: " + yer + ad + " yalniz dolu metinler icermeli");
            }
            sonuc.add(e.asString().trim());
        }
        return List.copyOf(sonuc);
    }

    private static SqlHatasi hata(String mesaj) {
        return new SqlHatasi("AYAR_HATASI", mesaj);
    }
}
