package StockMainAction.devtools.workflow.view;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ProjectDevelopmentControlCenterWindowContractTest {
    @Test
    public void windowSizingAndMandatoryPagesAreStable() {
        assertEquals(1600, ProjectDevelopmentControlCenterWindow.DEFAULT_SIZE.width);
        assertEquals(900, ProjectDevelopmentControlCenterWindow.DEFAULT_SIZE.height);
        assertEquals(1280, ProjectDevelopmentControlCenterWindow.MINIMUM_SIZE.width);
        assertEquals(720, ProjectDevelopmentControlCenterWindow.MINIMUM_SIZE.height);
        List<String> pages = ProjectDevelopmentControlCenterWindow.pageNames();
        assertEquals(7, pages.size());
        assertTrue(pages.contains("Overview"));
        assertTrue(pages.contains("Workflow"));
        assertTrue(pages.contains("Phases"));
        assertTrue(pages.contains("Acceptance Criteria"));
        assertTrue(pages.contains("Review"));
        assertTrue(pages.contains("Routing"));
        assertTrue(pages.contains("Evidence"));
    }
}
