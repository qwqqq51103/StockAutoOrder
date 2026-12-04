package StockMainAction.devtools.uiqa;

import java.awt.Component;
import java.awt.Container;
import java.awt.CardLayout;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JList;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import javax.swing.text.JTextComponent;

/** Safe, state-oriented Swing component-tree exploration. */
public final class SwingUiExplorer {
    private static final int MAX_STATES = 32;

    private SwingUiExplorer() {
    }

    @FunctionalInterface
    public interface StateRenderer {
        void render(String stateId) throws Exception;
    }

    public record State(String stateId, String kind, String path, String detail) {
        public Map<String, Object> toMap() {
            var result = new LinkedHashMap<String, Object>();
            result.put("stateId", stateId);
            result.put("kind", kind);
            result.put("path", path);
            result.put("detail", detail);
            return result;
        }
    }

    public record Interactive(String path, String kind, String text, boolean dangerous,
            String actionPolicy, Map<String, Object> metadata) {
        public Map<String, Object> toMap() {
            var result = new LinkedHashMap<String, Object>();
            result.put("path", path);
            result.put("kind", kind);
            result.put("text", text);
            result.put("dangerous", dangerous);
            result.put("actionPolicy", actionPolicy);
            result.put("metadata", metadata);
            return result;
        }
    }

    public record ExplorationResult(List<State> states, List<Interactive> interactives,
            int visitedComponents) {
        public Map<String, Object> toMap() {
            var result = new LinkedHashMap<String, Object>();
            result.put("stateCount", states.size());
            result.put("interactiveCount", interactives.size());
            result.put("visitedComponents", visitedComponents);
            result.put("states", states.stream().map(State::toMap).toList());
            result.put("interactives", interactives.stream().map(Interactive::toMap).toList());
            return result;
        }
    }

    public static ExplorationResult explore(Component root, StateRenderer renderer) throws Exception {
        final ExplorationResult[] result = new ExplorationResult[1];
        SwingUiEdt.runAndWait(() -> result[0] = exploreOnEdt(root, renderer));
        return result[0];
    }

    private static ExplorationResult exploreOnEdt(Component root, StateRenderer renderer)
            throws Exception {
        if (root == null) {
            return new ExplorationResult(List.of(), List.of(), 0);
        }
        List<State> states = new ArrayList<>();
        List<Interactive> interactives = new ArrayList<>();
        IdentityHashMap<Component, Boolean> visited = new IdentityHashMap<>();
        walk(root, "root", states, interactives, visited, renderer);
        return new ExplorationResult(List.copyOf(states), List.copyOf(interactives), visited.size());
    }

