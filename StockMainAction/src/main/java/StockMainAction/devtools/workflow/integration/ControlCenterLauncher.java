package StockMainAction.devtools.workflow.integration;

import StockMainAction.devtools.workflow.domain.WorkflowTypes.ExecutionPath;
import StockMainAction.devtools.workflow.view.ProjectDevelopmentControlCenterWindow;

import java.awt.Component;
import java.nio.file.Path;
import javax.swing.SwingUtilities;

/** PDCC 的 process-level launcher；MainView 只需呼叫此入口。 */
public final class ControlCenterLauncher {
    public static final String DEFAULT_PHASE_ID = "9.5";
    public static final ExecutionPath DEFAULT_EXECUTION_PATH = ExecutionPath.STANDARD;

    private static final SingleInstanceWindowRegistry<ProjectDevelopmentControlCenterWindow> WINDOWS =
            new SingleInstanceWindowRegistry<>();

    private ControlCenterLauncher() { }

    public static void open(Component owner, Path projectRoot) {
        open(owner, projectRoot, ControlCenterSnapshotLoader.defaultGlobalCodexRoot());
    }

    public static void open(Component owner, Path projectRoot, Path globalCodexRoot) {
        Runnable action = () -> openOnEdt(owner, projectRoot, globalCodexRoot);
        if (SwingUtilities.isEventDispatchThread()) action.run();
        else SwingUtilities.invokeLater(action);
    }

    public static ProjectDevelopmentControlCenterWindow currentWindow() {
        return WINDOWS.current();
    }

    private static void openOnEdt(Component owner, Path projectRoot, Path globalCodexRoot) {
        ProjectDevelopmentControlCenterWindow existing = WINDOWS.current();
        if (existing != null && existing.isDisplayable()) {
            focus(existing);
            return;
        }
        WINDOWS.clear(existing);

        ControlCenterSnapshotLoader loader = new ControlCenterSnapshotLoader(projectRoot, globalCodexRoot,
                DEFAULT_PHASE_ID, DEFAULT_EXECUTION_PATH);
        ProjectDevelopmentControlCenterWindow window = new ProjectDevelopmentControlCenterWindow();
        ControlCenterRefreshCoordinator coordinator =
                new ControlCenterRefreshCoordinator(loader::load, window.listener());
        window.replaceCoordinator(coordinator);
        if (!WINDOWS.tryRegister(window)) {
            coordinator.close();
            focus(WINDOWS.current());
            window.dispose();
            return;
        }
        window.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosed(java.awt.event.WindowEvent event) {
                WINDOWS.clear(window);
            }
        });
        window.setLocationRelativeTo(owner);
        window.setVisible(true);
        window.refresh();
    }

    private static void focus(ProjectDevelopmentControlCenterWindow window) {
        if (window == null) return;
        if (window.getState() == java.awt.Frame.ICONIFIED) window.setState(java.awt.Frame.NORMAL);
        window.toFront();
        window.requestFocus();
    }
}
