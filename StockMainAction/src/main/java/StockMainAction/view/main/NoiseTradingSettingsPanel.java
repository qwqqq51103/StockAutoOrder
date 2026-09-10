package StockMainAction.view.main;

import StockMainAction.model.NoiseTradingConfig;
import javax.swing.*;
import java.awt.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Noise baseline controls and explanations, displayed alongside signal statistics. */
public final class NoiseTradingSettingsPanel extends JPanel {
    private final JCheckBox enabled = new JCheckBox("啟用新噪音委託（停用不撤除既有委託）", true);
    private final JSpinner cooldownMin = new JSpinner(new SpinnerNumberModel(1.0, 1, 500, 1));
    private final JSpinner cooldownMax = new JSpinner(new SpinnerNumberModel(3.0, 1, 500, 1));
    private final JSpinner volumeMin = new JSpinner(new SpinnerNumberModel(10.0, 1, 100000, 10));
    private final JSpinner volumeMax = new JSpinner(new SpinnerNumberModel(200.0, 1, 100000, 10));
    private final JSpinner buyProbability = new JSpinner(new SpinnerNumberModel(50.0, 0, 100, 1));
    private final JSpinner marketProbability = new JSpinner(new SpinnerNumberModel(50.0, 0, 100, 1));
    private final JSpinner cancelProbability = new JSpinner(new SpinnerNumberModel(12.0, 0, 100, 1));
    private final JSpinner cancelDeviation = new JSpinner(new SpinnerNumberModel(1.5, 0.01, 50, 0.1));
    public NoiseTradingSettingsPanel(Supplier<NoiseTradingConfig> read,
            Consumer<NoiseTradingConfig> apply) {
        super(new BorderLayout());
        JPanel form = new JPanel();
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.setBorder(BorderFactory.createEmptyBorder(12,12,12,12));
        addSetting(form, "噪音交易開關", enabled, "套用後控制是否建立新噪音委託；停用不會自動撤除既有掛單，也不重置帳戶。");
        addSetting(form, "冷卻範圍 (ticks)", range(cooldownMin, cooldownMax),
                "每次出手後隨機等待此範圍的市場更新次數，再嘗試下單；越短越頻繁。自適應可能調整等待，1 tick 不固定等於 1 秒。");
        addSetting(form, "基礎單量範圍 (股)", range(volumeMin, volumeMax),
                "每次從此範圍抽取委託股數；自適應可約乘 0.6～2 倍，最後仍受可用現金或持股限制，並非保證成交量。");
        addSetting(form, "買入偏好 (%)", buyProbability,
                "50 表示基礎買賣均衡，越高越偏買、越低越偏賣。自適應會依訊號調整；缺乏現金、持股或對手報價時可能不下單。");
        addSetting(form, "基礎市價單比例 (%)", marketProbability,
                "越高越積極吃掉對手委託，可能增加成交與滑價；其餘使用限價單。自適應啟用時還受既有市價比例上下限約束。");
        addSetting(form, "每次決策撤單機率 (%)", cancelProbability,
                "每次可交易決策檢查過遠掛單的機率，不是每 tick 強制撤單；自適應另有既有撤單邏輯。提高會加快釋放舊掛單資源。");
        addSetting(form, "撤單價格偏離 (%)", cancelDeviation,
                "舊掛單價格偏離目前價格超過此比例時，才可被基礎撤單檢查移除。越小越常替換，越大越願意等待。");
        JTextArea help = new JTextArea("統計如何解讀：\n"
                + "噪音(A)依大單、失衡與多空訊號統計事件方向；噪音(B)以事件 K 線收盤價比較 +10 根 K 線後收盤價，判斷是否朝該方向推進。\n"
                + "這是圖表訊號的後續方向命中率，不是噪音交易者成交筆數或獲利率；尚未有 10 根後續 K 線的事件仍在等待。\n"
                + "自適應內部參數沿用目前模型配置；本頁只提供上述直接控制，移除重複進階調參。\n"
                + "「套用」下一次更新生效；「讀取目前設定」放棄未套用輸入；「重置預設」立即恢復本頁預設，不重置統計與自適應參數。");
        help.setEditable(false); help.setLineWrap(true); help.setWrapStyleWord(true);
        help.setOpaque(false);
        help.setBorder(BorderFactory.createTitledBorder("操作與統計說明"));
        JPanel content = new JPanel(new BorderLayout());
        content.add(form, BorderLayout.NORTH); content.add(help, BorderLayout.CENTER);
        add(new JScrollPane(content), BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton save = new JButton("套用");
        JButton load = new JButton("讀取目前設定");
        JButton reset = new JButton("重置預設");
        JLabel status = new JLabel(" ");
        save.addActionListener(e -> {
            try { apply.accept(toConfig()); setConfig(read.get()); status.setText("已套用"); }
            catch (IllegalArgumentException ex) { status.setText(ex.getMessage()); }
        });
        load.addActionListener(e -> { setConfig(read.get()); status.setText("已讀取"); });
        reset.addActionListener(e -> {
            apply.accept(NoiseTradingConfig.defaults()); setConfig(read.get()); status.setText("已重置");
        });
        save.setToolTipText("套用本頁所有輸入，下一次市場更新生效。");
        load.setToolTipText("重新讀取模型設定，放棄未套用輸入。");
        reset.setToolTipText("立即重置本頁設定；保留統計與自適應設定。");
        buttons.add(save); buttons.add(load); buttons.add(reset); buttons.add(status);
        add(buttons, BorderLayout.SOUTH);
        setConfig(read.get());
    }
    public NoiseTradingConfig toConfig() {
        for (JSpinner spinner : new JSpinner[]{cooldownMin, cooldownMax, volumeMin, volumeMax, buyProbability, marketProbability, cancelProbability, cancelDeviation}) {
            try { spinner.commitEdit(); }
            catch (java.text.ParseException ex) { throw new IllegalArgumentException("請輸入有效數值", ex); }
        }
        if (number(cooldownMin) > number(cooldownMax) || number(volumeMin) > number(volumeMax))
            throw new IllegalArgumentException("下限不可大於上限");
        return new NoiseTradingConfig(enabled.isSelected(), (int)number(cooldownMin), (int)number(cooldownMax),
                (int)number(volumeMin), (int)number(volumeMax), number(buyProbability)/100,
                number(marketProbability)/100, number(cancelProbability)/100, number(cancelDeviation)/100);
    }
    public void setConfig(NoiseTradingConfig config) {
        enabled.setSelected(config.enabled());
        cooldownMin.setValue((double) config.cooldownMin());
        cooldownMax.setValue((double) config.cooldownMax());
        volumeMin.setValue((double) config.volumeMin());
        volumeMax.setValue((double) config.volumeMax());
        buyProbability.setValue((double) config.buyProbability() * 100);
        marketProbability.setValue((double) config.marketProbability() * 100);
        cancelProbability.setValue((double) config.cancelProbability() * 100);
        cancelDeviation.setValue((double) config.cancelDeviation() * 100);
    }
    private static JPanel range(JSpinner minimum, JSpinner maximum) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        row.add(new JLabel("下限")); row.add(minimum);
        row.add(new JLabel("上限")); row.add(maximum);
        return row;
    }
    private static void addSetting(JPanel form, String title, JComponent control, String explanation) {
        JPanel section = new JPanel(new BorderLayout(8, 4));
        section.setBorder(BorderFactory.createTitledBorder(title));
        explainControls(control, explanation);
        section.add(control, BorderLayout.NORTH);
        JTextArea help = new JTextArea(explanation, 2, 48);
        help.setEditable(false); help.setFocusable(false);
        help.setLineWrap(true); help.setWrapStyleWord(true); help.setOpaque(false);
        section.add(help, BorderLayout.CENTER);
        form.add(section);
    }
    private static void explainControls(JComponent component, String text) {
        component.setToolTipText(text);
        component.getAccessibleContext().setAccessibleDescription(text);
        if (component instanceof JPanel panel)
            for (Component child : panel.getComponents())
                if (child instanceof JComponent jc) explainControls(jc, text);
    }
    private static double number(JSpinner spinner) { return ((Number)spinner.getValue()).doubleValue(); }
}
