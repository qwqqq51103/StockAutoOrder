package StockMainAction.devtools.uiqa;

import java.awt.Component;
import java.awt.Dimension;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Coordinates discovery, preview rendering, exploration, and artifact output. */
public final class SwingUiQaRunner {
    private SwingUiQaRunner() {
    }

    public record Config(Path projectRoot, Path sourceRoot, Path outputRoot, int maxRoots) {
        public static Config fromSystemProperties() {
            Path current = Path.of(System.getProperty("user.dir", "."))
                    .toAbsolutePath().normalize();
            Path projectRoot = propertyPath("ui.qa.projectRoot", detectProjectRoot(current));
            Path sourceRoot = propertyPath("ui.qa.sourceRoot",
                    projectRoot.resolve("StockMainAction/src/main/java"));
            Path outputRoot = propertyPath("ui.qa.output",
                    projectRoot.resolve("artifacts/ui-qa"));
            int maxRoots = integerProperty("ui.qa.maxRoots", 8);
            return new Config(projectRoot, sourceRoot, outputRoot, Math.max(1, maxRoots));
        }

        private static Path propertyPath(String key, Path fallback) {
            String value = System.getProperty(key);
            return value == null || value.isBlank()
                    ? fallback.toAbsolutePath().normalize()
                    : Path.of(value).toAbsolutePath().normalize();
        }

        private static int integerProperty(String key, int fallback) {
            try {
                return Integer.parseInt(System.getProperty(key, Integer.toString(fallback)));
            } catch (NumberFormatException ex) {
                return fallback;
            }
        }

        private static Path detectProjectRoot(Path current) {
            if (Files.isDirectory(current.resolve("StockMainAction/src/main/java"))) {
                return current;
            }
            if (Files.isDirectory(current.resolve("src/main/java"))
                    && current.getFileName() != null
                    && current.getFileName().toString().equalsIgnoreCase("StockMainAction")) {
                return current.getParent();
            }
            return current;
        }
    }

    public record RunSummary(Path runDirectory, int runNumber, String status,
            int discoveredCandidates, int renderedScreenshots, int componentCount,
            int inspectorIssues, String baselineKind) {
        public Map<String, Object> toMap() {
            var result = new LinkedHashMap<String, Object>();
            result.put("runDirectory", runDirectory.toString());
            result.put("runNumber", runNumber);
            result.put("status", status);
            result.put("discoveredCandidates", discoveredCandidates);
            result.put("renderedScreenshots", renderedScreenshots);
            result.put("componentCount", componentCount);
            result.put("inspectorIssues", inspectorIssues);
            result.put("baselineKind", baselineKind);
            return result;
        }
    }

