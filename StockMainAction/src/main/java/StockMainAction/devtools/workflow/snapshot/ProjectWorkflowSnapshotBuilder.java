package StockMainAction.devtools.workflow.snapshot;

import StockMainAction.devtools.workflow.adapter.*;
import StockMainAction.devtools.workflow.domain.*;
import StockMainAction.devtools.workflow.normalize.EvidenceNormalizer;
import StockMainAction.devtools.workflow.registry.ArtifactReference;
import StockMainAction.devtools.workflow.registry.ArtifactRegistry;
import StockMainAction.devtools.workflow.registry.ArtifactType;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

public final class ProjectWorkflowSnapshotBuilder {
    private final ArtifactRegistry registry;
    private final GlobalArtifactAdapter globalAdapter;
    private final ProjectArtifactAdapter projectAdapter;
    private final PhaseAdapter phaseAdapter;
    private final GitInfoAdapter gitAdapter;
    private final EvidenceNormalizer normalizer;
    private final Clock clock;
    private final Supplier<String> snapshotIdSupplier;

    public ProjectWorkflowSnapshotBuilder(ArtifactRegistry registry, GlobalArtifactAdapter globalAdapter,
                                          ProjectArtifactAdapter projectAdapter, PhaseAdapter phaseAdapter,
                                          GitInfoAdapter gitAdapter, EvidenceNormalizer normalizer,
                                          Clock clock, Supplier<String> snapshotIdSupplier) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.globalAdapter = Objects.requireNonNull(globalAdapter, "globalAdapter");
        this.projectAdapter = Objects.requireNonNull(projectAdapter, "projectAdapter");
        this.phaseAdapter = Objects.requireNonNull(phaseAdapter, "phaseAdapter");
        this.gitAdapter = Objects.requireNonNull(gitAdapter, "gitAdapter");
        this.normalizer = Objects.requireNonNull(normalizer, "normalizer");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.snapshotIdSupplier = Objects.requireNonNull(snapshotIdSupplier, "snapshotIdSupplier");
    }

    public ProjectWorkflowSnapshot build(ProjectDescriptor project, String currentPhaseId, ExecutionPath explicitPath) {
        Objects.requireNonNull(project, "project");
        Objects.requireNonNull(currentPhaseId, "currentPhaseId");
        Objects.requireNonNull(explicitPath, "explicitPath");
        if (!project.root().equals(registry.projectRoot()))
            throw new IllegalArgumentException("project descriptor root must match registry project root");
        if (!project.readOnly()) throw new IllegalArgumentException("PDCC snapshot requires a read-only project descriptor");
        List<ArtifactReference> references = registry.resolveAll();
        List<ArtifactReference> globalRefs = references.stream().filter(ref -> isGlobal(ref, registry)).toList();
        List<ArtifactReference> projectRefs = references.stream().filter(ref -> !isGlobal(ref, registry)).toList();
        AdapterResult<GlobalArtifactAdapter.GlobalProjection> global = globalAdapter.adapt(globalRefs);
        AdapterResult<ProjectArtifactAdapter.ProjectProjection> projectArtifacts = projectAdapter.adapt(projectRefs);
        PhaseAdapter.PhaseProjection phase = phaseAdapter.adapt(projectArtifacts.value(), currentPhaseId, explicitPath);
        AdapterResult<RepositoryState> git = gitAdapter.readRepositoryState(registry.projectRoot());

        List<EvidenceRecord> allEvidence = new ArrayList<>();
        allEvidence.addAll(global.evidence()); allEvidence.addAll(projectArtifacts.evidence()); allEvidence.addAll(git.evidence());
        allEvidence.addAll(phase.evidence());
        EvidenceNormalizer.NormalizationResult normalized = normalizer.normalize(allEvidence);
        List<SnapshotWarning> warnings = new ArrayList<>();
        warnings.addAll(global.warnings()); warnings.addAll(projectArtifacts.warnings()); warnings.addAll(git.warnings());
        warnings.addAll(normalized.warnings());
        if (explicitPath == ExecutionPath.UNKNOWN)
            warnings.add(new SnapshotWarning(WarningSeverity.BLOCKING, "EXECUTION_PATH_UNKNOWN",
                    "Execution path evidence is missing or unverified", List.of()));
        if (phase.review().status() == ReviewStatus.COMPLETED && !phase.review().findingsComplete())
            warnings.add(new SnapshotWarning(WarningSeverity.BLOCKING, "REVIEW_FINDINGS_UNVERIFIED",
                    "Completed review has no explicit finding evidence", phase.review().evidenceRefs()));
        if (phase.review().hasUnresolvedBlockingFindings())
            warnings.add(new SnapshotWarning(WarningSeverity.BLOCKING, "UNRESOLVED_P0_P1_FINDING",
                    "Review contains unresolved P0/P1 findings", phase.review().evidenceRefs()));
        List<String> doneEvidenceRefs = phase.evidence().stream()
                .filter(item -> "PHASE_STAGE".equals(item.type()))
                .filter(item -> item.summary().toUpperCase(java.util.Locale.ROOT).contains("CURRENT STAGE: DONE"))
                .map(EvidenceRecord::id).toList();
        boolean projectedDone = phase.workflow().stream()
                .anyMatch(item -> item.stage() == WorkflowTypes.WorkflowStage.DONE && item.current());
        if (!doneEvidenceRefs.isEmpty() && !projectedDone)
            warnings.add(new SnapshotWarning(WarningSeverity.BLOCKING, "INVALID_DONE_EVIDENCE",
                    "Explicit DONE evidence did not satisfy the completion gates", doneEvidenceRefs));
        List<RoutingRecord> routing = new ArrayList<>(global.value().routing()); routing.addAll(phase.routing());
        String recommendation = warnings.stream().anyMatch(item -> item.severity() == WarningSeverity.BLOCKING)
                ? "Resolve blocking evidence warnings before claiming completion"
                : "Continue with the current read-only workflow stage";
        return new ProjectWorkflowSnapshot(1, snapshotIdSupplier.get(), clock.instant(), project, git.value(), explicitPath,
                phase.phase(), phase.workflow(), phase.architecture(), phase.criteria(), phase.review(), routing,
                normalized.evidence(), normalized.conflicts(), warnings, recommendation);
    }

    private static boolean isGlobal(ArtifactReference ref, ArtifactRegistry registry) {
        if (ref.artifactType() == ArtifactType.GLOBAL_AGENTS || ref.artifactType() == ArtifactType.GLOBAL_CONFIG)
            return true;
        if (ref.artifactType() != ArtifactType.AGENT_CONFIG) return false;
        java.nio.file.Path path = ref.resolvedPath() != null ? ref.resolvedPath() : ref.expectedPath();
        return path != null && path.toAbsolutePath().normalize().startsWith(registry.globalCodexRoot());
    }
}
