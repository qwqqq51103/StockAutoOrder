package StockMainAction.devtools.uiqa;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import com.fasterxml.jackson.core.type.TypeReference;

/** Small JSON boundary used by the QA artifacts. */
final class SwingUiJson {
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT);

    private SwingUiJson() {
    }

    static void write(Path path, Object value) throws IOException {
        Files.createDirectories(path.toAbsolutePath().normalize().getParent());
        MAPPER.writeValue(path.toFile(), value);
    }

    static Map<String, Object> readMap(Path path) throws IOException {
        return MAPPER.readValue(Files.readString(path, StandardCharsets.UTF_8),
                new TypeReference<Map<String, Object>>() { });
    }
}