    public static RunSummary run(Config config) throws Exception {
        SwingUiPreviewMode.enable();
        Path outputRoot = config.outputRoot().toAbsolutePath().normalize();
        Files.createDirectories(outputRoot);
        int runNumber = nextRunNumber(outputRoot);
        Path runDirectory = outputRoot.resolve(String.format("run-%03d", runNumber));
        Path beforeDirectory = runDirectory.resolve("before");
        Path afterDirectory = runDirectory.resolve("after");
        Files.createDirectories(runDirectory);

        List<SwingUiDiscovery.Candidate> candidates = SwingUiDiscovery.discover(config.sourceRoot());
        SwingUiImpactAnalyzer.Impact impact = SwingUiImpactAnalyzer.analyze(
                config.projectRoot(), config.sourceRoot(), candidates);
        Set<String> selectedNames = new HashSet<>(impact.affectedUi());
        List<SwingUiDiscovery.Candidate> selected = candidates.stream()
                .filter(candidate -> selectedNames.isEmpty() || selectedNames.contains(candidate.className()))
                .toList();
        if (selected.isEmpty()) {
            selected = candidates;
        }

        SwingUiJson.write(runDirectory.resolve("ui-registry.json"),
                SwingUiDiscovery.registry(config.sourceRoot(), candidates));
        SwingUiJson.write(runDirectory.resolve("affected-ui.json"), impact.toMap());

        Path previousAfter = previousAfter(outputRoot, runNumber);
        String baselineKind;
        PassSnapshot before;
        PassSnapshot after;
        if (previousAfter != null) {
            copyDirectory(previousAfter, beforeDirectory);
            baselineKind = "previous-run-after";
            after = capturePass(selected, config.maxRoots(), afterDirectory);
            before = loadPreviousSnapshot(previousAfter, beforeDirectory);
        } else {
            baselineKind = "same-run-initial-pass";
            PassSnapshot initial = capturePass(selected, config.maxRoots(), beforeDirectory);
            copyDirectory(beforeDirectory, afterDirectory);
            before = initial;
            after = relocate(initial, afterDirectory);
        }

        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("schemaVersion", 1);
        manifest.put("run", runNumber);
        manifest.put("staticRegistry", SwingUiDiscovery.registry(config.sourceRoot(), candidates));
        manifest.put("impact", impact.toMap());
        manifest.put("selectedCandidateCount", selected.size());
        manifest.put("after", after.payload().get("launch"));
        manifest.put("screens", after.payload().get("screens"));
        SwingUiJson.write(runDirectory.resolve("ui-manifest.json"), manifest);

        Map<String, Object> layoutReport = new LinkedHashMap<>();
        layoutReport.put("schemaVersion", 1);
        layoutReport.put("run", runNumber);
        layoutReport.put("baselineKind", baselineKind);
        layoutReport.put("before", before.payload());
        layoutReport.put("after", after.payload());
        SwingUiJson.write(runDirectory.resolve("ui-report.json"), layoutReport);

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("schemaVersion", 1);
        report.put("title", "Autonomous Swing QA");
        report.put("run", runNumber);
        String overallStatus = after.screenshots() == 0
                ? "NO_SAFE_PREVIEW_ROOT"
                : after.issues() == 0 ? "PASS" : "WARNING";
        report.put("status", overallStatus);
        report.put("scope", impact.scope());
        report.put("affectedUi", impact.affectedUi());
        int safePreviewRootCount = 0;
        Object launchValue = after.payload().get("launch");
        if (launchValue instanceof Map<?, ?> launch
                && launch.get("rootCount") instanceof Number number) {
            safePreviewRootCount = number.intValue();
        }
        report.put("discovery", Map.of(
                "candidateCount", candidates.size(),
                "selectedCandidateCount", selected.size(),
                "safePreviewRootCount", safePreviewRootCount));
        report.put("rendering", Map.of(
                "screenshotCount", after.screenshots(),
                "componentCount", after.componentCount(),
                "output", afterDirectory.toString()));
        report.put("inspector", Map.of(
                "status", after.issues() == 0 ? "PASS" : "WARNING",
                "issueCount", after.issues(),
                "report", runDirectory.resolve("ui-report.json").toString()));
        report.put("visualReview", Map.of(
                "status", "PENDING_AGENT_REVIEW",
                "instruction", "Read representative PNGs with the visual inspection tool before accepting the run."));
        report.put("regression", regressionReport(
                baselineKind, beforeDirectory, afterDirectory, before, after));
        report.put("native", Map.of("status", "NOT_EXECUTED", "reason", "Headless offscreen QA is the primary path."));
        report.put("safety", Map.of(
                "previewMode", SwingUiPreviewMode.enabled(),
                "dangerousActions", "NEVER_CLICK",
                "productionWindows", "SKIPPED_UNLESS_PREVIEW_PROVIDER"));
        SwingUiJson.write(runDirectory.resolve("report.json"), report);

        RunSummary summary = new RunSummary(runDirectory, runNumber, String.valueOf(report.get("status")),
                candidates.size(), after.screenshots(), after.componentCount(), after.issues(), baselineKind);
        System.out.println("Autonomous Swing QA: " + SwingUiJsonSummary.format(summary));
        return summary;
    }

    public static void main(String[] args) throws Exception {
        run(Config.fromSystemProperties());
    }

    private record PassSnapshot(Map<String, Object> payload, int screenshots,
            int componentCount, int issues) {
    }

