package StockMainAction.devtools.workflow.view;

import StockMainAction.devtools.workflow.domain.PhaseRecord;
import StockMainAction.devtools.workflow.viewmodel.ProjectWorkflowViewModel;

import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.GridLayout;

/** 顯示 Phase contract 與其 evidence 狀態。 */
public final class PhasePanel extends JPanel {
    public PhasePanel() {
        setLayout(new BorderLayout());
        setMinimumSize(ViewPanelSupport.minimumPageSize());
        setViewModel(null);
    }

    public void setViewModel(ProjectWorkflowViewModel viewModel) {
        removeAll();
        if (viewModel == null) {
            add(ViewPanelSupport.scroll(ViewPanelSupport.emptyState("Phases", "Loading project phase specification...")), BorderLayout.CENTER);
            revalidate(); repaint(); return;
        }
        PhaseRecord phase = viewModel.phase();
        JPanel body = ViewPanelSupport.pageBody(new GridLayout(0, 1, 0, 10));
        if (phase.artifactStatus() == StockMainAction.devtools.workflow.domain.WorkflowTypes.ParseStatus.MISSING) {
            body.add(ViewPanelSupport.emptyState("Phase Specification — Missing",
                    "Scope cannot be fully verified."));
        }
        body.add(ViewPanelSupport.card("Phase Contract", ViewPanelSupport.keyValueGrid(
                "Phase ID", phase.id(), "Title", phase.title(), "Goal", phase.goal(),
                "Execution Path", ViewPanelSupport.status(phase.executionPath()),
                "Status", ViewPanelSupport.status(phase.lifecycleStatus()),
                "Artifact", ViewPanelSupport.status(phase.artifactStatus()),
                "Architecture Decision", phase.architectureDecisionRef(),
                "Review", ViewPanelSupport.status(phase.reviewStatus()))));
        body.add(ViewPanelSupport.card("Scope and Boundary", ViewPanelSupport.keyValueGrid(
                "In Scope", ViewPanelSupport.list(phase.inScope()),
                "Out of Scope", ViewPanelSupport.list(phase.outOfScope()),
                "Affected Files", ViewPanelSupport.list(phase.affectedFiles()),
                "Affected Modules", ViewPanelSupport.list(phase.affectedModules()),
                "Affected Contracts", ViewPanelSupport.list(phase.affectedContracts()),
                "Implementer Boundary", phase.implementerBoundary())));
        body.add(ViewPanelSupport.card("Delivery and Risk", ViewPanelSupport.keyValueGrid(
                "Dependencies", ViewPanelSupport.list(phase.dependencies()),
                "Acceptance Criteria", ViewPanelSupport.list(phase.acceptanceCriteriaRefs()),
                "Test Strategy", ViewPanelSupport.list(phase.testStrategy()),
                "Risks", ViewPanelSupport.list(phase.risks()),
                "Rollback", ViewPanelSupport.list(phase.rollback()),
                "Residual Risks", ViewPanelSupport.list(phase.residualRisks()),
                "Open Questions", ViewPanelSupport.list(phase.openQuestions()))));
        add(ViewPanelSupport.scroll(body), BorderLayout.CENTER);
        revalidate(); repaint();
    }
}
