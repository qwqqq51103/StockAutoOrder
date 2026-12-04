package StockMainAction.view.trading;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.application.formal.FormalTradingCommandGateway;
import StockMainAction.application.formal.FormalTradingQueryFacade;
import StockMainAction.model.StockMarketModel;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.repository.FileGameSaveRepository;
import StockMainAction.persistence.service.GameSessionPersistenceService;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import javax.swing.SwingUtilities;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Verifies the trace is connected to the existing refresh/render lifecycle. */
public class TradingDesktopLayoutTraceIntegrationTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void enabledPanelTraceCapturesRefreshAndIntelligenceRenderMarkers() throws Exception {
        String previous = System.getProperty(TradingDesktopLayoutTrace.ENABLE_PROPERTY);
        System.setProperty(TradingDesktopLayoutTrace.ENABLE_PROPERTY, "true");
        try {
            Path directory = temporaryFolder.newFolder("layout-trace-saves").toPath();
            try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                    GameSessionRuntime runtime = new GameSessionRuntime(model)) {
                runtime.runSimulationTick();
                GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                        runtime, new GameSessionSaveCodec(),
                        new FileGameSaveRepository(directory), CLOCK);
                FormalTradingQueryFacade query = new FormalTradingQueryFacade(runtime);
                TradingDesktopPanel[] panel = new TradingDesktopPanel[1];
                SwingUtilities.invokeAndWait(() -> panel[0] = new TradingDesktopPanel(
                        runtime, query, new FormalTradingCommandGateway(runtime, persistence)));

                long deadline = System.currentTimeMillis() + 2_000L;
                while (panel[0].latestWorkspace() == null && System.currentTimeMillis() < deadline) {
                    Thread.sleep(20L);
                }
                assertNotNull(panel[0].latestWorkspace());
                while (!panel[0].layoutTraceTextForTest()
                        .contains("MARKET_INTELLIGENCE_RENDER_AFTER")
                        && System.currentTimeMillis() < deadline) {
                    Thread.sleep(20L);
                }
                String trace = panel[0].layoutTraceTextForTest();
                assertTrue(trace.contains("TICK_REFRESH_BEFORE"));
                assertTrue(trace.contains("MARKET_INTELLIGENCE_RENDER_BEFORE"));
                assertTrue(trace.contains("MARKET_INTELLIGENCE_RENDER_AFTER"));
                assertFalse(trace.contains("Belief"));
                assertFalse(trace.contains("Goal"));
                assertFalse(trace.contains("Risk"));

                SwingUtilities.invokeAndWait(panel[0]::close);
            }
        } finally {
            if (previous == null) System.clearProperty(TradingDesktopLayoutTrace.ENABLE_PROPERTY);
            else System.setProperty(TradingDesktopLayoutTrace.ENABLE_PROPERTY, previous);
        }
    }
}
