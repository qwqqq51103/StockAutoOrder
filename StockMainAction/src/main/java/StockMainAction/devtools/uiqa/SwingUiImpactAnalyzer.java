package StockMainAction.devtools.uiqa;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Infers affected Swing scope from Git changes and source reachability hints. */
public final class SwingUiImpactAnalyzer {
    private SwingUiImpactAnalyzer() {
    }

    public record Impact(
            String scope,
            List<String> changedFiles,
            List<String> changedTypes,
            List<String> affectedUi,
            List<String> reasons) {
        public java.util.Map<String, Object> toMap() {
            var result = new LinkedHashMap<String, Object>();
            result.put("scope", scope);
            result.put("changedFiles", changedFiles);
            result.put("changedTypes", changedTypes);
            result.put("affectedUi", affectedUi);
            result.put("reasons", reasons);
            return result;
        }
    }

    public static Impact analyze(Path repositoryRoot,
            Path sourceRoot,
            List<SwingUiDiscovery.Candidate> candidates) {
        List<String> changedFiles = changedFiles(repositoryRoot);
        Set<String> changedTypes = changedFiles.stream()
                .filter(path -> path.endsWith(".java"))
                .map(path -> Path.of(path).getFileName().toString())
                .map(name -> name.endsWith(".java") ? name.substring(0, name.length() - 5) : name)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));

        String scope = inferScope(changedFiles);
        List<String> reasons = new ArrayList<>();
        reasons.add("git-diff-and-untracked-source");
        if (scope.equals("GLOBAL")) {
            reasons.add("shared-theme-token-or-root-ui-change");
        } else if (scope.equals("SHARED")) {
            reasons.add("shared-view-component-or-layout-change");
        } else {
            reasons.add("local-or-no-diff-change");
        }

        Set<String> affectedNames = new LinkedHashSet<>(candidates.stream()
                .filter(candidate -> isDirectlyAffected(candidate, changedFiles, changedTypes, scope))
                .map(SwingUiDiscovery.Candidate::className)
                .toList());
        boolean expanded;
        do {
            expanded = false;
            for (SwingUiDiscovery.Candidate candidate : candidates) {
                if (affectedNames.contains(candidate.className())) {
                    continue;
                }
                boolean referencesAffected = candidate.referencedTypes().stream()
                        .anyMatch(type -> affectedNames.stream()
                                .anyMatch(name -> type.equals(simpleName(name))));
                if (referencesAffected) {
                    affectedNames.add(candidate.className());
                    expanded = true;
                }
            }
        } while (expanded);
        if (affectedNames.size() > changedTypes.size()) {
            reasons.add("reverse-ui-reference-reachability");
        }
        List<String> affected = affectedNames.stream()
                .sorted(Comparator.naturalOrder())
                .toList();
        if (affected.isEmpty() && !candidates.isEmpty()) {
            affected = candidates.stream()
                    .filter(candidate -> candidate.kind() == SwingUiDiscovery.Kind.PANEL)
                    .limit(8)
                    .map(SwingUiDiscovery.Candidate::className)
                    .toList();
            reasons.add("fallback-to-safe-panel-candidates");
        }
        return new Impact(scope, changedFiles, List.copyOf(changedTypes), affected, reasons);
    }

    private static boolean isDirectlyAffected(SwingUiDiscovery.Candidate candidate,
            List<String> changedFiles,
            Set<String> changedTypes,
            String scope) {
        if (scope.equals("GLOBAL")) {
            return true;
        }
        if (changedFiles.contains(candidate.sourcePath())) {
            return true;
        }
        if (candidate.referencedTypes().stream().anyMatch(changedTypes::contains)) {
            return true;
        }
        if (scope.equals("SHARED")) {
            return candidate.sourcePath().contains("view/")
                    || candidate.className().contains("Trading");
        }
        return false;
    }

    private static String simpleName(String className) {
        int packageSeparator = className.lastIndexOf('.');
        String simple = packageSeparator >= 0 ? className.substring(packageSeparator + 1) : className;
        int nestedSeparator = simple.lastIndexOf('$');
        return nestedSeparator >= 0 ? simple.substring(nestedSeparator + 1) : simple;
    }

    private static String inferScope(List<String> changedFiles) {
        if (changedFiles.isEmpty()) {
            return "LOCAL";
        }
        for (String path : changedFiles) {
            String normalized = path.replace('\\', '/').toLowerCase(Locale.ROOT);
            if (normalized.contains("/view/ui/")
                    || normalized.endsWith("uitokens.java")
                    || normalized.endsWith("uithememanager.java")
                    || normalized.endsWith("uithemebootstrap.java")) {
                return "GLOBAL";
            }
        }
        for (String path : changedFiles) {
            String normalized = path.replace('\\', '/').toLowerCase(Locale.ROOT);
            if (normalized.contains("/view/") || normalized.contains("/devtools/uiqa/")) {
                return "SHARED";
            }
        }
        return "LOCAL";
    }

    private static List<String> changedFiles(Path repositoryRoot) {
        Set<String> files = new LinkedHashSet<>();
        files.addAll(runGit(repositoryRoot, "diff", "--name-only", "HEAD", "--"));
        files.addAll(runGit(repositoryRoot, "diff", "--cached", "--name-only", "--"));
        files.addAll(runGit(repositoryRoot, "ls-files", "--others", "--exclude-standard"));
        return files.stream().map(path -> path.replace('\\', '/')).sorted().toList();
    }

    private static List<String> runGit(Path repositoryRoot, String... arguments) {
        if (repositoryRoot == null || !Files.isDirectory(repositoryRoot.resolve(".git"))) {
            return List.of();
        }
        List<String> command = new ArrayList<>();
        command.add("git");
        command.addAll(List.of(arguments));
        try {
            Process process = new ProcessBuilder(command)
                    .directory(repositoryRoot.toFile())
                    .redirectErrorStream(true)
                    .start();
            List<String> lines;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    process.getInputStream(), StandardCharsets.UTF_8))) {
                lines = reader.lines().filter(line -> !line.isBlank()).toList();
            }
            process.waitFor();
            return lines;
        } catch (IOException ex) {
            return List.of();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return List.of();
        }
    }
}
