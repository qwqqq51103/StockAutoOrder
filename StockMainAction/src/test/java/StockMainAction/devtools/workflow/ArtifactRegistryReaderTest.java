package StockMainAction.devtools.workflow;

import StockMainAction.devtools.workflow.domain.AdapterResult;
import StockMainAction.devtools.workflow.reader.ArtifactReader;
import StockMainAction.devtools.workflow.reader.RawArtifact;
import StockMainAction.devtools.workflow.registry.*;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;
import static StockMainAction.devtools.workflow.registry.ArtifactRegistryEntry.RootScope.PROJECT;
import static org.junit.Assert.*;

public class ArtifactRegistryReaderTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void resolvesOnlyInjectedBoundedPathsAndReadsStrictUtf8() throws Exception {
        Path project = temporary.newFolder("project").toPath();
        Path global = temporary.newFolder("global").toPath();
        Files.writeString(project.resolve("phase.md"), "# Phase 9.4 — 測試");
        ArtifactRegistryEntry entry = new ArtifactRegistryEntry("phase", ArtifactType.PHASE_SPEC, "Phase",
                PROJECT, SearchPolicy.EXACT_PATH, List.of(Path.of("phase.md")), true,
                EvidenceProvenance.CURRENT, 1);
        ArtifactRegistry registry = new ArtifactRegistry(project, global, null, List.of(entry));
        ArtifactReference reference = registry.resolveAll().get(0);
        AdapterResult<RawArtifact> result = new ArtifactReader(registry.allowedRoots(), 1024,
                Duration.ofSeconds(1), Clock.fixed(P7C1Fixture.NOW, java.time.ZoneOffset.UTC)).read(reference);
        assertEquals(ParseStatus.PARSED, result.parseStatus());
        assertTrue(result.value().text().contains("測試"));
    }

    @Test
    public void rejectsTraversalAtRegistryBoundaryAsUnavailableReference() throws Exception {
        Path project = temporary.newFolder("project-traversal").toPath();
        Path global = temporary.newFolder("global-traversal").toPath();
        ArtifactRegistryEntry entry = new ArtifactRegistryEntry("escape", ArtifactType.OTHER, "Escape", PROJECT,
                SearchPolicy.EXACT_PATH, List.of(Path.of("..", "secret.txt")), false,
                EvidenceProvenance.UNKNOWN, 1);
        ArtifactReference reference = new ArtifactRegistry(project, global, null, List.of(entry)).resolveAll().get(0);
        assertEquals(ParseStatus.UNAVAILABLE, reference.parseStatus());
        assertFalse(reference.exists());
    }

    @Test
    public void boundedGlobExcludesGeneratedDirectory() throws Exception {
        Path project = temporary.newFolder("project-glob").toPath();
        Path global = temporary.newFolder("global-glob").toPath();
        Files.createDirectories(project.resolve("target"));
        Files.writeString(project.resolve("target/generated.md"), "generated");
        ArtifactRegistryEntry entry = new ArtifactRegistryEntry("generated", ArtifactType.OTHER, "Generated", PROJECT,
                SearchPolicy.GLOB_WITH_LIMIT, List.of(Path.of("target")), false,
                EvidenceProvenance.UNKNOWN, 5, "*.md");
        ArtifactReference reference = new ArtifactRegistry(project, global, null, List.of(entry)).resolve(entry).get(0);
        assertFalse(reference.exists());
        assertNull(reference.resolvedPath());
    }

    @Test
    public void missingArtifactIsRepresentedWithoutThrowing() throws Exception {
        Path project = temporary.newFolder("project-missing").toPath();
        Path global = temporary.newFolder("global-missing").toPath();
        ArtifactRegistryEntry entry = new ArtifactRegistryEntry("missing", ArtifactType.OTHER, "Missing", PROJECT,
                SearchPolicy.OPTIONAL, List.of(Path.of("missing.md")), false,
                EvidenceProvenance.PENDING, 1);
        ArtifactRegistry registry = new ArtifactRegistry(project, global, null, List.of(entry));
        AdapterResult<RawArtifact> result = new ArtifactReader(registry.allowedRoots(), 1024,
                Duration.ofSeconds(1), Clock.systemUTC()).read(registry.resolveAll().get(0));
        assertEquals(ParseStatus.MISSING, result.parseStatus());
        assertNull(result.value());
    }

    @Test
    public void missingRequiredArtifactProducesBlockingWarning() throws Exception {
        Path project = temporary.newFolder("project-required-missing").toPath();
        Path global = temporary.newFolder("global-required-missing").toPath();
        ArtifactRegistryEntry entry = new ArtifactRegistryEntry("required-missing", ArtifactType.PHASE_SPEC,
                "Required", PROJECT, SearchPolicy.EXACT_PATH, List.of(Path.of("missing.md")), true,
                EvidenceProvenance.CURRENT, 1);
        ArtifactRegistry registry = new ArtifactRegistry(project, global, null, List.of(entry));
        AdapterResult<RawArtifact> result = new ArtifactReader(registry.allowedRoots(), 1024,
                Duration.ofSeconds(1), Clock.systemUTC()).read(registry.resolveAll().get(0));
        assertEquals(ParseStatus.MISSING, result.parseStatus());
        assertEquals(WarningSeverity.BLOCKING, result.warnings().get(0).severity());
    }

    @Test
    public void invalidUtf8IsParseError() throws Exception {
        Path project = temporary.newFolder("project-invalid").toPath();
        Path global = temporary.newFolder("global-invalid").toPath();
        Path invalid = project.resolve("invalid.md");
        Files.write(invalid, new byte[]{(byte) 0xC3, (byte) 0x28});
        ArtifactReference reference = new ArtifactReference("invalid", ArtifactType.OTHER, "Invalid", invalid,
                invalid, true, EvidenceProvenance.CURRENT, ParseStatus.UNKNOWN);
        AdapterResult<RawArtifact> result = new ArtifactReader(java.util.Set.of(project), 1024,
                Duration.ofSeconds(1), Clock.systemUTC()).read(reference);
        assertEquals(ParseStatus.PARSE_ERROR, result.parseStatus());
        assertNull(result.value());
        assertEquals("INVALID_UTF8", result.warnings().get(0).code());
    }
}
