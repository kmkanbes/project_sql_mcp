package com.kanbes.projectsql.mcp;

import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpServerTransportProviderBase;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.util.concurrent.CountDownLatch;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * --stdio modu. Sunucuyu Spring AI kurar (spring.ai.mcp.server.stdio=true); burada yalniz tasiyici verilir, cunku:
 * <ul>
 *   <li>main, Spring baslamadan System.out'u stderr'e yonlendirir (gunlukler MCP iletilerine karismasin);
 *       Spring AI'nin varsayilan tasiyicisi System.out'a yazacagi icin gercek stdout burada verilir.</li>
 *   <li>Istemci kapaninca (stdin biter) uygulama cikar; varsayilan tasiyici bunu bildirmez.</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "calisma.mod", havingValue = "STDIO")
public class StdioMcpSunucusu {

    private static final Logger LOG = LoggerFactory.getLogger(StdioMcpSunucusu.class);
    private static volatile PrintStream mcpCikisi = System.out;

    private final CountDownLatch stdinBitti = new CountDownLatch(1);

    /** main, Spring baslamadan once gercek stdout'u buraya verir ve System.out'u stderr'e yonlendirir. */
    public static void cikisAyarla(PrintStream cikis) {
        mcpCikisi = cikis;
    }

    /** Spring AI'nin stdio tasiyicisinin yerine gecer (o @ConditionalOnMissingBean). */
    @Bean
    public McpServerTransportProviderBase stdioServerTransport(McpJsonMapper json) {
        return new StdioServerTransportProvider(json, new SonuBildiren(System.in, stdinBitti), mcpCikisi);
    }

    /** Istemci stdin'i kapatana kadar uygulamayi ayakta tutar. */
    @Bean
    public ApplicationRunner stdioBekleyici(ObjectProvider<McpSyncServer> sunucu) {
        return args -> {
            LOG.info("[project-sql] stdio MCP hazir");
            stdinBitti.await();
            sunucu.ifAvailable(McpSyncServer::closeGracefully);
        };
    }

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
