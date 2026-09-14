package StockMainAction.devtools.workflow.view;

import StockMainAction.devtools.workflow.domain.AcceptanceCriterion;
import StockMainAction.devtools.workflow.domain.ExecutorRecord;
import StockMainAction.devtools.workflow.domain.PhaseRecord;
import StockMainAction.devtools.workflow.domain.RoutingRecord;
import StockMainAction.devtools.workflow.domain.WorkflowNode;
import StockMainAction.devtools.workflow.viewmodel.ProjectWorkflowViewModel;

import java.awt.Component;
import java.awt.Container;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;

import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

public final class PdccTestFixtures {
    private PdccTestFixtures() { }

    public static ProjectWorkflowViewModel viewModel(boolean dirty, ReviewStatus reviewStatus, String actualModel) {
        ProjectWorkflowViewModel.Header header = new ProjectWorkflowViewModel.Header(
                "Sample Project", "C:\\sample", "STANDARD", "9.5", dirty ? "DIRTY" : "CLEAN",
                "main", "abc1234", dirty, dirty ? 2 : 0, dirty ? 1 : 0,
                dirty ? "UNCERTAIN" : "KNOWN", Instant.parse("2026-01-01T00:00:00Z"), true);
        ProjectWorkflowViewModel.Overview overview = new ProjectWorkflowViewModel.Overview(
                LifecycleStatus.INCOMPLETE, ArchitectureStatus.MISSING, reviewStatus,
                "Continue with the current read-only workflow stage");
        ExecutorRecord executor = new ExecutorRecord(ExecutorType.BUILT_IN_WORKER, "worker", "Built-in Worker",
                AgentRole.IMPLEMENTER, "test");
        RoutingStatus routingStatus = "Unknown".equals(actualModel) ? RoutingStatus.LIVE_UNVERIFIED : RoutingStatus.LIVE_VALIDATED;
        RoutingRecord routing = new RoutingRecord(AgentRole.IMPLEMENTER, "preferred", "medium",
                "configured", "medium", "requested", "medium", actualModel,
                "Unknown".equals(actualModel) ? "Unknown" : "medium", executor, routingStatus, List.of());
        WorkflowNode node = new WorkflowNode(WorkflowStage.IMPLEMENTATION, "Implementation",
                LifecycleStatus.INCOMPLETE, executor, routing, List.of("evidence:test"), null, null, true,
                "Test fixture");
        PhaseRecord phase = PhaseRecord.missing("9.5", ExecutionPath.STANDARD, "evidence:phase-spec");
        AcceptanceCriterion criterion = new AcceptanceCriterion("AC-1", "Functional", "Read-only display",
                AcceptanceVerificationStatus.NOT_VERIFIED, List.of("evidence:test"), null,
                "No explicit verification evidence");
        EnumMap<FindingSeverity, String> findings = new EnumMap<>(FindingSeverity.class);
        for (FindingSeverity severity : FindingSeverity.values()) findings.put(severity, "Unknown");
        ProjectWorkflowViewModel.Review review = new ProjectWorkflowViewModel.Review(true, "REVIEWER",
                "Unknown", reviewStatus, ReviewStatus.UNKNOWN, findings, reviewStatus != ReviewStatus.COMPLETED);
        return new ProjectWorkflowViewModel(header, overview, List.of(node), phase, List.of(criterion), review,
                List.of(routing), List.of(), List.of(), new ProjectWorkflowViewModel.Freshness(header.snapshotTime(), "Unknown"));
    }

    public static ProjectWorkflowViewModel repositoryUnavailableViewModel() {
        ProjectWorkflowViewModel base = viewModel(false, ReviewStatus.PENDING, "Unknown");
        ProjectWorkflowViewModel.Header header = new ProjectWorkflowViewModel.Header(
                "Sample Project", "C:\\sample", "STANDARD", "9.5", "UNAVAILABLE",
                "Unknown", "Unknown", false, 0, 0, "UNKNOWN", base.header().snapshotTime(), true);
        return new ProjectWorkflowViewModel(header, base.overview(), base.workflow(), base.phase(),
                base.acceptanceCriteria(), base.review(), base.routing(), base.evidence(), base.warnings(), base.freshness());
    }

    public static String componentText(Component component) {
        StringBuilder text = new StringBuilder();
        collect(component, text);
        return text.toString();
    }

    private static void collect(Component component, StringBuilder text) {
        if (component instanceof javax.swing.JLabel label) text.append(label.getText()).append('\n');
        if (component instanceof javax.swing.JTextArea area) text.append(area.getText()).append('\n');
        if (component instanceof javax.swing.JTable table) {
            for (int row = 0; row < table.getRowCount(); row++) for (int col = 0; col < table.getColumnCount(); col++)
                text.append(table.getValueAt(row, col)).append('\n');
        }
        if (component instanceof Container container)
            for (Component child : container.getComponents()) collect(child, text);
    }
}
