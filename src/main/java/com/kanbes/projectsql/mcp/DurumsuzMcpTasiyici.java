package com.kanbes.projectsql.mcp;

import io.modelcontextprotocol.server.McpStatelessServerHandler;
import io.modelcontextprotocol.spec.McpStatelessServerTransport;
import reactor.core.publisher.Mono;

/** MCP SDK'nin durumsuz tasiyicisi; HTTP istegini Spring controller alir, isleyiciye bu nesne uzerinden verir. */
public class DurumsuzMcpTasiyici implements McpStatelessServerTransport {

    private volatile McpStatelessServerHandler isleyici;

    @Override
    public void setMcpHandler(McpStatelessServerHandler handler) {
        this.isleyici = handler;
    }

    public McpStatelessServerHandler isleyici() {
        return isleyici;
    }

    @Override
    public Mono<Void> closeGracefully() {
        return Mono.empty();
    }
}
