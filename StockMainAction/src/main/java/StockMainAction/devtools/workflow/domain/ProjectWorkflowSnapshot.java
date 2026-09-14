package StockMainAction.devtools.workflow.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.ExecutionPath;

public record ProjectWorkflowSnapshot(int schemaVersion, String snapshotId, Instant generatedAt,
                                      ProjectDescriptor project, RepositoryState repository,
                                      ExecutionPath activeExecutionPath, PhaseRecord currentPhase,
                                      List<WorkflowNode> workflow, ArchitectureDecisionRecord architecture,
                                      List<AcceptanceCriterion> acceptanceCriteria, ReviewRecord review,
                                      List<RoutingRecord> routing, List<EvidenceRecord> evidence,
                                      List<EvidenceConflict> conflicts, List<SnapshotWarning> warnings,
                                      String nextRecommendation) {
    public ProjectWorkflowSnapshot {
        if (schemaVersion < 1) throw new IllegalArgumentException("schemaVersion must be positive");
        snapshotId = Objects.requireNonNull(snapshotId, "snapshotId");
        generatedAt = Objects.requireNonNull(generatedAt, "generatedAt");
        project = Objects.requireNonNull(project, "project"); repository = Objects.requireNonNull(repository, "repository");
        activeExecutionPath = Objects.requireNonNull(activeExecutionPath, "activeExecutionPath");
        currentPhase = Objects.requireNonNull(currentPhase, "currentPhase");
        workflow = List.copyOf(workflow == null ? List.of() : workflow);
        architecture = Objects.requireNonNull(architecture, "architecture");
        acceptanceCriteria = List.copyOf(acceptanceCriteria == null ? List.of() : acceptanceCriteria);
        review = Objects.requireNonNull(review, "review");
        routing = List.copyOf(routing == null ? List.of() : routing);
        evidence = List.copyOf(evidence == null ? List.of() : evidence);
        conflicts = List.copyOf(conflicts == null ? List.of() : conflicts);
        warnings = List.copyOf(warnings == null ? List.of() : warnings);
        nextRecommendation = nextRecommendation == null ? "" : nextRecommendation;
        long currentCount = workflow.stream().filter(WorkflowNode::current)
                .filter(node -> node.stage() != WorkflowTypes.WorkflowStage.EXPLORER
                        && node.stage() != WorkflowTypes.WorkflowStage.DEBUGGER).count();
        if (currentCount > 1) throw new IllegalArgumentException("primary workflow may have at most one current node");
    }
}
