package com.kanbes.projectsql.config;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.env.OriginTrackedMapPropertySource;
import org.springframework.boot.env.PropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.Resource;
import tools.jackson.core.JacksonException;
import tools.jackson.core.json.JsonReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@code .json} / {@code .jsonc} ayar dosyalarini (ornek: config.json) Spring ayari olarak okur.
 * Spring Boot yalniz .properties ve .yml okur; bu sinif META-INF/spring.factories ile eklenir.
 *
 * <ul>
 *   <li>{@code //} ve {@code /* *}{@code /} yorumlari ile sondaki virgul serbesttir.</li>
 *   <li>Kok nesnede {@code "project-sql"} anahtari yoksa her sey {@code project-sql.} altina konur; yani eski
 *       config.json bicimi ({@code {"hedefler": {...}}}) aynen kullanilabilir.</li>
 *   <li>Anahtarlar camelCase ({@code izinliSemalar}) veya tireli ({@code izinli-semalar}) yazilabilir.</li>
 * </ul>
 */
public class JsonAyarYukleyici implements PropertySourceLoader {

    static final String ONEK = "project-sql";

    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(JsonReadFeature.ALLOW_JAVA_COMMENTS)
            .enable(JsonReadFeature.ALLOW_TRAILING_COMMA)
            .build();

    @Override
    public String[] getFileExtensions() {
        return new String[] {"json", "jsonc"};
    }

    @Override
    public List<PropertySource<?>> load(String name, Resource resource) throws IOException {
        JsonNode kok;
        try (InputStream in = resource.getInputStream()) {
            kok = JSON.readTree(in);
        } catch (JacksonException e) {
            // Parola icerebilecek satir metni yerine yalniz konum
            throw new IllegalStateException(resource.getDescription() + " gecerli JSON degil (satir "
                    + e.getLocation().getLineNr() + ", sutun " + e.getLocation().getColumnNr() + ")");
        }
        if (kok == null || kok.isMissingNode() || kok.isNull()) {
            return List.of();
        }
        if (!kok.isObject()) {
            throw new IllegalStateException(resource.getDescription() + " bir JSON nesnesi ({...}) olmali");
        }
        Map<String, Object> duz = new LinkedHashMap<>();
        duzlestir(kok.has(ONEK) ? "" : ONEK, kok, duz);
        return List.of(new OriginTrackedMapPropertySource(name, duz));
    }

    static void duzlestir(String yol, JsonNode dugum, Map<String, Object> hedef) {
        if (dugum.isObject()) {
            for (Map.Entry<String, JsonNode> e : dugum.properties()) {
                duzlestir(yol.isEmpty() ? e.getKey() : yol + "." + e.getKey(), e.getValue(), hedef);
            }
        } else if (dugum.isArray()) {
            if (dugum.isEmpty()) {
                hedef.put(yol, ""); // bos liste: varsayilani bos listeyle ezer
            }
            for (int i = 0; i < dugum.size(); i++) {
                duzlestir(yol + "[" + i + "]", dugum.get(i), hedef);
            }
        } else if (!dugum.isNull()) {
            hedef.put(yol, dugum.isString() ? dugum.stringValue() : dugum.toString());
        }
    }
}
