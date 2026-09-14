package StockMainAction.devtools.workflow.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

public record WorkflowNode(WorkflowStage stage, String label, LifecycleStatus lifecycleStatus,
                           ExecutorRecord executor, RoutingRecord routing, List<String> evidenceRefs,
                           Instant startedAt, Instant completedAt, boolean current, String details) {
    public WorkflowNode {
        stage = Objects.requireNonNull(stage, "stage");
        label = Objects.requireNonNull(label, "label");
        lifecycleStatus = Objects.requireNonNull(lifecycleStatus, "lifecycleStatus");
        executor = Objects.requireNonNull(executor, "executor");
        evidenceRefs = List.copyOf(evidenceRefs == null ? List.of() : evidenceRefs);
        details = details == null ? "" : details;
    }
}
