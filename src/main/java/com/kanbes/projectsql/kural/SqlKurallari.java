package com.kanbes.projectsql.kural;

import com.kanbes.projectsql.hata.SqlHatasi;

import com.kanbes.projectsql.model.Ayarlar.Hedef;
import com.kanbes.projectsql.model.Ayarlar.Tur;
import com.kanbes.projectsql.kural.SqlMetni.Cins;
import com.kanbes.projectsql.kural.SqlMetni.Parca;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Sorgu calismadan uygulanan kurallar. Sybase'de tablo karari da buradadir; PostgreSQL'de sunucunun cozumlemesinden gelir. */
public final class SqlKurallari {

    /** Fonksiyon cagrisi; sema yazilmamissa bos. */
    public record Cagri(String sema, String ad) {
        public String tam() {
            return sema.isEmpty() ? ad : sema + "." + ad;
        }
    }

    /** Sybase tablo basvurusu; yazilmamis alan bos. */
    public record Tablo(String veritabani, String sahip, String ad, String ham) {
    }

    /** T-SQL'de ifadeler ; olmadan arka arkaya yazilabilir; bu sozcukler sorgunun hicbir yerinde (tirnaksiz) gecemez. */
    private static final Set<String> SYBASE_YASAK = Set.of("insert", "update", "delete", "merge", "into", "create",
            "drop", "alter", "truncate", "grant", "revoke", "deny", "exec", "execute", "call", "declare", "set", "setuser",
            "use", "begin", "commit", "rollback", "save", "savepoint", "prepare", "lock", "waitfor", "kill", "shutdown",
            "dbcc", "dump", "load", "unload", "disk", "mount", "unmount", "quiesce", "reconfigure", "checkpoint", "reorg",
            "print", "raiserror", "goto", "if", "while", "return", "open", "close", "fetch", "deallocate", "readtext",
            "writetext", "updatetext", "trigger", "procedure", "proc", "tran", "transaction");

    private static final Map<String, Set<String>> SYBASE_YASAK_IKILI = Map.of(
            "online", Set.of("database"), "install", Set.of("java"), "remove", Set.of("java", "external"),
            "transfer", Set.of("table"), "backup", Set.of("database", "transaction"), "restore", Set.of("database"),
            "start", Set.of("database", "engine", "java", "external", "event", "synchronization"),
            "stop", Set.of("database", "engine", "server", "java", "external"), "comment", Set.of("on"),
            "validate", Set.of("table", "database", "index"));

    /** Sybase'de izinli yerlesik fonksiyonlar; digerleri application.yml izinli-fonksiyonlar ile acilir. */
    private static final Set<String> SYBASE_FONKSIYONLARI = Set.of(
            "count", "count_big", "sum", "avg", "min", "max", "stddev", "stdev", "stddev_pop", "stddev_samp", "variance",
            "var", "var_pop", "var_samp", "list", "abs", "acos", "asin", "atan", "atan2", "atn2", "ceiling", "ceil", "cos",
            "cot", "degrees", "exp", "floor", "log", "log10", "mod", "pi", "power", "radians", "rand", "round", "sign",
            "sin", "sqrt", "square", "tan", "ascii", "char", "nchar", "char_length", "character_length", "charindex",
            "datalength", "difference", "left", "right", "len", "length", "lower", "upper", "lcase", "ucase", "ltrim",
            "rtrim", "trim", "patindex", "replicate", "repeat", "replace", "reverse", "soundex", "space", "str",
            "str_replace", "string", "stuff", "substring", "substr", "locate", "insertstr", "cast", "convert", "coalesce",
            "isnull", "nullif", "ifnull", "inttohex", "hextoint", "biginttohex", "hextobigint", "isnumeric", "isdate",
            "getdate", "getutcdate", "current_date", "current_time", "dateadd", "datediff", "datename", "datepart",
            "dateformat", "date", "time", "datetime", "day", "month", "year", "hour", "minute", "second", "quarter",
            "weekday", "today", "now", "days", "weeks", "months", "years", "row_number", "rank", "dense_rank",
            "percent_rank", "cume_dist", "ntile", "lag", "lead", "first_value", "last_value", "grouping", "greatest",
            "least");