    private static PassSnapshot relocate(PassSnapshot snapshot, Path directory) {
        Map<String, Object> payload = new LinkedHashMap<>(snapshot.payload());
        payload.put("directory", directory.toAbsolutePath().normalize().toString());
        return new PassSnapshot(payload, snapshot.screenshots(), snapshot.componentCount(),
                snapshot.issues());
    }

    private static PassSnapshot loadPreviousSnapshot(Path previousAfter, Path beforeDirectory) {
        Path reportPath = previousAfter.getParent().resolve("ui-report.json");
        try {
            Map<String, Object> report = SwingUiJson.readMap(reportPath);
            Object after = report.get("after");
            if (after instanceof Map<?, ?> afterMap) {
                Map<String, Object> payload = copyMap(afterMap);
                payload.put("directory", beforeDirectory.toAbsolutePath().normalize().toString());
                return new PassSnapshot(payload,
                        numberValue(payload.get("screenshotCount")),
                        numberValue(payload.get("componentCount")),
                        numberValue(payload.get("issueCount")));
            }
        } catch (IOException ignored) {
            // Keep the copied image baseline even if an older report is unavailable.
        }
        return new PassSnapshot(Map.of(
                "status", "COPIED_FROM_PREVIOUS_RUN",
                "directory", beforeDirectory.toString()), 0, 0, 0);
    }

    private static Map<String, Object> regressionReport(String baselineKind,
            Path beforeDirectory, Path afterDirectory,
            PassSnapshot before, PassSnapshot after) throws IOException {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("availability", baselineKind.equals("previous-run-after")
                ? "AVAILABLE" : "INITIAL_BASELINE");
        result.put("baselineKind", baselineKind);
        result.put("beforeDirectory", beforeDirectory.toString());
        result.put("afterDirectory", afterDirectory.toString());
        result.put("screenshotCountDelta", after.screenshots() - before.screenshots());
        result.put("componentCountDelta", after.componentCount() - before.componentCount());
        result.put("inspectorIssueDelta", after.issues() - before.issues());

        Map<String, String> beforePng = pngHashes(beforeDirectory);
        Map<String, String> afterPng = pngHashes(afterDirectory);
        Set<String> shared = new LinkedHashSet<>(beforePng.keySet());
        shared.retainAll(afterPng.keySet());
        int identical = 0;
        int changed = 0;
        for (String relative : shared) {
            if (beforePng.get(relative).equals(afterPng.get(relative))) {
                identical++;
            } else {
                changed++;
            }
        }
        Set<String> added = new LinkedHashSet<>(afterPng.keySet());
        added.removeAll(beforePng.keySet());
        Set<String> removed = new LinkedHashSet<>(beforePng.keySet());
        removed.removeAll(afterPng.keySet());
        result.put("screenshots", Map.of(
                "before", beforePng.size(),
                "after", afterPng.size(),
                "identical", identical,
                "changed", changed,
                "added", added.size(),
                "removed", removed.size()));

        Set<String> beforeRoots = screenRoots(before.payload());
        Set<String> afterRoots = screenRoots(after.payload());
        Set<String> missingRoots = new LinkedHashSet<>(beforeRoots);
        missingRoots.removeAll(afterRoots);
        Set<String> addedRoots = new LinkedHashSet<>(afterRoots);
        addedRoots.removeAll(beforeRoots);
        result.put("roots", Map.of(
                "before", beforeRoots,
                "after", afterRoots,
                "missing", missingRoots,
                "added", addedRoots));

        boolean regression = !missingRoots.isEmpty()
                || !removed.isEmpty()
                || after.issues() > before.issues();
        result.put("status", baselineKind.equals("previous-run-after")
                ? regression ? "WARNING" : "PASS"
                : "INITIAL_BASELINE");
        return result;
    }

    private static Map<String, String> pngHashes(Path directory) throws IOException {
        if (!Files.isDirectory(directory)) {
            return Map.of();
        }
        Map<String, String> hashes = new LinkedHashMap<>();
        try (var paths = Files.walk(directory)) {
            for (Path path : paths.filter(Files::isRegularFile)
                    .filter(file -> file.getFileName().toString().endsWith(".png"))
                    .sorted().toList()) {
                hashes.put(directory.relativize(path).toString().replace('\\', '/'), sha256(path));
            }
        }
        return hashes;
    }

