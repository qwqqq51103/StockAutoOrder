package StockMainAction.view.main;

import StockMainAction.model.StockMarketModel.RetailLogicModel;
import StockMainAction.model.StockMarketModel.RetailStrategyConfig;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.SpinnerNumberModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.function.Consumer;

/**
 * 散戶策略參數設定面板。
 */
public class RetailStrategySettingsPanel extends JPanel {
    private RetailStrategyConfig retainedConfig = RetailStrategyConfig.defaults();
    private final JTextArea activeLimits = new JTextArea(5, 50);
    private final JComboBox<String> logicCombo;
    private final JSpinner riskPctSpinner;
    private final JSpinner opportunityEventsSpinner;
    private final JSpinner minWaitSpinner;
    private final JSpinner signalScale = new JSpinner(new SpinnerNumberModel(1.0, 0.25, 2.0, 0.05));
    private final JSpinner orderLifetime = new JSpinner(new SpinnerNumberModel(30, 1, 1000, 1));
    private final JSpinner largeChance = new JSpinner(new SpinnerNumberModel(22.0, 0.0, 100.0, 1.0));

    public RetailStrategySettingsPanel(Consumer<RetailStrategyConfig> applyHandler,
            Runnable loadCurrentHandler,
            Runnable resetDefaultsHandler) {
        super(new BorderLayout());

        JPanel configPanel = new JPanel(new GridBagLayout());
        configPanel.setBorder(BorderFactory.createTitledBorder("散戶策略（按套用後生效）"));
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.insets = new Insets(6, 8, 6, 8);
        constraints.anchor = GridBagConstraints.WEST;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.weightx = 1.0;

        logicCombo = new JComboBox<>(new String[]{"混合(預設)", "趨勢追隨", "均值回歸", "保守"});
        riskPctSpinner = new JSpinner(new SpinnerNumberModel(3.0, 0.1, 15.0, 0.1));
        opportunityEventsSpinner = new JSpinner(new SpinnerNumberModel(5.0, 0.0, 60.0, 0.5));
        minWaitSpinner = new JSpinner(new SpinnerNumberModel(3, 0, 200, 1));

        int row = 0;
        addConfigRow(configPanel, constraints, row++, "模型", logicCombo, "混合綜合多種信號；趨勢追隨偏重動能；均值回歸偏重偏離均價；保守提高出手要求。仍受部位與冷卻限制。");
        addConfigRow(configPanel, constraints, row++, "一般買單現金上限 (%)", riskPctSpinner, "一般買單最多使用可用現金的此比例，不是總資產部位。大額機會單另按既有範圍計算，所有買單仍受剩餘部位限制。");
        addConfigRow(configPanel, constraints, row++, "全市場積極事件 (筆/分)", opportunityEventsSpinner, "全部散戶共用的每分鐘預期機會數，不是每人機率或保證成交筆數。設為 0 只停用額外機會，正常策略仍運作。");
        addConfigRow(configPanel, constraints, row++, "訊號門檻倍率", signalScale, "越低越容易觸發正常策略，越高越挑選訊號；1 為基準。不會取消資金、價差及風控限制。");
        addConfigRow(configPanel, constraints, row++, "最小交易間隔 (ticks)", minWaitSpinner, "同一散戶出手後至少等待的市場更新次數；1 tick 是一次市場更新，不固定等於 1 秒。回撤可能使等待更長。");
        addConfigRow(configPanel, constraints, row++, "掛單有效期 (ticks)", orderLifetime, "未成交委託到期會撤除並釋放資金或股票。越短越快重新判斷，過短可能使排隊委託來不及成交。");
        addConfigRow(configPanel, constraints, row++, "機會單中大單比例 (%)", largeChance, "額外機會被採用時成為大單的機率，並非全部交易比例。大額買單仍受既有現金比例範圍及部位空間限制。");
        addConfigRow(configPanel, constraints, row, "部位保護", new JLabel("目標 2%～6%／軟上限 10%／硬上限 15%"), "以總資產估算持股比重；超過軟上限只能減碼，新增買單不得突破硬上限。價格上漲本身仍可能使比重超限。");

        JButton applyButton = new JButton("套用");
        JButton loadButton = new JButton("讀取目前設定");
        JButton resetButton = new JButton("重置預設");
        applyButton.addActionListener(e -> {
            if (applyHandler != null) {
                try { applyHandler.accept(toConfig()); }
                catch (IllegalArgumentException ex) {
                    javax.swing.JOptionPane.showMessageDialog(this, ex.getMessage(),
                            "設定無效", javax.swing.JOptionPane.WARNING_MESSAGE);
                }
            }
        });
        loadButton.addActionListener(e -> {
            if (loadCurrentHandler != null) {
                loadCurrentHandler.run();
            }
        });
        resetButton.addActionListener(e -> {
            if (resetDefaultsHandler != null) {
                resetDefaultsHandler.run();
            }
        });

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(applyButton);
        buttons.add(loadButton);
        buttons.add(resetButton);

        JTextArea help = new JTextArea("修改後按「套用」才生效。「讀取目前設定」放棄未套用輸入。\n"
                + "「重置預設」立即恢復全部策略預設（含進階參數）；一般套用保留收起的進階設定。");
        help.setEditable(false);
        help.setLineWrap(true);
        help.setWrapStyleWord(true);
        help.setOpaque(false);
        help.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        applyButton.setToolTipText("套用本頁輸入，後續策略決策使用新設定。");
        loadButton.setToolTipText("從模型重新讀取設定，放棄未套用輸入。");
        resetButton.setToolTipText("立即恢復全部散戶策略預設，包含進階設定。");

        JPanel contents = new JPanel(new BorderLayout());
        contents.add(configPanel, BorderLayout.NORTH);
        activeLimits.setEditable(false);
        activeLimits.setFocusable(false);
        activeLimits.setLineWrap(true);
        activeLimits.setWrapStyleWord(true);
        activeLimits.setOpaque(false);
        activeLimits.setBorder(BorderFactory.createTitledBorder("目前進階限制（唯讀）"));
        contents.add(activeLimits, BorderLayout.CENTER);
        contents.add(help, BorderLayout.SOUTH);
        add(new JScrollPane(contents), BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
        setConfig(retainedConfig);
    }

    public RetailStrategyConfig toConfig() {
        for (JSpinner spinner : new JSpinner[]{riskPctSpinner, opportunityEventsSpinner,
                minWaitSpinner, signalScale, orderLifetime, largeChance}) {
            try { spinner.commitEdit(); }
            catch (java.text.ParseException ex) { throw new IllegalArgumentException("請輸入有效數值", ex); }
        }
        return new RetailStrategyConfig(
                selectedModel(),
                doubleValue(riskPctSpinner) / 100.0,
                doubleValue(opportunityEventsSpinner),
                retainedConfig.spreadLimitRatio,
                retainedConfig.rsiBuy,
                retainedConfig.rsiSell,
                retainedConfig.trendEntry,
                retainedConfig.macdHistEntry,
                intValue(minWaitSpinner),
                retainedConfig.lossCooldownPerLoss,
                new StockMainAction.model.bot.RetailActivityConfig(doubleValue(signalScale),
                        retainedConfig.activity.maxCooldownTicks(), retainedConfig.activity.recoveryTicks(), intValue(orderLifetime),
                        doubleValue(largeChance) / 100, retainedConfig.activity.largeBuyMin(),
                        retainedConfig.activity.largeBuyMax()));
    }

    public void setConfig(RetailStrategyConfig config) {
        RetailStrategyConfig value = config == null ? RetailStrategyConfig.defaults() : config;
        retainedConfig = value;
        logicCombo.setSelectedItem(labelFor(value.model));
        riskPctSpinner.setValue(value.riskPerTrade * 100.0);
        opportunityEventsSpinner.setValue(value.opportunityEventsPerMinute);
        minWaitSpinner.setValue(value.minTradeWaitTicks);
        signalScale.setValue(value.activity.signalScale());
        orderLifetime.setValue(value.activity.orderLifetimeTicks());
        largeChance.setValue(value.activity.largeOrderProbability() * 100);
        activeLimits.setText(String.format(java.util.Locale.ROOT,
                "大額機會買單：可用現金 %.2f%%～%.2f%%，且受剩餘部位空間限制。\n"
                + "價差門檻：%.2f%%；價差過大時額外機會可能不執行。\n"
                + "每 1%% 回撤增加 %d ticks 冷卻；回撤冷卻上限 %d ticks（實際至少為最小交易間隔）。\n"
                + "回撤達 12%% 時進入風控休息；至少等待 %d ticks，並清倉且無未成交委託後才恢復。\n"
                + "以上值沿用目前模型設定；重置預設會一併恢復，不會重置帳戶資金或歷史績效。",
                value.activity.largeBuyMin() * 100, value.activity.largeBuyMax() * 100,
                value.spreadLimitRatio * 100, value.lossCooldownPerLoss,
                value.activity.maxCooldownTicks(), value.activity.recoveryTicks()));
    }

    public String selectedLabel() {
        Object selected = logicCombo.getSelectedItem();
        return selected == null ? "混合(預設)" : selected.toString();
    }

    private RetailLogicModel selectedModel() {
        String selected = selectedLabel();
        if ("趨勢追隨".equals(selected)) return RetailLogicModel.TREND_FOLLOW;
        if ("均值回歸".equals(selected)) return RetailLogicModel.MEAN_REVERT;
        if ("保守".equals(selected)) return RetailLogicModel.CONSERVATIVE;
        return RetailLogicModel.MIXED;
    }

    private static String labelFor(RetailLogicModel model) {
        if (model == RetailLogicModel.TREND_FOLLOW) return "趨勢追隨";
        if (model == RetailLogicModel.MEAN_REVERT) return "均值回歸";
        if (model == RetailLogicModel.CONSERVATIVE) return "保守";
        return "混合(預設)";
    }

    private static void addConfigRow(JPanel panel, GridBagConstraints constraints,
            int row, String label, JComponent component, String explanation) {
        component.setToolTipText(explanation);
        component.getAccessibleContext().setAccessibleDescription(explanation);
        constraints.gridy = row * 2;
        constraints.gridx = 0;
        constraints.weightx = 0.0;
        panel.add(new JLabel(label + ":"), constraints);
        constraints.gridx = 1;
        constraints.weightx = 1.0;
        panel.add(component, constraints);
        constraints.gridy++;
        constraints.gridx = 0;
        constraints.gridwidth = 2;
        JTextArea help = new JTextArea(explanation);
        help.setEditable(false);
        help.setFocusable(false);
        help.setOpaque(false);
        help.setLineWrap(true);
        help.setWrapStyleWord(true);
        help.setColumns(50);
        panel.add(help, constraints);
        constraints.gridwidth = 1;
    }

    private static int intValue(JSpinner spinner) {
        return ((Number) spinner.getValue()).intValue();
    }

    private static double doubleValue(JSpinner spinner) {
        return ((Number) spinner.getValue()).doubleValue();
    }
}
