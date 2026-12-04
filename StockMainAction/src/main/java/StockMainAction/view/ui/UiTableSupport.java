package StockMainAction.view.ui;

import java.awt.Component;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;

/** Shared, intentionally small table presentation policy. */
public final class UiTableSupport {
    private UiTableSupport() {
    }

    public static void configure(JTable table, int... numericColumns) {
        if (table == null) return;
        table.setRowHeight(UiTokens.TABLE_ROW_HEIGHT);
        table.setFillsViewportHeight(true);
        table.setAutoCreateRowSorter(true);
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setPreferredSize(
                new java.awt.Dimension(0, UiTokens.TABLE_HEADER_HEIGHT));
        table.getTableHeader().setFont(UiTokens.BODY_BOLD_FONT);
        table.setFont(UiTokens.BODY_FONT);
        table.setIntercellSpacing(new java.awt.Dimension(4, 1));
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(false);
        DefaultTableCellRenderer right = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable source, Object value,
                    boolean selected, boolean focused, int row, int column) {
                Component component = super.getTableCellRendererComponent(
                        source, value, selected, focused, row, column);
                setHorizontalAlignment(SwingConstants.RIGHT);
                setFont(UiTokens.NUMERIC_FONT);
                return component;
            }
        };
        right.setHorizontalAlignment(SwingConstants.RIGHT);
        right.setFont(UiTokens.NUMERIC_FONT);
        for (int column : numericColumns) {
            if (column >= 0 && column < table.getColumnCount()) {
                table.getColumnModel().getColumn(column).setCellRenderer(right);
            }
        }
    }
}
