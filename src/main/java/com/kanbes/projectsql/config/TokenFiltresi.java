package com.kanbes.projectsql.config;

import com.kanbes.projectsql.business.TokenServisi;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Butun HTTP isteklerinde: tarayicidan gelen (Origin basligi olan) istek reddedilir, Bearer token zorunludur,
 * govde 1 MB'i gecemez. Token dosyasi yoksa ilk acilista olusturulur.
 */
@Component
@ConditionalOnWebApplication
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TokenFiltresi extends OncePerRequestFilter {

    public static final long EN_FAZLA_GOVDE = 1024 * 1024;
    private static final Logger LOG = LoggerFactory.getLogger(TokenFiltresi.class);

    private final TokenServisi tokenServisi;

    public TokenFiltresi(TokenServisi tokenServisi) throws IOException {
        this.tokenServisi = tokenServisi;
        tokenServisi.okuVeyaOlustur();
        LOG.info("HTTP token dosyasi: {}", tokenServisi.dosya());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest istek, HttpServletResponse yanit, FilterChain zincir)
            throws ServletException, IOException {
        yanit.setHeader("Cache-Control", "no-store");
        if (istek.getHeader("Origin") != null) {
            hata(yanit, 403, "ORIGIN_RED");
            return;
        }
        try {
            if (!tokenServisi.yetkili(istek.getHeader("Authorization"), false)) {
                yanit.setHeader("WWW-Authenticate", "Bearer");
                hata(yanit, 401, "YETKISIZ");
                return;
            }
        } catch (IOException e) {
            hata(yanit, 503, "TOKEN_DOSYASI");
            return;
        }
        if (istek.getContentLengthLong() > EN_FAZLA_GOVDE) {
            hata(yanit, 413, "ISTEK_BUYUK");
            return;
        }
        zincir.doFilter(istek, yanit);
    }

    private static void hata(HttpServletResponse yanit, int durum, String kod) throws IOException {
        yanit.setStatus(durum);
        yanit.setContentType("application/json;charset=UTF-8");
        yanit.getOutputStream().write(("{\"kod\":\"" + kod + "\"}").getBytes(StandardCharsets.UTF_8));
    }
}
