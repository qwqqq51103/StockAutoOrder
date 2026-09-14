package StockMainAction.devtools.workflow.view;

import StockMainAction.devtools.workflow.domain.RoutingRecord;
import StockMainAction.devtools.workflow.domain.WorkflowNode;
import StockMainAction.devtools.workflow.viewmodel.ProjectWorkflowViewModel;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Font;

/** 以 compact cards 呈現 workflow，不引入 graph framework。 */
public final class WorkflowPanel extends JPanel {
    public WorkflowPanel() {
        setLayout(new BorderLayout());
        setMinimumSize(ViewPanelSupport.minimumPageSize());
        setViewModel(null);
    }

    public void setViewModel(ProjectWorkflowViewModel viewModel) {
        removeAll();
        if (viewModel == null) {
            add(ViewPanelSupport.scroll(ViewPanelSupport.emptyState("Workflow", "Loading project workflow snapshot...")), BorderLayout.CENTER);
            revalidate(); repaint(); return;
        }
        JPanel body = ViewPanelSupport.pageBody(new java.awt.GridLayout(0, 1, 0, 8));
        body.add(ViewPanelSupport.card("Active Execution Path",
                ViewPanelSupport.keyValueGrid("Path", viewModel.header().executionPath(), "Current Stage", ViewPanelSupport.stage(viewModel.workflow()))));
        if (viewModel.workflow().isEmpty()) {
            body.add(ViewPanelSupport.emptyState("No workflow nodes", "目前沒有可驗證的 workflow node evidence。"));
        } else {
            for (WorkflowNode node : viewModel.workflow()) body.add(nodeCard(node));
        }
        add(ViewPanelSupport.scroll(body), BorderLayout.CENTER);
        revalidate(); repaint();
    }

    private static JPanel nodeCard(WorkflowNode node) {
        JPanel card = new JPanel(new BorderLayout(10, 5));
        card.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEtchedBorder(),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)));
        String status = ViewPanelSupport.status(node.lifecycleStatus());
        String marker = node.current() ? "  ← YOU ARE HERE" : "";
        JLabel heading = new JLabel(ViewPanelSupport.status(node.stage()) + "  " + ViewPanelSupport.symbolFor(status)
                + " " + status + marker);
        heading.setFont(heading.getFont().deriveFont(Font.BOLD));
        card.add(heading, BorderLayout.NORTH);
        RoutingRecord routing = node.routing();
        String routingText = routing == null ? "Unknown" : ViewPanelSupport.status(routing.status())
                + " / Actual " + ViewPanelSupport.safe(routing.actualModel())
                + " " + ViewPanelSupport.safe(routing.actualReasoning());
        card.add(ViewPanelSupport.keyValueGrid("Executor", node.executor().displayName(),
                "Evidence", node.evidenceRefs().isEmpty() ? "Unknown" : Integer.toString(node.evidenceRefs().size()),
                "Routing", routingText, "Details", ViewPanelSupport.safe(node.details())), BorderLayout.CENTER);
        return card;
    }
}
