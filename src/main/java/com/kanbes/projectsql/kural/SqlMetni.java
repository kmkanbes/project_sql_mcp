package com.kanbes.projectsql.kural;

import com.kanbes.projectsql.hata.SqlHatasi;

import com.kanbes.projectsql.model.Ayarlar.Tur;
import java.util.ArrayList;
import java.util.List;

/**
 * SQL'i veritabaninin sozcuk kurallariyla (tirnak, dolar tirnak, ic ice yorum, koseli parantez) parcalara ayirir.
 * Yorumlar atilir ve veritabanina {@link #temiz} gonderilir: yorumun nerede bittigi konusunda sunucuyla
 * aramizda fark olusamaz. Belirsiz her yazim reddedilir.
 */
public record SqlMetni(String temiz, List<Parca> parcalar, Tur tur) {

    public enum Cins { AD, TIRNAKLI_AD, METIN, SAYI, ISARET }

    /** deger: AD icin kucuk harf, TIRNAKLI_AD icin tirnaksiz hali. ham: kaynaktaki yazim. */
    public record Parca(Cins cins, String deger, String ham) {

        boolean kelime(String... kelimeler) {
            if (cins == Cins.AD) {
                for (String k : kelimeler) {
                    if (deger.equals(k)) {
                        return true;
                    }
                }
            }
            return false;
        }

        boolean isaret(String i) {
            return cins == Cins.ISARET && deger.equals(i);
        }

        boolean ad() {
            return cins == Cins.AD || cins == Cins.TIRNAKLI_AD;
        }
    }

    private static final Parca YOK = new Parca(Cins.ISARET, "", "");

    Parca al(int i) {
        return i >= 0 && i < parcalar.size() ? parcalar.get(i) : YOK;
    }

    /** Denetim kaydi icin: metin ve sayi sabitleri '?' olur, yorumlar zaten yoktur. */
    public String maskeli() {
        StringBuilder s = new StringBuilder();
        for (Parca p : parcalar) {
            // Sybase'de "..." ayara gore metin sabiti olabilir
            boolean sabit = p.cins == Cins.METIN || p.cins == Cins.SAYI || (tur == Tur.SYBASE && p.ham.startsWith("\""));
            s.append(sabit ? "?" : p.ham).append(' ');
        }
        return s.toString().trim();
    }

