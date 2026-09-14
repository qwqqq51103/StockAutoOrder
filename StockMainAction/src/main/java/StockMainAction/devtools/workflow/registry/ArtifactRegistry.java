package StockMainAction.devtools.workflow.registry;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.ParseStatus;
import static StockMainAction.devtools.workflow.registry.ArtifactRegistryEntry.RootScope;

public final class ArtifactRegistry {
    private static final Set<String> EXCLUDED_SCAN_DIRECTORIES = Set.of(
            "target", "logs", "build", "dist", "out", "generated", "node_modules");
    private static final Set<String> BINARY_SCAN_EXTENSIONS = Set.of(
            ".class", ".jar", ".zip", ".7z", ".png", ".jpg", ".jpeg", ".gif", ".bmp",
            ".ico", ".exe", ".dll", ".so", ".dylib", ".bin");

    private final Path projectRoot;
    private final Path globalCodexRoot;
    private final Path workflowOutputRoot;
    private final List<ArtifactRegistryEntry> entries;

    public ArtifactRegistry(Path projectRoot, Path globalCodexRoot, Path workflowOutputRoot,
                            List<ArtifactRegistryEntry> entries) {
        this.projectRoot = normalizeRequired(projectRoot, "projectRoot");
        this.globalCodexRoot = normalizeRequired(globalCodexRoot, "globalCodexRoot");
        this.workflowOutputRoot = workflowOutputRoot == null ? null : workflowOutputRoot.toAbsolutePath().normalize();
        this.entries = List.copyOf(entries == null ? List.of() : entries);
    }

    public Path projectRoot() { return projectRoot; }
    public Path globalCodexRoot() { return globalCodexRoot; }
    public Path workflowOutputRoot() { return workflowOutputRoot; }
    public List<ArtifactRegistryEntry> entries() { return entries; }

    public Set<Path> allowedRoots() {
        Set<Path> roots = new LinkedHashSet<>(List.of(projectRoot, globalCodexRoot));
        if (workflowOutputRoot != null) roots.add(workflowOutputRoot);
        return Set.copyOf(roots);
    }

    public List<ArtifactReference> resolveAll() {
        List<ArtifactReference> resolved = new ArrayList<>();
        for (ArtifactRegistryEntry entry : entries) resolved.addAll(resolve(entry));
        return List.copyOf(resolved);
    }

    public List<ArtifactReference> resolve(ArtifactRegistryEntry entry) {
        Objects.requireNonNull(entry, "entry");
        if (entry.artifactType() == ArtifactType.GIT_STATE) return List.of();
        Path root = rootFor(entry.rootScope());
        if (root == null) return List.of(missing(entry, null));
        List<Path> candidates;
        try {
            candidates = entry.expectedPaths().stream().map(path -> resolveContained(root, path)).toList();
        } catch (IllegalArgumentException ex) {
            return List.of(unavailable(entry));
        }
        return switch (entry.searchPolicy()) {
            case EXACT_PATH, OPTIONAL -> List.of(reference(entry, candidates.get(0), candidates.get(0)));
            case FIRST_EXISTING -> List.of(firstExisting(entry, candidates));
            case EXPLICIT_MANIFEST -> candidates.stream().limit(entry.resultLimit())
                    .map(path -> reference(entry, path, path)).toList();
            case GLOB_WITH_LIMIT -> glob(entry, root, candidates.get(0));
        };
    }

    private List<ArtifactReference> glob(ArtifactRegistryEntry entry, Path root, Path patternPath) {
        Path directory = entry.globPattern() == null ? patternPath.getParent() : patternPath;
        if (directory == null || !directory.normalize().startsWith(root)
                || excludedFromBoundedScan(root, directory)) return List.of(unavailable(entry));
        if (!Files.exists(directory)) return List.of(missing(entry, patternPath));
        if (!Files.isDirectory(directory) || !isRealContained(root, directory)) return List.of(unavailable(entry));
        String pattern = entry.globPattern() == null ? patternPath.getFileName().toString() : entry.globPattern();
        List<ArtifactReference> matches = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory, pattern)) {
            for (Path path : stream) {
                if (matches.size() == entry.resultLimit()) break;
                if (!isRealContained(root, path) || excludedFromBoundedScan(root, path))
                    return List.of(unavailable(entry));
                if (!Files.isRegularFile(path)) continue;
                Path safe = resolveContained(root, root.relativize(path.toAbsolutePath().normalize()));
                matches.add(reference(entry, safe, patternPath));
            }
        } catch (IOException | SecurityException ex) {
            return List.of(unavailable(entry));
        }
        return matches.isEmpty() ? List.of(missing(entry, patternPath)) : List.copyOf(matches);
    }

    private static boolean excludedFromBoundedScan(Path root, Path path) {
        Path relative = root.relativize(path.toAbsolutePath().normalize());
        for (int i = 0; i < relative.getNameCount(); i++) {
            String segment = relative.getName(i).toString().toLowerCase(Locale.ROOT);
            if (EXCLUDED_SCAN_DIRECTORIES.contains(segment) || ".git".equals(segment)) return true;
        }
        String name = path.getFileName() == null ? "" : path.getFileName().toString().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        return dot >= 0 && BINARY_SCAN_EXTENSIONS.contains(name.substring(dot));
    }

    private ArtifactReference firstExisting(ArtifactRegistryEntry entry, List<Path> candidates) {
        for (Path candidate : candidates) if (Files.isRegularFile(candidate)) return reference(entry, candidate, candidate);
        return missing(entry, candidates.get(0));
    }

    private ArtifactReference reference(ArtifactRegistryEntry entry, Path path, Path expected) {
        boolean exists = Files.isRegularFile(path);
        return new ArtifactReference(entry.id(), entry.artifactType(), entry.logicalName(), exists ? path : null,
                expected, exists, entry.provenancePolicy(), exists ? ParseStatus.UNKNOWN : ParseStatus.MISSING,
                entry.required());
    }

    private ArtifactReference missing(ArtifactRegistryEntry entry, Path expected) {
        return new ArtifactReference(entry.id(), entry.artifactType(), entry.logicalName(), null, expected,
                false, entry.provenancePolicy(), ParseStatus.MISSING, entry.required());
    }

    private ArtifactReference unavailable(ArtifactRegistryEntry entry) {
        return new ArtifactReference(entry.id(), entry.artifactType(), entry.logicalName(), null, null,
                false, entry.provenancePolicy(), ParseStatus.UNAVAILABLE, entry.required());
    }

    private Path rootFor(RootScope scope) {
        return switch (scope) { case PROJECT -> projectRoot; case GLOBAL_CODEX -> globalCodexRoot; case WORKFLOW_OUTPUT -> workflowOutputRoot; };
    }

    private static Path resolveContained(Path root, Path relative) {
        if (relative.isAbsolute()) throw new IllegalArgumentException("registry paths must be relative to an injected root");
        Path resolved = root.resolve(relative).normalize();
        if (!resolved.startsWith(root)) throw new IllegalArgumentException("artifact path escapes configured root");
        return resolved;
    }

    private static boolean isRealContained(Path root, Path candidate) {
        try {
            Path realRoot = root.toRealPath();
            return candidate.toRealPath().startsWith(realRoot);
        } catch (IOException ex) {
            return false;
        }
    }

    private static Path normalizeRequired(Path path, String name) {
        return Objects.requireNonNull(path, name).toAbsolutePath().normalize();
    }
}