    /** Ardindan parantez gelebilen ama fonksiyon olmayan sozcukler (Sybase). */
    private static final Set<String> SYBASE_PARANTEZLI = Set.of("in", "exists", "and", "or", "not", "select", "from",
            "where", "on", "when", "then", "else", "case", "union", "all", "any", "some", "by", "join", "as", "like",
            "between", "having", "over", "except", "intersect", "distinct", "top", "is", "escape", "end", "varchar",
            "nvarchar", "unichar", "univarchar", "binary", "varbinary", "numeric", "decimal", "dec", "float",
            "bigdatetime", "bigtime", "index");

    /** Takma ad olamayacak sozcukler; "ad(kolon, ...)" listesi fonksiyon cagrisindan bunlarla ayrilir. */
    private static final Set<String> SOZDIZIMI = Set.of("select", "distinct", "all", "any", "some", "where", "and", "or",
            "not", "on", "having", "by", "when", "then", "else", "case", "between", "like", "ilike", "similar", "in", "is",
            "limit", "offset", "union", "except", "intersect", "using", "over", "filter", "within", "values", "exists",
            "partition", "join", "from", "lateral", "order", "group", "window", "escape", "collate", "with", "recursive",
            "top", "fetch", "array", "row", "rows", "interval", "grouping", "sets", "rollup", "cube", "to", "as", "end");

    private SqlKurallari() {
    }

    public static void ortak(SqlMetni m) {
        if (m.parcalar().isEmpty()) {
            throw new SqlHatasi("SQL_YAZIMI", "SQL bos olamaz");
        }
        int derinlik = 0;
        int ilk = -1;
        for (int i = 0; i < m.parcalar().size(); i++) {
            Parca p = m.al(i);
            if (p.isaret(";")) {
                throw new SqlHatasi("TEK_IFADE", "Tek seferde yalniz bir SQL ifadesi calistirilabilir");
            }
            if (p.isaret("(")) {
                derinlik++;
            } else if (p.isaret(")")) {
                if (--derinlik < 0) {
                    throw new SqlHatasi("SQL_YAZIMI", "Parantezler eslesmiyor");
                }
            } else if (ilk < 0) {
                ilk = i;
            }
        }
        if (derinlik != 0) {
            throw new SqlHatasi("SQL_YAZIMI", "Parantezler eslesmiyor");
        }
        if (!m.al(ilk).kelime("select", "with")) {
            throw new SqlHatasi("YALNIZ_SELECT", "Yalniz SELECT veya WITH ... SELECT calistirilabilir");
        }
        for (int i = 0; i < m.parcalar().size(); i++) {
            Parca p = m.al(i);
            Parca once = m.al(i - 1);
            Parca sonra = m.al(i + 1);
            if (p.cins() != Cins.AD || once.isaret(".")) {
                continue;
            }
            boolean yasak;
            if (m.tur() == Tur.SYBASE) {
                if (p.deger().startsWith("#") || (p.deger().startsWith("@") && !p.deger().startsWith("@@"))) {
                    throw new SqlHatasi("YAZMA_YASAK", "Degisken (@) ve gecici tablo (#) kullanilamaz: " + p.ham());
                }
                yasak = SYBASE_YASAK.contains(p.deger())
                        || SYBASE_YASAK_IKILI.getOrDefault(p.deger(), Set.of()).contains(sonra.deger());
            } else {
                if (p.kelime("for") && sonra.kelime("update", "share", "no", "key")) {
                    throw new SqlHatasi("KILIT_YASAK", "FOR UPDATE / FOR SHARE satir kilitler; kullanilamaz");
                }
                yasak = p.kelime("into", "insert", "update", "delete", "merge", "drop", "truncate",
                        "alter", "create", "grant", "revoke", "execute", "call", "copy", "do");
            }
            if (yasak) {
                throw new SqlHatasi("YAZMA_YASAK", "Yazma veya yonetim komutu iceren SQL reddedildi: " + p.ham()
                        + ". Bu bir kolon adiysa cift tirnak icinde yaz.");
            }
        }
        if (m.al(ilk).kelime("with")) {
            int seviye = 0;
            for (int i = ilk + 1; i < m.parcalar().size(); i++) {
                Parca p = m.al(i);
                if (p.isaret("(")) seviye++;
                if (p.isaret(")")) seviye--;
                if (seviye == 0 && p.kelime("select")) return;
            }
            throw new SqlHatasi("YALNIZ_SELECT", "WITH sonrasinda ana sorgu SELECT olmali");
        }
    }

