package StockMainAction.devtools.workflow.view;

import StockMainAction.devtools.workflow.domain.AcceptanceCriterion;
import StockMainAction.devtools.workflow.viewmodel.ProjectWorkflowViewModel;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.GridLayout;

import static StockMainAction.devtools.workflow.domain.WorkflowTypes.AcceptanceVerificationStatus;

/** 逐項顯示 Acceptance Criteria 與其驗證 evidence。 */
public final class AcceptanceCriteriaPanel extends JPanel {
    public AcceptanceCriteriaPanel() {
        setLayout(new BorderLayout());
        setMinimumSize(ViewPanelSupport.minimumPageSize());
        setViewModel(null);
    }

    public void setViewModel(ProjectWorkflowViewModel viewModel) {
        removeAll();
        if (viewModel == null) {
            add(ViewPanelSupport.scroll(ViewPanelSupport.emptyState("Acceptance Criteria", "Loading verification evidence...")), BorderLayout.CENTER);
            revalidate(); repaint(); return;
        }
        JPanel body = ViewPanelSupport.pageBody(new GridLayout(0, 1, 0, 8));
        body.add(ViewPanelSupport.card("Summary", ViewPanelSupport.keyValueGrid("PASS", count(viewModel, AcceptanceVerificationStatus.PASS),
                "FAIL", count(viewModel, AcceptanceVerificationStatus.FAIL),
                "BLOCKED", count(viewModel, AcceptanceVerificationStatus.BLOCKED),
                "NOT VERIFIED", count(viewModel, AcceptanceVerificationStatus.NOT_VERIFIED),
                "Total", viewModel.acceptanceCriteria().isEmpty() ? "Unknown" : Integer.toString(viewModel.acceptanceCriteria().size()))));
        if (viewModel.acceptanceCriteria().isEmpty()) {
            body.add(ViewPanelSupport.emptyState("No Acceptance Criteria", "沒有可顯示的 Acceptance Criteria evidence。"));
        } else {
            for (AcceptanceCriterion criterion : viewModel.acceptanceCriteria()) body.add(row(criterion));
        }
        add(ViewPanelSupport.scroll(body), BorderLayout.CENTER);
        revalidate(); repaint();
    }

    private static JPanel row(AcceptanceCriterion criterion) {
        JPanel row = new JPanel(new BorderLayout(8, 4));
        row.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEtchedBorder(),
                BorderFactory.createEmptyBorder(5, 8, 5, 8)));
        JPanel heading = new JPanel(new BorderLayout(8, 0));
        heading.add(new JLabel(ViewPanelSupport.safe(criterion.id())), BorderLayout.WEST);
        heading.add(new StatusBadge(ViewPanelSupport.status(criterion.verificationStatus())), BorderLayout.EAST);
        row.add(heading, BorderLayout.NORTH);
        row.add(ViewPanelSupport.readOnlyText(criterion.description() + "\nEvidence: "
                + (criterion.evidenceRefs().isEmpty() ? "Unknown" : String.join(", ", criterion.evidenceRefs()))
                + "\nLast verification: " + ViewPanelSupport.timestamp(criterion.lastVerifiedAt())
                + "\n" + ViewPanelSupport.safe(criterion.verificationReason())), BorderLayout.CENTER);
        return row;
    }

    private static String count(ProjectWorkflowViewModel viewModel, AcceptanceVerificationStatus wanted) {
        long count = viewModel.acceptanceCriteria().stream().filter(item -> item.verificationStatus() == wanted).count();
        return viewModel.acceptanceCriteria().isEmpty() ? "Unknown" : Long.toString(count);
    }
}
