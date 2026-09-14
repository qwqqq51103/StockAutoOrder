package StockMainAction.devtools.workflow.domain;

import java.time.Instant;
import java.util.Objects;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

public record RepositoryState(String branch, String head, boolean dirty, int trackedChangeCount,
                              int untrackedChangeCount, AttributionStatus attributionStatus,
                              Instant observedAt, String source, RepositoryAvailability status) {
    public RepositoryState {
        branch = Objects.requireNonNull(branch, "branch");
        head = Objects.requireNonNull(head, "head");
        if (trackedChangeCount < 0 || untrackedChangeCount < 0) throw new IllegalArgumentException("change counts must be non-negative");
        attributionStatus = Objects.requireNonNull(attributionStatus, "attributionStatus");
        observedAt = Objects.requireNonNull(observedAt, "observedAt");
        source = Objects.requireNonNull(source, "source");
        status = Objects.requireNonNull(status, "status");
    }

    public static RepositoryState unavailable(Instant observedAt) {
        return new RepositoryState("Unknown", "Unknown", false, 0, 0, AttributionStatus.UNKNOWN,
                observedAt, "git-cli", RepositoryAvailability.UNAVAILABLE);
    }
}
