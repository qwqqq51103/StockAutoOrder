package StockMainAction.devtools.workflow.domain;

import java.util.List;
import java.util.Objects;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

public record ReviewFinding(String id, FindingSeverity severity, String title, String description,
                            String file, String symbol, FindingStatus status, List<String> evidenceRefs) {
    public ReviewFinding {
        id = Objects.requireNonNull(id, "id"); severity = Objects.requireNonNull(severity, "severity");
        title = Objects.requireNonNull(title, "title"); description = Objects.requireNonNull(description, "description");
        file = file == null ? "" : file; symbol = symbol == null ? "" : symbol;
        status = Objects.requireNonNull(status, "status");
        evidenceRefs = List.copyOf(evidenceRefs == null ? List.of() : evidenceRefs);
    }
}
