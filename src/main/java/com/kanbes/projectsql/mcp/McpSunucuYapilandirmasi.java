package com.kanbes.projectsql.mcp;

import io.modelcontextprotocol.server.McpServer.StatelessSyncSpecification;
import io.modelcontextprotocol.server.McpServer.SyncSpecification;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpStatelessServerFeatures;
import io.modelcontextprotocol.server.McpStatelessSyncServer;
import java.util.List;
import org.springframework.ai.mcp.customizer.McpServerCustomizer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MCP sunucusunu Spring AI (spring-ai-starter-mcp-server-webmvc) kurar; burada yalniz araclar ve ayarlar verilir.
 *
 * <pre>
 * HTTP  : spring.ai.mcp.server.protocol=STATELESS -> POST /mcp (Spring AI'nin WebMvcStatelessServerTransport'u)
 *         Arac listesi: List&lt;McpStatelessServerFeatures.SyncToolSpecification&gt; bean'i.
 * stdio : spring.ai.mcp.server.stdio=true          -> stdin/stdout (tasiyici StdioMcpSunucusu'nda)
 *         Arac listesi: List&lt;McpServerFeatures.SyncToolSpecification&gt; bean'i.
 * </pre>
 *
 * Mod secimi ProjectSqlMcpApplication.main'de "calisma.mcp-*" varsayilanlariyla yapilir (bkz. application.yml).
 * Istek yonlendirmesi (method=tools/call, params.name -> arac) MCP SDK'dadir; ad -> servis eslesmesi McpAraclari'ndadir.
 */
@Configuration(proxyBeanMethods = false)
public class McpSunucuYapilandirmasi {

    /** HTTP (durumsuz) modda baslangictaki araclar. sql_sorgula sorgu iznine gore sonradan eklenip cikarilir. */
    @Bean
    public List<McpStatelessServerFeatures.SyncToolSpecification> mcpHttpAraclari(McpAraclari araclar) {
        return araclar.liste().stream().map(McpSunucuYapilandirmasi::durumsuz).toList();
    }

    /** stdio modda araclar. */
    @Bean
    public List<McpServerFeatures.SyncToolSpecification> mcpStdioAraclari(McpAraclari araclar) {
        return araclar.liste().stream()
                .map(a -> new McpServerFeatures.SyncToolSpecification(a.tool(),
                        (degisim, istek) -> a.cagir().apply(istek.arguments())))
                .toList();
    }

    /** Sunucu adi, surum ve talimat tek yerde (McpAraclari); sayilari metin gonderen modeller icin sema dogrulamasi kapali. */
    @Bean
    public McpServerCustomizer<StatelessSyncSpecification> mcpHttpAyari() {
        return b -> b.serverInfo(McpAraclari.SUNUCU_ADI, McpAraclari.SURUM)
                .instructions(McpAraclari.TALIMAT)
                .validateToolInputs(false);
    }

    @Bean
    public McpServerCustomizer<SyncSpecification<?>> mcpStdioAyari() {
        return b -> b.serverInfo(McpAraclari.SUNUCU_ADI, McpAraclari.SURUM)
                .instructions(McpAraclari.TALIMAT)
                .validateToolInputs(false);
    }

    /** Araç kapatılınca hem tools/list hem tools/call için sunucu kaydı kaldırılır. */
    @Bean
    public SmartInitializingSingleton aracGuncelleyici(ObjectProvider<McpStatelessSyncServer> sunucu,
                                                       McpAraclari araclar) {
        return () -> sunucu.ifAvailable(s -> araclar.dinle(() -> {
            var mevcut = s.listTools().stream().map(t -> t.name()).toList();
            var istenen = araclar.liste();
            for (var durum : araclar.durum()) {
                if (!durum.etkin() && mevcut.contains(durum.ad())) s.removeTool(durum.ad());
            }
            for (var arac : istenen) {
                if (!mevcut.contains(arac.tool().name())) s.addTool(durumsuz(arac));
            }
        }));
    }

    private static McpStatelessServerFeatures.SyncToolSpecification durumsuz(McpAraclari.Arac a) {
        return new McpStatelessServerFeatures.SyncToolSpecification(a.tool(),
                (ctx, istek) -> a.cagir().apply(istek.arguments()));
    }
}