    public static List<Cagri> cagrilar(SqlMetni m) {
        List<Cagri> sonuc = new ArrayList<>();
        for (int i = 0; i < m.parcalar().size(); i++) {
            if (m.al(i).ad() && m.al(i + 1).isaret("(") && !(m.tur() == Tur.SYBASE && tabloIpucu(m, i + 2))) {
                sonuc.add(cagri(m, i));
            }
        }
        return sonuc;
    }

    /** Sybase: tablo (index ix1), tablo (parallel 2) */
    private static boolean tabloIpucu(SqlMetni m, int i) {
        return m.al(i).kelime("index", "prefetch", "lru", "mru", "parallel")
                && (m.al(i + 1).ad() || m.al(i + 1).cins() == Cins.SAYI || m.al(i + 1).isaret(")"));
    }

    /** PostgreSQL "satir.f" yazimini f(satir) sayabilir; parantezsiz noktali adlar bu yuzden ayrica denetlenir. */
    public static List<String> noktaliAdlar(SqlMetni m) {
        List<String> sonuc = new ArrayList<>();
        for (int i = 1; i < m.parcalar().size(); i++) {
            if (m.al(i).ad() && m.al(i - 1).isaret(".") && !m.al(i + 1).isaret("(")) {
                sonuc.add(m.al(i).deger());
            }
        }
        return sonuc;
    }

    private static Cagri cagri(SqlMetni m, int i) {
        boolean nitelikli = m.al(i - 1).isaret(".") && m.al(i - 2).ad();
        return new Cagri(nitelikli ? m.al(i - 2).deger() : "", m.al(i).deger());
    }

    public static boolean fonksiyonIzinli(Hedef hedef, String ad) {
        return hedef.izinliFonksiyonlar().stream().anyMatch(ad::equalsIgnoreCase);
    }

    public static SqlHatasi fonksiyonHatasi(String ad, String neden) {
        return new SqlHatasi("FONKSIYON_YASAK", "'" + ad + "' fonksiyonu kullanilamaz: " + neden
                + ". Guvenliyse kullanici application.yml izinli-fonksiyonlar listesine ekleyebilir.");
    }

    public static void sybaseFonksiyonlari(SqlMetni m, Hedef hedef) {
        for (Cagri c : cagrilar(m)) {
            String ad = c.ad().toLowerCase(Locale.ROOT);
            boolean yerlesik = c.sema().isEmpty()
                    && (SYBASE_FONKSIYONLARI.contains(ad) || SYBASE_PARANTEZLI.contains(ad));
            if (!yerlesik && !fonksiyonIzinli(hedef, c.tam())) {
                throw fonksiyonHatasi(c.tam(), "izinli yerlesik fonksiyonlar arasinda degil");
            }
        }
    }

    private static final class Duzey {
        boolean from;
        boolean bekler;
        boolean yeni = true;
    }

