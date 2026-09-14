package StockMainAction.devtools.workflow;

import StockMainAction.devtools.workflow.domain.ProjectWorkflowSnapshot;
import StockMainAction.devtools.workflow.domain.RepositoryState;
import StockMainAction.devtools.workflow.domain.RoutingRecord;
import StockMainAction.devtools.workflow.domain.WorkflowNode;
import StockMainAction.devtools.workflow.viewmodel.ProjectWorkflowViewModel;
import org.junit.Test;

import java.nio.file.Path;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;
import static org.junit.Assert.*;

public class P7C1FixtureTest {
    @Test
    public void preservesP7C1IncompleteBlockedAndUnknownSemantics() {
        ProjectWorkflowSnapshot snapshot = P7C1Fixture.snapshot(Path.of("fixture-project"));
        assertEquals(ExecutionPath.ARCHITECTURE, snapshot.activeExecutionPath());
        assertEquals(LifecycleStatus.INCOMPLETE, snapshot.currentPhase().lifecycleStatus());
        assertEquals(ParseStatus.MISSING, snapshot.currentPhase().artifactStatus());
        assertTrue(snapshot.repository().dirty());
        assertEquals(AttributionStatus.UNCERTAIN, snapshot.repository().attributionStatus());
        assertEquals(LifecycleStatus.BLOCKED, snapshot.workflow().stream()
                .filter(node -> node.stage() == WorkflowStage.VERIFICATION).findFirst().orElseThrow().lifecycleStatus());
        assertEquals("Conditionally approved evidence", snapshot.workflow().stream()
                .filter(node -> node.stage() == WorkflowStage.PLANNER).findFirst().orElseThrow().details());
        assertEquals(ReviewStatus.NOT_REVIEWED, snapshot.review().status());
        assertEquals(ReviewStatus.TIMEOUT, snapshot.review().lastAttempt());
        assertEquals(ArchitectureStatus.CONDITIONALLY_ACCEPTED, snapshot.architecture().status());
        assertEquals(ParseStatus.MISSING, snapshot.evidence().get(0).parseStatus());
        assertEquals(EvidenceProvenance.PENDING, snapshot.evidence().get(0).provenance());
        assertEquals(AcceptanceVerificationStatus.BLOCKED, snapshot.acceptanceCriteria().get(0).verificationStatus());
    }

    @Test
    public void configuredAndRequestedRoutingNeverPretendToBeActual() {
        RoutingRecord routing = P7C1Fixture.snapshot(Path.of("fixture-project")).routing().get(0);
        assertEquals("Sol", routing.configuredModel());
        assertEquals("Sol", routing.requestedModel());
        assertEquals("Unknown", routing.actualModel());
        assertEquals(RoutingStatus.MISSING_TERMINAL_RESULT, routing.status());
    }

    @Test
    public void notReviewedViewModelShowsUnknownP0AndP1() {
        ProjectWorkflowViewModel model = P7C1Fixture.viewModel(Path.of("fixture-project"));
        assertEquals("Unknown", model.review().findingCounts().get(FindingSeverity.P0));
        assertEquals("Unknown", model.review().findingCounts().get(FindingSeverity.P1));
        assertEquals("DIRTY", model.header().repositoryState());
        assertTrue(model.header().readOnly());
    }

    @Test
    public void unavailableRepositoryNeverProjectsAsClean() {
        ProjectWorkflowSnapshot base = P7C1Fixture.snapshot(Path.of("fixture-project"));
        ProjectWorkflowSnapshot unavailable = new ProjectWorkflowSnapshot(base.schemaVersion(), base.snapshotId(),
                base.generatedAt(), base.project(), RepositoryState.unavailable(base.generatedAt()),
                base.activeExecutionPath(), base.currentPhase(), base.workflow(), base.architecture(),
                base.acceptanceCriteria(), base.review(), base.routing(), base.evidence(), base.conflicts(),
                base.warnings(), base.nextRecommendation());
        assertEquals("UNAVAILABLE", ProjectWorkflowViewModel.from(unavailable).header().repositoryState());
    }

    @Test(expected = UnsupportedOperationException.class)
    public void snapshotCollectionsAreImmutable() {
        ProjectWorkflowSnapshot snapshot = P7C1Fixture.snapshot(Path.of("fixture-project"));
        snapshot.workflow().add((WorkflowNode) null);
    }
}