    private static void walk(Component component,
            String path,
            List<State> states,
            List<Interactive> interactives,
            IdentityHashMap<Component, Boolean> visited,
            StateRenderer renderer) throws Exception {
        if (visited.put(component, Boolean.TRUE) != null) {
            return;
        }
        addInteractive(component, path, interactives);
        if (states.size() < MAX_STATES && component instanceof JTabbedPane tabs) {
            int original = tabs.getSelectedIndex();
            for (int index = 0; index < tabs.getTabCount() && states.size() < MAX_STATES; index++) {
                tabs.setSelectedIndex(index);
                String title = tabs.getTitleAt(index);
                String stateId = "tab-" + index + "-" + safe(title);
                states.add(new State(stateId, "TAB", path, title));
                renderer.render(stateId);
            }
            if (original >= 0 && original < tabs.getTabCount()) {
                tabs.setSelectedIndex(original);
            }
        }
        if (states.size() < MAX_STATES && component instanceof Container container
                && container.getLayout() instanceof CardLayout cards
                && container.getComponentCount() > 0) {
            Component original = visibleChild(container);
            cards.first(container);
            for (int index = 0; index < container.getComponentCount()
                    && states.size() < MAX_STATES; index++) {
                container.doLayout();
                Component active = visibleChild(container);
                String detail = active == null ? "card-" + index : stableName(active);
                String stateId = "card-" + index + "-" + safe(detail);
                states.add(new State(stateId, "CARD", path, detail));
                renderer.render(stateId);
                cards.next(container);
            }
            if (original != null) {
                cards.first(container);
                for (int index = 0; index < container.getComponentCount(); index++) {
                    if (visibleChild(container) == original) {
                        break;
                    }
                    cards.next(container);
                }
            }
        }
        if (states.size() < MAX_STATES && component instanceof JSplitPane split) {
            int original = split.getDividerLocation();
            for (double proportion : new double[] {0.2, 0.5, 0.8}) {
                split.setDividerLocation(proportion);
                split.doLayout();
                String stateId = "split-" + Math.round(proportion * 100);
                states.add(new State(stateId, "SPLIT", path, stateId));
                renderer.render(stateId);
            }
            if (original >= 0) {
                split.setDividerLocation(original);
            }
        }
        if (states.size() < MAX_STATES && component instanceof JTable table) {
            int[] selected = table.getSelectedRows();
            java.awt.Rectangle visible = table.getVisibleRect();
            if (table.getRowCount() == 0) {
                states.add(new State("table-empty", "TABLE", path, "rows=0"));
                renderer.render("table-empty");
                if (table.getModel() instanceof DefaultTableModel model) {
                    Object[] previewRow = new Object[model.getColumnCount()];
                    java.util.Arrays.fill(previewRow, "Preview");
                    model.addRow(previewRow);
                    table.revalidate();
                    table.doLayout();
                    states.add(new State("table-data", "TABLE", path,
                            "rows=" + table.getRowCount() + ", columns=" + table.getColumnCount()));
                    renderer.render("table-data");
                    model.setRowCount(0);
                }
            } else {
                states.add(new State("table-data", "TABLE", path,
                        "rows=" + table.getRowCount() + ", columns=" + table.getColumnCount()));
                renderer.render("table-data");
                table.setRowSelectionInterval(0, 0);
                states.add(new State("table-selection", "TABLE", path,
                        "rows=" + table.getRowCount() + ", columns=" + table.getColumnCount()));
                renderer.render("table-selection");
                if (table.getRowCount() > 1) {
                    table.scrollRectToVisible(new java.awt.Rectangle(
                            0, table.getHeight(), Math.max(1, table.getWidth()), 1));
                    states.add(new State("table-scroll", "TABLE", path,
                            "rows=" + table.getRowCount() + ", bottom-visible"));
                    renderer.render("table-scroll");
                }
                table.clearSelection();
                for (int row : selected) {
                    if (row >= 0 && row < table.getRowCount()) {
                        table.addRowSelectionInterval(row, row);
                    }
                }
                table.scrollRectToVisible(visible);
            }
        }
        if (component instanceof Container container) {
            Component[] children = container.getComponents();
            for (int index = 0; index < children.length; index++) {
                walk(children[index], path + "." + stableName(children[index]) + "[" + index + "]",
                        states, interactives, visited, renderer);
            }
        }
    }

    private static void addInteractive(Component component, String path,
            List<Interactive> interactives) {
        if (component.getClass().getName().startsWith("javax.swing.plaf.")) {
            return;
        }
        String kind = null;
        String text = "";
        Map<String, Object> metadata = new LinkedHashMap<>();
        if (component instanceof AbstractButton button) {
            kind = Boolean.TRUE.equals(button.getClientProperty("ui.preview.dialogTrigger"))
                    ? "DIALOG_TRIGGER" : component.getClass().getSimpleName();
            text = button.getText() == null ? "" : button.getText();
            metadata.put("selected", button.isSelected());
            if ("DIALOG_TRIGGER".equals(kind)) {
                metadata.put("previewOnly", true);
            }
        } else if (component instanceof JTable table) {
            kind = "JTable";
            metadata.put("rows", table.getRowCount());
            metadata.put("columns", table.getColumnCount());
        } else if (component instanceof JComboBox<?> comboBox) {
            kind = "JComboBox";
            metadata.put("items", comboBox.getItemCount());
            metadata.put("selectedIndex", comboBox.getSelectedIndex());
        } else if (component instanceof JList<?> list) {
            kind = "JList";
            metadata.put("items", list.getModel().getSize());
        } else if (component instanceof JTextComponent textComponent) {
            kind = component.getClass().getSimpleName();
            metadata.put("editable", textComponent.isEditable());
        } else if (component instanceof JTabbedPane tabs) {
            kind = "JTabbedPane";
            metadata.put("tabs", tabs.getTabCount());
        } else if (component instanceof JSplitPane split) {
            kind = "JSplitPane";
            metadata.put("orientation", split.getOrientation());
        }
        if (kind != null) {
            boolean dangerous = SwingUiPreviewMode.isDangerousAction(text);
            interactives.add(new Interactive(path, kind, text, dangerous,
                    dangerous ? "NEVER_CLICK" : "OBSERVE_ONLY", metadata));
        }
    }

    private static String stableName(Component component) {
        String name = component.getName();
        return name == null || name.isBlank() ? component.getClass().getSimpleName() : name;
    }

    private static Component visibleChild(Container container) {
        for (Component child : container.getComponents()) {
            if (child.isVisible()) {
                return child;
            }
        }
        return null;
    }

    private static String safe(String value) {
        if (value == null || value.isBlank()) {
            return "untitled";
        }
        return value.replaceAll("[^A-Za-z0-9_-]+", "_");
    }
}
