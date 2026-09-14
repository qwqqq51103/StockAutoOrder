package StockMainAction.devtools.workflow;

import StockMainAction.devtools.workflow.adapter.*;
import StockMainAction.devtools.workflow.domain.ProjectDescriptor;
import StockMainAction.devtools.workflow.domain.ProjectWorkflowSnapshot;
import StockMainAction.devtools.workflow.normalize.EvidenceNormalizer;
import StockMainAction.devtools.workflow.parser.MarkdownArtifactParser;
import StockMainAction.devtools.workflow.parser.TomlArtifactParser;
import StockMainAction.devtools.workflow.reader.ArtifactReader;
import StockMainAction.devtools.workflow.registry.*;
import StockMainAction.devtools.workflow.snapshot.ProjectWorkflowSnapshotBuilder;
import StockMainAction.devtools.workflow.viewmodel.ProjectWorkflowViewModel;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;
import static StockMainAction.devtools.workflow.registry.ArtifactRegistryEntry.RootScope.*;
import static org.junit.Assert.*;

public class ProjectWorkflowSnapshotBuilderTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void buildsArchitectureSnapshotFromInjectedRootsWithoutGameplayRuntime() throws Exception {
        Path projectRoot = temporary.newFolder("project").toPath();
        Path globalRoot = temporary.newFolder("global").toPath();
        Files.createDirectories(projectRoot.resolve("docs"));
        Files.writeString(projectRoot.resolve("docs/phase.md"),
                "# Phase 9.4 — PDCC Core\n- **ADR**: ADR-0002\n## Goal\nBuild core\n## Acceptance Criteria\n- [ ] targeted tests\n");
        Files.writeString(projectRoot.resolve("docs/adr.md"),
                "# ADR-0002 — Read-only\n- **Status**: Accepted\n## Decision\nRead-only projection\n");
        Files.writeString(globalRoot.resolve("implementer.toml"),
                "model = \"configured-sol\"\nmodel_reasoning_effort = \"medium\"\nsecret = \"never-expose\"\n");
        Files.writeString(projectRoot.resolve("project-agent.toml"),
                "model = \"project-only\"\nrole = \"implementer\"\n");
        List<ArtifactRegistryEntry> entries = List.of(
                entry("phase", ArtifactType.PHASE_SPEC, "Phase 9.4", PROJECT, "docs/phase.md"),
                entry("adr", ArtifactType.ADR, "ADR-0002", PROJECT, "docs/adr.md"),
                entry("implementer", ArtifactType.AGENT_CONFIG, "implementer", GLOBAL_CODEX, "implementer.toml"),
                entry("project-agent", ArtifactType.AGENT_CONFIG, "project-agent", PROJECT, "project-agent.toml"));
        ArtifactRegistry registry = new ArtifactRegistry(projectRoot, globalRoot, null, entries);
        ArtifactReader reader = new ArtifactReader(registry.allowedRoots(), 64 * 1024, Duration.ofSeconds(1), fixedClock());
        MarkdownArtifactParser markdown = new MarkdownArtifactParser();
        TomlArtifactParser toml = new TomlArtifactParser();
        GitCommandRunner gitRunner = (root, arguments, timeout, max) -> {
            String output = arguments.get(0).equals("status") ? "?? new.txt\0"
                    : arguments.contains("--abbrev-ref") ? "phase-9-4\n" : "123abcd\n";
            return new GitCommandRunner.GitCommandResult(0, output.getBytes(StandardCharsets.UTF_8), new byte[0], false, false);
        };
        ProjectWorkflowSnapshotBuilder builder = new ProjectWorkflowSnapshotBuilder(registry,
                new GlobalArtifactAdapter(reader, markdown, toml), new ProjectArtifactAdapter(reader, markdown, toml),
                new PhaseAdapter(), new GitInfoAdapter(gitRunner, Duration.ofSeconds(1), 4096, fixedClock()),
                new EvidenceNormalizer(), fixedClock(), () -> "snapshot:test");
        ProjectWorkflowSnapshot snapshot = builder.build(
                new ProjectDescriptor("project", projectRoot, "Project", "Java", true), "9.4", ExecutionPath.ARCHITECTURE);
        assertEquals("snapshot:test", snapshot.snapshotId());
        assertEquals(ExecutionPath.ARCHITECTURE, snapshot.activeExecutionPath());
        assertEquals(LifecycleStatus.INCOMPLETE, snapshot.currentPhase().lifecycleStatus());
        assertEquals(ArchitectureStatus.ACCEPTED, snapshot.architecture().status());
        assertTrue(snapshot.repository().dirty());
        assertEquals("configured-sol", snapshot.routing().stream()
                .filter(item -> item.role() == AgentRole.IMPLEMENTER && item.configuredModel().equals("configured-sol"))
                .findFirst().orElseThrow().configuredModel());
        assertFalse(snapshot.routing().stream().anyMatch(item -> "project-only".equals(item.configuredModel())));
        assertTrue(snapshot.conflicts().isEmpty());
        assertFalse(snapshot.toString().contains("never-expose"));
    }

    @Test
    public void builderDoesNotGuessUnknownExecutionPath() throws Exception {
        Path projectRoot = temporary.newFolder("unknown-project").toPath();
        Path globalRoot = temporary.newFolder("unknown-global").toPath();
        ArtifactRegistry registry = new ArtifactRegistry(projectRoot, globalRoot, null, List.of());
        ArtifactReader reader = new ArtifactReader(registry.allowedRoots(), 1024, Duration.ofSeconds(1), fixedClock());
        MarkdownArtifactParser markdown = new MarkdownArtifactParser(); TomlArtifactParser toml = new TomlArtifactParser();
        GitCommandRunner runner = (root, arguments, timeout, max) -> new GitCommandRunner.GitCommandResult(1, null, null, false, false);
        ProjectWorkflowSnapshot snapshot = new ProjectWorkflowSnapshotBuilder(registry,
                new GlobalArtifactAdapter(reader, markdown, toml),
                new ProjectArtifactAdapter(reader, markdown, toml), new PhaseAdapter(),
                new GitInfoAdapter(runner, Duration.ofSeconds(1), 4096, fixedClock()), new EvidenceNormalizer(),
                fixedClock(), () -> "id").build(new ProjectDescriptor("p", projectRoot, "p", "Java", true),
                "9.4", ExecutionPath.UNKNOWN);
        assertEquals(ExecutionPath.UNKNOWN, snapshot.activeExecutionPath());
        assertTrue(snapshot.warnings().stream().anyMatch(item -> "EXECUTION_PATH_UNKNOWN".equals(item.code())));
    }

    @Test
    public void architectureStatusKeepsConditionalAcceptanceDistinct() throws Exception {
        Path projectRoot = temporary.newFolder("conditional-project").toPath();
        Path globalRoot = temporary.newFolder("conditional-global").toPath();
        Files.createDirectories(projectRoot.resolve("docs"));
        Files.writeString(projectRoot.resolve("docs/phase.md"),
                "# Phase 9.4\n- **ADR**: ADR-0002\n## Goal\nCore\n");
        Files.writeString(projectRoot.resolve("docs/adr.md"),
                "# ADR-0002\n- **Status**: Conditionally Accepted\n## Decision\nRead-only\n");
        Files.writeString(projectRoot.resolve("docs/adr-wrong.md"),
                "# ADR-00020\n- **Status**: Accepted\n## Decision\nWrong\n");
        ArtifactRegistry registry = new ArtifactRegistry(projectRoot, globalRoot, null, List.of(
                entry("phase", ArtifactType.PHASE_SPEC, "Phase 9.4", PROJECT, "docs/phase.md"),
                entry("adr-wrong", ArtifactType.ADR, "ADR-00020", PROJECT, "docs/adr-wrong.md"),
                entry("adr", ArtifactType.ADR, "ADR-0002", PROJECT, "docs/adr.md")));
        ArtifactReader reader = new ArtifactReader(registry.allowedRoots(), 4096, Duration.ofSeconds(1), fixedClock());
        MarkdownArtifactParser markdown = new MarkdownArtifactParser();
        TomlArtifactParser toml = new TomlArtifactParser();
        GitCommandRunner runner = (root, arguments, timeout, max) ->
                new GitCommandRunner.GitCommandResult(1, null, null, false, false);
        ProjectWorkflowSnapshot snapshot = new ProjectWorkflowSnapshotBuilder(registry,
                new GlobalArtifactAdapter(reader, markdown, toml), new ProjectArtifactAdapter(reader, markdown, toml),
                new PhaseAdapter(), new GitInfoAdapter(runner, Duration.ofSeconds(1), 4096, fixedClock()),
                new EvidenceNormalizer(), fixedClock(), () -> "conditional").build(
                new ProjectDescriptor("p", projectRoot, "p", "Java", true), "9.4", ExecutionPath.ARCHITECTURE);
        assertEquals(ArchitectureStatus.CONDITIONALLY_ACCEPTED, snapshot.architecture().status());
    }

    @Test
    public void qualifiedAcceptedArchitectureStatusIsRecognizedWithoutSubstringGuessing() throws Exception {
        Path projectRoot = temporary.newFolder("qualified-adr-project").toPath();
        Path globalRoot = temporary.newFolder("qualified-adr-global").toPath();
        Files.writeString(projectRoot.resolve("phase.md"),
                "# Phase 9.4\n- **ADR**: ADR-0002\n## Goal\nCore\n");
        Files.writeString(projectRoot.resolve("adr.md"),
                "# ADR-0002\n- **Status**: 已採用，附帶 Implementation Constraints。\n## Decision\nRead-only\n");
        ArtifactRegistry registry = new ArtifactRegistry(projectRoot, globalRoot, null, List.of(
                entry("phase", ArtifactType.PHASE_SPEC, "Phase 9.4", PROJECT, "phase.md"),
                entry("adr", ArtifactType.ADR, "ADR-0002", PROJECT, "adr.md")));
        ArtifactReader reader = new ArtifactReader(registry.allowedRoots(), 4096, Duration.ofSeconds(1), fixedClock());
        MarkdownArtifactParser markdown = new MarkdownArtifactParser();
        TomlArtifactParser toml = new TomlArtifactParser();
        ProjectWorkflowSnapshot snapshot = new ProjectWorkflowSnapshotBuilder(registry,
                new GlobalArtifactAdapter(reader, markdown, toml), new ProjectArtifactAdapter(reader, markdown, toml),
                new PhaseAdapter(), new GitInfoAdapter((root, arguments, timeout, max) ->
                        new GitCommandRunner.GitCommandResult(1, null, null, false, false),
                        Duration.ofSeconds(1), 4096, fixedClock()), new EvidenceNormalizer(), fixedClock(), () -> "qualified-adr")
                .build(new ProjectDescriptor("p", projectRoot, "p", "Java", true), "9.4", ExecutionPath.ARCHITECTURE);
        assertEquals(ArchitectureStatus.ACCEPTED, snapshot.architecture().status());
    }

    @Test
    public void historicalOrWrongPhaseArtifactCannotBecomeCurrentProjection() throws Exception {
        Path projectRoot = temporary.newFolder("wrong-phase-project").toPath();
        Path globalRoot = temporary.newFolder("wrong-phase-global").toPath();
        Files.writeString(projectRoot.resolve("phase-9-3.md"), "# Phase 9.3\n## Goal\nOld\n");
        ArtifactRegistry registry = new ArtifactRegistry(projectRoot, globalRoot, null, List.of(
                entry("old-phase", ArtifactType.PHASE_SPEC, "Phase 9.3", PROJECT, "phase-9-3.md")));
        ArtifactReader reader = new ArtifactReader(registry.allowedRoots(), 4096, Duration.ofSeconds(1), fixedClock());
        MarkdownArtifactParser markdown = new MarkdownArtifactParser();
        TomlArtifactParser toml = new TomlArtifactParser();
        ProjectWorkflowSnapshot snapshot = new ProjectWorkflowSnapshotBuilder(registry,
                new GlobalArtifactAdapter(reader, markdown, toml), new ProjectArtifactAdapter(reader, markdown, toml),
                new PhaseAdapter(), new GitInfoAdapter((root, arguments, timeout, max) ->
                        new GitCommandRunner.GitCommandResult(1, null, null, false, false),
                        Duration.ofSeconds(1), 4096, fixedClock()), new EvidenceNormalizer(), fixedClock(), () -> "wrong")
                .build(new ProjectDescriptor("p", projectRoot, "p", "Java", true), "9.4", ExecutionPath.STANDARD);
        assertEquals(ParseStatus.MISSING, snapshot.currentPhase().artifactStatus());
        assertTrue(snapshot.workflow().stream().anyMatch(node -> node.stage() == WorkflowStage.UNKNOWN && node.current()));
    }

    @Test
    public void phaseIdentifierMatchingUsesExactCanonicalBoundary() throws Exception {
        Path projectRoot = temporary.newFolder("phase-boundary-project").toPath();
        Path globalRoot = temporary.newFolder("phase-boundary-global").toPath();
        Files.writeString(projectRoot.resolve("phase-9-40.md"), "# Phase 9.40\n## Goal\nWrong\n");
        Files.writeString(projectRoot.resolve("phase-19-4.md"), "# Phase 19.4\n## Goal\nWrong\n");
        Files.writeString(projectRoot.resolve("phase-p9-4.md"), "# P9.4\n## Goal\nCorrect\n");
        ArtifactRegistry registry = new ArtifactRegistry(projectRoot, globalRoot, null, List.of(
                entry("phase-9-40", ArtifactType.PHASE_SPEC, "Phase 9.40", PROJECT, "phase-9-40.md"),
                entry("phase-19-4", ArtifactType.PHASE_SPEC, "Phase 19.4", PROJECT, "phase-19-4.md"),
                entry("phase-p9-4", ArtifactType.PHASE_SPEC, "P9.4", PROJECT, "phase-p9-4.md")));
        ArtifactReader reader = new ArtifactReader(registry.allowedRoots(), 4096, Duration.ofSeconds(1), fixedClock());
        MarkdownArtifactParser markdown = new MarkdownArtifactParser();
        TomlArtifactParser toml = new TomlArtifactParser();
        ProjectWorkflowSnapshot snapshot = new ProjectWorkflowSnapshotBuilder(registry,
                new GlobalArtifactAdapter(reader, markdown, toml), new ProjectArtifactAdapter(reader, markdown, toml),
                new PhaseAdapter(), new GitInfoAdapter((root, arguments, timeout, max) ->
                        new GitCommandRunner.GitCommandResult(1, null, null, false, false),
                        Duration.ofSeconds(1), 4096, fixedClock()), new EvidenceNormalizer(), fixedClock(), () -> "phase-boundary")
                .build(new ProjectDescriptor("p", projectRoot, "p", "Java", true), "9.4", ExecutionPath.STANDARD);
        assertEquals(ParseStatus.PARSED, snapshot.currentPhase().artifactStatus());
        assertEquals("P9.4", snapshot.currentPhase().title());
        assertEquals("Correct", snapshot.currentPhase().goal());
        assertTrue(snapshot.conflicts().isEmpty());
    }

    @Test
    public void acceptanceEvidenceUsesExactStatusCellAndAggregatesConflicts() throws Exception {
        Path projectRoot = temporary.newFolder("acceptance-boundary-project").toPath();
        Path globalRoot = temporary.newFolder("acceptance-boundary-global").toPath();
        Files.writeString(projectRoot.resolve("phase.md"),
                "# Phase 9.4\n## Goal\nCore\n## Acceptance Criteria\n"
                        + "- [ ] AC-1 registry works\n- [ ] AC-2 recovery is verified\n"
                        + "- [ ] AC-3 conflict is visible\n- [ ] AC-4 unsupported status stays unknown\n");
        Files.writeString(projectRoot.resolve("test.md"),
                "# Phase 9.4 Test Report\n"
                        + "| Acceptance Criteria | Status | Notes |\n| --- | --- | --- |\n"
                        + "| AC-1.1 | PASS | dotted child is not AC-1 |\n"
                        + "| AC-2 | NOT_VERIFIED | expected PASS after rework |\n"
                        + "| AC-3 | PASS | first observation |\n"
                        + "| AC-3 | FAIL | conflicting observation |\n"
                        + "| AC-4 | UNSUCCESSFUL | unsupported token |\n");
        Files.writeString(projectRoot.resolve("build.md"),
                "# Phase 9.4 Build Report\n"
                        + "| Acceptance Criteria | Status |\n| --- | --- |\n| AC-2 | PASS |\n");
        ArtifactRegistry registry = new ArtifactRegistry(projectRoot, globalRoot, null, List.of(
                entry("phase", ArtifactType.PHASE_SPEC, "Phase 9.4", PROJECT, "phase.md"),
                entry("test", ArtifactType.TEST_REPORT, "Phase 9.4 Test Report", PROJECT, "test.md"),
                entry("build", ArtifactType.BUILD_REPORT, "Phase 9.4 Build Report", PROJECT, "build.md")));
        ArtifactReader reader = new ArtifactReader(registry.allowedRoots(), 8192, Duration.ofSeconds(1), fixedClock());
        MarkdownArtifactParser markdown = new MarkdownArtifactParser();
        TomlArtifactParser toml = new TomlArtifactParser();
        ProjectWorkflowSnapshot snapshot = new ProjectWorkflowSnapshotBuilder(registry,
                new GlobalArtifactAdapter(reader, markdown, toml), new ProjectArtifactAdapter(reader, markdown, toml),
                new PhaseAdapter(), new GitInfoAdapter((root, arguments, timeout, max) ->
                        new GitCommandRunner.GitCommandResult(1, null, null, false, false),
                        Duration.ofSeconds(1), 4096, fixedClock()), new EvidenceNormalizer(), fixedClock(),
                () -> "acceptance-boundary").build(
                new ProjectDescriptor("p", projectRoot, "p", "Java", true), "9.4", ExecutionPath.STANDARD);
        assertEquals(AcceptanceVerificationStatus.NOT_VERIFIED, snapshot.acceptanceCriteria().get(0).verificationStatus());
        assertEquals(AcceptanceVerificationStatus.BLOCKED, snapshot.acceptanceCriteria().get(1).verificationStatus());
        assertEquals(AcceptanceVerificationStatus.BLOCKED, snapshot.acceptanceCriteria().get(2).verificationStatus());
        assertEquals(AcceptanceVerificationStatus.NOT_VERIFIED, snapshot.acceptanceCriteria().get(3).verificationStatus());
        assertEquals(LifecycleStatus.BLOCKED, snapshot.workflow().stream()
                .filter(node -> node.stage() == WorkflowStage.VERIFICATION).findFirst().orElseThrow().lifecycleStatus());
    }

    @Test
    public void verificationArtifactProvidesExplicitAcceptanceEvidence() throws Exception {
        Path projectRoot = temporary.newFolder("verification-project").toPath();
        Path globalRoot = temporary.newFolder("verification-global").toPath();
        Files.writeString(projectRoot.resolve("phase.md"),
                "# Phase 9.4\n## Goal\nCore\n## Acceptance Criteria\n"
                        + "- [ ] AC-1 registry works\n- [ ] AC-10 extended registry works\n");
        Files.writeString(projectRoot.resolve("implementation.md"),
                "# Phase 9.4 Implementation\n- **Status**: PASSED\n- **Verification Status**: PASS\n");
        Files.writeString(projectRoot.resolve("test.md"),
                "# Phase 9.4 Test Report\n- **Status**: PASS\n"
                        + "| Acceptance Criteria | Status |\n| --- | --- |\n"
                        + "| AC-10 | FAIL |\n| AC-1 | PASS |\n");
        ArtifactRegistry registry = new ArtifactRegistry(projectRoot, globalRoot, null, List.of(
                entry("phase", ArtifactType.PHASE_SPEC, "Phase 9.4", PROJECT, "phase.md"),
                entry("implementation", ArtifactType.IMPLEMENTATION_REPORT, "Phase 9.4 Implementation", PROJECT,
                        "implementation.md"),
                entry("test", ArtifactType.TEST_REPORT, "Phase 9.4 Test Report", PROJECT, "test.md")));
        ArtifactReader reader = new ArtifactReader(registry.allowedRoots(), 4096, Duration.ofSeconds(1), fixedClock());
        MarkdownArtifactParser markdown = new MarkdownArtifactParser();
        TomlArtifactParser toml = new TomlArtifactParser();
        ProjectWorkflowSnapshot snapshot = new ProjectWorkflowSnapshotBuilder(registry,
                new GlobalArtifactAdapter(reader, markdown, toml), new ProjectArtifactAdapter(reader, markdown, toml),
                new PhaseAdapter(), new GitInfoAdapter((root, arguments, timeout, max) ->
                        new GitCommandRunner.GitCommandResult(1, null, null, false, false),
                        Duration.ofSeconds(1), 4096, fixedClock()), new EvidenceNormalizer(), fixedClock(), () -> "verification")
                .build(new ProjectDescriptor("p", projectRoot, "p", "Java", true), "9.4", ExecutionPath.STANDARD);
        assertEquals(AcceptanceVerificationStatus.PASS, snapshot.acceptanceCriteria().get(0).verificationStatus());
        assertTrue(snapshot.acceptanceCriteria().get(0).evidenceRefs().contains("evidence:test"));
        assertEquals(AcceptanceVerificationStatus.FAIL, snapshot.acceptanceCriteria().get(1).verificationStatus());
        assertEquals(LifecycleStatus.FAILED, snapshot.workflow().stream()
                .filter(node -> node.stage() == WorkflowStage.VERIFICATION).findFirst().orElseThrow().lifecycleStatus());
    }

    @Test
    public void phaseAcceptanceCriteriaCanBeReadFromQualifiedTable() throws Exception {
        Path projectRoot = temporary.newFolder("phase-table-project").toPath();
        Path globalRoot = temporary.newFolder("phase-table-global").toPath();
        Files.writeString(projectRoot.resolve("phase.md"),
                "# Phase 9.4\n## Goal\nCore\n## Unrelated Matrix\n"
                        + "| ID | Description |\n| --- | --- |\n| AC-99 | unrelated |\n"
                        + "## Acceptance Criteria\n"
                        + "| ID | Description | Boundary |\n| --- | --- | --- |\n"
                        + "| AC-1 | registry is observed | read-only |\n");
        Files.writeString(projectRoot.resolve("test.md"),
                "# Phase 9.4 Test Report\n| Acceptance Criteria | Status |\n| --- | --- |\n| AC-1 | PASS |\n");
        ArtifactRegistry registry = new ArtifactRegistry(projectRoot, globalRoot, null, List.of(
                entry("phase", ArtifactType.PHASE_SPEC, "Phase 9.4", PROJECT, "phase.md"),
                entry("test", ArtifactType.TEST_REPORT, "Phase 9.4 Test Report", PROJECT, "test.md")));
        ArtifactReader reader = new ArtifactReader(registry.allowedRoots(), 8192, Duration.ofSeconds(1), fixedClock());
        MarkdownArtifactParser markdown = new MarkdownArtifactParser();
        TomlArtifactParser toml = new TomlArtifactParser();
        ProjectWorkflowSnapshot snapshot = new ProjectWorkflowSnapshotBuilder(registry,
                new GlobalArtifactAdapter(reader, markdown, toml), new ProjectArtifactAdapter(reader, markdown, toml),
                new PhaseAdapter(), new GitInfoAdapter((root, arguments, timeout, max) ->
                        new GitCommandRunner.GitCommandResult(1, null, null, false, false),
                        Duration.ofSeconds(1), 4096, fixedClock()), new EvidenceNormalizer(), fixedClock(), () -> "phase-table")
                .build(new ProjectDescriptor("p", projectRoot, "p", "Java", true), "9.4", ExecutionPath.STANDARD);
        assertEquals(1, snapshot.acceptanceCriteria().size());
        assertEquals("AC-1", snapshot.acceptanceCriteria().get(0).id());
        assertEquals("registry is observed", snapshot.acceptanceCriteria().get(0).description());
        assertEquals(AcceptanceVerificationStatus.PASS, snapshot.acceptanceCriteria().get(0).verificationStatus());
        assertEquals(List.of("AC-1"), snapshot.currentPhase().acceptanceCriteriaRefs());
    }

    @Test
    public void openP1FindingBlocksCompletedReview() throws Exception {
        Path projectRoot = temporary.newFolder("review-project").toPath();
        Path globalRoot = temporary.newFolder("review-global").toPath();
        Files.writeString(projectRoot.resolve("phase.md"), "# Phase 9.4\n## Goal\nCore\n");
        Files.writeString(projectRoot.resolve("implementation.md"),
                "# Phase 9.4 Implementation\n- **Status**: PASSED\n- **Verification Status**: PASS\n");
        Files.writeString(projectRoot.resolve("review.md"),
                "# Phase 9.4 Review\n- **Status**: COMPLETED\n"
                        + "| Severity | Status | Title |\n| --- | --- | --- |\n| P1 | OPEN | Boundary issue |\n");
        ArtifactRegistry registry = new ArtifactRegistry(projectRoot, globalRoot, null, List.of(
                entry("phase", ArtifactType.PHASE_SPEC, "Phase 9.4", PROJECT, "phase.md"),
                entry("implementation", ArtifactType.IMPLEMENTATION_REPORT, "Phase 9.4 Implementation", PROJECT,
                        "implementation.md"),
                entry("review", ArtifactType.REVIEW_REPORT, "Phase 9.4 Review", PROJECT, "review.md")));
        ArtifactReader reader = new ArtifactReader(registry.allowedRoots(), 4096, Duration.ofSeconds(1), fixedClock());
        MarkdownArtifactParser markdown = new MarkdownArtifactParser();
        TomlArtifactParser toml = new TomlArtifactParser();
        ProjectWorkflowSnapshot snapshot = new ProjectWorkflowSnapshotBuilder(registry,
                new GlobalArtifactAdapter(reader, markdown, toml), new ProjectArtifactAdapter(reader, markdown, toml),
                new PhaseAdapter(), new GitInfoAdapter((root, arguments, timeout, max) ->
                        new GitCommandRunner.GitCommandResult(1, null, null, false, false),
                        Duration.ofSeconds(1), 4096, fixedClock()), new EvidenceNormalizer(), fixedClock(), () -> "review")
                .build(new ProjectDescriptor("p", projectRoot, "p", "Java", true), "9.4", ExecutionPath.STANDARD);
        assertTrue(snapshot.review().hasUnresolvedBlockingFindings());
        assertEquals(LifecycleStatus.BLOCKED, snapshot.workflow().stream()
                .filter(node -> node.stage() == WorkflowStage.REVIEW).findFirst().orElseThrow().lifecycleStatus());
        assertTrue(snapshot.warnings().stream().anyMatch(item -> "UNRESOLVED_P0_P1_FINDING".equals(item.code())));
        assertEquals("1", ProjectWorkflowViewModel.from(snapshot).review().findingCounts().get(FindingSeverity.P1));
    }

    @Test
    public void implementationCompletionDoesNotImplyVerificationPass() throws Exception {
        Path projectRoot = temporary.newFolder("verification-gap-project").toPath();
        Path globalRoot = temporary.newFolder("verification-gap-global").toPath();
        Files.writeString(projectRoot.resolve("phase.md"),
                "# Phase 9.4\n## Goal\nCore\n## Acceptance Criteria\n- [ ] AC-1 registry works\n");
        Files.writeString(projectRoot.resolve("implementation.md"),
                "# Phase 9.4 Implementation\n- **Status**: PASSED\n");
        Files.writeString(projectRoot.resolve("test.md"),
                "# Phase 9.4 Test Report\n- **Status**: UNSUCCESSFUL\n");
        ArtifactRegistry registry = new ArtifactRegistry(projectRoot, globalRoot, null, List.of(
                entry("phase", ArtifactType.PHASE_SPEC, "Phase 9.4", PROJECT, "phase.md"),
                entry("implementation", ArtifactType.IMPLEMENTATION_REPORT, "Phase 9.4 Implementation", PROJECT,
                        "implementation.md"),
                entry("test", ArtifactType.TEST_REPORT, "Phase 9.4 Test Report", PROJECT, "test.md")));
        ArtifactReader reader = new ArtifactReader(registry.allowedRoots(), 4096, Duration.ofSeconds(1), fixedClock());
        MarkdownArtifactParser markdown = new MarkdownArtifactParser();
        TomlArtifactParser toml = new TomlArtifactParser();
        ProjectWorkflowSnapshot snapshot = new ProjectWorkflowSnapshotBuilder(registry,
                new GlobalArtifactAdapter(reader, markdown, toml), new ProjectArtifactAdapter(reader, markdown, toml),
                new PhaseAdapter(), new GitInfoAdapter((root, arguments, timeout, max) ->
                        new GitCommandRunner.GitCommandResult(1, null, null, false, false),
                        Duration.ofSeconds(1), 4096, fixedClock()), new EvidenceNormalizer(), fixedClock(), () -> "gap")
                .build(new ProjectDescriptor("p", projectRoot, "p", "Java", true), "9.4", ExecutionPath.STANDARD);
        assertEquals(LifecycleStatus.UNKNOWN, snapshot.workflow().stream()
                .filter(node -> node.stage() == WorkflowStage.VERIFICATION).findFirst().orElseThrow().lifecycleStatus());
        assertEquals(AcceptanceVerificationStatus.NOT_VERIFIED,
                snapshot.acceptanceCriteria().get(0).verificationStatus());
    }

    @Test
    public void explicitDoneCannotBypassVerificationAndReviewGates() throws Exception {
        Path projectRoot = temporary.newFolder("done-gate-project").toPath();
        Path globalRoot = temporary.newFolder("done-gate-global").toPath();
        Files.writeString(projectRoot.resolve("phase.md"),
                "# Phase 9.4\n- **Current Stage**: DONE\n## Goal\nCore\n## Acceptance Criteria\n- [ ] AC-1 registry works\n");
        Files.writeString(projectRoot.resolve("implementation.md"),
                "# Phase 9.4 Implementation\n- **Status**: PASSED\n- **Current Stage**: DONE\n");
        ArtifactRegistry registry = new ArtifactRegistry(projectRoot, globalRoot, null, List.of(
                entry("phase", ArtifactType.PHASE_SPEC, "Phase 9.4", PROJECT, "phase.md"),
                entry("implementation", ArtifactType.IMPLEMENTATION_REPORT, "Phase 9.4 Implementation", PROJECT,
                        "implementation.md")));
        ArtifactReader reader = new ArtifactReader(registry.allowedRoots(), 4096, Duration.ofSeconds(1), fixedClock());
        MarkdownArtifactParser markdown = new MarkdownArtifactParser();
        TomlArtifactParser toml = new TomlArtifactParser();
        ProjectWorkflowSnapshot snapshot = new ProjectWorkflowSnapshotBuilder(registry,
                new GlobalArtifactAdapter(reader, markdown, toml), new ProjectArtifactAdapter(reader, markdown, toml),
                new PhaseAdapter(), new GitInfoAdapter((root, arguments, timeout, max) ->
                        new GitCommandRunner.GitCommandResult(1, null, null, false, false),
                        Duration.ofSeconds(1), 4096, fixedClock()), new EvidenceNormalizer(), fixedClock(), () -> "done-gate")
                .build(new ProjectDescriptor("p", projectRoot, "p", "Java", true), "9.4", ExecutionPath.STANDARD);
        assertFalse(snapshot.workflow().stream().anyMatch(node -> node.stage() == WorkflowStage.DONE && node.current()));
        assertTrue(snapshot.workflow().stream().anyMatch(node -> node.stage() == WorkflowStage.UNKNOWN && node.current()));
        assertTrue(snapshot.warnings().stream().anyMatch(item -> "INVALID_DONE_EVIDENCE".equals(item.code())));
    }

    @Test
    public void conflictingCurrentStageEvidenceIsNotResolvedByFirstArtifact() throws Exception {
        Path projectRoot = temporary.newFolder("stage-conflict-project").toPath();
        Path globalRoot = temporary.newFolder("stage-conflict-global").toPath();
        Files.writeString(projectRoot.resolve("phase.md"),
                "# Phase 9.4\n- **Current Stage**: REWORK\n## Goal\nCore\n");
        Files.writeString(projectRoot.resolve("implementation.md"),
                "# Phase 9.4 Implementation\n- **Status**: PASSED\n- **Current Stage**: RE-REVIEW\n");
        ArtifactRegistry registry = new ArtifactRegistry(projectRoot, globalRoot, null, List.of(
                entry("phase", ArtifactType.PHASE_SPEC, "Phase 9.4", PROJECT, "phase.md"),
                entry("implementation", ArtifactType.IMPLEMENTATION_REPORT, "Phase 9.4 Implementation", PROJECT,
                        "implementation.md")));
        ArtifactReader reader = new ArtifactReader(registry.allowedRoots(), 4096, Duration.ofSeconds(1), fixedClock());
        MarkdownArtifactParser markdown = new MarkdownArtifactParser();
        TomlArtifactParser toml = new TomlArtifactParser();
        ProjectWorkflowSnapshot snapshot = new ProjectWorkflowSnapshotBuilder(registry,
                new GlobalArtifactAdapter(reader, markdown, toml), new ProjectArtifactAdapter(reader, markdown, toml),
                new PhaseAdapter(), new GitInfoAdapter((root, arguments, timeout, max) ->
                        new GitCommandRunner.GitCommandResult(1, null, null, false, false),
                        Duration.ofSeconds(1), 4096, fixedClock()), new EvidenceNormalizer(), fixedClock(), () -> "stage-conflict")
                .build(new ProjectDescriptor("p", projectRoot, "p", "Java", true), "9.4", ExecutionPath.STANDARD);
        assertTrue(snapshot.workflow().stream().anyMatch(node -> node.stage() == WorkflowStage.UNKNOWN && node.current()));
        assertTrue(snapshot.conflicts().stream().anyMatch(item -> item.conflictType() == ConflictType.VALUE_CONFLICT));
    }

    @Test
    public void acceptedArchitectureAndAllEvidenceGatesAllowDone() throws Exception {
        ProjectWorkflowSnapshot snapshot = buildCompletedSnapshot("done-positive", "Accepted", true,
                ExecutionPath.ARCHITECTURE);
        assertEquals(ArchitectureStatus.ACCEPTED, snapshot.architecture().status());
        assertTrue(snapshot.workflow().stream().anyMatch(node -> node.stage() == WorkflowStage.DONE && node.current()));
        assertFalse(snapshot.warnings().stream().anyMatch(item -> "INVALID_DONE_EVIDENCE".equals(item.code())));
    }

    @Test
    public void rejectedOrMissingArchitectureCannotAllowDone() throws Exception {
        ProjectWorkflowSnapshot rejected = buildCompletedSnapshot("done-rejected", "Rejected", true,
                ExecutionPath.ARCHITECTURE);
        assertEquals(ArchitectureStatus.REJECTED, rejected.architecture().status());
        assertFalse(rejected.workflow().stream().anyMatch(node -> node.stage() == WorkflowStage.DONE && node.current()));
        assertTrue(rejected.warnings().stream().anyMatch(item -> "INVALID_DONE_EVIDENCE".equals(item.code())));

        ProjectWorkflowSnapshot missing = buildCompletedSnapshot("done-missing-adr", "Accepted", false,
                ExecutionPath.ARCHITECTURE);
        assertEquals(ArchitectureStatus.MISSING, missing.architecture().status());
        assertFalse(missing.workflow().stream().anyMatch(node -> node.stage() == WorkflowStage.DONE && node.current()));
    }

    @Test
    public void unknownExecutionPathCannotAllowDone() throws Exception {
        ProjectWorkflowSnapshot snapshot = buildCompletedSnapshot("done-unknown-path", "Accepted", true,
                ExecutionPath.UNKNOWN);
        assertFalse(snapshot.workflow().stream().anyMatch(node -> node.stage() == WorkflowStage.DONE && node.current()));
        assertTrue(snapshot.warnings().stream().anyMatch(item -> "EXECUTION_PATH_UNKNOWN".equals(item.code())));
        assertTrue(snapshot.warnings().stream().anyMatch(item -> "INVALID_DONE_EVIDENCE".equals(item.code())));
    }

    @Test
    public void notAcceptedArchitectureStatusDoesNotBecomeAccepted() throws Exception {
        ProjectWorkflowSnapshot snapshot = buildCompletedSnapshot("done-not-accepted", "Not Accepted", true,
                ExecutionPath.ARCHITECTURE);
        assertEquals(ArchitectureStatus.UNKNOWN, snapshot.architecture().status());
        assertFalse(snapshot.workflow().stream().anyMatch(node -> node.stage() == WorkflowStage.DONE && node.current()));
    }

    private ProjectWorkflowSnapshot buildCompletedSnapshot(String folder, String architectureStatus,
                                                            boolean includeAdr, ExecutionPath executionPath) throws Exception {
        Path projectRoot = temporary.newFolder(folder + "-project").toPath();
        Path globalRoot = temporary.newFolder(folder + "-global").toPath();
        Files.writeString(projectRoot.resolve("phase.md"),
                "# Phase 9.4\n- **ADR**: ADR-0002\n- **Current Stage**: DONE\n"
                        + "## Goal\nCore\n## Acceptance Criteria\n- [ ] AC-1 registry works\n");
        Files.writeString(projectRoot.resolve("implementation.md"),
                "# Phase 9.4 Implementation\n- **Status**: DONE\n");
        Files.writeString(projectRoot.resolve("test.md"),
                "# Phase 9.4 Test Report\n| Acceptance Criteria | Status |\n| --- | --- |\n| AC-1 | PASS |\n");
        Files.writeString(projectRoot.resolve("review.md"),
                "# Phase 9.4 Review\n- **Status**: COMPLETED\n## Findings\nP0: 0\nP1: 0\nP2: 0\nP3: 0\n");
        if (includeAdr) Files.writeString(projectRoot.resolve("adr.md"),
                "# ADR-0002\n- **Status**: " + architectureStatus + "\n## Decision\nRead-only\n");
        List<ArtifactRegistryEntry> entries = new ArrayList<>();
        entries.add(entry("phase", ArtifactType.PHASE_SPEC, "Phase 9.4", PROJECT, "phase.md"));
        entries.add(entry("implementation", ArtifactType.IMPLEMENTATION_REPORT, "Phase 9.4 Implementation",
                PROJECT, "implementation.md"));
        entries.add(entry("test", ArtifactType.TEST_REPORT, "Phase 9.4 Test Report", PROJECT, "test.md"));
        entries.add(entry("review", ArtifactType.REVIEW_REPORT, "Phase 9.4 Review", PROJECT, "review.md"));
        if (includeAdr) entries.add(entry("adr", ArtifactType.ADR, "ADR-0002", PROJECT, "adr.md"));
        ArtifactRegistry registry = new ArtifactRegistry(projectRoot, globalRoot, null, entries);
        ArtifactReader reader = new ArtifactReader(registry.allowedRoots(), 8192, Duration.ofSeconds(1), fixedClock());
        MarkdownArtifactParser markdown = new MarkdownArtifactParser();
        TomlArtifactParser toml = new TomlArtifactParser();
        return new ProjectWorkflowSnapshotBuilder(registry,
                new GlobalArtifactAdapter(reader, markdown, toml), new ProjectArtifactAdapter(reader, markdown, toml),
                new PhaseAdapter(), new GitInfoAdapter((root, arguments, timeout, max) ->
                        new GitCommandRunner.GitCommandResult(1, null, null, false, false),
                        Duration.ofSeconds(1), 4096, fixedClock()), new EvidenceNormalizer(), fixedClock(),
                () -> folder).build(new ProjectDescriptor("p", projectRoot, "p", "Java", true), "9.4", executionPath);
    }

    private static ArtifactRegistryEntry entry(String id, ArtifactType type, String name,
                                               ArtifactRegistryEntry.RootScope root, String path) {
        return new ArtifactRegistryEntry(id, type, name, root, SearchPolicy.EXACT_PATH, List.of(Path.of(path)),
                true, EvidenceProvenance.CURRENT, 1);
    }
    private static Clock fixedClock() { return Clock.fixed(P7C1Fixture.NOW, ZoneOffset.UTC); }
}
