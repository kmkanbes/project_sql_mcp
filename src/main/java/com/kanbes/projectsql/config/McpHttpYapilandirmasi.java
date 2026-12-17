package com.kanbes.projectsql.config;

import com.kanbes.projectsql.business.SorguIzniServisi;
import com.kanbes.projectsql.mcp.DurumsuzMcpTasiyici;
import com.kanbes.projectsql.mcp.McpAraclari;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.server.McpStatelessSyncServer;
import io.modelcontextprotocol.spec.McpSchema.ServerCapabilities;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** HTTP modunda /mcp ucu icin durumsuz (stateless) Streamable HTTP MCP sunucusu. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication
public class McpHttpYapilandirmasi {

    @Bean
    public DurumsuzMcpTasiyici durumsuzMcpTasiyici() {
        return new DurumsuzMcpTasiyici();
    }

    @Bean(destroyMethod = "close")
    public McpStatelessSyncServer mcpHttpSunucusu(DurumsuzMcpTasiyici tasiyici, McpAraclari araclar,
                                                  SorguIzniServisi sorguIzni) {
        McpStatelessSyncServer sunucu = McpServer.sync(tasiyici)
                .serverInfo(McpAraclari.SUNUCU_ADI, McpAraclari.SURUM)
                .instructions(McpAraclari.TALIMAT)
                .capabilities(ServerCapabilities.builder().tools(false).build())
                .requestTimeout(Duration.ofMinutes(5))
                .validateToolInputs(false) // sayilari metin olarak gonderen modeller icin donusum araclarda yapilir
                .tools(araclar.liste().stream().map(McpHttpYapilandirmasi::tanim).toList())
                .build();
        // Sorgu izni calisirken degisince sql_sorgula listeye eklenir / listeden cikar (durumsuz: sonraki tools/list).
        sorguIzni.dinle(() -> {
            boolean listede = sunucu.listTools().stream().anyMatch(t -> t.name().equals(McpAraclari.SORGULA));
            if (sorguIzni.herhangiAcik() && !listede) {
                sunucu.addTool(tanim(araclar.sorgulaAraci()));
            } else if (!sorguIzni.herhangiAcik() && listede) {
                sunucu.removeTool(McpAraclari.SORGULA);
            }
        });
        return sunucu;
    }

    private static SyncToolSpecification tanim(McpAraclari.Arac a) {
        return new SyncToolSpecification(a.tool(), (ctx, istek) -> a.cagir().apply(istek.arguments()));
    }
}
