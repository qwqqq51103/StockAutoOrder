package StockMainAction.devtools.workflow.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

public record ReviewRecord(boolean required, AgentRole reviewerRole, ExecutorRecord executor,
                           ReviewStatus status, ReviewStatus lastAttempt, Instant lastAttemptAt,
                           List<ReviewFinding> findings, boolean reReviewRequired, List<String> evidenceRefs,
                           boolean findingsComplete) {
    public ReviewRecord(boolean required, AgentRole reviewerRole, ExecutorRecord executor,
                        ReviewStatus status, ReviewStatus lastAttempt, Instant lastAttemptAt,
                        List<ReviewFinding> findings, boolean reReviewRequired, List<String> evidenceRefs) {
        this(required, reviewerRole, executor, status, lastAttempt, lastAttemptAt, findings,
                reReviewRequired, evidenceRefs, false);
    }

    public ReviewRecord {
        reviewerRole = Objects.requireNonNull(reviewerRole, "reviewerRole");
        executor = Objects.requireNonNull(executor, "executor"); status = Objects.requireNonNull(status, "status");
        lastAttempt = Objects.requireNonNull(lastAttempt, "lastAttempt");
        findings = List.copyOf(findings == null ? List.of() : findings);
        evidenceRefs = List.copyOf(evidenceRefs == null ? List.of() : evidenceRefs);
    }

    public boolean hasUnresolvedBlockingFindings() {
        return findings.stream().anyMatch(finding ->
                (finding.severity() == FindingSeverity.P0 || finding.severity() == FindingSeverity.P1)
                        && (finding.status() == FindingStatus.OPEN || finding.status() == FindingStatus.UNKNOWN));
    }
}