    /**
     * Sybase: FROM/JOIN altindaki butun tablolari cikarir. Beklenen yerde taninmayan bir sey varsa reddeder;
     * boylece kacirilan bir tablo izinsiz okunamaz.
     */
    public static List<Tablo> sybaseTablolari(SqlMetni m) {
        List<Tablo> sonuc = new ArrayList<>();
        Deque<Duzey> yigin = new ArrayDeque<>();
        yigin.push(new Duzey());
        Set<String> cteler = new HashSet<>();
        String bekleyenCte = null;
        boolean withIle = m.al(0).kelime("with");
        boolean anaSorgu = false;

        for (int i = 0; i < m.parcalar().size(); i++) {
            Parca p = m.al(i);
            Duzey d = yigin.peek();
            boolean yeni = d.yeni;
            d.yeni = false;

            // WITH ad AS ( ... ): ad, ancak govdesi kapandiktan sonra CTE sayilir; oncesinde gercek tablodur.
            if (withIle && !anaSorgu && yigin.size() == 1) {
                if (p.kelime("select")) {
                    anaSorgu = true;
                } else if (p.ad() && m.al(i + 1).kelime("as") && m.al(i + 2).isaret("(")) {
                    bekleyenCte = p.deger().toLowerCase(Locale.ROOT);
                }
            }

            if (p.isaret("(")) {
                Duzey alt = new Duzey();
                alt.from = d.bekler;
                alt.bekler = d.bekler;
                d.bekler = false;
                yigin.push(alt);
            } else if (p.isaret(")")) {
                if (d.bekler) {
                    throw tabloAnlasilmadi();
                }
                yigin.pop();
                if (bekleyenCte != null && yigin.size() == 1) {
                    cteler.add(bekleyenCte);
                    bekleyenCte = null;
                }
            } else if (d.bekler) {
                if (p.kelime("select") && yeni) {
                    d.bekler = false;
                    d.from = false;
                    continue;
                }
                if (!p.ad() || p.kelime("lateral", "table", "only", "openstring", "openxml", "unnest", "select", "with")) {
                    throw tabloAnlasilmadi();
                }
                List<String> adlar = new ArrayList<>(List.of(p.deger()));
                StringBuilder ham = new StringBuilder(p.ham());
                while (m.al(i + 1).isaret(".")) {
                    i++;
                    ham.append('.');
                    if (m.al(i + 1).isaret(".")) {
                        adlar.add("");
                    } else if (m.al(i + 1).ad()) {
                        i++;
                        adlar.add(m.al(i).deger());
                        ham.append(m.al(i).ham());
                    } else {
                        throw tabloAnlasilmadi();
                    }
                }
                if (adlar.size() > 3) {
                    throw new SqlHatasi("TABLO_YASAK", "Uzak sunucu tablosu kullanilamaz: " + ham);
                }
                if (m.al(i + 1).isaret("(") && !tabloIpucu(m, i + 2)) {
                    throw new SqlHatasi("TABLO_YASAK", "FROM icinde fonksiyon/prosedur cagrilamaz: " + ham);
                }
                d.bekler = false;
                int son = adlar.size() - 1;
                if (son > 0 || !cteler.contains(adlar.getFirst().toLowerCase(Locale.ROOT))) {
                    sonuc.add(new Tablo(son > 1 ? adlar.getFirst() : "", son > 0 ? adlar.get(son - 1) : "",
                            adlar.get(son), ham.toString()));
                }
            } else if (p.isaret(",") && d.from) {
                d.bekler = true;
            } else if (!m.al(i - 1).isaret(".")) {
                if (p.kelime("from", "join", "apply")) {
                    d.from = true;
                    d.bekler = true;
                } else if (p.kelime("where", "group", "having", "order", "union", "except", "intersect", "select", "for",
                        "compute", "plan")) {
                    d.from = false;
                }
            }
        }
        if (yigin.peek().bekler) {
            throw tabloAnlasilmadi();
        }
        return sonuc;
    }

    private static SqlHatasi tabloAnlasilmadi() {
        return new SqlHatasi("TABLO_ANLASILMADI", "FROM/JOIN altindaki tablo adi cozumlenemedi; sorguyu sadelestir");
    }

