package StockMainAction;

import StockMainAction.controller.StockMarketController;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.game.GameSettings;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.util.logging.LogViewerWindow;
import StockMainAction.util.logging.MarketLogger;
import StockMainAction.view.ControlView;
import StockMainAction.view.MainView;
import StockMainAction.view.ui.UiThemeBootstrap;
import StockMainAction.view.trading.TradingDesktopLayoutTraceDiagnostics;
import java.time.Clock;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import javax.swing.*;

/**
 * 股票市場模擬 - 應用程式入口點 基於MVC架構的主控程式，負責初始化並啟動各個組件
 */
public class StockMarketSimulation {

    private static final MarketLogger logger = MarketLogger.getInstance();

    /**
     * 主程式入口點
     *
     * @param args 命令列參數
     */
    public static void main(String[] args) {
        logger.info("股票市場模擬程式啟動", "APPLICATION_START");
        TradingDesktopLayoutTraceDiagnostics.registerApplicationMainClass(
                StockMarketSimulation.class.getName());

        // Look-and-feel policy is centralized so every desktop entry point uses
        // the same product default and fallback behavior.
        if (!UiThemeBootstrap.installDefault()) {
            System.err.println("無法套用系統外觀，將使用 Swing 預設外觀");
        }

        // 使用Swing的事件分派線程初始化UI
        SwingUtilities.invokeLater(() -> {
            try {
                GameSettings settings = GameSettings.load(args);
                // 1. 建立模型 (Model) - 包含所有業務邏輯和數據
                StockMarketModel model = StockMarketModel.createProductionSession(
                        settings.getSeed(), Clock.systemUTC(), settings.getMode());
                GameSessionRuntime sessionRuntime = new GameSessionRuntime(model);
                logger.info("市場模型初始化完成", "APPLICATION_START");

                // 2. 建立視圖 (View) - 用戶界面組件
                MainView mainView = new MainView(resolveProjectRoot());
                ControlView controlView = new ControlView();
                logger.info("界面視圖初始化完成", "APPLICATION_START");

                // 3. 建立控制器 (Controller) - 連接模型和視圖
                StockMarketController controller = new StockMarketController(
                        sessionRuntime, mainView, controlView, settings);
                logger.info("控制器初始化完成", "APPLICATION_START");

                // 4. 顯示視圖
                // ControlView remains available as a debug/rollback surface,
                // but the accepted Trading Desktop is the player-facing shell.
                // Do not dock the legacy control surface into the production
                // trading workspace; doing so would consume its responsive
                // width at normal desktop sizes.
                mainView.setVisible(true);

                // 5. 開啟日誌查看器
                //關閉原因 已在StockMarketController構造函數啟用
//                new LogViewerWindow();

                // 6. 啟動模擬
                controller.startSimulation();
                logger.info("股票市場模擬程式初始化完成，模擬已啟動", "APPLICATION_START");

            } catch (Exception e) {
                logger.error("股票市場模擬程式啟動失敗", "APPLICATION_START");
                logger.error(e, "APPLICATION_START");
                JOptionPane.showMessageDialog(null,
                        "股票市場模擬程式啟動失敗：" + e.getMessage(),
                        "錯誤",
                        JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    static Path resolveProjectRoot() {
        try {
            String configured = System.getProperty("pdcc.project.root");
            if (configured == null || configured.isBlank()) return null;
            Path candidate = Path.of(configured).toAbsolutePath().normalize();
            return Files.isDirectory(candidate) ? candidate : null;
        } catch (InvalidPathException | SecurityException ignored) {
            return null;
        }
    }
}
