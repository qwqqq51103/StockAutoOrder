package StockMainAction.view.ui;

import java.awt.Component;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JViewport;
import javax.swing.BorderFactory;
import javax.swing.border.TitledBorder;

/** Shared presentation styling for the player-facing Swing surface. */
public final class UiPresentationSupport {
    private UiPresentationSupport() {
    }

    /** Applies the current palette to standard Swing children without touching domain state. */
    public static void applyTree(JComponent root, UiTokens.Palette palette) {
        if (root == null || palette == null) return;
        applyComponent(root, palette);
        for (Component child : root.getComponents()) {
            if (child instanceof JComponent component) applyTree(component, palette);
        }
    }

    private static void applyComponent(JComponent component, UiTokens.Palette palette) {
        if (component instanceof JTable table) {
            table.setOpaque(true);
            table.setBackground(palette.input());
            table.setForeground(palette.text());
            table.setGridColor(palette.border());
            table.setSelectionBackground(palette.selection());
            table.setSelectionForeground(palette.text());
            if (table.getTableHeader() != null) {
                table.getTableHeader().setOpaque(true);
                table.getTableHeader().setBackground(palette.elevated());
                table.getTableHeader().setForeground(palette.text());
                table.getTableHeader().setBorder(
                        BorderFactory.createMatteBorder(0, 0, 1, 0, palette.border()));
            }
        } else if (component instanceof JScrollPane scrollPane) {
            scrollPane.setOpaque(true);
            scrollPane.setBackground(palette.surface());
            scrollPane.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, palette.border()));
            if (scrollPane.getViewport() != null) {
                scrollPane.getViewport().setBackground(palette.input());
            }
        } else if (component instanceof JViewport viewport) {
            viewport.setOpaque(true);
            viewport.setBackground(palette.input());
        } else if (component instanceof JTextField || component instanceof JTextArea) {
            component.setOpaque(true);
            component.setBackground(palette.input());
            component.setForeground(palette.text());
        } else if (component instanceof JComboBox<?> comboBox) {
            comboBox.setOpaque(true);
            comboBox.setBackground(palette.input());
            comboBox.setForeground(palette.text());
        } else if (component instanceof JButton button) {
            button.setOpaque(true);
            button.setBackground(palette.elevated());
            button.setForeground(palette.text());
        } else if (component instanceof JTabbedPane tabs) {
            tabs.setOpaque(true);
            tabs.setBackground(palette.surface());
            tabs.setForeground(palette.text());
        } else if (component instanceof JLabel label) {
            label.setForeground(palette.text());
        } else if (component instanceof JPanel) {
            component.setOpaque(true);
            component.setBackground(palette.panel());
            component.setForeground(palette.text());
        } else {
            component.setForeground(palette.text());
        }
        if (component.getBorder() instanceof TitledBorder titledBorder) {
            titledBorder.setTitleColor(palette.text());
            titledBorder.setBorder(BorderFactory.createLineBorder(palette.border()));
        }
    }
}
