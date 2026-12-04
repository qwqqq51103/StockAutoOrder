package StockMainAction.view.trading;

import java.awt.Window;
import javax.swing.JMenuBar;

/**
 * One-shot startup evidence for the opt-in native layout trace path.
 *
 * <p>This class only reports wiring facts when the trace property is enabled.
 * It does not enable the trace, mutate Swing state, or participate in layout.
 */
public final class TradingDesktopLayoutTraceDiagnostics {
    private static volatile String registeredMainClass;
    private static boolean startupEvidencePrinted;

    private TradingDesktopLayoutTraceDiagnostics() { }

    public static void registerApplicationMainClass(String mainClass) {
        if (!TradingDesktopLayoutTrace.propertyEnabled()) return;
        if (mainClass != null && !mainClass.isBlank()) {
            registeredMainClass = mainClass;
        }
    }

    public static synchronized void printStartupEvidence(
            Window window,
            JMenuBar menuBar,
            TradingDesktopPanel activePanel,
            boolean exportMenuInstalled) {
        if (!TradingDesktopLayoutTrace.propertyEnabled()) return;
        if (startupEvidencePrinted) return;
        startupEvidencePrinted = true;
        String rawValue = System.getProperty(TradingDesktopLayoutTrace.ENABLE_PROPERTY);
        String mainClass = registeredMainClass;
        if (mainClass == null || mainClass.isBlank()) {
            mainClass = detectMainClass();
        }
        System.out.println("[UI Layout Trace Diagnostic]");
        System.out.println("property." + TradingDesktopLayoutTrace.ENABLE_PROPERTY
                + "=" + rawValue);
        System.out.println("traceEnabled="
                + (activePanel != null && activePanel.layoutTraceEnabled()));
        System.out.println("mainClass=" + mainClass);
        System.out.println("windowClass="
                + (window == null ? "<none>" : window.getClass().getName()));
        System.out.println("menuBarClass="
                + (menuBar == null ? "<none>" : menuBar.getClass().getName()));
        System.out.println("exportMenuInstalled=" + exportMenuInstalled);
    }

    private static String detectMainClass() {
        String command = System.getProperty("sun.java.command");
        if (command == null || command.isBlank()) return "<unknown>";
        int firstSpace = command.indexOf(' ');
        return firstSpace < 0 ? command : command.substring(0, firstSpace);
    }
}
