package StockMainAction.devtools.workflow.view;

import StockMainAction.devtools.workflow.viewmodel.ProjectWorkflowViewModel;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.ReviewStatus;

public class ProjectWorkflowViewModelDisplayTest {
    @Test
    public void reviewPendingKeepsBlockingCountsUnknown() {
        String text = rendered(new ReviewPanel(), PdccTestFixtures.viewModel(true, ReviewStatus.PENDING, "Unknown"));
        assertTrue(text.contains("NOT REVIEWED"));
        assertTrue(text.contains("P0"));
        assertTrue(text.contains("P1"));
        assertTrue(text.contains("Unknown"));
        assertTrue(text.contains("Blocking findings unknown"));
    }

    @Test
    public void dirtyRepositoryIsNotRenderedAsFailure() {
        String text = rendered(new OverviewPanel(), PdccTestFixtures.viewModel(true, ReviewStatus.PENDING, "Unknown"));
        assertTrue(text.contains("DIRTY"));
        assertFalse(text.contains("Repository\nFAILED"));
    }

    @Test
    public void unavailableRepositoryIsNotRenderedAsClean() {
        String text = rendered(new OverviewPanel(), PdccTestFixtures.repositoryUnavailableViewModel());
        assertTrue(text.contains("UNAVAILABLE"));
        assertFalse(text.contains("Dirty\nCLEAN"));
    }

    @Test
    public void missingActualRoutingIsRenderedAsUnknown() {
        String text = rendered(new RoutingPanel(), PdccTestFixtures.viewModel(false, ReviewStatus.PENDING, "Unknown"));
        assertTrue(text.contains("Unknown"));
    }

    @Test
    public void missingPhaseShowsHonestScopeWarning() {
        String text = rendered(new PhasePanel(), PdccTestFixtures.viewModel(false, ReviewStatus.PENDING, "Unknown"));
        assertTrue(text.contains("Phase Specification"));
        assertTrue(text.contains("Missing"));
        assertTrue(text.contains("Scope cannot be fully verified."));
    }

    @Test
    public void acceptanceCriteriaUsesExplicitVerificationVocabulary() {
        String text = rendered(new AcceptanceCriteriaPanel(), PdccTestFixtures.viewModel(false, ReviewStatus.PENDING, "Unknown"));
        assertTrue(text.contains("NOT VERIFIED"));
        assertTrue(text.contains("AC-1"));
    }

    private static String rendered(javax.swing.JComponent panel, ProjectWorkflowViewModel viewModel) {
        if (panel instanceof OverviewPanel overview) overview.setViewModel(viewModel);
        if (panel instanceof ReviewPanel review) review.setViewModel(viewModel);
        if (panel instanceof RoutingPanel routing) routing.setViewModel(viewModel);
        if (panel instanceof PhasePanel phase) phase.setViewModel(viewModel);
        if (panel instanceof AcceptanceCriteriaPanel criteria) criteria.setViewModel(viewModel);
        return PdccTestFixtures.componentText(panel);
    }
}
