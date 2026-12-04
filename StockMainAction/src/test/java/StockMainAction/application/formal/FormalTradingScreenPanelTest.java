package StockMainAction.application.formal;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertEquals;

import StockMainAction.model.StockMarketModel;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.repository.FileGameSaveRepository;
import StockMainAction.persistence.service.GameSessionPersistenceService;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.view.formal.FormalTradingScreenPanel;
import StockMainAction.view.ui.UiTokens;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import javax.swing.SwingUtilities;
import org.jfree.chart.JFreeChart;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Headless construction and session-rebind evidence for the formal screen. */
public class FormalTradingScreenPanelTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void panelBuildsOnEdtAndSupportsPublishRebind() throws Exception {
        Path directory = temporaryFolder.newFolder("formal-screen").toPath();
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(),
                    new FileGameSaveRepository(directory), CLOCK);
            FormalTradingQueryFacade query = new FormalTradingQueryFacade(runtime);
            FormalTradingCommandGateway commands = new FormalTradingCommandGateway(
                    runtime, persistence);
            FormalTradingScreenPanel[] panelRef = new FormalTradingScreenPanel[1];

            SwingUtilities.invokeAndWait(() -> {
                panelRef[0] = new FormalTradingScreenPanel(query, commands);
                panelRef[0].rebindAfterSessionPublish();
                panelRef[0].rebindAfterSessionPublish();
                panelRef[0].rebindAfterSessionPublish();
                panelRef[0].rebindAfterSessionPublish();
            });
            assertNotNull(panelRef[0]);
            assertEquals(UiTokens.FORMAL_MIN_WIDTH, panelRef[0].getMinimumSize().width);
            assertEquals(UiTokens.FORMAL_MIN_HEIGHT, panelRef[0].getMinimumSize().height);
            panelRef[0].close();
            SwingUtilities.invokeAndWait(() -> { });
        }
    }

    @Test
    public void ohlcChartRendersDetachedDatasetWithoutRendererFailure() throws Exception {
        Path directory = temporaryFolder.newFolder("formal-chart").toPath();
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(),
                    new FileGameSaveRepository(directory), CLOCK);
            FormalTradingScreenPanel[] panelRef = new FormalTradingScreenPanel[1];
            SwingUtilities.invokeAndWait(() -> panelRef[0] = new FormalTradingScreenPanel(
                    new FormalTradingQueryFacade(runtime),
                    new FormalTradingCommandGateway(runtime, persistence)));

            FormalTradingScreenPanel panel = panelRef[0];
            Method applyCandles = FormalTradingScreenPanel.class
                    .getDeclaredMethod("applyCandles", List.class);
            applyCandles.setAccessible(true);
            var candle = new FormalTradingViewSnapshot.CandleView(
                    1, 10.0, 11.0, 9.5, 10.5, 120, true);
            SwingUtilities.invokeAndWait(() -> {
                try {
                    applyCandles.invoke(panel, List.of(candle));
                } catch (ReflectiveOperationException exception) {
                    throw new AssertionError(exception);
                }
            });

            Field chartField = FormalTradingScreenPanel.class.getDeclaredField("priceChart");
            chartField.setAccessible(true);
            JFreeChart chart = (JFreeChart) chartField.get(panel);
            BufferedImage image = new BufferedImage(900, 600, BufferedImage.TYPE_INT_ARGB);
            var graphics = image.createGraphics();
            try {
                chart.draw(graphics, new Rectangle2D.Double(0, 0, 900, 600));
            } finally {
                graphics.dispose();
            }
            panel.close();
            SwingUtilities.invokeAndWait(() -> { });
        }
    }
}
