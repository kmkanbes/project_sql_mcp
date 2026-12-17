package com.kanbes.projectsql.mcp;

import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema.ServerCapabilities;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.util.concurrent.CountDownLatch;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** --stdio modunda MCP'yi stdin/stdout uzerinden sunar; istemci kapaninca (stdin biter) uygulama cikar. */
@Component
@ConditionalOnProperty(name = "calisma.mod", havingValue = "STDIO")
public class StdioMcpSunucusu implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(StdioMcpSunucusu.class);
    private static volatile PrintStream mcpCikisi = System.out;

    private final McpAraclari araclar;
    private final McpJsonMapper json;

    public StdioMcpSunucusu(McpAraclari araclar, McpJsonMapper json) {
        this.araclar = araclar;
        this.json = json;
    }

    /** main, Spring baslamadan once gercek stdout'u buraya verir ve System.out'u stderr'e yonlendirir. */
    public static void cikisAyarla(PrintStream cikis) {
        mcpCikisi = cikis;
    }

    @Override
    public void run(ApplicationArguments args) throws InterruptedException {
        CountDownLatch bitti = new CountDownLatch(1);
        McpSyncServer sunucu = McpServer.sync(new StdioServerTransportProvider(json, new SonuBildiren(System.in, bitti), mcpCikisi))
                .serverInfo(McpAraclari.SUNUCU_ADI, McpAraclari.SURUM)
                .instructions(McpAraclari.TALIMAT)
                .capabilities(ServerCapabilities.builder().tools(false).build())
                .validateToolInputs(false) // sayilari metin olarak gonderen modeller icin donusum araclarda yapilir
                .tools(araclar.liste().stream()
                        .map(a -> new SyncToolSpecification(a.tool(), (degisim, istek) -> a.cagir().apply(istek.arguments())))
                        .toList())
                .build();
        LOG.info("[project-sql] stdio MCP hazir");
        bitti.await();
        sunucu.closeGracefully();
    }

    /** Istemci kapaninca surec asili kalmasin. */
    private static final class SonuBildiren extends FilterInputStream {

        private final CountDownLatch bitti;

        SonuBildiren(InputStream in, CountDownLatch bitti) {
            super(in);
            this.bitti = bitti;
        }

        @Override
        public int read() throws IOException {
            return isle(super.read());
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            return isle(super.read(b, off, len));
        }

        private int isle(int n) {
            if (n < 0) {
                bitti.countDown();
            }
            return n;
        }
    }
}