    public static SqlMetni ayir(String sql, Tur tur) {
        boolean pg = tur == Tur.POSTGRESQL;
        List<Parca> parcalar = new ArrayList<>();
        StringBuilder temiz = new StringBuilder(sql.length());
        boolean oncekiKacisli = false;
        int n = sql.length();
        int i = 0;
        while (i < n) {
            char c = sql.charAt(i);
            char s = i + 1 < n ? sql.charAt(i + 1) : '\0';
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\f' || c == 0x0B) {
                temiz.append(c);
                i++;
                continue;
            }
            if (c < ' ' || c == 0x7F) {
                throw yazim("SQL icinde kontrol karakteri var");
            }
            if (c == '-' && s == '-') {
                while (i < n && sql.charAt(i) != '\n' && sql.charAt(i) != '\r') {
                    i++;
                }
                temiz.append(' ');
                continue;
            }
            if (c == '/' && s == '*') {
                i = yorumSonu(sql, i, pg);
                temiz.append(' ');
                continue;
            }
            if (!pg && c == '/' && s == '/') {
                throw yazim("Sybase hedefinde cift bolu yorumu desteklenmiyor; -- kullan");
            }

            int bas = i;
            Parca parca;
            boolean kacisli = false;
            if (c == '\'' || (pg && s == '\'' && "eEbBxXnN".indexOf(c) >= 0)) {
                kacisli = c == 'e' || c == 'E';
                if (oncekiKacisli) {
                    throw yazim("E'...' metninin hemen ardindan baska bir metin gelemez");
                }
                i = tirnakSonu(sql, c == '\'' ? i : i + 1, '\'', kacisli);
                parca = new Parca(Cins.METIN, "", sql.substring(bas, i));
            } else if (pg && (c == 'u' || c == 'U') && s == '&' && i + 2 < n && "'\"".indexOf(sql.charAt(i + 2)) >= 0) {
                throw yazim("U&'...' yazimi desteklenmiyor");
            } else if (c == '"') {
                i = tirnakSonu(sql, i, '"', false);
                parca = new Parca(Cins.TIRNAKLI_AD, sql.substring(bas + 1, i - 1).replace("\"\"", "\""),
                        sql.substring(bas, i));
            } else if (!pg && c == '[') {
                int son = sql.indexOf(']', i);
                if (son < 0 || (son + 1 < n && sql.charAt(son + 1) == ']')) {
                    throw yazim("Koseli parantezli ad kapanmiyor");
                }
                i = son + 1;
                parca = new Parca(Cins.TIRNAKLI_AD, sql.substring(bas + 1, son), sql.substring(bas, i));
            } else if (pg && c == '$') {
                i = dolarSonu(sql, i);
                parca = new Parca(Cins.METIN, "", sql.substring(bas, i));
            } else if (adBasi(c, pg)) {
                while (i < n && (adBasi(sql.charAt(i), pg) || rakam(sql.charAt(i)) || sql.charAt(i) == '$')) {
                    i++;
                }
                parca = new Parca(Cins.AD, kucuk(sql.substring(bas, i)), sql.substring(bas, i));
            } else if (rakam(c) || (c == '.' && rakam(s))) {
                i = sayiSonu(sql, i);
                parca = new Parca(Cins.SAYI, "", sql.substring(bas, i));
            } else if (c == '{' || c == '}') {
                throw yazim("{ } (JDBC kacis yazimi) kullanilamaz");
            } else {
                i++;
                parca = new Parca(Cins.ISARET, String.valueOf(c), String.valueOf(c));
            }
            oncekiKacisli = kacisli;
            parcalar.add(parca);
            temiz.append(parca.ham);
        }
        // Sondaki noktali virgul serbesttir
        while (!parcalar.isEmpty() && parcalar.getLast().isaret(";")) {
            parcalar.removeLast();
            temiz.setLength(temiz.lastIndexOf(";"));
        }
        return new SqlMetni(temiz.toString().trim(), List.copyOf(parcalar), tur);
    }

    private static int yorumSonu(String sql, int i, boolean icIce) {
        int derinlik = 0;
        while (i < sql.length()) {
            if (sql.startsWith("/*", i)) {
                if (derinlik > 0 && !icIce) {
                    throw yazim("Ic ice yorum kullanilamaz");
                }
                derinlik++;
                i += 2;
            } else if (sql.startsWith("*/", i)) {
                derinlik--;
                i += 2;
                if (derinlik == 0) {
                    return i;
                }
            } else {
                i++;
            }
        }
        throw yazim("Yorum kapanmiyor");
    }

    private static int tirnakSonu(String sql, int i, char tirnak, boolean kacisli) {
        int n = sql.length();
        i++;
        while (i < n) {
            char c = sql.charAt(i);
            if (kacisli && c == '\\') {
                i += 2;
            } else if (c == tirnak) {
                if (i + 1 < n && sql.charAt(i + 1) == tirnak) {
                    i += 2;
                } else {
                    return i + 1;
                }
            } else {
                i++;
            }
        }
        throw yazim("Tirnak kapanmiyor");
    }

    private static int dolarSonu(String sql, int i) {
        int son = i + 1;
        while (son < sql.length() && (adBasi(sql.charAt(son), true) || (son > i + 1 && rakam(sql.charAt(son))))) {
            son++;
        }
        if (son >= sql.length() || sql.charAt(son) != '$') {
            throw yazim("Parametre ($1) kullanilamaz; degeri dogrudan yaz");
        }
        String etiket = sql.substring(i, son + 1);
        int kapanis = sql.indexOf(etiket, son + 1);
        if (kapanis < 0) {
            throw yazim("Dolar tirnagi kapanmiyor");
        }
        return kapanis + etiket.length();
    }

    private static int sayiSonu(String sql, int i) {
        int n = sql.length();
        while (i < n && (rakam(sql.charAt(i)) || sql.charAt(i) == '_')) {
            i++;
        }
        if (i < n && sql.charAt(i) == '.') {
            i++;
            while (i < n && rakam(sql.charAt(i))) {
                i++;
            }
        }
        if (i < n && (sql.charAt(i) == 'e' || sql.charAt(i) == 'E')) {
            int j = i + 1;
            if (j < n && (sql.charAt(j) == '+' || sql.charAt(j) == '-')) {
                j++;
            }
            if (j < n && rakam(sql.charAt(j))) {
                while (j < n && rakam(sql.charAt(j))) {
                    j++;
                }
                i = j;
            }
        }
        return i;
    }

    private static boolean adBasi(char c, boolean pg) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_' || c >= 0x80
                || (!pg && (c == '@' || c == '#'));
    }

    private static boolean rakam(char c) {
        return c >= '0' && c <= '9';
    }

    /** Yalniz ASCII: Turkce I/i kurallari veya Unicode harfler anahtar sozcuk uretemesin. */
    private static String kucuk(String s) {
        StringBuilder b = new StringBuilder(s);
        for (int i = 0; i < b.length(); i++) {
            char c = b.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                b.setCharAt(i, (char) (c + 32));
            }
        }
        return b.toString();
    }

    private static SqlHatasi yazim(String mesaj) {
        return new SqlHatasi("SQL_YAZIMI", mesaj);
    }
}
