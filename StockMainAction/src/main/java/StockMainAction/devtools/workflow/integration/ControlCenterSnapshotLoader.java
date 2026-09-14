package StockMainAction.devtools.workflow.integration;

import StockMainAction.devtools.workflow.adapter.GitInfoAdapter;
import StockMainAction.devtools.workflow.adapter.GlobalArtifactAdapter;
import StockMainAction.devtools.workflow.adapter.PhaseAdapter;
import StockMainAction.devtools.workflow.adapter.ProcessBuilderGitCommandRunner;
import StockMainAction.devtools.workflow.adapter.ProjectArtifactAdapter;
import StockMainAction.devtools.workflow.domain.ProjectDescriptor;
import StockMainAction.devtools.workflow.domain.ProjectWorkflowSnapshot;
import StockMainAction.devtools.workflow.normalize.EvidenceNormalizer;
import StockMainAction.devtools.workflow.parser.MarkdownArtifactParser;
import StockMainAction.devtools.workflow.parser.TomlArtifactParser;
import StockMainAction.devtools.workflow.reader.ArtifactReader;
import StockMainAction.devtools.workflow.registry.ArtifactRegistry;
import StockMainAction.devtools.workflow.registry.ArtifactRegistryEntry;
import StockMainAction.devtools.workflow.registry.ArtifactType;
import StockMainAction.devtools.workflow.registry.SearchPolicy;
import StockMainAction.devtools.workflow.snapshot.ProjectWorkflowSnapshotBuilder;
import StockMainAction.devtools.workflow.viewmodel.ProjectWorkflowViewModel;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.ExecutionPath;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.EvidenceProvenance;
import static StockMainAction.devtools.workflow.registry.ArtifactRegistryEntry.RootScope;

/**
 * PDCC 唯讀 snapshot 入口。所有 root 都由 caller 注入，避免 UI 猜測 Project 位置。
 */
public final class ControlCenterSnapshotLoader {
    private static final long MAX_ARTIFACT_BYTES = 256 * 1024L;
    private static final int MAX_GIT_OUTPUT_BYTES = 64 * 1024;

    private final Path projectRoot;
    private final Path globalCodexRoot;
    private final String currentPhaseId;
    private final ExecutionPath executionPath;
    private final Clock clock;

    public ControlCenterSnapshotLoader(Path projectRoot, Path globalCodexRoot,
                                       String currentPhaseId, ExecutionPath executionPath) {
        this(projectRoot, globalCodexRoot, currentPhaseId, executionPath, Clock.systemUTC());
    }

