package StockMainAction.view.main;

import StockMainAction.model.game.*;
import static StockMainAction.model.game.MarketEventDefinition.*;
import javax.swing.*;
import java.awt.*;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

/** Runtime event editor; no simulation mutation is performed on the EDT. */
public final class MarketEventSettingsPanel extends JPanel {
    private final Supplier<ScenarioEventEngine> source;
    private final JComboBox<String> selection = new JComboBox<>();
    private final JCheckBox enabled = new JCheckBox("納入隨機抽選"), automatic = new JCheckBox("自動事件");
    private final JSpinner weight = number(10, 0, 100, 1), duration = number(120, 10, 3600, 1),
            turn = number(100, 10, 100, 1), interval = number(120, 10, 7200, 1);
    private final JSpinner[][][] values = new JSpinner[2][Role.values().length][6];
    private final JTextArea description = new JTextArea(3, 60), history = new JTextArea(5, 60);
    private final JLabel status = new JLabel("等待模型初始化");
    private final Timer timer;
    private boolean loaded;

    public MarketEventSettingsPanel(Supplier<ScenarioEventEngine> source) {
        super(new BorderLayout(6, 6)); this.source = source;
        JPanel content = new JPanel(); content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));
        controls.add(automatic); controls.add(new JLabel("最短啟動間隔 ticks")); controls.add(interval);
        JButton automation = new JButton("套用自動設定"); controls.add(automation);
        automation.addActionListener(e -> safely(() -> {
            interval.commitEdit(); engine().configureAutomation(automatic.isSelected(), integer(interval));
        }));
        content.add(controls);
        for (var d : MarketEventCatalog.defaults()) selection.addItem(d.title());
        JPanel settings = new JPanel(new FlowLayout(FlowLayout.LEFT));
        settings.add(selection); settings.add(enabled);
        settings.add(new JLabel("權重")); settings.add(weight);
        settings.add(new JLabel("持續 ticks")); settings.add(duration);
        settings.add(new JLabel("轉折 %")); settings.add(turn); content.add(settings);
        description.setEditable(false); description.setLineWrap(true); description.setWrapStyleWord(true);
        content.add(description);
        JTabbedPane phases = new JTabbedPane();
        String[] labels = {"影響比例 %", "方向 %", "活躍倍率", "單量倍率", "積極程度 %", "做市價差倍率"};
        String[] tips = {"此類交易者中受影響的比例；0 不影響，100 全部。固定抽樣，不是每 tick 重抽。",
                "-100 強烈偏賣、0 中性、100 強烈偏買；不保證成交或價格方向。",
                "0 暫停事件新單；倍率調整冷卻，散戶仍遵守最短等待與停損。",
                "事件單量倍率，0 暫停新單；仍受現金、持股及散戶部位上限約束。",
                "提高主動成交傾向；主力仍檢查成交帶，做市商縮小報價距離、不強制市價成交。",
                "僅做市商有效；大於 1 擴大報價價差，小於 1 收窄。"};
        for (int p = 0; p < 2; p++) {
            JPanel grid = new JPanel(new GridLayout(Role.values().length + 1, 7, 5, 6)); grid.add(new JLabel("交易者"));
            for (int c = 0; c < 6; c++) { JLabel l = new JLabel(labels[c]); l.setToolTipText(tips[c]); grid.add(l); }
            for (Role role : Role.values()) {
                grid.add(new JLabel(role.toString()));
                for (int c = 0; c < 6; c++) {
                    JSpinner s = number(c == 5 ? 1 : 0, c == 1 ? -100 : c == 5 ? .5 : 0,
                            c == 0 || c == 1 || c == 4 ? 100 : c == 5 ? 4 : 3, c == 2 || c == 3 || c == 5 ? .0001 : 1);
                    s.setToolTipText(tips[c]); s.setEnabled(c != 5 || role == Role.MARKET_MAKER);
                    values[p][role.ordinal()][c] = s; grid.add(s);
                }
            }
            phases.addTab(p == 0 ? "前段影響" : "後段影響", grid);
        }
        content.add(phases);
        JTextArea help = new JTextArea("說明：轉折 100% 表示全程使用前段；例如 40% 表示經過總時長的 40% 後切換後段。\n"
                + "權重只影響自動抽選，0 不被抽中；事件不疊加，最短間隔從前次啟動計算，尚未結束不抽新事件。\n"
                + "ticks 是模擬步數，暫停時不推進。套用只影響下次事件；手動觸發或結束於下一 tick 生效。\n"
                + "參數只保留於本次遊戲。事件不直接改價格、不操作玩家帳戶；API 散戶受影響時暫用本機事件風控。\n"
                + "偏賣者沒有股票不會憑空賣出；偏買者仍受現金與部位限制。事件結束後回到原策略。");
        help.setEditable(false); help.setLineWrap(true); help.setWrapStyleWord(true); content.add(help);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        button(actions, "套用此事件", () -> engine().update(readDefinition()));
        button(actions, "套用並觸發", () -> { var d = readDefinition(); engine().update(d); engine().request(d.id()); });
        button(actions, "重置此事件", () -> { engine().reset(selected().id()); load(); });
        button(actions, "結束目前事件", () -> engine().cancel());
        content.add(actions); content.add(status);
        history.setEditable(false); content.add(new JScrollPane(history));
        add(new JScrollPane(content), BorderLayout.CENTER);
        selection.addActionListener(e -> { if (source.get() != null) load(); });
        timer = new Timer(500, e -> refresh()); refresh();
    }
    private static JSpinner number(double value, double min, double max, double step) {
        JSpinner spinner = new JSpinner(new SpinnerNumberModel(value, min, max, step));
        spinner.setEditor(new JSpinner.NumberEditor(spinner, step < .01 ? "0.0000" : "0.##"));
        return spinner;
    }
    private static int integer(JSpinner s) { return ((Number)s.getValue()).intValue(); }
    private ScenarioEventEngine engine() {
        var e = source.get(); if (e == null) throw new IllegalStateException("模型尚未初始化"); return e;
    }
    private MarketEventDefinition selected() { return engine().definitions().get(selection.getSelectedIndex()); }
    private void button(JPanel panel, String label, CheckedAction action) {
        JButton button = new JButton(label); panel.add(button); button.addActionListener(e -> safely(action));
    }
    private interface CheckedAction { void run() throws Exception; }
    private void safely(CheckedAction action) {
        try { action.run(); refresh(); }
        catch (Exception ex) { JOptionPane.showMessageDialog(this, ex.getMessage(), "事件設定", JOptionPane.WARNING_MESSAGE); }
    }
    private void load() {
        var d = selected(); enabled.setSelected(d.enabled()); weight.setValue((double)d.weight());
        duration.setValue((double)d.durationTicks()); turn.setValue((double)d.phaseSwitchPercent());
        description.setText(d.description());
        for (int p = 0; p < 2; p++) for (Role r : Role.values()) {
            Impact i = (p == 0 ? d.firstPhase() : d.secondPhase()).get(r);
            double[] row = {i.coverage()*100, i.direction()*100, i.activity(), i.volumeMultiplier(), i.aggression()*100, i.spreadMultiplier()};
            for (int c = 0; c < 6; c++) values[p][r.ordinal()][c].setValue(row[c]);
        }
    }
    MarketEventDefinition readDefinition() throws java.text.ParseException {
        weight.commitEdit(); duration.commitEdit(); turn.commitEdit();
        var d = selected();
        return new MarketEventDefinition(d.id(), d.title(), d.description(), enabled.isSelected(), integer(weight),
                integer(duration), integer(turn), readPhase(0), readPhase(1));
    }
    private Map<Role, Impact> readPhase(int p) throws java.text.ParseException {
        EnumMap<Role, Impact> result = new EnumMap<>(Role.class);
        for (Role r : Role.values()) {
            double[] v = new double[6];
            for (int c = 0; c < 6; c++) { var s = values[p][r.ordinal()][c]; s.commitEdit(); v[c] = ((Number)s.getValue()).doubleValue(); }
            result.put(r, new Impact(v[0]/100, v[1]/100, v[2], v[3], v[4]/100, v[5]));
        }
        return result;
    }
    private void refresh() {
        var e = source.get(); if (e == null) return;
        if (!loaded) { loaded = true; automatic.setSelected(e.automatic()); interval.setValue((double)e.intervalTicks()); load(); }
        status.setText(e.status()); history.setText(String.join("\n", e.history()));
    }
    @Override public void addNotify() { super.addNotify(); timer.start(); }
    @Override public void removeNotify() { timer.stop(); super.removeNotify(); }
}
