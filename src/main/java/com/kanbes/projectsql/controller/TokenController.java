package com.kanbes.projectsql.controller;

import com.kanbes.projectsql.business.TokenServisi;
import com.kanbes.projectsql.controller.dto.SqlIstekleri.HataYaniti;
import java.io.IOException;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** Gecerli token ile yeni token uretir. Govde bos nesne ({}) olmalidir. */
@RestController
@ConditionalOnWebApplication
public class TokenController {

    private final TokenServisi tokenServisi;

    public TokenController(TokenServisi tokenServisi) {
        this.tokenServisi = tokenServisi;
    }

    @PostMapping(path = "/api/token/yenile", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> yenile(@RequestHeader("Authorization") String auth,
                                    @RequestBody Map<String, Object> govde) {
        if (govde == null || !govde.isEmpty()) {
            return ResponseEntity.badRequest().body(new HataYaniti("BOS_NESNE_GEREKLI", "Govde {} olmali"));
        }
        try {
            if (!tokenServisi.yetkili(auth, true)) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new HataYaniti("YETKISIZ", "Gecersiz token"));
            }
            return ResponseEntity.ok(Map.of("yenilendi", true));
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new HataYaniti("TOKEN_DOSYASI", "Token dosyasi okunamadi"));
        }
    }
}
