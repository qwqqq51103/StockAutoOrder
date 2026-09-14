package StockMainAction.devtools.workflow.view;

import StockMainAction.devtools.workflow.domain.EvidenceRecord;
import StockMainAction.devtools.workflow.viewmodel.ProjectWorkflowViewModel;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;

/** Evidence table 與 read-only detail pane；不顯示 parser raw text。 */
public final class EvidencePanel extends JPanel {
    private static final String[] COLUMNS = {"Type", "Source", "Path", "Provenance", "Parse Status", "Verification", "Timestamp"};
    private final JTextArea details = ViewPanelSupport.readOnlyText("選取 evidence row 查看摘要。");
    private List<EvidenceRecord> currentEvidence = List.of();

    public EvidencePanel() {
        setLayout(new BorderLayout());
        setMinimumSize(ViewPanelSupport.minimumPageSize());
        details.setBorder(BorderFactory.createTitledBorder("Evidence Detail"));
        setViewModel(null);
    }

    public void setViewModel(ProjectWorkflowViewModel viewModel) {
        removeAll();
        currentEvidence = viewModel == null ? List.of() : List.copyOf(viewModel.evidence());
        if (viewModel == null) {
            add(ViewPanelSupport.emptyState("Evidence", "Loading evidence snapshot..."), BorderLayout.CENTER);
            revalidate(); repaint(); return;
        }
        DefaultTableModel model = new DefaultTableModel(COLUMNS, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        for (EvidenceRecord evidence : currentEvidence) {
            model.addRow(new Object[]{ViewPanelSupport.safe(evidence.type()), ViewPanelSupport.safe(evidence.sourceKind()),
                    ViewPanelSupport.safe(evidence.sourcePath()), ViewPanelSupport.status(evidence.provenance()),
                    ViewPanelSupport.status(evidence.parseStatus()), ViewPanelSupport.status(evidence.verificationStatus()),
                    ViewPanelSupport.timestamp(evidence.observedAt())});
        }
        JTable table = new JTable(model);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        table.setFillsViewportHeight(true);
        table.setRowHeight(24);
        table.getSelectionModel().addListSelectionListener(event -> {
            if (event.getValueIsAdjusting()) return;
            int row = table.getSelectedRow();
            if (row < 0) {
                details.setText("選取 evidence row 查看摘要。");
                return;
            }
            int modelRow = table.convertRowIndexToModel(row);
            if (modelRow < currentEvidence.size()) showDetails(currentEvidence.get(modelRow));
        });
        JScrollPane tableScroll = new JScrollPane(table);
        tableScroll.setPreferredSize(new Dimension(760, 360));
        JScrollPane detailScroll = new JScrollPane(details);
        detailScroll.setPreferredSize(new Dimension(420, 360));
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tableScroll, detailScroll);
        split.setResizeWeight(0.62);
        add(split, BorderLayout.CENTER);
        if (currentEvidence.isEmpty()) add(new JLabel("No verification evidence available."), BorderLayout.SOUTH);
        revalidate(); repaint();
    }

    private void showDetails(EvidenceRecord evidence) {
        List<String> lines = new ArrayList<>();
        lines.add("ID: " + ViewPanelSupport.safe(evidence.id()));
        lines.add("Type: " + ViewPanelSupport.safe(evidence.type()));
        lines.add("Source: " + ViewPanelSupport.safe(evidence.sourceKind()));
        lines.add("Path: " + ViewPanelSupport.safe(evidence.sourcePath()));
        lines.add("Provenance: " + ViewPanelSupport.status(evidence.provenance()));
        lines.add("Parse: " + ViewPanelSupport.status(evidence.parseStatus()));
        lines.add("Verification: " + ViewPanelSupport.status(evidence.verificationStatus()));
        lines.add("Observed: " + ViewPanelSupport.timestamp(evidence.observedAt()));
        lines.add("Effective: " + ViewPanelSupport.timestamp(evidence.effectiveAt()));
        lines.add("Superseded By: " + ViewPanelSupport.safe(evidence.supersededBy()));
        lines.add("");
        lines.add("Summary: " + ViewPanelSupport.safe(evidence.summary()));
        lines.add("Details:");
        lines.add(ViewPanelSupport.list(evidence.details()));
        details.setText(String.join("\n", lines));
        details.setCaretPosition(0);
    }
}