    /**
     * Hassas kolon yalniz dogrudan (SELECT * ile) gelip maskelenebilir. Adiyla kullanilirsa deger bir ifade, filtre
     * veya siralama uzerinden sizabilir; kolonun adini gizleyebilecek yazimlar da bu tablolarda reddedilir.
     */
    public static void hassas(SqlMetni m, Predicate<String> hassasKolon) {
        boolean yildiz = false;
        boolean kume = false;
        for (int i = 0; i < m.parcalar().size(); i++) {
            Parca p = m.al(i);
            Parca once = m.al(i - 1);
            Parca sonra = m.al(i + 1);
            if (p.ad() && !sonra.isaret("(") && hassasKolon.test(p.deger())) {
                throw new SqlHatasi("HASSAS_KOLON", "'" + p.deger()
                        + "' hassas kolon; sorguda adiyla kullanilamaz. Bu kolonu sorgudan cikar.");
            }
            yildiz |= p.kelime("table") || (p.isaret("*") && (once.isaret(".") || once.isaret(",")
                    || once.kelime("select", "distinct", "all") || sonra.kelime("from") || sonra.isaret(",")));
            kume |= p.kelime("union", "except", "intersect");
            if (kolonListesi(m, i)) {
                throw new SqlHatasi("HASSAS_KOLON", "Sorgudaki tablolardan biri hassas kolon iceriyor; "
                        + "takma_ad(kolon, ...) listesi kullanilamaz");
            }
        }
        if (yildiz && kume) {
            throw new SqlHatasi("HASSAS_KOLON", "Sorgudaki tablolardan biri hassas kolon iceriyor; "
                    + "UNION/EXCEPT/INTERSECT ile birlikte * yerine kolon adlarini yaz");
        }
    }

    /** "x(a, b)": tablo takma adina veya CTE'ye verilen kolon listesi mi, yoksa fonksiyon cagrisi mi? */
    private static boolean kolonListesi(SqlMetni m, int i) {
        Parca ad = m.al(i);
        if (!ad.ad() || !m.al(i + 1).isaret("(") || (ad.cins() == Cins.AD && SOZDIZIMI.contains(ad.deger()))) {
            return false;
        }
        int j = i + 2;
        while (m.al(j).ad() && m.al(j + 1).isaret(",")) {
            j += 2;
        }
        if (!m.al(j).ad() || !m.al(j + 1).isaret(")")) {
            return false;
        }
        Parca once = m.al(i - 1);
        boolean takmaAd = once.cins() == Cins.TIRNAKLI_AD || once.isaret(")") || once.kelime("as")
                || (once.cins() == Cins.AD && !SOZDIZIMI.contains(once.deger()));
        boolean cte = m.al(j + 2).kelime("as")
                && (m.al(j + 3).isaret("(") || m.al(j + 3).kelime("materialized", "not"));
        return takmaAd || cte;
    }

    /** yasakTablolar, izinliSemalar, izinliTablolar. Engel yoksa null. */
    public static String tabloEngeli(Hedef hedef, String sema, String tablo) {
        if (listede(hedef.yasakTablolar(), sema, tablo)) {
            return "yasakTablolar listesinde";
        }
        if (hedef.izinliSemalar().stream().noneMatch(sema::equalsIgnoreCase)) {
            return "'" + sema + "' semasi izinli degil (izinli: " + hedef.izinliSemalar() + ")";
        }
        if (!hedef.izinliTablolar().isEmpty() && !listede(hedef.izinliTablolar(), sema, tablo)) {
            return "izinliTablolar listesinde yok";
        }
        return null;
    }

    public static SqlHatasi tabloHatasi(String tablo, String neden) {
        return new SqlHatasi("TABLO_YASAK", "'" + tablo + "' okunamaz: " + neden);
    }

    /** Desen "tablo" veya "sema.tablo"; * joker. */
    public static boolean listede(List<String> desenler, String sema, String tablo) {
        return desenler.stream().anyMatch(desen -> {
            String regex = Arrays.stream(desen.split("\\*", -1)).map(Pattern::quote).collect(Collectors.joining(".*"));
            return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
                    .matcher(desen.contains(".") ? sema + "." + tablo : tablo).matches();
        });
    }
}