    public ControlCenterSnapshotLoader(Path projectRoot, Path globalCodexRoot,
                                       String currentPhaseId, ExecutionPath executionPath, Clock clock) {
        this.projectRoot = normalize(projectRoot, "projectRoot");
        this.globalCodexRoot = normalize(globalCodexRoot, "globalCodexRoot");
        this.currentPhaseId = requireText(currentPhaseId, "currentPhaseId");
        this.executionPath = Objects.requireNonNull(executionPath, "executionPath");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public ProjectWorkflowViewModel load() {
        ArtifactRegistry registry = new ArtifactRegistry(projectRoot, globalCodexRoot, null, entries());
        ArtifactReader reader = new ArtifactReader(registry.allowedRoots(), MAX_ARTIFACT_BYTES,
                Duration.ofSeconds(2), clock);
        MarkdownArtifactParser markdown = new MarkdownArtifactParser();
        TomlArtifactParser toml = new TomlArtifactParser();
        ProjectWorkflowSnapshotBuilder builder = new ProjectWorkflowSnapshotBuilder(registry,
                new GlobalArtifactAdapter(reader, markdown, toml),
                new ProjectArtifactAdapter(reader, markdown, toml), new PhaseAdapter(),
                new GitInfoAdapter(new ProcessBuilderGitCommandRunner(), Duration.ofSeconds(3),
                        MAX_GIT_OUTPUT_BYTES, clock), new EvidenceNormalizer(), clock,
                () -> "pdcc-" + UUID.randomUUID());
        String displayName = projectRoot.getFileName() == null ? projectRoot.toString() : projectRoot.getFileName().toString();
        ProjectDescriptor descriptor = new ProjectDescriptor("pdcc-project", projectRoot, displayName,
                "Java Swing", true);
        ProjectWorkflowSnapshot snapshot = builder.build(descriptor, currentPhaseId, executionPath);
        return ProjectWorkflowViewModel.from(snapshot);
    }

    public static Path defaultGlobalCodexRoot() {
        return Path.of(System.getProperty("user.home", "."), ".codex").toAbsolutePath().normalize();
    }

    private List<ArtifactRegistryEntry> entries() {
        List<ArtifactRegistryEntry> entries = new ArrayList<>();

        add(entries, "project-agents", ArtifactType.PROJECT_AGENTS, RootScope.PROJECT,
                "AGENTS.md", EvidenceProvenance.CURRENT);
        add(entries, "adr-0002", ArtifactType.ADR, RootScope.PROJECT,
                "docs/architecture/decisions/ADR-0002-pdcc-read-only-boundary.md", EvidenceProvenance.CURRENT);
        add(entries, "phase-9-5-spec", ArtifactType.PHASE_SPEC, RootScope.PROJECT,
                "docs/implementation/phase-9-5-pdcc-swing-mvp-spec.md", EvidenceProvenance.CURRENT);
        add(entries, "phase-9-5-implementation", ArtifactType.IMPLEMENTATION_REPORT, RootScope.PROJECT,
                "docs/implementation/phase-9-5-pdcc-swing-mvp-report.md", EvidenceProvenance.CURRENT);
        add(entries, "phase-9-5-verification", ArtifactType.TEST_REPORT, RootScope.PROJECT,
                "docs/implementation/phase-9-5-pdcc-swing-mvp-verification.md", EvidenceProvenance.CURRENT);
        add(entries, "phase-9-5-build", ArtifactType.BUILD_REPORT, RootScope.PROJECT,
                "docs/implementation/phase-9-5-pdcc-swing-mvp-build.md", EvidenceProvenance.CURRENT);
        add(entries, "phase-9-5-review", ArtifactType.REVIEW_REPORT, RootScope.PROJECT,
                "docs/implementation/phase-9-5-pdcc-swing-mvp-review.md", EvidenceProvenance.CURRENT);
        add(entries, "phase-9-4-history", ArtifactType.PHASE_SPEC, RootScope.PROJECT,
                "docs/implementation/phase-9-4-pdcc-core-implementation-report.md", EvidenceProvenance.HISTORICAL);

        addGlobal(entries, "global-agents", ArtifactType.GLOBAL_AGENTS, "AGENTS.md");
        addGlobal(entries, "global-config", ArtifactType.GLOBAL_CONFIG, "config.toml");
        addGlobal(entries, "global-architect", ArtifactType.AGENT_CONFIG, "agents/architect.toml");
        addGlobal(entries, "global-planner", ArtifactType.AGENT_CONFIG, "agents/planner.toml");
        addGlobal(entries, "global-explorer", ArtifactType.AGENT_CONFIG, "agents/explorer.toml");
        addGlobal(entries, "global-debugger", ArtifactType.AGENT_CONFIG, "agents/debugger.toml");
        addGlobal(entries, "global-reviewer", ArtifactType.AGENT_CONFIG, "agents/reviewer.toml");
        return List.copyOf(entries);
    }

    private static void add(List<ArtifactRegistryEntry> entries, String id, ArtifactType type,
                            RootScope scope, String relativePath, EvidenceProvenance provenance) {
        entries.add(new ArtifactRegistryEntry(id, type, relativePath, scope, SearchPolicy.OPTIONAL,
                List.of(Path.of(relativePath)), false, provenance, 1));
    }

    private static void addGlobal(List<ArtifactRegistryEntry> entries, String id, ArtifactType type,
                                  String relativePath) {
        add(entries, id, type, RootScope.GLOBAL_CODEX, relativePath, EvidenceProvenance.CURRENT);
    }

    private static Path normalize(Path path, String name) {
        return Objects.requireNonNull(path, name).toAbsolutePath().normalize();
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " must not be blank");
        return value;
    }
}
