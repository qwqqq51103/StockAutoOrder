package StockMainAction.devtools.workflow.domain;

import java.util.List;
import java.util.Objects;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

public record ArchitectureDecisionRecord(String id, String title, ArchitectureStatus status, String decision,
                                         List<String> constraints, List<String> consequences,
                                         List<String> reopenTriggers, EvidenceProvenance provenance,
                                         String artifactRef) {
    public ArchitectureDecisionRecord {
        id = safe(id); title = safe(title); status = Objects.requireNonNull(status, "status");
        decision = safe(decision); constraints = copy(constraints); consequences = copy(consequences);
        reopenTriggers = copy(reopenTriggers); provenance = Objects.requireNonNull(provenance, "provenance");
        artifactRef = safe(artifactRef);
    }
    private static String safe(String value) { return value == null || value.isBlank() ? "Unknown" : value; }
    private static List<String> copy(List<String> value) { return List.copyOf(value == null ? List.of() : value); }
}
