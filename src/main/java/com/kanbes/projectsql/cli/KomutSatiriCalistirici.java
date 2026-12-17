package com.kanbes.projectsql.cli;

import com.kanbes.projectsql.business.SqlSorguServisi;
import com.kanbes.projectsql.business.TokenServisi;
import com.kanbes.projectsql.hata.SqlHatasi;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.stereotype.Component;

/** --kontrol, --token-olustur ve --token-yenile komutlari. HTTP ve stdio modlarinda hicbir sey yapmaz. */
@Component
public class KomutSatiriCalistirici implements ApplicationRunner, ExitCodeGenerator {

    private final CalismaModu.Mod mod;
    private final String kontrolHedefi;
    private final SqlSorguServisi sorgu;
    private final TokenServisi token;
    private int cikisKodu;

    public KomutSatiriCalistirici(@Value("${calisma.mod:HTTP}") CalismaModu.Mod mod,
                                  @Value("${calisma.kontrol-hedefi:}") String kontrolHedefi,
                                  SqlSorguServisi sorgu, TokenServisi token) {
        this.mod = mod;
        this.kontrolHedefi = kontrolHedefi;
        this.sorgu = sorgu;
        this.token = token;
    }

    @Override
    public void run(ApplicationArguments args) {
        switch (mod) {
            case KONTROL -> kontrol();
            case TOKEN_OLUSTUR, TOKEN_YENILE -> token();
            default -> {
                // HTTP ve STDIO kendi bilesenlerinde calisir
            }
        }
    }

    /** MCP istemcisi olmadan baglantiyi dener. Adres iceren ayrinti yalniz gunlukte (stderr) gorunur. */
    private void kontrol() {
        try {
            sorgu.baglantiKontrol(kontrolHedefi).forEach((k, v) -> System.out.println(k + ": " + v));
        } catch (SqlHatasi e) {
            System.err.println(e.kod() + ": " + e.getMessage());
            cikisKodu = 1;
        }
    }

    private void token() {
        try {
            if (mod == CalismaModu.Mod.TOKEN_YENILE) {
                token.yenile();
            } else {
                token.okuVeyaOlustur();
            }
            System.out.println("Token dosyasi: " + token.dosya());
        } catch (IOException | SecurityException | UnsupportedOperationException e) {
            System.err.println("project-sql-token.txt ve dosya izinlerini kontrol edin.");
            cikisKodu = 2;
        }
    }

    @Override
    public int getExitCode() {
        return cikisKodu;
    }
}
