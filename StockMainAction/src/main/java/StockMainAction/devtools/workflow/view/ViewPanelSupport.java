package StockMainAction.devtools.workflow.view;

import StockMainAction.devtools.workflow.domain.WorkflowNode;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static StockMainAction.devtools.workflow.domain.WorkflowTypes.WorkflowStage;

final class ViewPanelSupport {
    private static final DateTimeFormatter LOCAL_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.systemDefault());

    private ViewPanelSupport() { }

    static JPanel pageBody(LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setBorder(BorderFactory.createEmptyBorder(12, 16, 16, 16));
        return panel;
    }

    static JPanel card(String title, JComponent content) {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(title),
                BorderFactory.createEmptyBorder(6, 8, 8, 8)));
        panel.add(content, BorderLayout.CENTER);
        return panel;
    }

    static JPanel keyValueGrid(String... pairs) {
        JPanel grid = new JPanel(new GridLayout(0, 2, 10, 6));
        for (int i = 0; i < pairs.length; i += 2) {
            String key = pairs[i];
            String value = i + 1 < pairs.length ? pairs[i + 1] : "Unknown";
            JLabel keyLabel = new JLabel(safe(key));
            keyLabel.setFont(keyLabel.getFont().deriveFont(Font.BOLD));
            grid.add(keyLabel);
            grid.add(new JLabel(safe(value)));
        }
        return grid;
    }

    static JTextArea readOnlyText(String value) {
        JTextArea area = new JTextArea(safe(value));
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setRows(4);
        area.setMargin(new Insets(4, 5, 4, 5));
        area.setOpaque(false);
        return area;
    }

    static JScrollPane scroll(JComponent content) {
        JScrollPane scroll = new JScrollPane(content);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        return scroll;
    }

    static JPanel emptyState(String title, String detail) {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
        JLabel heading = new JLabel(safe(title));
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 16f));
        panel.add(heading, BorderLayout.NORTH);
        panel.add(readOnlyText(detail), BorderLayout.CENTER);
        return panel;
    }

    static JPanel titledText(String title, String value) {
        return card(title, readOnlyText(value));
    }

    static String safe(String value) {
        return value == null || value.isBlank() ? "Unknown" : value;
    }

    static String status(Enum<?> value) {
        return value == null ? "Unknown" : value.name().replace('_', ' ');
    }

    static String list(List<String> values) {
        if (values == null || values.isEmpty()) return "None recorded";
        return String.join("\n", values.stream().map(value -> "• " + safe(value)).toList());
    }

    static String timestamp(Instant value) {
        return value == null ? "Unknown" : LOCAL_TIME.format(value);
    }

    static String path(Path value) {
        return value == null ? "Unknown" : value.toString();
    }

    static WorkflowNode currentNode(List<WorkflowNode> nodes) {
        if (nodes == null) return null;
        return nodes.stream().filter(WorkflowNode::current).findFirst().orElse(null);
    }

    static String stage(List<WorkflowNode> nodes) {
        WorkflowNode node = currentNode(nodes);
        return node == null ? "Unknown" : status(node.stage()) + " / " + status(node.lifecycleStatus());
    }

    static String symbolFor(String status) {
        String normalized = status == null ? "" : status.toUpperCase();
        if (normalized.contains("PASS") || normalized.contains("DONE") || normalized.contains("COMPLETED")) return "●";
        if (normalized.contains("FAIL") || normalized.contains("BLOCK") || normalized.contains("REJECT")) return "■";
        if (normalized.contains("PENDING") || normalized.contains("UNKNOWN") || normalized.contains("INCOMPLETE")) return "◆";
        return "○";
    }

    static Dimension minimumPageSize() { return new Dimension(640, 420); }
}
