package StockMainAction.devtools.workflow.integration;

import StockMainAction.devtools.workflow.viewmodel.ProjectWorkflowViewModel;
import org.junit.Assume;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static StockMainAction.devtools.workflow.domain.WorkflowTypes.ExecutionPath;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.ReviewStatus;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class ControlCenterSnapshotLoaderTest {
    @Test
    public void buildsAReadOnlyViewModelFromTheInjectedProjectRoot() {
        Path launchRoot = Path.of(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
        Path projectRoot = launchRoot.getFileName() != null
                && "StockMainAction".equalsIgnoreCase(launchRoot.getFileName().toString())
                ? launchRoot.getParent() : launchRoot;
        Assume.assumeTrue(Files.isDirectory(projectRoot.resolve("StockMainAction")));
        ProjectWorkflowViewModel viewModel = new ControlCenterSnapshotLoader(projectRoot,
                projectRoot.resolve(".missing-test-codex"), "9.5", ExecutionPath.STANDARD).load();
        assertNotNull(viewModel);
        assertEquals(projectRoot.toString(), viewModel.header().projectPath());
        assertEquals("STANDARD", viewModel.header().executionPath());
        assertEquals("9.5", viewModel.phase().id());
        assertEquals(ReviewStatus.COMPLETED, viewModel.review().status());
        assertNotNull(viewModel.evidence());
    }
}
