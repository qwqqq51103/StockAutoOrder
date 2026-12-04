package StockMainAction.uiqa;

import StockMainAction.devtools.uiqa.SwingUiQaRunner;
import org.junit.Assume;
import org.junit.Test;

/** Maven entry point; normal test runs skip the autonomous visual pass unless enabled. */
public class AutonomousSwingQaTest {
    @Test
    public void runAutonomousQaWhenEnabled() throws Exception {
        Assume.assumeTrue(Boolean.getBoolean("ui.qa.enabled"));
        SwingUiQaRunner.RunSummary summary = SwingUiQaRunner.run(
                SwingUiQaRunner.Config.fromSystemProperties());
        org.junit.Assert.assertTrue("Autonomous QA produced no safe preview root",
                summary.renderedScreenshots() > 0);
    }
}
