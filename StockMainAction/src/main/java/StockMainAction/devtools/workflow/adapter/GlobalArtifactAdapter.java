package StockMainAction.devtools.workflow.adapter;

import StockMainAction.devtools.workflow.domain.*;
import StockMainAction.devtools.workflow.parser.MarkdownArtifactParser;
import StockMainAction.devtools.workflow.parser.TomlArtifactParser;
import StockMainAction.devtools.workflow.reader.ArtifactReader;
import StockMainAction.devtools.workflow.registry.ArtifactReference;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

public final class GlobalArtifactAdapter {
    private final SourceAdapterSupport support;

    public GlobalArtifactAdapter(ArtifactReader reader, MarkdownArtifactParser markdown, TomlArtifactParser toml) {
        support = new SourceAdapterSupport(reader, markdown, toml);
    }

    public AdapterResult<GlobalProjection> adapt(List<ArtifactReference> references) {
        AdapterResult<List<ParsedArtifact>> result = support.parse(references);
        List<RoutingRecord> routing = new ArrayList<>();
        for (ParsedArtifact artifact : result.value()) {
            if (artifact.toml() == null || artifact.toml().parseStatus() != ParseStatus.PARSED) continue;
            AgentRole role = roleFrom(artifact.reference().logicalName());
            if (role == AgentRole.UNKNOWN) continue;
            Map<String, String> values = artifact.toml().allowedValues();
            String model = find(values, "model");
            String reasoning = find(values, "model_reasoning_effort", "reasoning_effort", "reasoning");
            ExecutorRecord executor = new ExecutorRecord(ExecutorType.GLOBAL_AGENT,
                    artifact.reference().id(), artifact.reference().logicalName(), role, artifact.reference().id());
            routing.add(new RoutingRecord(role, "Unknown", "Unknown", model, reasoning,
                    "Unknown", "Unknown", "Unknown", "Unknown", executor,
                    RoutingStatus.CONFIG_VALID, List.of("evidence:" + artifact.reference().id())));
        }
        return new AdapterResult<>(new GlobalProjection(routing), result.evidence(), result.warnings(), result.parseStatus());
    }

    public record GlobalProjection(List<RoutingRecord> routing) {
        public GlobalProjection { routing = List.copyOf(routing); }
    }

    private static String find(Map<String, String> values, String... leaves) {
        for (String leaf : leaves) for (Map.Entry<String, String> entry : values.entrySet())
            if (entry.getKey().equals(leaf) || entry.getKey().endsWith("." + leaf)) return entry.getValue();
        return "Unknown";
    }
    private static AgentRole roleFrom(String value) {
        String name = value.toLowerCase(Locale.ROOT);
        for (AgentRole role : AgentRole.values()) if (name.contains(role.name().toLowerCase(Locale.ROOT))) return role;
        return AgentRole.UNKNOWN;
    }
}
