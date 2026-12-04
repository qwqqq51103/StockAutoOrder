package StockMainAction.view.trading;

import StockMainAction.application.formal.FormalTradingCommandGateway;
import StockMainAction.application.formal.FormalTradingQueryFacade;
import StockMainAction.application.formal.FormalTradingSaveFacade;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.view.main.UiThemeManager;
import StockMainAction.view.ui.UiTokens;
import java.awt.BorderLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.Objects;
import javax.swing.ButtonGroup;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JRadioButtonMenuItem;

/** Independent player-facing JFrame; MainView and ControlView are untouched. */
public final class ModernTradingWindow extends JFrame {
    private final GameSessionRuntime runtime;
    private final TradingDesktopPanel content;
    private final UiThemeManager themeManager = new UiThemeManager();
    private boolean darkTheme = true;

    public ModernTradingWindow(GameSessionRuntime runtime,
            FormalTradingQueryFacade queryFacade,
            FormalTradingCommandGateway commandGateway) {
        this(runtime, queryFacade, commandGateway, null);
    }

    public ModernTradingWindow(GameSessionRuntime runtime,
            FormalTradingQueryFacade queryFacade,
            FormalTradingCommandGateway commandGateway,
            FormalTradingSaveFacade saveFacade) {
        super("交易桌面 Demo");
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        Objects.requireNonNull(queryFacade, "queryFacade");
        Objects.requireNonNull(commandGateway, "commandGateway");
        this.content = new TradingDesktopPanel(runtime, queryFacade, commandGateway, saveFacade);
        setName("modern-trading-window");
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setLayout(new BorderLayout());
        setJMenuBar(createMenuBar());
        add(content, BorderLayout.CENTER);
        setMinimumSize(new java.awt.Dimension(UiTokens.FORMAL_MIN_WIDTH, UiTokens.FORMAL_MIN_HEIGHT));
        setSize(1440, 900);
        setLocationByPlatform(true);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent event) {
                closeWindow();
            }
        });
    }

    public TradingDesktopPanel contentPanel() {
        return content;
    }

    public void closeWindow() {
        var discardToken = runtime.researchDiscardToken();
        boolean hasDraft = content.hasUnsubmittedResearchDraft();
        String warning = (discardToken.hasResearch()
                ? "目前場次的研究假設與筆記不包含在存檔中，關閉後會遺失。\n" : "")
                + (hasDraft ? "尚未儲存的研究表單內容也會遺失。\n" : "");
        if ((discardToken.hasResearch() || hasDraft)
                && JOptionPane.showConfirmDialog(this,
                        warning + "確定關閉交易桌面嗎？",
                        "關閉交易桌面", JOptionPane.YES_NO_OPTION,
                        JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
            return;
        }
        if (!runtime.closeIfResearchUnchanged(discardToken)) {
            JOptionPane.showMessageDialog(this,
                    "確認期間研究內容已更新，尚未關閉。請重新確認。",
                    "研究已更新", JOptionPane.WARNING_MESSAGE);
            return;
        }
        content.close();
        dispose();
    }

    private JMenuBar createMenuBar() {
        JMenuBar bar = new JMenuBar();
        JMenu view = new JMenu("檢視");
        JRadioButtonMenuItem dark = new JRadioButtonMenuItem("深色主題", true);
        JRadioButtonMenuItem light = new JRadioButtonMenuItem("淺色主題", false);
        ButtonGroup group = new ButtonGroup();
        group.add(dark);
        group.add(light);
        dark.addActionListener(event -> setTheme(true));
        light.addActionListener(event -> setTheme(false));
        view.add(dark);
        view.add(light);
        JMenu session = new JMenu("遊戲");
        JMenuItem save = new JMenuItem("儲存遊戲…");
        save.addActionListener(event -> chooseSlot(SessionMenuCommand.SAVE));
        JMenuItem load = new JMenuItem("載入遊戲…");
        load.addActionListener(event -> chooseSlot(SessionMenuCommand.LOAD));
        JMenuItem refresh = new JMenuItem("重新整理");
        refresh.addActionListener(event -> content.requestRefresh());
        session.add(save);
        session.add(load);
        session.addSeparator();
        session.add(refresh);
        bar.add(view);
        bar.add(session);
        if (content.layoutTraceEnabled()) {
            JMenu diagnostics = new JMenu("開發工具");
            JMenuItem exportTrace = new JMenuItem("匯出版面追蹤…");
            exportTrace.addActionListener(event -> exportLayoutTrace());
            diagnostics.add(exportTrace);
            bar.add(diagnostics);
        }
        return bar;
    }

    private void setTheme(boolean dark) {
        darkTheme = dark;
        if (darkTheme) themeManager.apply(true, this);
        else themeManager.applyLight(this);
        content.applyPalette();
    }

    private void chooseSlot(SessionMenuCommand command) {
        content.openSaveManager(this, command);
    }

    private void exportLayoutTrace() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("匯出版面追蹤");
        chooser.setSelectedFile(new java.io.File("trading-desktop-layout-trace.txt"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try {
            content.exportLayoutTrace(chooser.getSelectedFile().toPath());
        } catch (IOException exception) {
            JOptionPane.showMessageDialog(this,
                    "版面追蹤匯出失敗：" + exception.getMessage(),
                    "版面追蹤", JOptionPane.ERROR_MESSAGE);
        }
    }
}
