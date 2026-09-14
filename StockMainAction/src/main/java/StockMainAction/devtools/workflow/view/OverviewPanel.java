package StockMainAction.devtools.workflow.view;

import StockMainAction.devtools.workflow.domain.AcceptanceCriterion;
import StockMainAction.devtools.workflow.domain.WorkflowNode;
import StockMainAction.devtools.workflow.viewmodel.ProjectWorkflowViewModel;

import javax.swing.JPanel;
import java.awt.GridLayout;
import java.util.EnumMap;
import java.util.List;

import static StockMainAction.devtools.workflow.domain.WorkflowTypes.AcceptanceVerificationStatus;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.WorkflowStage;

/** PDCC 首頁摘要，只讀取已正規化的 ViewModel。 */
public final class OverviewPanel extends JPanel {
    public OverviewPanel() {
        setLayout(new java.awt.BorderLayout());
        setMinimumSize(ViewPanelSupport.minimumPageSize());
        setViewModel(null);
    }

    public void setViewModel(ProjectWorkflowViewModel viewModel) {
        removeAll();
        if (viewModel == null) {
            add(ViewPanelSupport.scroll(ViewPanelSupport.emptyState("Loading project workflow snapshot...",
                    "尚未取得可顯示的 Project snapshot。")), java.awt.BorderLayout.CENTER);
            revalidate(); repaint(); return;
        }
        ProjectWorkflowViewModel.Header header = viewModel.header();
        ProjectWorkflowViewModel.Overview overview = viewModel.overview();
        JPanel body = ViewPanelSupport.pageBody(new GridLayout(0, 1, 0, 10));
        body.add(ViewPanelSupport.card("Project Summary", ViewPanelSupport.keyValueGrid(
                "Project", header.projectName(), "Path", header.projectPath(),
                "Branch", header.branch(), "HEAD", header.head(),
                "Repository", header.repositoryState(), "Dirty", dirtyDisplay(header),
                "Tracked", Integer.toString(header.trackedChangeCount()),
                "Untracked", Integer.toString(header.untrackedChangeCount()),
                "Attribution", header.attributionStatus(), "Execution Path", header.executionPath(),
                "Read-only", Boolean.toString(header.readOnly()))));
        body.add(ViewPanelSupport.card("Current Workflow", ViewPanelSupport.keyValueGrid(
                "Current Phase", header.phaseId(), "Current Stage / Status", ViewPanelSupport.stage(viewModel.workflow()),
                "Architecture Gate", ViewPanelSupport.status(overview.architectureStatus()),
                "Implementation", ViewPanelSupport.status(viewModel.phase().lifecycleStatus()),
                "Verification", workflowStatus(viewModel.workflow(), WorkflowStage.VERIFICATION),
                "Review", ViewPanelSupport.status(overview.reviewStatus()),
                "P0", finding(viewModel, "P0"), "P1", finding(viewModel, "P1"),
                "Done", doneStatus(viewModel.workflow()))));
        body.add(ViewPanelSupport.card("Delivery Summary", ViewPanelSupport.keyValueGrid(
                "Acceptance Criteria", acceptanceSummary(viewModel.acceptanceCriteria()),
                "Architecture Decision", ViewPanelSupport.status(viewModel.overview().architectureStatus()),
                "Review Recommendation", ViewPanelSupport.safe(viewModel.overview().nextRecommendation()),
                "Warning Count", Integer.toString(viewModel.warnings().size()))));
        body.add(ViewPanelSupport.titledText("Next Recommended Action", viewModel.overview().nextRecommendation()));
        if (!viewModel.warnings().isEmpty()) {
            body.add(ViewPanelSupport.titledText("Evidence Warnings", String.join("\n", viewModel.warnings().stream()
                    .map(warning -> ViewPanelSupport.status(warning.severity()) + " — " + warning.message()).toList())));
        }
        add(ViewPanelSupport.scroll(body), java.awt.BorderLayout.CENTER);
        revalidate(); repaint();
    }

    private static String workflowStatus(List<WorkflowNode> nodes, WorkflowStage wanted) {
        return nodes.stream().filter(node -> node.stage() == wanted).findFirst()
                .map(node -> ViewPanelSupport.status(node.lifecycleStatus())).orElse("Unknown");
    }

    private static String dirtyDisplay(ProjectWorkflowViewModel.Header header) {
        if ("DIRTY".equalsIgnoreCase(header.repositoryState())) return "DIRTY";
        if ("CLEAN".equalsIgnoreCase(header.repositoryState())) return "CLEAN";
        return "Unknown (" + ViewPanelSupport.safe(header.repositoryState()) + ")";
    }

    private static String doneStatus(List<WorkflowNode> nodes) {
        return nodes.stream().filter(node -> node.stage() == WorkflowStage.DONE).findFirst()
                .map(node -> ViewPanelSupport.status(node.lifecycleStatus())).orElse("No");
    }

    private static String finding(ProjectWorkflowViewModel viewModel, String severity) {
        return viewModel.review().findingCounts().entrySet().stream()
                .filter(entry -> entry.getKey().name().equals(severity)).map(java.util.Map.Entry::getValue)
                .findFirst().orElse("Unknown");
    }

    private static String acceptanceSummary(List<AcceptanceCriterion> criteria) {
        if (criteria == null || criteria.isEmpty()) return "Verified: 0 / Total: Unknown";
        EnumMap<AcceptanceVerificationStatus, Integer> counts = new EnumMap<>(AcceptanceVerificationStatus.class);
        for (AcceptanceVerificationStatus status : AcceptanceVerificationStatus.values()) counts.put(status, 0);
        for (AcceptanceCriterion criterion : criteria) counts.merge(criterion.verificationStatus(), 1, Integer::sum);
        return "PASS " + counts.get(AcceptanceVerificationStatus.PASS)
                + " / FAIL " + counts.get(AcceptanceVerificationStatus.FAIL)
                + " / BLOCKED " + counts.get(AcceptanceVerificationStatus.BLOCKED)
                + " / NOT VERIFIED " + counts.get(AcceptanceVerificationStatus.NOT_VERIFIED)
                + " (Total " + criteria.size() + ")";
    }
}
