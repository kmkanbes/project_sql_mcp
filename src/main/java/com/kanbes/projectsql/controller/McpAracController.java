package com.kanbes.projectsql.controller;

import com.kanbes.projectsql.mcp.McpAraclari;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.web.bind.annotation.*;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/mcp-araclari")
public class McpAracController {
    private final McpAraclari araclar;

    public McpAracController(McpAraclari araclar) { this.araclar = araclar; }

    public record Secim(String ad, Boolean acik) {}

    @GetMapping
    public List<McpAraclari.Durum> liste() { return araclar.durum(); }

    @PostMapping(consumes = "application/json")
    public List<McpAraclari.Durum> ayarla(@RequestBody Secim secim) {
        araclar.ayarla(secim.ad(), secim.acik());
        return liste();
    }
}
