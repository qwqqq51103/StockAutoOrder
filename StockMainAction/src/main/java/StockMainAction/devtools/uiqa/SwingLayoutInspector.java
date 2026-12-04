package StockMainAction.devtools.uiqa;

import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JLayeredPane;
import javax.swing.JRootPane;
import javax.swing.JScrollPane;
import javax.swing.JViewport;

/** Runtime geometry checks with explicit exceptions for overlay and viewport trees. */
public final class SwingLayoutInspector {
    private SwingLayoutInspector() {
    }

    public record Issue(String code, String severity, String path, String component,
            Rectangle bounds, String message) {
        public Map<String, Object> toMap() {
            var result = new LinkedHashMap<String, Object>();
            result.put("code", code);
            result.put("severity", severity);
            result.put("path", path);
            result.put("component", component);
            result.put("bounds", Map.of(
                    "x", bounds.x,
                    "y", bounds.y,
                    "width", bounds.width,
                    "height", bounds.height));
            result.put("message", message);
            return result;
        }
    }

    public record ComponentMetric(String path, String component, String name,
            Rectangle bounds, Rectangle preferredBounds, boolean visible, boolean enabled) {
        public Map<String, Object> toMap() {
            var result = new LinkedHashMap<String, Object>();
            result.put("path", path);
            result.put("component", component);
            result.put("name", name);
            result.put("bounds", rectangle(bounds));
            result.put("preferred", rectangle(preferredBounds));
            result.put("visible", visible);
            result.put("enabled", enabled);
            return result;
        }

        private static Map<String, Integer> rectangle(Rectangle value) {
            return Map.of("x", value.x, "y", value.y,
                    "width", value.width, "height", value.height);
        }
    }

    public record LayoutReport(String root, int componentCount, List<ComponentMetric> components,
            List<Issue> issues) {
        public int issueCount() {
            return issues.size();
        }

        public Map<String, Object> toMap() {
            var result = new LinkedHashMap<String, Object>();
            result.put("root", root);
            result.put("componentCount", componentCount);
            result.put("issueCount", issueCount());
            result.put("components", components.stream().map(ComponentMetric::toMap).toList());
            result.put("issues", issues.stream().map(Issue::toMap).toList());
            return result;
        }
    }

    public static LayoutReport inspect(Component root) {
        if (root == null) {
            return new LayoutReport("null", 0, List.of(), List.of());
        }
        List<ComponentMetric> components = new ArrayList<>();
        List<Issue> issues = new ArrayList<>();
        inspect(root, "root", components, issues, new IdentityHashMap<>());
        return new LayoutReport(describe(root), components.size(), List.copyOf(components), List.copyOf(issues));
    }

    private static void inspect(Component component,
            String path,
            List<ComponentMetric> components,
            List<Issue> issues,
            IdentityHashMap<Component, Boolean> visited) {
        if (visited.put(component, Boolean.TRUE) != null) {
            return;
        }
        Rectangle bounds = component.getBounds();
        Rectangle preferred = component.getPreferredSize() == null
                ? new Rectangle() : new Rectangle(component.getPreferredSize());
        components.add(new ComponentMetric(path, component.getClass().getName(),
                component.getName(), bounds, preferred, component.isVisible(), component.isEnabled()));
        if (component.isVisible()
                && (bounds.width <= 0 || bounds.height <= 0)
                && !isIgnorableZeroSize(component)
                && !isIntentionalEmptyContainer(component)) {
            issues.add(new Issue("ZERO_OR_NEGATIVE_BOUNDS", "P1", path,
                    component.getClass().getName(), bounds,
                    "Visible component has zero or negative geometry."));
        }
        if (!(component instanceof Container container)) {
            return;
        }

        Component[] children = container.getComponents();
        for (int index = 0; index < children.length; index++) {
            Component child = children[index];
            String childPath = path + "." + stableName(child) + "[" + index + "]";
            Rectangle childBounds = child.getBounds();
            if (!isViewportOrOverlay(container)
                    && !isIgnorableInfrastructure(container)
                    && !isIgnorableInfrastructure(child)
                    && isOutside(container, childBounds)) {
                issues.add(new Issue("OUTSIDE_PARENT", "P1", childPath,
                        child.getClass().getName(), childBounds,
                        "Child bounds extend outside the parent content area."));
            }
            inspect(child, childPath, components, issues, visited);
        }
        if (!isViewportOrOverlay(container)) {
            findOverlaps(container, children, path, issues);
        }
    }

    private static void findOverlaps(Container parent,
            Component[] children,
            String parentPath,
            List<Issue> issues) {
        for (int left = 0; left < children.length; left++) {
            Component first = children[left];
            if (!first.isVisible() || first.getWidth() <= 0 || first.getHeight() <= 0) {
                continue;
            }
            for (int right = left + 1; right < children.length; right++) {
                Component second = children[right];
                if (!second.isVisible() || second.getWidth() <= 0 || second.getHeight() <= 0) {
                    continue;
                }
                Rectangle intersection = first.getBounds().intersection(second.getBounds());
                if (!intersection.isEmpty()) {
                    issues.add(new Issue("SIBLING_OVERLAP", "P1",
                            parentPath + "." + stableName(first) + " + " + stableName(second),
                            parent.getClass().getName(), intersection,
                            "Visible siblings overlap outside an overlay/viewport container."));
                }
            }
        }
    }

    private static boolean isOutside(Container parent, Rectangle child) {
        return child.x < 0 || child.y < 0
                || child.x + child.width > parent.getWidth()
                || child.y + child.height > parent.getHeight();
    }

    private static boolean isViewportOrOverlay(Container container) {
        return container instanceof JLayeredPane
                || container instanceof JViewport
                || container instanceof JScrollPane
                || container instanceof JRootPane
                || container instanceof javax.swing.JScrollBar
                || container.getLayout() instanceof javax.swing.OverlayLayout;
    }

    private static boolean isIgnorableInfrastructure(Component component) {
        return component instanceof javax.swing.JScrollBar
                || component.getClass().getName().startsWith("javax.swing.plaf.");
    }

    private static boolean isIgnorableZeroSize(Component component) {
        String className = component.getClass().getName();
        if (className.startsWith("javax.swing.plaf.")
                || component instanceof javax.swing.JScrollBar) {
            return true;
        }
        if (component instanceof javax.swing.JLabel label) {
            return label.getText() == null || label.getText().isBlank();
        }
        return false;
    }

    private static boolean isIntentionalEmptyContainer(Component component) {
        if (!(component instanceof javax.swing.JPanel panel) || component.getName() != null) {
            return false;
        }
        for (Component child : panel.getComponents()) {
            if (!child.isVisible()) {
                continue;
            }
            Rectangle bounds = child.getBounds();
            if (bounds.width > 0 && bounds.height > 0) {
                return false;
            }
            if (child instanceof javax.swing.JLabel label
                    && (label.getText() == null || label.getText().isBlank())) {
                continue;
            }
            if (child instanceof Container) {
                if (!isIntentionalEmptyContainer(child)) {
                    return false;
                }
                continue;
            }
            if (!(child instanceof javax.swing.JLabel label)
                    || (label.getText() != null && !label.getText().isBlank())) {
                return false;
            }
        }
        return true;
    }

    private static String describe(Component component) {
        return component.getName() == null || component.getName().isBlank()
                ? component.getClass().getSimpleName() : component.getName();
    }

    private static String stableName(Component component) {
        String name = component.getName();
        return name == null || name.isBlank() ? component.getClass().getSimpleName() : name;
    }
}
