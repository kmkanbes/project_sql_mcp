package com.kanbes.projectsql.hata;

import com.kanbes.projectsql.hata.SqlHatasi;

/** Istemciye gosterilebilir hata: sabit bir kod ve parola/adres icermeyen bir mesaj. */
public class SqlHatasi extends RuntimeException {

    private final String kod;

    public SqlHatasi(String kod, String mesaj) {
        super(mesaj);
        this.kod = kod;
    }

    public String kod() {
        return kod;
    }
}
