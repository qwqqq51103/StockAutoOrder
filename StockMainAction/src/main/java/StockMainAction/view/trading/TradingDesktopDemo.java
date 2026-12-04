package StockMainAction.view.trading;

import StockMainAction.application.formal.FormalTradingCommandGateway;
import StockMainAction.application.formal.FormalTradingQueryFacade;
import StockMainAction.application.formal.FormalTradingSaveFacade;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.game.GameSettings;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.repository.FileGameSaveRepository;
import StockMainAction.persistence.service.GameSessionPersistenceService;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.view.ui.UiThemeBootstrap;
import java.nio.file.Path;
import java.time.Clock;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * Standalone UI-DEMO-1 entry point.  It composes the existing production
 * runtime and formal application boundaries without constructing MainView.
 */
public final class TradingDesktopDemo {
    private TradingDesktopDemo() { }

    public static void main(String[] args) {
        TradingDesktopLayoutTraceDiagnostics.registerApplicationMainClass(
                TradingDesktopDemo.class.getName());
        UiThemeBootstrap.installDefault();
        SwingUtilities.invokeLater(() -> start(args));
    }

    static ModernTradingWindow start(String[] args) {
        try {
            GameSettings settings = GameSettings.load(args);
            StockMarketModel model = new StockMarketModel(settings.getSeed(), Clock.systemUTC());
            GameSessionRuntime runtime = new GameSessionRuntime(model);
            Path saveDirectory = Path.of(System.getProperty("user.home", "."),
                    ".stock-main-action", "saves");
            GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(),
                    new FileGameSaveRepository(saveDirectory), Clock.systemUTC());
            FormalTradingQueryFacade query = new FormalTradingQueryFacade(runtime);
            FormalTradingCommandGateway commands = new FormalTradingCommandGateway(runtime, persistence);
            FormalTradingSaveFacade saves = new FormalTradingSaveFacade(persistence);
            ModernTradingWindow window = new ModernTradingWindow(runtime, query, commands, saves);
            window.setVisible(true);
            runtime.startAutoPriceFluctuation();
            return window;
        } catch (RuntimeException exception) {
            JOptionPane.showMessageDialog(null, "交易桌面啟動失敗：請稍後重試",
                    "交易桌面", JOptionPane.ERROR_MESSAGE);
            throw exception;
        }
    }
}
