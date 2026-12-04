package StockMainAction.view.components;

import StockMainAction.model.game.CompetitionStanding;
import StockMainAction.model.game.GameMode;
import StockMainAction.model.game.GameSettings;
import StockMainAction.model.game.SimulationSpeed;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.text.DecimalFormat;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

/** Continuous human-vs-machine competition dashboard; there are no missions or stages. */
public class GameDashboardPanel extends JPanel {
    private final JComboBox<GameMode> modeCombo = new JComboBox<>(GameMode.values());
    private final JComboBox<SimulationSpeed> speedCombo = new JComboBox<>(SimulationSpeed.values());
    private final JCheckBox apiEnabled = new JCheckBox("OpenAI 菁英對手");
    private final JSpinner eliteCount = new JSpinner(new SpinnerNumberModel(3, 0, 3, 1));
    private final JLabel seedLabel = new JLabel("-");
    private final JLabel playerRankLabel = new JLabel("-");
    private final JLabel leaderLabel = new JLabel("-");
    private final JLabel apiStatusLabel = new JLabel("未啟用菁英對手");
    private final DefaultTableModel rankingModel = new DefaultTableModel(
            new String[]{"排名", "參與者", "身分", "智慧", "總資產", "報酬率", "最大回撤", "競技分"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable rankingTable = new JTable(rankingModel);
    private final JTextArea eventArea = new JTextArea(6, 30);
    private Listener listener;
    private boolean applyingSettings;

    public GameDashboardPanel() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createTitledBorder("人機對戰"));
        setMinimumSize(new Dimension(470, 420));
        add(createControlPanel(), BorderLayout.NORTH);
        add(createCompetitionPanel(), BorderLayout.CENTER);
    }

    public void setListener(Listener listener) { this.listener = listener; }

    public void applySettings(GameSettings settings) {
        if (settings == null) return;
        applyingSettings = true;
        try {
            modeCombo.setSelectedItem(settings.getMode());
            speedCombo.setSelectedItem(settings.getSpeed());
            apiEnabled.setSelected(settings.isAiApiEnabled());
            eliteCount.setValue(settings.getEliteBotCount());
            seedLabel.setText(Long.toString(settings.getSeed()));
        } finally {
            applyingSettings = false;
        }
    }

    public void updateCompetition(List<CompetitionStanding> standings, String apiStatus) {
        SwingUtilities.invokeLater(() -> {
            rankingModel.setRowCount(0);
            CompetitionStanding player = null;
            CompetitionStanding leader = standings == null || standings.isEmpty() ? null : standings.get(0);
            DecimalFormat money = new DecimalFormat("#,##0.00");
            if (standings != null) {
                for (CompetitionStanding standing : standings) {
                    rankingModel.addRow(new Object[]{standing.rank(), standing.traderId(), standing.role(),
                            standing.intelligence(), money.format(standing.totalAssets()),
                            String.format("%+.2f%%", standing.returnPct()),
                            String.format("%.2f%%", standing.maxDrawdownPct()),
                            String.format("%+.2f", standing.competitionScore())});
                    if (standing.human()) player = standing;
                }
            }
            playerRankLabel.setText(player == null ? "-" : player.rank() + " / " + standings.size());
            leaderLabel.setText(leader == null ? "-" : leader.traderId());
            apiStatusLabel.setText(apiStatus == null || apiStatus.isBlank() ? "未啟用菁英對手" : apiStatus);
        });
    }

    public void appendEvent(String text) {
        if (text == null || text.isBlank()) return;
        SwingUtilities.invokeLater(() -> {
            eventArea.append(text + "\n");
            eventArea.setCaretPosition(eventArea.getDocument().getLength());
        });
    }

    private JPanel createControlPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createTitledBorder("對戰與速度"));
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(4, 6, 4, 6); gc.anchor = GridBagConstraints.WEST;
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.gridx = 0; gc.gridy = 0; panel.add(new JLabel("對戰模式"), gc);
        gc.gridx = 1; panel.add(modeCombo, gc);
        gc.gridx = 2; panel.add(new JLabel("速度"), gc);
        gc.gridx = 3; panel.add(speedCombo, gc);
        gc.gridx = 4; panel.add(new JLabel("Seed"), gc);
        gc.gridx = 5; seedLabel.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12)); panel.add(seedLabel, gc);
        gc.gridx = 0; gc.gridy = 1; gc.gridwidth = 2; panel.add(apiEnabled, gc);
        gc.gridx = 2; gc.gridwidth = 1; panel.add(new JLabel("菁英 AI 數量"), gc);
        gc.gridx = 3; panel.add(eliteCount, gc);
        gc.gridx = 4; JButton saveButton = new JButton("保存設定"); panel.add(saveButton, gc);

        modeCombo.addActionListener(e -> { if (!applyingSettings && listener != null) listener.onModeChanged((GameMode) modeCombo.getSelectedItem()); });
        speedCombo.addActionListener(e -> { if (!applyingSettings && listener != null) listener.onSpeedChanged((SimulationSpeed) speedCombo.getSelectedItem()); });
        apiEnabled.addActionListener(e -> notifyAiSettings());
        eliteCount.addChangeListener(e -> notifyAiSettings());
        saveButton.addActionListener(e -> { if (listener != null) listener.onSaveSettings(); });
        return panel;
    }

    private void notifyAiSettings() {
        if (!applyingSettings && listener != null) {
            listener.onAiSettingsChanged(apiEnabled.isSelected(), (Integer) eliteCount.getValue());
        }
    }

    private JPanel createCompetitionPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        JPanel summary = new JPanel(new FlowLayout(FlowLayout.LEFT, 16, 4));
        summary.add(new JLabel("玩家排名：")); summary.add(playerRankLabel);
        summary.add(new JLabel("目前領先：")); summary.add(leaderLabel);
        summary.add(new JLabel("AI 狀態：")); summary.add(apiStatusLabel);
        panel.add(summary, BorderLayout.NORTH);
        rankingTable.setAutoCreateRowSorter(true);
        rankingTable.setFillsViewportHeight(true);
        JScrollPane rankingScroll = new JScrollPane(rankingTable);
        rankingScroll.setBorder(BorderFactory.createTitledBorder("即時人機排行榜（報酬率－回撤懲罰）"));
        panel.add(rankingScroll, BorderLayout.CENTER);
        eventArea.setEditable(false); eventArea.setLineWrap(true); eventArea.setWrapStyleWord(true);
        eventArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JScrollPane eventScroll = new JScrollPane(eventArea);
        eventScroll.setBorder(BorderFactory.createTitledBorder("共同市場事件"));
        panel.add(eventScroll, BorderLayout.SOUTH);
        return panel;
    }

    public interface Listener {
        void onModeChanged(GameMode mode);
        void onSpeedChanged(SimulationSpeed speed);
        void onAiSettingsChanged(boolean enabled, int eliteBotCount);
        void onSaveSettings();
    }
}
