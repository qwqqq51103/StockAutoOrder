package StockMainAction.devtools.workflow.domain;

import java.util.List;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.ParseStatus;

public record AdapterResult<T>(T value, List<EvidenceRecord> evidence, List<SnapshotWarning> warnings,
                               ParseStatus parseStatus) {
    public AdapterResult {
        evidence = List.copyOf(evidence == null ? List.of() : evidence);
        warnings = List.copyOf(warnings == null ? List.of() : warnings);
    }
}
