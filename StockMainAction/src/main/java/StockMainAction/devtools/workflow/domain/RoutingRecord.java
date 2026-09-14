package StockMainAction.devtools.workflow.domain;

import java.util.List;
import java.util.Objects;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

public record RoutingRecord(AgentRole role, String preferredModel, String preferredReasoning,
                            String configuredModel, String configuredReasoning,
                            String requestedModel, String requestedReasoning,
                            String actualModel, String actualReasoning, ExecutorRecord executor,
                            RoutingStatus status, List<String> evidenceRefs) {
    public RoutingRecord {
        role = Objects.requireNonNull(role, "role");
        preferredModel = safe(preferredModel);
        preferredReasoning = safe(preferredReasoning);
        configuredModel = safe(configuredModel);
        configuredReasoning = safe(configuredReasoning);
        requestedModel = safe(requestedModel);
        requestedReasoning = safe(requestedReasoning);
        actualModel = safe(actualModel);
        actualReasoning = safe(actualReasoning);
        executor = Objects.requireNonNull(executor, "executor");
        status = Objects.requireNonNull(status, "status");
        evidenceRefs = List.copyOf(evidenceRefs == null ? List.of() : evidenceRefs);
    }

    private static String safe(String value) { return value == null || value.isBlank() ? "Unknown" : value; }
}
