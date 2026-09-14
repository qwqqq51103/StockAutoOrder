package StockMainAction.devtools.workflow.parser;

import org.tomlj.Toml;
import org.tomlj.TomlParseResult;
import org.tomlj.TomlTable;
import StockMainAction.devtools.workflow.normalize.SecretRedactor;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.ParseStatus;

public final class TomlArtifactParser {
    private static final Set<String> ALLOWED_LEAVES = Set.of(
            "model", "reasoning", "model_reasoning_effort", "reasoning_effort", "role", "name");

    public ParsedToml parse(String text) {
        if (text == null) return new ParsedToml(Map.of(), List.of("TOML input is unavailable"), ParseStatus.PARSE_ERROR);
        TomlParseResult result = Toml.parse(text);
        if (result.hasErrors()) return new ParsedToml(Map.of(),
                List.of("TOML syntax error count: " + result.errors().size()), ParseStatus.PARSE_ERROR);
        Map<String, String> values = new LinkedHashMap<>();
        collect(result, "", values);
        return new ParsedToml(values, List.of(), ParseStatus.PARSED);
    }

    private static void collect(TomlTable table, String prefix, Map<String, String> values) {
        for (String key : table.keySet()) {
            Object value = table.get(key);
            String path = prefix.isEmpty() ? key : prefix + "." + key;
            if (value instanceof TomlTable child) collect(child, path, values);
            else if (ALLOWED_LEAVES.contains(key.toLowerCase(Locale.ROOT)) && value != null)
                values.put(path, SecretRedactor.redact(String.valueOf(value)));
        }
    }
}
