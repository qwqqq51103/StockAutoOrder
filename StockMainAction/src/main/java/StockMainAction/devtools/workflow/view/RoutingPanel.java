package StockMainAction.devtools.workflow.view;

import StockMainAction.devtools.workflow.domain.RoutingRecord;
import StockMainAction.devtools.workflow.viewmodel.ProjectWorkflowViewModel;

import javax.swing.JTable;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;

/** 清楚區分 Preferred、Configured、Requested、Actual 與 Executor。 */
public final class RoutingPanel extends JPanel {
    private static final String[] COLUMNS = {"Role", "Preferred", "Configured", "Requested", "Actual", "Executor", "Status"};

    public RoutingPanel() {
        setLayout(new BorderLayout());
        setMinimumSize(ViewPanelSupport.minimumPageSize());
        setViewModel(null);
    }

    public void setViewModel(ProjectWorkflowViewModel viewModel) {
        removeAll();
        if (viewModel == null) {
            add(ViewPanelSupport.emptyState("Routing", "Loading runtime routing evidence..."), BorderLayout.CENTER);
            revalidate(); repaint(); return;
        }
        DefaultTableModel model = new DefaultTableModel(COLUMNS, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        for (RoutingRecord record : viewModel.routing()) {
            model.addRow(new Object[]{ViewPanelSupport.status(record.role()), pair(record.preferredModel(), record.preferredReasoning()),
                    pair(record.configuredModel(), record.configuredReasoning()), pair(record.requestedModel(), record.requestedReasoning()),
                    pair(record.actualModel(), record.actualReasoning()), record.executor().displayName(), ViewPanelSupport.status(record.status())});
        }
        JTable table = new JTable(model);
        table.setAutoCreateRowSorter(true);
        table.setFillsViewportHeight(true);
        table.setRowHeight(24);
        table.setToolTipText("Actual 只有在 live evidence 存在時才會填入");
        add(new JScrollPane(table), BorderLayout.CENTER);
        revalidate(); repaint();
    }

    private static String pair(String model, String reasoning) {
        return ViewPanelSupport.safe(model) + " / " + ViewPanelSupport.safe(reasoning);
    }
}
