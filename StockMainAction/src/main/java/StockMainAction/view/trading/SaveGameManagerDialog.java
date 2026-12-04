package StockMainAction.view.trading;

import StockMainAction.application.formal.FormalCommandResult;
import StockMainAction.application.formal.FormalTradingSaveFacade;
import StockMainAction.application.formal.SaveGameSummary;
import StockMainAction.application.formal.SaveNameSupport;
import StockMainAction.application.research.PlayerResearchDiscardToken;
import StockMainAction.view.formal.FormalTradingUiFormatter;
import StockMainAction.view.ui.UiPresentationSupport;
import StockMainAction.view.ui.UiTokens;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicLong;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.CardLayout;

/**
 * Game-style save/load inventory dialog.  It only consumes detached
 * application projections and delegates mutations through the formal command
 * target; repository I/O is always performed by background workers.
 */
public final class SaveGameManagerDialog extends JDialog {
    private static final DateTimeFormatter SAVED_AT_FORMAT =
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm")
                    .withZone(ZoneId.systemDefault());

    private final SessionMenuCommand command;
    private final FormalTradingSaveFacade saveFacade;
    private final SaveManagerCommandTarget commandTarget;
    private final ExecutorService inventoryWorker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "save-manager-inventory-worker");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicLong refreshVersion = new AtomicLong();
    private final DefaultListModel<SaveGameSummary> listModel = new DefaultListModel<>();
    private final JList<SaveGameSummary> saveList = new JList<>(listModel);
    private final JTextField nameField = new JTextField();
    private final JButton primaryButton = new JButton();
    private final JButton deleteButton = new JButton("刪除存檔");
    private final JButton refreshButton = new JButton("重新整理");
    private final JButton cancelButton = new JButton("取消");
    private final JLabel statusLabel = new JLabel("正在讀取存檔…");
    private final JLabel emptyState = new JLabel();
    private final JPanel listCards = new JPanel(new CardLayout());
    private boolean busy;
    private boolean closed;

    private SaveGameManagerDialog(Window owner,
            SessionMenuCommand command,
            FormalTradingSaveFacade saveFacade,
            SaveManagerCommandTarget commandTarget) {
        super(owner, command.dialogTitle(), ModalityType.APPLICATION_MODAL);
        this.command = Objects.requireNonNull(command, "command");
        this.saveFacade = Objects.requireNonNull(saveFacade, "saveFacade");
        this.commandTarget = Objects.requireNonNull(commandTarget, "commandTarget");
        buildUi();
        refreshInventory();
    }

    public static void open(Window owner,
            SessionMenuCommand command,
            FormalTradingSaveFacade saveFacade,
            SaveManagerCommandTarget commandTarget) {
        SaveGameManagerDialog dialog = new SaveGameManagerDialog(owner, command,
                saveFacade, commandTarget);
        dialog.setLocationByPlatform(true);
        dialog.setSize(new Dimension(720, 540));
        dialog.setMinimumSize(new Dimension(620, 440));
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }

    private void buildUi() {
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setName("save-game-manager-dialog");
        setLayout(new BorderLayout(UiTokens.SPACE_3, UiTokens.SPACE_3));
        ((JPanel) getContentPane()).setBorder(BorderFactory.createEmptyBorder(
                UiTokens.SPACE_4, UiTokens.SPACE_4, UiTokens.SPACE_3, UiTokens.SPACE_4));

        JPanel header = new JPanel(new BorderLayout(0, UiTokens.SPACE_1));
        JLabel title = new JLabel(command == SessionMenuCommand.SAVE ? "儲存遊戲進度" : "載入遊戲進度");
        title.setFont(UiTokens.SECTION_FONT);
        JLabel hint = new JLabel(command == SessionMenuCommand.SAVE
                ? "輸入新的存檔名稱，或選擇既有存檔進行覆蓋。"
                : "選擇要繼續的存檔；存檔名稱由遊戲管理。 ");
        hint.setFont(UiTokens.BODY_FONT);
        header.add(title, BorderLayout.NORTH);
        header.add(hint, BorderLayout.CENTER);
        add(header, BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(UiTokens.SPACE_2, UiTokens.SPACE_2));
        if (command == SessionMenuCommand.SAVE) center.add(createNameEditor(), BorderLayout.NORTH);

        saveList.setName("save-manager-list");
        saveList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        saveList.setCellRenderer(new SaveCellRenderer());
        saveList.addListSelectionListener(event -> {
            if (event.getValueIsAdjusting()) return;
            SaveGameSummary selected = saveList.getSelectedValue();
            if (command == SessionMenuCommand.SAVE && selected != null && selected.loadable()) {
                nameField.setText(selected.displayName().isBlank() ? "" : selected.displayName());
            }
            updateButtons();
        });
        JScrollPane scroll = new JScrollPane(saveList);
        scroll.setBorder(BorderFactory.createLineBorder(UiTokens.currentPalette().border()));
        emptyState.setHorizontalAlignment(JLabel.CENTER);
        emptyState.setFont(UiTokens.BODY_FONT);
        listCards.add(scroll, "list");
        listCards.add(emptyState, "empty");
        center.add(listCards, BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout(UiTokens.SPACE_2, UiTokens.SPACE_2));
        statusLabel.setFont(UiTokens.BODY_FONT);
        footer.add(statusLabel, BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, UiTokens.SPACE_2, 0));
        primaryButton.setText(command == SessionMenuCommand.SAVE ? "儲存遊戲" : "載入遊戲");
        primaryButton.addActionListener(event -> primaryAction());
        deleteButton.addActionListener(event -> deleteSelected());
        refreshButton.addActionListener(event -> refreshInventory());
        cancelButton.addActionListener(event -> dispose());
        actions.add(deleteButton);
        actions.add(refreshButton);
        actions.add(cancelButton);
        actions.add(primaryButton);
        footer.add(actions, BorderLayout.EAST);
        add(footer, BorderLayout.SOUTH);

        UiPresentationSupport.applyTree((javax.swing.JComponent) getContentPane(),
                UiTokens.currentPalette());
        updateButtons();
    }

    private JPanel createNameEditor() {
        JPanel editor = new JPanel(new GridBagLayout());
        editor.setBorder(BorderFactory.createTitledBorder("存檔名稱"));
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.insets = new Insets(4, 6, 4, 6);
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.weightx = 0;
        editor.add(new JLabel("名稱"), constraints);
        constraints.gridx = 1;
        constraints.weightx = 1;
        editor.add(nameField, constraints);
        nameField.setToolTipText("可使用中文或一般文字；系統會建立安全的內部存檔索引");
        nameField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { updateButtons(); }
            @Override public void removeUpdate(DocumentEvent event) { updateButtons(); }
            @Override public void changedUpdate(DocumentEvent event) { updateButtons(); }
        });
        return editor;
    }

    private void refreshInventory() {
        if (closed) return;
        busy = true;
        long version = refreshVersion.incrementAndGet();
        statusLabel.setText("正在讀取存檔…");
        updateButtons();
        try {
            inventoryWorker.execute(() -> {
                List<SaveGameSummary> saves;
                RuntimeException failure = null;
                try {
                    saves = saveFacade.listSaves();
                } catch (RuntimeException exception) {
                    saves = List.of();
                    failure = exception;
                }
                List<SaveGameSummary> result = saves;
                RuntimeException error = failure;
                SwingUtilities.invokeLater(() -> {
                    if (closed || version != refreshVersion.get()) return;
                    busy = false;
                    if (error != null) {
                        statusLabel.setText("存檔清單暫時無法讀取，請稍後重試");
                        showCard(false);
                    } else {
                        listModel.clear();
                        result.forEach(listModel::addElement);
                        showCard(result.isEmpty());
                        statusLabel.setText(result.isEmpty() ? "目前沒有存檔" : "請選擇要操作的存檔");
                    }
                    updateButtons();
                });
            });
        } catch (RejectedExecutionException ignored) {
            busy = false;
            statusLabel.setText("存檔清單暫時無法讀取");
            updateButtons();
        }
    }

    private void showCard(boolean empty) {
        emptyState.setText(command == SessionMenuCommand.SAVE
                ? "目前沒有存檔，可建立第一個存檔"
                : "目前沒有可載入的存檔");
        ((CardLayout) listCards.getLayout()).show(listCards, empty ? "empty" : "list");
    }

    private void primaryAction() {
        if (busy) return;
        if (command == SessionMenuCommand.SAVE) saveSelected();
        else loadSelected();
    }

    private void saveSelected() {
        String displayName;
        try {
            displayName = SaveNameSupport.normalize(nameField.getText());
        } catch (IllegalArgumentException exception) {
            statusLabel.setText(exception.getMessage());
            return;
        }
        SaveGameSummary existing = existingForSave(displayName);
        String saveId = existing == null
                ? SaveNameSupport.toSaveId(displayName).value()
                : existing.saveId().value();
        if (existing != null && !confirm("確定要覆蓋『" + existing.displayLabel() + "』嗎？",
                "覆蓋存檔")) return;
        busy = true;
        statusLabel.setText("正在儲存遊戲…");
        updateButtons();
        commandTarget.saveSession(saveId, displayName, result -> {
            if (closed) return;
            busy = false;
            if (result != null && result.successful()) {
                statusLabel.setText("已儲存「" + displayName + "」");
                refreshInventory();
            } else {
                statusLabel.setText("儲存失敗：" + readableResult(result));
                updateButtons();
            }
        });
    }

    private SaveGameSummary existingForSave(String displayName) {
        SaveGameSummary selected = saveList.getSelectedValue();
        if (selected != null && selected.loadable()) return selected;
        String expectedId = SaveNameSupport.toSaveId(displayName).value();
        for (int index = 0; index < listModel.size(); index++) {
            SaveGameSummary candidate = listModel.get(index);
            if (candidate.loadable() && (candidate.saveId().value().equals(expectedId)
                    || candidate.displayName().equals(displayName))) return candidate;
        }
        return null;
    }

    private void loadSelected() {
        SaveGameSummary selected = saveList.getSelectedValue();
        if (selected == null || !selected.loadable()) {
            statusLabel.setText("請先選擇可載入的存檔");
            return;
        }
        PlayerResearchDiscardToken researchToken = commandTarget.captureResearchDiscardToken();
        boolean hasUnsubmittedDraft = commandTarget.hasUnsubmittedResearchDraft();
        String researchWarning = researchToken != null && researchToken.hasResearch()
                ? "\n目前場次的研究假設與筆記不包含在存檔中，載入後會遺失。"
                : "";
        String draftWarning = hasUnsubmittedDraft
                ? "\n目前尚未儲存的研究表單內容也會在載入成功後捨棄。"
                : "";
        if (!confirm("確定載入『" + selected.displayLabel() + "』嗎？目前遊戲將被替換。"
                + researchWarning + draftWarning,
                "載入存檔")) return;
        busy = true;
        statusLabel.setText("正在載入遊戲…");
        updateButtons();
        commandTarget.loadSession(selected.saveId().value(), researchToken, result -> {
            if (closed) return;
            if (result != null && result.successful()) {
                dispose();
            } else {
                busy = false;
                statusLabel.setText("載入失敗：" + readableResult(result));
                updateButtons();
            }
        });
    }

    private void deleteSelected() {
        if (busy) return;
        SaveGameSummary selected = saveList.getSelectedValue();
        if (selected == null || !selected.loadable()) return;
        if (!confirm("確定要刪除『" + selected.displayLabel() + "』嗎？此操作無法復原。",
                "刪除存檔")) return;
        busy = true;
        statusLabel.setText("正在刪除存檔…");
        updateButtons();
        try {
            inventoryWorker.execute(() -> {
                RuntimeException failure = null;
                try {
                    saveFacade.deleteSave(selected.saveId());
                } catch (RuntimeException exception) {
                    failure = exception;
                }
                RuntimeException error = failure;
                SwingUtilities.invokeLater(() -> {
                    if (closed) return;
                    busy = false;
                    if (error != null) {
                        statusLabel.setText("刪除失敗，目前遊戲進度未變更");
                    } else {
                        statusLabel.setText("存檔已刪除");
                        refreshInventory();
                    }
                    updateButtons();
                });
            });
        } catch (RejectedExecutionException ignored) {
            busy = false;
            statusLabel.setText("刪除失敗，目前遊戲進度未變更");
            updateButtons();
        }
    }

    private boolean confirm(String message, String title) {
        return JOptionPane.showConfirmDialog(this, message, title,
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    private String readableResult(FormalCommandResult<?> result) {
        return FormalTradingUiFormatter.readableReason(result == null ? "操作失敗" : result.message());
    }

    private void updateButtons() {
        SaveGameSummary selected = saveList.getSelectedValue();
        boolean canLoad = selected != null && selected.loadable();
        deleteButton.setEnabled(!busy && canLoad);
        refreshButton.setEnabled(!busy);
        cancelButton.setEnabled(!busy);
        if (command == SessionMenuCommand.SAVE) {
            primaryButton.setEnabled(!busy && !nameField.getText().strip().isEmpty());
        } else {
            primaryButton.setEnabled(!busy && canLoad);
        }
        saveList.setEnabled(!busy);
        nameField.setEnabled(!busy);
    }

    @Override
    public void dispose() {
        if (closed) return;
        closed = true;
        refreshVersion.incrementAndGet();
        inventoryWorker.shutdownNow();
        super.dispose();
    }

    private static final class SaveCellRenderer extends JPanel
            implements javax.swing.ListCellRenderer<SaveGameSummary> {
        private final JLabel title = new JLabel();
        private final JLabel detail = new JLabel();
        private final JLabel state = new JLabel();

        private SaveCellRenderer() {
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(BorderFactory.createEmptyBorder(7, 10, 7, 10));
            title.setFont(UiTokens.BODY_BOLD_FONT);
            detail.setFont(UiTokens.BODY_FONT);
            state.setFont(UiTokens.BODY_FONT);
            add(title);
            add(detail);
            add(state);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends SaveGameSummary> list,
                SaveGameSummary value, int index, boolean selected, boolean focused) {
            UiTokens.Palette palette = UiTokens.currentPalette();
            setOpaque(true);
            setBackground(selected ? palette.selection() : palette.input());
            title.setForeground(palette.text());
            detail.setForeground(palette.mutedText());
            state.setForeground(value.loadable() ? palette.mutedText() : UiTokens.WARNING);
            title.setText(value.displayLabel());
            if (value.loadable()) {
                String when = value.savedAt() == null ? "時間未知" : SAVED_AT_FORMAT.format(value.savedAt());
                detail.setText(when + " · Tick " + value.tick());
                String assets = Double.isFinite(value.playerTotalAssets())
                        ? FormalTradingUiFormatter.money(value.playerTotalAssets()) : "資產資料未知";
                state.setText((value.symbol().isBlank() ? "市場未知" : value.symbol())
                        + " · 資產 " + assets);
            } else {
                detail.setText(value.status() == SaveGameSummary.Status.UNSUPPORTED
                        ? "格式版本不支援，無法載入"
                        : "檔案內容無法讀取，無法載入");
                state.setText("此項目已停用");
            }
            return this;
        }
    }
}
