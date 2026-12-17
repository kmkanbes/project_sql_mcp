package com.kanbes.projectsql.controller;

import com.kanbes.projectsql.mcp.DurumsuzMcpTasiyici;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Durumsuz Streamable HTTP MCP ucu. Her JSON-RPC istegi kendi basina islenir; oturum tutulmaz. */
@RestController
@ConditionalOnWebApplication
public class McpController {

    private final DurumsuzMcpTasiyici tasiyici;
    private final McpJsonMapper json;

    public McpController(DurumsuzMcpTasiyici tasiyici, McpJsonMapper json) {
        this.tasiyici = tasiyici;
        this.json = json;
    }

    @PostMapping(path = "/mcp", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> mcp(@RequestBody String govde) throws IOException {
        var mesaj = McpSchema.deserializeJsonRpcMessage(json, govde);
        if (mesaj instanceof McpSchema.JSONRPCRequest istek) {
            var cevap = tasiyici.isleyici().handleRequest(McpTransportContext.EMPTY, istek).block();
            return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(json.writeValueAsString(cevap));
        }
        if (mesaj instanceof McpSchema.JSONRPCNotification bildirim) {
            tasiyici.isleyici().handleNotification(McpTransportContext.EMPTY, bildirim).block();
            return ResponseEntity.accepted().build();
        }
        return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON).body("{\"kod\":\"GECERSIZ_MCP\"}");
    }
}
