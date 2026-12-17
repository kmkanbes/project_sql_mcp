package com.kanbes.projectsql;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.server.McpStatelessServerHandler;
import io.modelcontextprotocol.server.McpStatelessSyncServer;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpStatelessServerTransport;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import reactor.core.publisher.Mono;

import static java.nio.charset.StandardCharsets.UTF_8;

/** REST ve durumsuz Streamable HTTP ayni arac tanimlarini kullanir. */
final class SqlRestController implements AutoCloseable {
    private static final int SINIR = 1024 * 1024;
    private final HttpServer http;
    private final McpStatelessSyncServer mcp;
    private final Tasiyici tasiyici = new Tasiyici();
    private final McpJsonMapper json = McpJsonDefaults.getMapper();
    private final Map<String, Ana.Arac> yollar = new HashMap<>();
    private final Path config;

    SqlRestController(int port, Path config, List<Ana.Arac> araclar, String talimat) throws IOException {
        this.config = config;
        for (var a : araclar) {
            yollar.put("/api/sql/" + a.tool().name().substring(4).replace('_', '-'), a);
        }
        mcp = McpServer.sync(tasiyici).serverInfo("project-sql", "0.1.0").instructions(talimat)
                .capabilities(McpSchema.ServerCapabilities.builder().tools(false).build())
                .requestTimeout(Duration.ofMinutes(5)).validateToolInputs(false)
                .tools(araclar.stream().map(a -> new SyncToolSpecification(a.tool(),
                        (ctx, istek) -> a.cagir().apply(istek.arguments()))).toList()).build();
        http = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 32);
        http.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        http.createContext("/", this::isle);
    }

    int port() {
        return http.getAddress().getPort();
    }

    void baslat() {
        http.start();
        System.err.println("[project-sql] http://127.0.0.1:" + port() + " MCP /mcp REST /api/sql/");
    }

    private void isle(HttpExchange x) throws IOException {
        try (x) {
            Yanit cevap;
            try {
                cevap = yonlendir(x);
            } catch (SqlHatasi hata) {
                cevap = new Yanit(400, Map.of("kod", hata.kod(), "mesaj", hata.getMessage()));
            } catch (IOException | IllegalArgumentException hata) {
                cevap = hata(400, "GECERSIZ_ISTEK");
            } catch (RuntimeException hata) {
                cevap = hata(500, "BEKLENMEYEN_HATA");
            }
            x.getResponseHeaders().set("Cache-Control", "no-store");
            if (cevap.veri() == null) {
                x.sendResponseHeaders(cevap.durum(), -1);
                return;
            }
            byte[] veri = json.writeValueAsBytes(cevap.veri());
            x.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            x.sendResponseHeaders(cevap.durum(), veri.length);
            x.getResponseBody().write(veri);
        }
    }

    private Yanit yonlendir(HttpExchange x) throws IOException {
        var headers = x.getRequestHeaders();
        if (headers.containsKey("Origin")) return hata(403, "ORIGIN_RED");
        String auth = headers.getFirst("Authorization");
        try {
            if (!HttpTokenServisi.yetkili(config, auth, false)) {
                x.getResponseHeaders().set("WWW-Authenticate", "Bearer");
                return hata(401, "YETKISIZ");
            }
        } catch (IOException e) {
            return hata(503, "TOKEN_DOSYASI");
        }
        String yol = x.getRequestURI().getPath();
        boolean yenile = yol.equals("/api/token/yenile");
        Ana.Arac arac = yollar.get(yol);
        if (!yenile && arac == null && !yol.equals("/mcp")) return hata(404, "YOL_YOK");
        if (!"POST".equals(x.getRequestMethod())) {
            x.getResponseHeaders().set("Allow", "POST");
            return hata(405, "POST_GEREKLI");
        }
        String tip = headers.getFirst("Content-Type");
        if (tip == null || !"application/json".equalsIgnoreCase(tip.split(";", 2)[0].trim())) {
            return hata(415, "JSON_GEREKLI");
        }
        byte[] veri = x.getRequestBody().readNBytes(SINIR + 1);
        if (veri.length > SINIR) return hata(413, "ISTEK_BUYUK");
        if (yenile) {
            var istek = json.readValue(veri, new TypeRef<Map<String,Object>>() {});
            if (istek == null || !istek.isEmpty()) return hata(400, "BOS_NESNE_GEREKLI");
            try {
                if (!HttpTokenServisi.yetkili(config, auth, true)) return hata(401, "YETKISIZ");
                return new Yanit(200, Map.of("yenilendi", true));
            } catch (IOException e) {
                return hata(503, "TOKEN_DOSYASI");
            }
        }
        if (arac == null) return mcpIstegi(new String(veri, UTF_8));
        Map<String, Object> a = json.readValue(veri, new TypeRef<Map<String, Object>>() {});
        if (a == null || !(arac.tool().inputSchema().get("properties") instanceof Map<?, ?> alanlar)
                || !alanlar.keySet().containsAll(a.keySet())) {
            return hata(400, "GECERSIZ_ALAN");
        }
        return new Yanit(200, arac.is().apply(a));
    }

    private Yanit mcpIstegi(String veri) throws IOException {
        var mesaj = McpSchema.deserializeJsonRpcMessage(json, veri);
        if (mesaj instanceof McpSchema.JSONRPCRequest istek) {
            return new Yanit(200, tasiyici.handler.handleRequest(McpTransportContext.EMPTY, istek).block());
        }
        if (mesaj instanceof McpSchema.JSONRPCNotification bildirim) {
            tasiyici.handler.handleNotification(McpTransportContext.EMPTY, bildirim).block();
            return new Yanit(202, null);
        }
        return hata(400, "GECERSIZ_MCP");
    }

    private record Yanit(int durum, Object veri) {}

    private static Yanit hata(int durum, String kod) {
        return new Yanit(durum, Map.of("kod", kod));
    }

    @Override
    public void close() {
        http.stop(1);
        mcp.close();
    }

    private static final class Tasiyici implements McpStatelessServerTransport {
        private McpStatelessServerHandler handler;

        @Override
        public void setMcpHandler(McpStatelessServerHandler handler) {
            this.handler = handler;
        }

        @Override
        public Mono<Void> closeGracefully() {
            return Mono.empty();
        }
    }
}
