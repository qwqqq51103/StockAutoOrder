package StockMainAction.devtools.workflow;

import StockMainAction.devtools.workflow.domain.*;
import StockMainAction.devtools.workflow.viewmodel.ProjectWorkflowViewModel;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

final class P7C1Fixture {
    static final Instant NOW = Instant.parse("2026-09-11T16:00:00Z");

    private P7C1Fixture() { }

    static ProjectWorkflowSnapshot snapshot(Path root) {
        ExecutorRecord implementer = new ExecutorRecord(ExecutorType.BUILT_IN_WORKER, "worker:p7-c1",
                "Built-in Worker", AgentRole.IMPLEMENTER, "P7 checkpoint");
        RoutingRecord routing = new RoutingRecord(AgentRole.IMPLEMENTER, "Sol", "Medium", "Sol", "Medium",
                "Sol", "Medium", "Unknown", "Unknown", implementer,
                RoutingStatus.MISSING_TERMINAL_RESULT, List.of("routing:p7-c1"));
        ReviewRecord review = new ReviewRecord(true, AgentRole.REVIEWER, ExecutorRecord.unknown(AgentRole.REVIEWER),
                ReviewStatus.NOT_REVIEWED, ReviewStatus.TIMEOUT, null, List.of(), false, List.of("review:p7-c1"));
        ExecutorRecord planner = ExecutorRecord.unknown(AgentRole.PLANNER);
        ExecutorRecord architect = ExecutorRecord.unknown(AgentRole.ARCHITECT);
        ArchitectureDecisionRecord architecture = new ArchitectureDecisionRecord("ADR-P7", "Pending materialization",
                ArchitectureStatus.CONDITIONALLY_ACCEPTED, "Checkpoint only", List.of(), List.of(), List.of(),
                EvidenceProvenance.PENDING, "adr:p7-c1");
        PhaseRecord phase = new PhaseRecord("P7-C1", "Kevin Goal-aware Tactical Strategy Refinement", "Unknown",
                ExecutionPath.ARCHITECTURE, LifecycleStatus.INCOMPLETE, ParseStatus.MISSING, "ADR-P7",
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), "Unknown", List.of("AC-P7-1"),
                List.of(), List.of(), List.of(), List.of(), List.of(), ReviewStatus.NOT_REVIEWED, List.of("phase:p7-c1"));
        List<WorkflowNode> workflow = List.of(
                node(WorkflowStage.ARCHITECTURE_GATE, LifecycleStatus.PASSED, architect, null, false),
                node(WorkflowStage.ARCHITECT, LifecycleStatus.PASSED, architect, null, false),
                node(WorkflowStage.ARCHITECTURE_DECISION, LifecycleStatus.PENDING, architect, null, false),
                new WorkflowNode(WorkflowStage.PLANNER, "Planner", LifecycleStatus.PASSED, planner, null,
                        List.of("planner:p7-c1"), null, null, false, "Conditionally approved evidence"),
                node(WorkflowStage.IMPLEMENTATION, LifecycleStatus.INCOMPLETE, implementer, routing, true),
                node(WorkflowStage.VERIFICATION, LifecycleStatus.BLOCKED, implementer, routing, false),
                node(WorkflowStage.REVIEW, LifecycleStatus.PENDING, review.executor(), null, false));
        EvidenceRecord adrMissing = new EvidenceRecord("adr:p7-c1", "ADR", "PROJECT", "expected/ADR-P7.md",
                "ADR-P7", EvidenceProvenance.PENDING, ParseStatus.MISSING, EvidenceVerificationStatus.NOT_VERIFIED,
                NOW, null, "", "ADR pending materialization", List.of());
        AcceptanceCriterion blocked = new AcceptanceCriterion("AC-P7-1", "State consistency",
                "Single recovery authority", AcceptanceVerificationStatus.BLOCKED, List.of("phase:p7-c1"), null,
                "Runtime evidence pending");
        RepositoryState repository = new RepositoryState("codex/phase2b2-goal-aware-tactical-strategy", "f4c9060",
                true, 14, 30, AttributionStatus.UNCERTAIN, NOW, "git-cli", RepositoryAvailability.AVAILABLE);
        return new ProjectWorkflowSnapshot(1, "fixture:p7-c1", NOW,
                new ProjectDescriptor("自動掛單版本", root, "自動掛單版本", "Java Swing Project", true),
                repository, ExecutionPath.ARCHITECTURE, phase, workflow, architecture, List.of(blocked), review,
                List.of(routing), List.of(adrMissing), List.of(), List.of(), "Complete implementation evidence");
    }

    static ProjectWorkflowViewModel viewModel(Path root) { return ProjectWorkflowViewModel.from(snapshot(root)); }

    private static WorkflowNode node(WorkflowStage stage, LifecycleStatus status, ExecutorRecord executor,
                                     RoutingRecord routing, boolean current) {
        return new WorkflowNode(stage, stage.name(), status, executor, routing, List.of(), null, null, current, "");
    }
}
