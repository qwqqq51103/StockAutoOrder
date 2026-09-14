package StockMainAction.devtools.workflow.viewmodel;

import StockMainAction.devtools.workflow.domain.*;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

public record ProjectWorkflowViewModel(Header header, Overview overview, List<WorkflowNode> workflow,
                                       PhaseRecord phase, List<AcceptanceCriterion> acceptanceCriteria,
                                       Review review, List<RoutingRecord> routing, List<EvidenceRecord> evidence,
                                       List<SnapshotWarning> warnings, Freshness freshness) {
    public ProjectWorkflowViewModel {
        workflow = List.copyOf(workflow); acceptanceCriteria = List.copyOf(acceptanceCriteria);
        routing = List.copyOf(routing); evidence = List.copyOf(evidence); warnings = List.copyOf(warnings);
    }

    public static ProjectWorkflowViewModel from(ProjectWorkflowSnapshot snapshot) {
        RepositoryState repository = snapshot.repository();
        Header header = new Header(snapshot.project().displayName(), snapshot.project().root().toString(),
                snapshot.activeExecutionPath().name(), snapshot.currentPhase().id(), repositoryState(repository),
                repository.branch(), repository.head(), repository.dirty(), repository.trackedChangeCount(),
                repository.untrackedChangeCount(), repository.attributionStatus().name(), snapshot.generatedAt(),
                snapshot.project().readOnly());
        Overview overview = new Overview(snapshot.currentPhase().lifecycleStatus(), snapshot.architecture().status(),
                snapshot.review().status(), snapshot.nextRecommendation());
        Map<FindingSeverity, String> findings = new EnumMap<>(FindingSeverity.class);
        for (FindingSeverity severity : FindingSeverity.values()) findings.put(severity, "Unknown");
        if (snapshot.review().status() == ReviewStatus.COMPLETED && snapshot.review().findingsComplete()) {
            for (FindingSeverity severity : FindingSeverity.values()) {
                long count = snapshot.review().findings().stream().filter(item -> item.severity() == severity).count();
                findings.put(severity, Long.toString(count));
            }
        }
        Review review = new Review(snapshot.review().required(), snapshot.review().reviewerRole().name(),
                snapshot.review().executor().displayName(), snapshot.review().status(),
                snapshot.review().lastAttempt(), findings, snapshot.review().reReviewRequired());
        return new ProjectWorkflowViewModel(header, overview, snapshot.workflow(), snapshot.currentPhase(),
                snapshot.acceptanceCriteria(), review, snapshot.routing(), snapshot.evidence(), snapshot.warnings(),
                new Freshness(snapshot.generatedAt(), "Unknown"));
    }

    private static String repositoryState(RepositoryState repository) {
        return switch (repository.status()) {
            case AVAILABLE -> repository.dirty() ? "DIRTY" : "CLEAN";
            case UNAVAILABLE -> "UNAVAILABLE";
            case UNKNOWN -> "UNKNOWN";
        };
    }

    public record Header(String projectName, String projectPath, String executionPath, String phaseId,
                         String repositoryState, String branch, String head, boolean dirty,
                         int trackedChangeCount, int untrackedChangeCount, String attributionStatus,
                         Instant snapshotTime, boolean readOnly) {
        public Header(String projectName, String executionPath, String phaseId, String repositoryState,
                      boolean readOnly) {
            this(projectName, "Unknown", executionPath, phaseId, repositoryState, "Unknown", "Unknown",
                    "DIRTY".equalsIgnoreCase(repositoryState), 0, 0, "Unknown", null, readOnly);
        }
    }
    public record Overview(LifecycleStatus phaseStatus, ArchitectureStatus architectureStatus,
                           ReviewStatus reviewStatus, String nextRecommendation) { }
    public record Review(boolean required, String reviewerRole, String executor, ReviewStatus status,
                         ReviewStatus lastAttempt, Map<FindingSeverity, String> findingCounts,
                         boolean reReviewRequired) {
        public Review(boolean required, ReviewStatus status, Map<FindingSeverity, String> findingCounts) {
            this(required, "Unknown", "Unknown", status, ReviewStatus.UNKNOWN, findingCounts, false);
        }
        public Review { findingCounts = Map.copyOf(findingCounts); }
    }
    public record Freshness(Instant generatedAt, String staleAfter) { }
}