    private static String sha256(Path path) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (var input = Files.newInputStream(path)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) >= 0) {
                    if (read > 0) {
                        digest.update(buffer, 0, read);
                    }
                }
            }
            StringBuilder result = new StringBuilder(64);
            for (byte value : digest.digest()) {
                result.append(String.format("%02x", value & 0xff));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required for UI regression artifacts", ex);
        }
    }

    private static Set<String> screenRoots(Map<String, Object> payload) {
        Set<String> roots = new LinkedHashSet<>();
        Object screens = payload.get("screens");
        if (!(screens instanceof List<?> screenList)) {
            return roots;
        }
        for (Object value : screenList) {
            if (!(value instanceof Map<?, ?> screen)) {
                continue;
            }
            Object root = screen.get("root");
            if (root instanceof Map<?, ?> rootMap && rootMap.get("id") != null) {
                roots.add(String.valueOf(rootMap.get("id")));
            } else if (root != null) {
                roots.add(String.valueOf(root));
            }
        }
        return roots;
    }

    private static Map<String, Object> copyMap(Map<?, ?> source) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            if (entry.getKey() != null) {
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        }
        return result;
    }

    private static int numberValue(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }

    private static PassSnapshot capturePass(List<SwingUiDiscovery.Candidate> candidates,
            int maxRoots,
            Path directory) throws Exception {
        Files.createDirectories(directory);
        SwingUiLauncher.LaunchResult launch = SwingUiLauncher.launch(candidates,
                Thread.currentThread().getContextClassLoader(), maxRoots);
        List<Map<String, Object>> screens = new ArrayList<>();
        int screenshotCount = 0;
        int componentCount = 0;
        int issues = 0;
        for (SwingUiLauncher.PreviewRoot root : launch.roots()) {
            List<Dimension> dimensions = dimensions(root.component());
            List<Map<String, Object>> screenshots = new ArrayList<>();
            List<Map<String, Object>> layouts = new ArrayList<>();
            Dimension defaultSize = new Dimension(1280, 720);
            for (Dimension dimension : dimensions) {
                String suffix = dimension.width + "x" + dimension.height;
                Path path = directory.resolve("screenshots")
                        .resolve(safe(root.id()) + "__initial__" + suffix + ".png");
                SwingScreenshotRenderer.RenderedScreenshot rendered =
                        SwingScreenshotRenderer.render(root.component(), dimension, path);
                screenshots.add(rendered.toMap());
                screenshotCount++;
                SwingLayoutInspector.LayoutReport report = SwingLayoutInspector.inspect(root.component());
                Map<String, Object> layout = new LinkedHashMap<>(report.toMap());
                layout.put("resolution", suffix);
                layouts.add(layout);
                componentCount += report.componentCount();
                issues += report.issueCount();
                if (dimension.width == 1280 && dimension.height == 720) {
                    defaultSize = dimension;
                }
            }
            final Dimension stateSize = defaultSize;
            Map<String, Integer> stateOccurrences = new HashMap<>();
            SwingUiExplorer.ExplorationResult exploration = SwingUiExplorer.explore(root.component(), stateId -> {
                int occurrence = stateOccurrences.merge(stateId, 1, Integer::sum);
                String uniqueStateId = occurrence == 1
                        ? stateId : stateId + "-" + occurrence;
                Path statePath = directory.resolve("screenshots")
                        .resolve(safe(root.id()) + "__state__" + safe(uniqueStateId)
                                + "__" + stateSize.width + "x" + stateSize.height + ".png");
                SwingScreenshotRenderer.render(root.component(), stateSize, statePath);
            });
            for (SwingUiExplorer.State state : exploration.states()) {
                screenshotCount++;
            }
            Map<String, Object> screen = new LinkedHashMap<>();
            screen.put("root", root.toMap());
            screen.put("dimensions", dimensions.stream().map(SwingUiQaRunner::dimensionMap).toList());
            screen.put("screenshots", screenshots);
            screen.put("layouts", layouts);
            screen.put("exploration", exploration.toMap());
            screens.add(screen);
            SwingUiLauncher.close(root);
        }

        Map<String, Object> launchMap = new LinkedHashMap<>();
        launchMap.put("rootCount", launch.roots().size());
        launchMap.put("roots", launch.roots().stream().map(SwingUiLauncher.PreviewRoot::toMap).toList());
        launchMap.put("skippedCount", launch.skipped().size());
        launchMap.put("skipped", launch.skipped().stream().map(SwingUiLauncher.Skipped::toMap).toList());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("directory", directory.toString());
        payload.put("launch", launchMap);
        payload.put("screens", screens);
        payload.put("screenshotCount", screenshotCount);
        payload.put("componentCount", componentCount);
        payload.put("issueCount", issues);
        return new PassSnapshot(payload, screenshotCount, componentCount, issues);
    }

    private static List<Dimension> dimensions(Component component) {
        Set<String> seen = new LinkedHashSet<>();
        List<Dimension> dimensions = new ArrayList<>();
        addDimension(dimensions, seen, component.getMinimumSize(), "minimum");
        addDimension(dimensions, seen, component.getPreferredSize(), "preferred");
        addDimension(dimensions, seen, new Dimension(1280, 720), "default");
        addDimension(dimensions, seen, new Dimension(1366, 768), "matrix");
        addDimension(dimensions, seen, new Dimension(1440, 900), "matrix");
        addDimension(dimensions, seen, new Dimension(1920, 1080), "matrix");
        return List.copyOf(dimensions);
    }

    private static void addDimension(List<Dimension> dimensions, Set<String> seen,
            Dimension value, String label) {
        if (value == null || value.width <= 0 || value.height <= 0
                || value.width > 3840 || value.height > 2160) {
            return;
        }
        String key = value.width + "x" + value.height;
        if (seen.add(key)) {
            dimensions.add(new Dimension(value));
        }
    }

    private static Map<String, Object> dimensionMap(Dimension dimension) {
        return Map.of("width", dimension.width, "height", dimension.height);
    }

    private static int nextRunNumber(Path outputRoot) throws IOException {
        try (var paths = Files.list(outputRoot)) {
            return paths.map(path -> path.getFileName().toString())
                    .filter(name -> name.matches("run-\\d{3}"))
                    .map(name -> Integer.parseInt(name.substring(4)))
                    .max(Comparator.naturalOrder())
                    .orElse(0) + 1;
        }
    }

    private static Path previousAfter(Path outputRoot, int currentRun) throws IOException {
        try (var paths = Files.list(outputRoot)) {
            return paths.filter(Files::isDirectory)
                    .filter(path -> path.getFileName().toString().matches("run-\\d{3}"))
                    .filter(path -> !path.getFileName().toString().equals(String.format("run-%03d", currentRun)))
                    .sorted(Comparator.comparing(Path::toString).reversed())
                    .map(path -> path.resolve("after"))
                    .filter(Files::isDirectory)
                    .findFirst().orElse(null);
        }
    }

    private static void copyDirectory(Path source, Path destination) throws IOException {
        if (source == null || !Files.isDirectory(source)) {
            return;
        }
        try (var paths = Files.walk(source)) {
            for (Path path : paths.toList()) {
                Path target = destination.resolve(source.relativize(path));
                if (Files.isDirectory(path)) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(path, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private static String safe(String value) {
        return value.replaceAll("[^A-Za-z0-9_.-]+", "_");
    }

    private static final class SwingUiJsonSummary {
        private SwingUiJsonSummary() {
        }

        static String format(RunSummary summary) {
            return "run=" + summary.runNumber()
                    + ", status=" + summary.status()
                    + ", candidates=" + summary.discoveredCandidates()
                    + ", screenshots=" + summary.renderedScreenshots()
                    + ", components=" + summary.componentCount()
                    + ", inspectorIssues=" + summary.inspectorIssues()
                    + ", artifacts=" + summary.runDirectory();
        }
    }
}
