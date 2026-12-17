package com.kanbes.projectsql.controller;

import com.kanbes.projectsql.business.BaglantiServisi;
import org.springframework.web.bind.annotation.PutMapping;
import com.kanbes.projectsql.model.Baglanti;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication
public class BaglantiController {
    private final BaglantiServisi servis;


    public BaglantiController(BaglantiServisi servis) {
        this.servis = servis;
    }

    @GetMapping(value = "/", produces = "text/html;charset=UTF-8")
    public ClassPathResource sayfa() { return new ClassPathResource("ui/baglantilar.html"); }

    @GetMapping(value = "/baglantilar.js", produces = "text/javascript;charset=UTF-8")
    public ClassPathResource betik() { return new ClassPathResource("ui/baglantilar.js"); }

    @GetMapping(value = "/baglantilar.css", produces = "text/css;charset=UTF-8")
    public ClassPathResource stil() { return new ClassPathResource("ui/baglantilar.css"); }

    @GetMapping("/api/baglantilar")
    public Map<String, Object> liste() { return servis.liste(); }

    @PutMapping(value = "/api/baglantilar", consumes = "application/json")
    public Map<String, Object> guncelle(@RequestBody Baglanti bilgi) {
        servis.guncelle(bilgi);
        return liste();
    }

    @PostMapping(value = "/api/baglantilar", consumes = "application/json")
    public Map<String, Object> ekle(@RequestBody Baglanti bilgi) {
        servis.ekle(bilgi);
        return liste();
    }
}
