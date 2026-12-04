package StockMainAction.devtools.uiqa;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Static source discovery for Swing windows, panels, and navigation containers. */
public final class SwingUiDiscovery {
    private static final Pattern PACKAGE = Pattern.compile(
            "(?m)^\\s*package\\s+([A-Za-z_$][\\w$]*(?:\\.[A-Za-z_$][\\w$]*)*)\\s*;");
    private static final Pattern TYPE = Pattern.compile(
            "(?m)(public\\s+|protected\\s+|private\\s+)?"
                    + "(?:abstract\\s+|final\\s+)?class\\s+([A-Za-z_$][\\w$]*)"
                    + "\\s+extends\\s+(JFrame|JDialog|JPanel|Window|Dialog)\\b");
    private static final Pattern NAME = Pattern.compile("setName\\s*\\(\\s*\"([^\"]+)\"\\s*\\)");
    private static final Pattern NEW_TYPE = Pattern.compile("\\bnew\\s+([A-Z][A-Za-z0-9_$]*)\\s*\\(");

    private SwingUiDiscovery() {
    }

    public enum Kind {
        FRAME, DIALOG, PANEL
    }

    public record Candidate(
            String className,
            String sourcePath,
            Kind kind,
            boolean publicType,
            boolean noArgConstructor,
            boolean mainEntry,
            boolean usesInvokeLater,
            boolean usesContentPane,
            boolean usesTabs,
            boolean usesSplitPane,
            boolean usesCardLayout,
            boolean usesDialogs,
            List<String> componentNames,
            List<String> referencedTypes,
            List<String> runtimeSignals) {
        public Map<String, Object> toMap() {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("className", className);
            result.put("sourcePath", sourcePath);
            result.put("kind", kind.name());
            result.put("publicType", publicType);
            result.put("noArgConstructor", noArgConstructor);
            result.put("mainEntry", mainEntry);
            result.put("usesInvokeLater", usesInvokeLater);
            result.put("usesContentPane", usesContentPane);
            result.put("usesTabs", usesTabs);
            result.put("usesSplitPane", usesSplitPane);
            result.put("usesCardLayout", usesCardLayout);
            result.put("usesDialogs", usesDialogs);
            result.put("componentNames", componentNames);
            result.put("referencedTypes", referencedTypes);
            result.put("runtimeSignals", runtimeSignals);
            return result;
        }
    }

    public static List<Candidate> discover(Path sourceRoot) throws IOException {
        if (sourceRoot == null || !Files.isDirectory(sourceRoot)) {
            return List.of();
        }
        List<Candidate> candidates = new ArrayList<>();
        try (var files = Files.walk(sourceRoot)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java"))
                    .sorted().collect(Collectors.toList())) {
                candidates.addAll(discoverFile(sourceRoot, file));
            }
        }
        return candidates.stream()
                .sorted(Comparator.comparing(Candidate::className))
                .toList();
    }

    public static Map<String, Object> registry(Path sourceRoot, List<Candidate> candidates) {
        Map<String, Object> registry = new LinkedHashMap<>();
        registry.put("schemaVersion", 1);
        registry.put("sourceRoot", sourceRoot.toAbsolutePath().normalize().toString());
        registry.put("candidateCount", candidates.size());
        registry.put("candidates", candidates.stream().map(Candidate::toMap).toList());
        return registry;
    }

    private static List<Candidate> discoverFile(Path sourceRoot, Path file) throws IOException {
        String source = Files.readString(file, StandardCharsets.UTF_8);
        Matcher packageMatcher = PACKAGE.matcher(source);
        String packageName = packageMatcher.find() ? packageMatcher.group(1) : "";
        String fileClass = stripExtension(file.getFileName().toString());
        List<Candidate> result = new ArrayList<>();

        Matcher typeMatcher = TYPE.matcher(source);
        while (typeMatcher.find()) {
            String simpleName = typeMatcher.group(2);
            String superType = typeMatcher.group(3);
            String className = packageName.isBlank() ? simpleName : packageName + "." + simpleName;
            if (!simpleName.equals(fileClass)) {
                className = (packageName.isBlank() ? fileClass : packageName + "." + fileClass)
                        + "$" + simpleName;
            }
            String constructorPattern = "\\b" + Pattern.quote(simpleName) + "\\s*\\(\\s*\\)";
            boolean noArg = Pattern.compile(constructorPattern).matcher(source).find();
            List<String> names = findAll(NAME, source);
            List<String> referenced = findAll(NEW_TYPE, source);
            List<String> runtimeSignals = runtimeSignals(source);
            result.add(new Candidate(
                    className,
                    sourceRoot.relativize(file).toString().replace('\\', '/'),
                    kindOf(superType),
                    typeMatcher.group(1) != null,
                    noArg,
                    source.contains("static void main(") || source.contains("static void main ("),
                    source.contains("invokeLater") || source.contains("invokeAndWait"),
                    source.contains("setContentPane") || source.contains("getContentPane"),
                    source.contains("JTabbedPane") || source.contains("addTab("),
                    source.contains("JSplitPane"),
                    source.contains("CardLayout"),
                    source.contains("JDialog") || source.contains("showMessageDialog")
                            || source.contains("createDialog"),
                    names,
                    referenced,
                    runtimeSignals));
        }
        return result;
    }

    private static Kind kindOf(String superType) {
        return switch (superType) {
            case "JFrame", "Window" -> Kind.FRAME;
            case "JDialog", "Dialog" -> Kind.DIALOG;
            default -> Kind.PANEL;
        };
    }

    private static List<String> findAll(Pattern pattern, String source) {
        List<String> values = new ArrayList<>();
        Matcher matcher = pattern.matcher(source);
        while (matcher.find()) {
            String value = matcher.group(1);
            if (!values.contains(value)) {
                values.add(value);
            }
        }
        return values;
    }

    private static String stripExtension(String name) {
        return name.endsWith(".java") ? name.substring(0, name.length() - 5) : name;
    }

    private static List<String> runtimeSignals(String source) {
        List<String> signals = new ArrayList<>();
        Map<String, String> patterns = Map.of(
                "ProcessBuilder", "process",
                "new Socket", "network",
                "DriverManager", "database",
                "Files.", "filesystem",
                "Runtime.getRuntime", "process",
                "setVisible(true", "native-window",
                "startSimulation", "simulation",
                "connect(", "connection",
                "login(", "login");
        for (Map.Entry<String, String> entry : patterns.entrySet()) {
            if (source.contains(entry.getKey())) {
                signals.add(entry.getValue());
            }
        }
        return signals.stream().distinct().sorted().toList();
    }
}
