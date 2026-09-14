package StockMainAction.devtools.workflow.domain;

import java.util.List;
import java.util.Objects;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.WarningSeverity;

public record SnapshotWarning(WarningSeverity severity, String code, String message, List<String> evidenceRefs) {
    public SnapshotWarning {
        severity = Objects.requireNonNull(severity, "severity");
        code = Objects.requireNonNull(code, "code");
        message = Objects.requireNonNull(message, "message");
        evidenceRefs = List.copyOf(evidenceRefs == null ? List.of() : evidenceRefs);
    }
}
