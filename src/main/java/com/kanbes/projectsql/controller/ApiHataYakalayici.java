package com.kanbes.projectsql.controller;

import com.kanbes.projectsql.controller.dto.SqlIstekleri.HataYaniti;
import com.kanbes.projectsql.hata.SqlHatasi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;

/**
 * REST hatalarini {"kod","mesaj"} bicimine cevirir. Beklenmeyen hatanin ayrintisi (olasi veri veya baglanti
 * bilgisi) istemciye gitmez, yalniz sunucu gunlugune yazilir.
 */
@RestControllerAdvice
@ConditionalOnWebApplication
public class ApiHataYakalayici {

    private static final Logger LOG = LoggerFactory.getLogger(ApiHataYakalayici.class);

    @ExceptionHandler(SqlHatasi.class)
    public ResponseEntity<HataYaniti> sqlHatasi(SqlHatasi e) {
        return ResponseEntity.badRequest().body(new HataYaniti(e.kod(), e.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<HataYaniti> okunamadi(HttpMessageNotReadableException e) {
        if (e.getCause() instanceof UnrecognizedPropertyException u) {
            return ResponseEntity.badRequest().body(new HataYaniti("GECERSIZ_ALAN",
                    "Bilinmeyen alan: " + u.getPropertyName()));
        }
        return ResponseEntity.badRequest().body(new HataYaniti("GECERSIZ_ISTEK", "Govde gecerli JSON degil"));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<HataYaniti> yontem(HttpRequestMethodNotSupportedException e) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).header("Allow", "POST")
                .body(new HataYaniti("POST_GEREKLI", "Yalniz POST"));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<HataYaniti> tip(HttpMediaTypeNotSupportedException e) {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .body(new HataYaniti("JSON_GEREKLI", "Content-Type: application/json olmali"));
    }

    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public ResponseEntity<HataYaniti> yolYok(Exception e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new HataYaniti("YOL_YOK", "Boyle bir uc yok"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<HataYaniti> beklenmeyen(Exception e) {
        LOG.error("Beklenmeyen hata: {} @ {}", e.getClass().getName(),
                e.getStackTrace().length == 0 ? "?" : e.getStackTrace()[0]);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new HataYaniti("BEKLENMEYEN_HATA", e.getClass().getSimpleName()));
    }
}
