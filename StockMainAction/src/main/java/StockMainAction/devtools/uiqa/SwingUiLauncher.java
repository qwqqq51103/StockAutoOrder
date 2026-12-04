package StockMainAction.devtools.uiqa;

import java.awt.Component;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ServiceLoader;

/** Safe preview launcher that never starts the production JFrame entry point. */
public final class SwingUiLauncher {
    private SwingUiLauncher() {
    }

    public record PreviewRoot(String id, String className, String sourcePath,
            SwingUiDiscovery.Kind kind, Component component) {
        public java.util.Map<String, Object> toMap() {
            var result = new LinkedHashMap<String, Object>();
            result.put("id", id);
            result.put("className", className);
            result.put("sourcePath", sourcePath);
            result.put("kind", kind.name());
            result.put("component", component.getClass().getName());
            result.put("name", component.getName());
            return result;
        }
    }

    public record Skipped(String className, String sourcePath, String reason) {
        public java.util.Map<String, Object> toMap() {
            return MapBuilder.of("className", className, "sourcePath", sourcePath, "reason", reason);
        }
    }

    public record LaunchResult(List<PreviewRoot> roots, List<Skipped> skipped) {
        public java.util.Map<String, Object> toMap() {
            var result = new LinkedHashMap<String, Object>();
            result.put("roots", roots.stream().map(PreviewRoot::toMap).toList());
            result.put("skipped", skipped.stream().map(Skipped::toMap).toList());
            return result;
        }
    }

    public static LaunchResult launch(List<SwingUiDiscovery.Candidate> candidates,
            ClassLoader classLoader,
            int maxRoots) throws Exception {
        SwingUiPreviewMode.enable();
        List<PreviewRoot> roots = new ArrayList<>();
        List<Skipped> skipped = new ArrayList<>();
        List<SwingUiDiscovery.Candidate> ordered = candidates == null ? List.of() : candidates.stream()
                .sorted(Comparator.comparingInt(SwingUiLauncher::rank)
                        .thenComparing(SwingUiDiscovery.Candidate::className))
                .toList();
        for (SwingUiPreviewProvider provider : ServiceLoader.load(
                SwingUiPreviewProvider.class, classLoader)) {
            if (roots.size() >= maxRoots) {
                break;
            }
            try {
                Component component = createProvider(provider);
                String id = "provider-" + safe(provider.id());
                component.setName(component.getName() == null ? id : component.getName());
                roots.add(new PreviewRoot(id, provider.getClass().getName(), "service-loader",
                        SwingUiDiscovery.Kind.PANEL, component));
            } catch (RuntimeException ex) {
                skipped.add(new Skipped(provider.getClass().getName(), "service-loader",
                        "preview-provider-failed:" + ex.getClass().getSimpleName()));
            }
        }
        for (SwingUiDiscovery.Candidate candidate : ordered) {
            if (roots.size() >= maxRoots) {
                break;
            }
            if (!candidate.noArgConstructor()) {
                skipped.add(new Skipped(candidate.className(), candidate.sourcePath(), "no-public-no-arg-constructor"));
                continue;
            }
            if (candidate.kind() != SwingUiDiscovery.Kind.PANEL) {
                skipped.add(new Skipped(candidate.className(), candidate.sourcePath(),
                        "window-requires-explicit-preview-provider"));
                continue;
            }
            String shellReason = productionShellReason(candidate);
            if (shellReason != null) {
                skipped.add(new Skipped(candidate.className(), candidate.sourcePath(), shellReason));
                continue;
            }
            try {
                Component component = createReflective(candidate.className(), classLoader);
                String id = "screen-" + safe(candidate.className());
                component.setName(component.getName() == null ? id : component.getName());
                roots.add(new PreviewRoot(id, candidate.className(), candidate.sourcePath(),
                        candidate.kind(), component));
            } catch (Throwable ex) {
                skipped.add(new Skipped(candidate.className(), candidate.sourcePath(),
                        "construction-failed:" + ex.getClass().getSimpleName()));
            }
        }
        return new LaunchResult(List.copyOf(roots), List.copyOf(skipped));
    }

    public static void close(PreviewRoot root) throws Exception {
        if (root == null || root.component() == null) {
            return;
        }
        Runnable close = () -> {
            Component component = root.component();
            try {
                if (component instanceof AutoCloseable closeable) {
                    closeable.close();
                    return;
                }
                Method dispose = component.getClass().getMethod("dispose");
                dispose.invoke(component);
            } catch (NoSuchMethodException ignored) {
                // Most panels have no lifecycle method.
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        };
        SwingUiEdt.runAndWait(close::run);
    }

    private static Component createProvider(SwingUiPreviewProvider provider) {
        final Component[] result = new Component[1];
        try {
            SwingUiEdt.runAndWait(() -> result[0] = provider.createPreview());
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
        return result[0];
    }

    private static Component createReflective(String className, ClassLoader classLoader)
            throws Exception {
        final Component[] result = new Component[1];
        final Exception[] failure = new Exception[1];
        Runnable task = () -> {
            try {
                Class<?> type = Class.forName(className, true, classLoader);
                if (!Component.class.isAssignableFrom(type)) {
                    throw new IllegalArgumentException("not a Component: " + className);
                }
                Constructor<?> constructor = type.getDeclaredConstructor();
                if (!constructor.canAccess(null)) {
                    constructor.setAccessible(true);
                }
                result[0] = (Component) constructor.newInstance();
            } catch (Exception ex) {
                failure[0] = ex;
            }
        };
        SwingUiEdt.runAndWait(task::run);
        if (failure[0] != null) {
            throw failure[0];
        }
        return result[0];
    }

    private static String productionShellReason(SwingUiDiscovery.Candidate candidate) {
        String name = candidate.className().toLowerCase(java.util.Locale.ROOT);
        String source = candidate.sourcePath().toLowerCase(java.util.Locale.ROOT);
        if (candidate.className().contains("$")) {
            return "nested-component-not-a-preview-root";
        }
        if (!candidate.runtimeSignals().isEmpty()) {
            return "external-runtime-signals-require-preview-provider:" + candidate.runtimeSignals();
        }
        if (source.contains("devtools/") || source.contains("workflow/")) {
            return "devtools-ui-excluded-from-product-preview";
        }
        if (name.contains("mainview") || name.contains("controlview")
                || name.contains("tradingdesktoppanel") || name.contains("formaltradingscreen")
                || name.contains("quicktrade") || name.contains("orderentry")) {
            return "production-shell-or-command-surface-requires-runtime";
        }
        return null;
    }

    private static int rank(SwingUiDiscovery.Candidate candidate) {
        String name = candidate.className().toLowerCase(java.util.Locale.ROOT);
        if (name.contains("trading")) {
            return 0;
        }
        if (name.contains("market") || name.contains("orderbook") || name.contains("portfolio")) {
            return 1;
        }
        if (name.contains("main")) {
            return 3;
        }
        return 2;
    }

    private static String safe(String value) {
        return value.replaceAll("[^A-Za-z0-9_.-]+", "_");
    }

    private static final class MapBuilder {
        private MapBuilder() {
        }

        static java.util.Map<String, Object> of(Object... values) {
            var result = new LinkedHashMap<String, Object>();
            for (int index = 0; index + 1 < values.length; index += 2) {
                result.put(String.valueOf(values[index]), values[index + 1]);
            }
            return result;
        }
    }
}
