package StockMainAction.devtools.workflow.domain;

import java.util.Objects;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

public record ExecutorRecord(ExecutorType executorType, String executorId, String displayName,
                             AgentRole role, String source) {
    public ExecutorRecord {
        executorType = Objects.requireNonNull(executorType, "executorType");
        executorId = Objects.requireNonNull(executorId, "executorId");
        displayName = Objects.requireNonNull(displayName, "displayName");
        role = Objects.requireNonNull(role, "role");
        source = Objects.requireNonNull(source, "source");
    }

    public static ExecutorRecord unknown(AgentRole role) {
        return new ExecutorRecord(ExecutorType.UNKNOWN, "unknown", "Unknown", role, "unknown");
    }
}
