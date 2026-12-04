package StockMainAction.view.trading;

import StockMainAction.application.formal.FormalCommandResult;
import StockMainAction.application.formal.FormalCommandStatus;
import StockMainAction.application.research.PlayerEvidenceRole;
import StockMainAction.application.research.PlayerHypothesisId;
import StockMainAction.application.research.PlayerHypothesisStatus;
import StockMainAction.application.research.PlayerResearchEvidenceOption;
import StockMainAction.application.research.PlayerResearchEvidenceView;
import StockMainAction.application.research.PlayerResearchHypothesisView;
import StockMainAction.application.research.PlayerResearchNotebook;
import StockMainAction.application.research.PlayerResearchWorkspaceView;
import StockMainAction.view.ui.UiPresentationSupport;
import StockMainAction.view.ui.UiTokens;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.JOptionPane;

/** Player-authored hypothesis and public-evidence workspace. */
public final class PlayerResearchPanel extends JPanel {
    public interface Listener {
        void onCreate(String target, String thesis, String notes);
        void onUpdate(PlayerHypothesisId id, String target, String thesis, String notes,
                int confidence, PlayerHypothesisStatus status, String invalidationReason);
        void onDelete(PlayerHypothesisId id);
        void onAttachEvidence(PlayerHypothesisId id, PlayerResearchEvidenceOption source,
                PlayerEvidenceRole role, String note);
        void onRemoveEvidence(PlayerHypothesisId id, PlayerResearchEvidenceView evidence);
        default void onCarryToDecision(PlayerHypothesisId id) { }
    }

    private final Listener listener;
    private final DefaultListModel<PlayerResearchHypothesisView> hypothesesModel = new DefaultListModel<>();
    private final JList<PlayerResearchHypothesisView> hypothesesList = new JList<>(hypothesesModel);
    private final DefaultListModel<PlayerResearchEvidenceOption> sourceModel = new DefaultListModel<>();
    private final JList<PlayerResearchEvidenceOption> sourcesList = new JList<>(sourceModel);
    private final DefaultListModel<PlayerResearchEvidenceView> evidenceModel = new DefaultListModel<>();
    private final JList<PlayerResearchEvidenceView> evidenceList = new JList<>(evidenceModel);
    private final JLabel lifecycleWarning = new JLabel(
            "研究只保存在目前場次記憶體；存檔不包含，載入或關閉會清除。狀態與信心都是玩家自己的判斷。");
    private final JLabel statusLabel = new JLabel("建立自己的假設，整理支持、反證與背景資料。");
    private final JLabel tickInfo = new JLabel("尚未建立");
    private final JTextField targetField = new JTextField();
    private final JTextField thesisField = new JTextField();
    private final JTextArea notesArea = new JTextArea(3, 30);
    private final JTextField invalidationReasonField = new JTextField();
    private final JSpinner confidenceSpinner = new JSpinner(new SpinnerNumberModel(50, 0, 100, 1));
    private final JComboBox<PlayerHypothesisStatus> hypothesisStatus =
            new JComboBox<>(PlayerHypothesisStatus.values());
    private final JComboBox<PlayerEvidenceRole> evidenceRole =
            new JComboBox<>(PlayerEvidenceRole.values());
    private final JTextArea evidenceNoteArea = new JTextArea(2, 24);
    private final JButton newButton = new JButton("新增假設");
    private final JButton saveButton = new JButton("儲存判斷");
    private final JButton deleteButton = new JButton("刪除假設");
    private final JButton attachButton = new JButton("附加到假設");
    private final JButton removeEvidenceButton = new JButton("移除證據");
    private final JButton carryButton = new JButton("帶入交易決策");
    private PlayerResearchWorkspaceView workspace;
    private PlayerHypothesisId selectedId;
    private PlayerHypothesisId selectAfterRefresh;
    private long renderedRevision = -1L;
    private long generation = -1L;
    private boolean creating;
    private boolean dirty;
    private boolean evidenceNoteDirty;
    private boolean commandBusy;
    private boolean externalBusy;
    private boolean loadingForm;
    private ResearchCommand pendingCommand;
    private boolean workspaceReady;

    public PlayerResearchPanel(Listener listener) {
        this.listener = Objects.requireNonNull(listener, "listener");
        setName("player-research-panel");
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        add(lifecycleWarning, BorderLayout.NORTH);
        add(buildContent(), BorderLayout.CENTER);
        add(statusLabel, BorderLayout.SOUTH);
        configureComponents();
        installDirtyTracking();
        applyPalette();
        updateButtons();
    }

    public void apply(PlayerResearchWorkspaceView next) {
        if (!javax.swing.SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("player research projection must be applied on the EDT");
        }
        Objects.requireNonNull(next, "next");
        workspaceReady = true;
        boolean generationChanged = generation != next.generation();
        EvidenceKey selectedSourceKey = generationChanged
                ? null : evidenceKey(sourcesList.getSelectedValue());
        EvidenceKey selectedEvidenceKey = generationChanged
                ? null : evidenceKey(evidenceList.getSelectedValue());
        int sourceViewportStart = generationChanged ? -1 : sourcesList.getFirstVisibleIndex();
        int evidenceViewportStart = generationChanged ? -1 : evidenceList.getFirstVisibleIndex();
        if (generationChanged) {
            generation = next.generation();
            selectedId = null;
            selectAfterRefresh = null;
            creating = false;
            dirty = false;
            renderedRevision = -1L;
            clearForm();
        }
        PlayerHypothesisId preserveId = selectAfterRefresh != null
                ? selectAfterRefresh : selectedId;
        workspace = next;
        loadingForm = true;
        hypothesesModel.clear();
        for (PlayerResearchHypothesisView hypothesis : next.hypotheses()) {
            hypothesesModel.addElement(hypothesis);
        }
        replaceEvidenceModel(sourceModel, sourcesList, next.availableEvidence(),
                PlayerResearchPanel::evidenceKey, selectedSourceKey, sourceViewportStart);
        int index = findHypothesisIndex(preserveId);
        if (index >= 0) {
            hypothesesList.setSelectedIndex(index);
            selectedId = hypothesesModel.get(index).id();
            if (!dirty && !creating && renderedRevision != next.revision()) {
                loadForm(hypothesesModel.get(index));
            } else {
                renderEvidence(hypothesesModel.get(index), selectedEvidenceKey,
                        evidenceViewportStart);
            }
        } else if (!creating) {
            selectedId = null;
            hypothesesList.clearSelection();
            if (!dirty) {
                clearForm();
                renderEvidence(null, selectedEvidenceKey, evidenceViewportStart);
            }
        }
        loadingForm = false;
        selectAfterRefresh = null;
        renderedRevision = next.revision();
        updateWorkspaceStatus();
        updateButtons();
    }

    public void commandCompleted(FormalCommandResult<?> result) {
        if (!javax.swing.SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("research command completion must be handled on the EDT");
        }
        commandBusy = false;
        boolean successful = result != null && result.successful();
        if (successful) {
            switch (pendingCommand == null ? ResearchCommand.NONE : pendingCommand) {
                case CREATE -> {
                    dirty = false;
                    creating = false;
                    if (result.value() instanceof PlayerHypothesisId id) {
                        selectAfterRefresh = id;
                        selectedId = id;
                    }
                }
                case UPDATE -> dirty = false;
                case DELETE -> {
                    dirty = false;
                    creating = false;
                    selectedId = null;
                    clearForm();
                }
                case ATTACH -> {
                    loadingForm = true;
                    evidenceNoteArea.setText("");
                    loadingForm = false;
                    evidenceNoteDirty = false;
                }
                case REMOVE, NONE -> { }
            }
            statusLabel.setText("研究已更新。這是玩家的研究紀錄，不會自動送出委託。");
        } else {
            String reason = result == null ? "操作失敗" : result.message();
            statusLabel.setText("研究操作未完成：" + reason);
        }
        pendingCommand = null;
        updateButtons();
    }

    public void setBusy(boolean nextBusy) {
        externalBusy = nextBusy;
        updateButtons();
    }

    public void clearForGeneration(long nextGeneration) {
        apply(new PlayerResearchWorkspaceView(nextGeneration, 0L, 0L,
                java.util.List.of(), java.util.List.of()));
        workspaceReady = false;
        updateButtons();
    }

    JList<PlayerResearchHypothesisView> hypothesesListForTest() { return hypothesesList; }
    JList<PlayerResearchEvidenceOption> sourcesListForTest() { return sourcesList; }
    JList<PlayerResearchEvidenceView> evidenceListForTest() { return evidenceList; }
    JTextField targetFieldForTest() { return targetField; }
    JTextField thesisFieldForTest() { return thesisField; }
    JTextArea notesAreaForTest() { return notesArea; }
    JTextArea evidenceNoteAreaForTest() { return evidenceNoteArea; }
    JComboBox<PlayerEvidenceRole> evidenceRoleForTest() { return evidenceRole; }
    JButton createButtonForTest() { return newButton; }
    JButton saveButtonForTest() { return saveButton; }
    JButton attachButtonForTest() { return attachButton; }
    JButton removeEvidenceButtonForTest() { return removeEvidenceButton; }
    JButton carryButtonForTest() { return carryButton; }
    PlayerResearchHypothesisView selectedHypothesisForTest() { return selectedHypothesis(); }
    boolean hasUnsavedDraft() { return dirty || evidenceNoteDirty; }

    public void applyPalette() {
        UiTokens.Palette palette = UiTokens.currentPalette();
        UiPresentationSupport.applyTree(this, palette);
        lifecycleWarning.setForeground(UiTokens.WARNING);
        lifecycleWarning.setBorder(BorderFactory.createEmptyBorder(2, 4, 6, 4));
    }

    private JPanel buildContent() {
        JPanel split = new JPanel(new java.awt.GridLayout(1, 2, 8, 0));
        JPanel left = new JPanel(new BorderLayout(4, 4));
        left.setBorder(BorderFactory.createTitledBorder("我的假設（玩家推測）"));
        hypothesesList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        hypothesesList.setCellRenderer(new HypothesisRenderer());
        left.add(new JScrollPane(hypothesesList), BorderLayout.CENTER);
        JPanel listActions = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 4));
        listActions.add(newButton);
        listActions.add(deleteButton);
        listActions.add(carryButton);
        left.add(listActions, BorderLayout.SOUTH);
        left.setPreferredSize(new Dimension(240, 360));

        JPanel editor = new JPanel(new BorderLayout(4, 4));
        editor.setBorder(BorderFactory.createTitledBorder("假設與證據"));
        JPanel fields = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(3, 4, 3, 4);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 0;
        addField(fields, c, 0, "推測對象", targetField);
        addField(fields, c, 1, "推測內容", thesisField);
        c.gridx = 0; c.gridy = 2; c.anchor = GridBagConstraints.NORTHWEST;
        fields.add(new JLabel("研究筆記"), c);
        notesArea.setLineWrap(true);
        notesArea.setWrapStyleWord(true);
        JScrollPane notesScroll = new JScrollPane(notesArea);
        c.gridx = 1; c.weightx = 1; c.weighty = 1; c.fill = GridBagConstraints.BOTH;
        fields.add(notesScroll, c);
        addField(fields, c, 3, "信心（手動）", confidenceSpinner);
        addField(fields, c, 4, "判斷狀態（手動）", hypothesisStatus);
        addField(fields, c, 5, "失效原因（可選）", invalidationReasonField);
        addField(fields, c, 6, "建立／更新時間", tickInfo);
        JPanel saveActions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 4));
        saveActions.add(saveButton);
        JPanel form = new JPanel(new BorderLayout(4, 4));
        form.add(fields, BorderLayout.CENTER);
        form.add(saveActions, BorderLayout.SOUTH);

        JPanel evidence = new JPanel(new GridBagLayout());
        evidence.setBorder(BorderFactory.createTitledBorder("公開證據"));
        sourcesList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        sourcesList.setCellRenderer(new SourceRenderer());
        evidenceList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        evidenceList.setCellRenderer(new AttachedEvidenceRenderer());
        GridBagConstraints e = new GridBagConstraints();
        e.insets = new Insets(3, 4, 3, 4);
        e.fill = GridBagConstraints.BOTH;
        e.weightx = 1;
        e.weighty = 0.5;
        e.gridx = 0; e.gridy = 0;
        evidence.add(new JScrollPane(sourcesList), e);
        JPanel attachControls = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 2));
        attachControls.add(evidenceRole);
        attachControls.add(attachButton);
        e.gridy = 1; e.weighty = 0;
        evidence.add(attachControls, e);
        evidenceNoteArea.setLineWrap(true);
        evidenceNoteArea.setWrapStyleWord(true);
        JScrollPane evidenceNoteScroll = new JScrollPane(evidenceNoteArea);
        evidenceNoteScroll.setPreferredSize(new Dimension(0, 54));
        e.gridy = 2; e.weighty = 0;
        evidence.add(evidenceNoteScroll, e);
        e.gridy = 3; e.weighty = 0.5;
        evidence.add(new JScrollPane(evidenceList), e);
        JPanel removeControls = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 2));
        removeControls.add(removeEvidenceButton);
        e.gridy = 4; e.weighty = 0;
        evidence.add(removeControls, e);
        JPanel editorStack = new JPanel(new BorderLayout(0, 6));
        editorStack.add(form, BorderLayout.NORTH);
        editorStack.add(evidence, BorderLayout.CENTER);
        editor.add(new JScrollPane(editorStack), BorderLayout.CENTER);

        split.add(left);
        split.add(editor);
        newButton.addActionListener(event -> beginCreate());
        saveButton.addActionListener(event -> saveForm());
        deleteButton.addActionListener(event -> deleteSelected());
        carryButton.addActionListener(event -> carrySelectedToDecision());
        attachButton.addActionListener(event -> attachSelectedSource());
        removeEvidenceButton.addActionListener(event -> removeSelectedEvidence());
        hypothesesList.addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting() && !loadingForm) selectionChanged();
        });
        sourcesList.addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) updateButtons();
        });
        evidenceList.addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) updateButtons();
        });
        return split;
    }

    private void configureComponents() {
        targetField.setName("player-research-target");
        thesisField.setName("player-research-thesis");
        notesArea.setName("player-research-notes");
        invalidationReasonField.setName("player-research-invalidation-reason");
        hypothesesList.setName("player-research-hypotheses");
        sourcesList.setName("player-research-public-sources");
        evidenceList.setName("player-research-attached-evidence");
        confidenceSpinner.setToolTipText("玩家自行評估的 0–100 信心，不會自動推算");
        hypothesisStatus.setRenderer(new EnumRenderer());
        evidenceRole.setRenderer(new EnumRenderer());
        sourcesList.setVisibleRowCount(3);
        evidenceList.setVisibleRowCount(3);
        notesArea.setToolTipText("最多 4,000 個 Unicode 字元");
        evidenceNoteArea.setToolTipText("最多 500 個 Unicode 字元");
        lifecycleWarning.setToolTipText("玩家研究不包含在目前存檔格式中");
    }

    private void installDirtyTracking() {
        DocumentListener change = new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { markDirty(); }
            @Override public void removeUpdate(DocumentEvent event) { markDirty(); }
            @Override public void changedUpdate(DocumentEvent event) { markDirty(); }
        };
        targetField.getDocument().addDocumentListener(change);
        thesisField.getDocument().addDocumentListener(change);
        notesArea.getDocument().addDocumentListener(change);
        invalidationReasonField.getDocument().addDocumentListener(change);
        evidenceNoteArea.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { markEvidenceNoteDirty(); }
            @Override public void removeUpdate(DocumentEvent event) { markEvidenceNoteDirty(); }
            @Override public void changedUpdate(DocumentEvent event) { markEvidenceNoteDirty(); }
        });
        confidenceSpinner.addChangeListener(event -> markDirty());
        hypothesisStatus.addActionListener(event -> markDirty());
    }

    private void markDirty() {
        if (!loadingForm && !isBusy()) {
            dirty = true;
            updateButtons();
        }
    }

    private void markEvidenceNoteDirty() {
        if (!loadingForm && !isBusy()) {
            evidenceNoteDirty = true;
            updateButtons();
        }
    }

    private void beginCreate() {
        if (!confirmDiscardEditor()) return;
        selectedId = null;
        creating = true;
        dirty = false;
        loadingForm = true;
        hypothesesList.clearSelection();
        loadingForm = false;
        clearForm();
        targetField.requestFocusInWindow();
        updateButtons();
    }

    private void saveForm() {
        if (!dirty && !creating) {
            statusLabel.setText("內容尚未變更");
            return;
        }
        commandBusy = true;
        pendingCommand = creating ? ResearchCommand.CREATE : ResearchCommand.UPDATE;
        updateButtons();
        String target = targetField.getText();
        String thesis = thesisField.getText();
        String notes = notesArea.getText();
        if (creating) {
            listener.onCreate(target, thesis, notes);
        } else if (selectedId != null) {
            listener.onUpdate(selectedId, target, thesis, notes,
                    ((Number) confidenceSpinner.getValue()).intValue(),
                    (PlayerHypothesisStatus) hypothesisStatus.getSelectedItem(),
                    invalidationReasonField.getText());
        } else {
            commandBusy = false;
            statusLabel.setText("請先選取或新增一個假設");
            updateButtons();
        }
    }

    private void deleteSelected() {
        if (isBusy() || selectedId == null) return;
        if (!confirmDiscardEditor()) return;
        int answer = JOptionPane.showConfirmDialog(this,
                "確定刪除這個假設及其研究證據嗎？", "刪除假設",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.YES_OPTION) return;
        commandBusy = true;
        pendingCommand = ResearchCommand.DELETE;
        updateButtons();
        listener.onDelete(selectedId);
    }

    private void attachSelectedSource() {
        PlayerResearchHypothesisView selectedHypothesis = selectedHypothesis();
        PlayerResearchEvidenceOption source = sourcesList.getSelectedValue();
        if (selectedHypothesis == null || source == null) {
            statusLabel.setText("請先選取假設及一筆仍保留的公開來源");
            return;
        }
        commandBusy = true;
        pendingCommand = ResearchCommand.ATTACH;
        updateButtons();
        listener.onAttachEvidence(selectedHypothesis.id(), source,
                (PlayerEvidenceRole) evidenceRole.getSelectedItem(), evidenceNoteArea.getText());
    }

    private void removeSelectedEvidence() {
        PlayerResearchHypothesisView hypothesis = selectedHypothesis();
        PlayerResearchEvidenceView evidence = evidenceList.getSelectedValue();
        if (hypothesis == null || evidence == null) return;
        commandBusy = true;
        pendingCommand = ResearchCommand.REMOVE;
        updateButtons();
        listener.onRemoveEvidence(hypothesis.id(), evidence);
    }

    private void selectionChanged() {
        PlayerResearchHypothesisView selected = hypothesesList.getSelectedValue();
        PlayerHypothesisId nextId = selected == null ? null : selected.id();
        if (Objects.equals(selectedId, nextId) && !creating) return;
        if (!confirmDiscardEditor()) {
            int oldIndex = findHypothesisIndex(selectedId);
            loadingForm = true;
            if (oldIndex >= 0) hypothesesList.setSelectedIndex(oldIndex);
            else hypothesesList.clearSelection();
            loadingForm = false;
            return;
        }
        creating = false;
        dirty = false;
        selectedId = nextId;
        loadingForm = true;
        evidenceNoteArea.setText("");
        evidenceNoteDirty = false;
        loadingForm = false;
        if (selected != null) loadForm(selected);
        else clearForm();
        updateWorkspaceStatus();
        updateButtons();
    }

    private boolean confirmDiscardEditor() {
        if (!hasUnsavedDraft()) return true;
        return JOptionPane.showConfirmDialog(this,
                "目前尚未儲存的編輯會被捨棄，是否繼續？", "未儲存的研究編輯",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    private void loadForm(PlayerResearchHypothesisView hypothesis) {
        loadingForm = true;
        targetField.setText(hypothesis.target());
        thesisField.setText(hypothesis.thesis());
        notesArea.setText(hypothesis.notes());
        confidenceSpinner.setValue(hypothesis.confidence());
        hypothesisStatus.setSelectedItem(hypothesis.status());
        invalidationReasonField.setText(hypothesis.invalidationReason());
        tickInfo.setText("建立 Tick " + hypothesis.createdTick()
                + "　·　更新 Tick " + hypothesis.updatedTick());
        loadingForm = false;
        renderEvidence(hypothesis);
        dirty = false;
    }

    private void clearForm() {
        loadingForm = true;
        targetField.setText("");
        thesisField.setText("");
        notesArea.setText("");
        confidenceSpinner.setValue(50);
        hypothesisStatus.setSelectedItem(PlayerHypothesisStatus.OPEN);
        invalidationReasonField.setText("");
        evidenceNoteArea.setText("");
        evidenceNoteDirty = false;
        tickInfo.setText("尚未建立");
        loadingForm = false;
        renderEvidence(null);
    }

    private void renderEvidence(PlayerResearchHypothesisView hypothesis) {
        renderEvidence(hypothesis, evidenceKey(evidenceList.getSelectedValue()),
                evidenceList.getFirstVisibleIndex());
    }

    private void renderEvidence(PlayerResearchHypothesisView hypothesis,
            EvidenceKey selectedKey, int viewportStart) {
        List<PlayerResearchEvidenceView> values = hypothesis == null
                ? List.of() : hypothesis.evidence();
        replaceEvidenceModel(evidenceModel, evidenceList, values,
                PlayerResearchPanel::evidenceKey, selectedKey, viewportStart);
    }

    private static <T, K> void replaceEvidenceModel(DefaultListModel<T> model, JList<T> list,
            List<T> values, Function<T, K> key, K selectedKey, int viewportStart) {
        boolean equal = model.size() == values.size();
        if (equal) {
            for (int index = 0; index < values.size(); index++) {
                if (!Objects.equals(model.get(index), values.get(index))) {
                    equal = false;
                    break;
                }
            }
        }
        if (equal) return;

        list.clearSelection();
        model.clear();
        values.forEach(model::addElement);
        if (selectedKey != null) {
            for (int index = 0; index < model.size(); index++) {
                if (Objects.equals(key.apply(model.get(index)), selectedKey)) {
                    list.setSelectedIndex(index);
                    break;
                }
            }
        }
        if (viewportStart >= 0 && model.size() > 0) {
            list.ensureIndexIsVisible(Math.min(viewportStart, model.size() - 1));
        }
    }

    private static EvidenceKey evidenceKey(PlayerResearchEvidenceOption option) {
        return option == null ? null : new EvidenceKey(option.generation(), option.sequence());
    }

    private static EvidenceKey evidenceKey(PlayerResearchEvidenceView evidence) {
        return evidence == null ? null : new EvidenceKey(
                evidence.source().sourceGeneration(), evidence.source().sourceSequence());
    }

    private void updateButtons() {
        boolean enabled = workspaceReady && !isBusy();
        newButton.setEnabled(enabled && (workspace == null
                || workspace.hypotheses().size() < 64 || creating));
        saveButton.setEnabled(enabled && (creating || selectedId != null) && (dirty || creating));
        deleteButton.setEnabled(enabled && selectedId != null && !creating);
        carryButton.setEnabled(enabled && selectedId != null && !creating
                && !hasUnsavedDraft() && selectedHypothesis() != null);
        attachButton.setEnabled(enabled && selectedId != null && !creating
                && sourcesList.getSelectedValue() != null);
        removeEvidenceButton.setEnabled(enabled && selectedId != null
                && evidenceList.getSelectedValue() != null);
        targetField.setEnabled(enabled);
        thesisField.setEnabled(enabled);
        notesArea.setEnabled(enabled);
        invalidationReasonField.setEnabled(enabled && !creating);
        confidenceSpinner.setEnabled(enabled && !creating);
        hypothesisStatus.setEnabled(enabled && !creating);
        evidenceRole.setEnabled(enabled && selectedId != null && !creating);
        evidenceNoteArea.setEnabled(enabled && selectedId != null && !creating);
        hypothesesList.setEnabled(enabled);
        sourcesList.setEnabled(enabled);
        evidenceList.setEnabled(enabled);
    }

    private void updateWorkspaceStatus() {
        if (workspace == null) return;
        PlayerResearchHypothesisView selected = selectedHypothesis();
        if (hasUnsavedDraft()) {
            statusLabel.setText("先儲存或取消目前研究草稿，再將已保存假設帶入交易決策。");
        } else if (workspace.hypotheses().size() >= PlayerResearchNotebook.MAX_HYPOTHESES && !creating) {
            statusLabel.setText("已達每場 64 個假設上限；可編輯或刪除既有假設。");
        } else if (selected != null
                && selected.evidence().size() >= PlayerResearchNotebook.MAX_EVIDENCE_PER_HYPOTHESIS) {
            statusLabel.setText("此假設已達 32 筆證據上限；可移除既有證據後再附加。");
        } else if (workspace.availableEvidence().isEmpty()) {
            statusLabel.setText("目前沒有仍保留的公開轉折；可先建立假設，之後再補充證據。");
        } else {
            statusLabel.setText("可選公開來源 " + workspace.availableEvidence().size()
                    + " 筆（最多顯示最近 20 筆）；附加時會再次確認來源仍有效。");
        }
    }

    private PlayerResearchHypothesisView selectedHypothesis() {
        return hypothesesList.getSelectedValue();
    }

    private void carrySelectedToDecision() {
        if (isBusy()) return;
        if (hasUnsavedDraft()) {
            statusLabel.setText("請先儲存或取消研究草稿，再帶入交易決策。");
            return;
        }
        PlayerResearchHypothesisView selected = selectedHypothesis();
        if (selected == null || selectedId == null || !selected.id().equals(selectedId)) {
            statusLabel.setText("請先選取一份已保存的假設。");
            return;
        }
        listener.onCarryToDecision(selected.id());
    }

    private boolean isBusy() {
        return commandBusy || externalBusy;
    }

    private enum ResearchCommand { NONE, CREATE, UPDATE, DELETE, ATTACH, REMOVE }

    private record EvidenceKey(long generation, long sequence) { }

    private int findHypothesisIndex(PlayerHypothesisId id) {
        if (id == null) return -1;
        for (int index = 0; index < hypothesesModel.size(); index++) {
            if (id.equals(hypothesesModel.get(index).id())) return index;
        }
        return -1;
    }

    private static void addField(JPanel panel, GridBagConstraints c, int row,
            String label, java.awt.Component field) {
        c.gridx = 0; c.gridy = row; c.weightx = 0; c.weighty = 0;
        c.fill = GridBagConstraints.HORIZONTAL; c.anchor = GridBagConstraints.WEST;
        panel.add(new JLabel(label), c);
        c.gridx = 1; c.weightx = 1;
        panel.add(field, c);
    }

    private static String displayStatus(PlayerHypothesisStatus value) {
        return switch (value) {
            case OPEN -> "待觀察";
            case SUPPORTED -> "有支持線索";
            case CONFIRMED -> "玩家判斷：確認";
            case REFUTED -> "玩家判斷：被反證";
            case MISLEADING -> "玩家判斷：可能誤導";
            case INVALIDATED -> "玩家判斷：已失效";
        };
    }

    private static String displayRole(PlayerEvidenceRole role) {
        return switch (role) {
            case SUPPORTS -> "支持";
            case CONTRADICTS -> "反證";
            case CONTEXT -> "背景";
        };
    }

    private final class HypothesisRenderer extends DefaultListCellRenderer {
        @Override public java.awt.Component getListCellRendererComponent(JList<?> list,
                Object value, int index, boolean selected, boolean focus) {
            super.getListCellRendererComponent(list, value, index, selected, focus);
            if (value instanceof PlayerResearchHypothesisView hypothesis) {
                setText("<html><b>" + escape(hypothesis.target()) + "</b>　"
                        + hypothesis.confidence() + "%<br>" + escape(hypothesis.thesis())
                        + "<br><small>玩家判斷：" + displayStatus(hypothesis.status())
                        + "　·　" + hypothesis.evidence().size() + " 筆證據</small></html>");
                setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
            }
            return this;
        }
    }

    private static final class SourceRenderer extends DefaultListCellRenderer {
        @Override public java.awt.Component getListCellRendererComponent(JList<?> list,
                Object value, int index, boolean selected, boolean focus) {
            super.getListCellRendererComponent(list, value, index, selected, focus);
            if (value instanceof PlayerResearchEvidenceOption source) {
                setText("<html><b>" + escape(source.symbol()) + "　Tick " + source.observedTick()
                        + "　#" + source.sequence() + "</b><br>" + escape(source.publicType())
                        + " / " + source.transitionKind() + " / " + source.direction()
                        + "<br><small>" + escape(source.summary())
                        + (source.summaryComplete() ? "" : "（摘要不完整）") + "</small></html>");
                setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));
            }
            return this;
        }
    }

    private static final class AttachedEvidenceRenderer extends DefaultListCellRenderer {
        @Override public java.awt.Component getListCellRendererComponent(JList<?> list,
                Object value, int index, boolean selected, boolean focus) {
            super.getListCellRendererComponent(list, value, index, selected, focus);
            if (value instanceof PlayerResearchEvidenceView evidence) {
                var source = evidence.source();
                setText("<html><b>" + displayRole(evidence.role()) + "　" + escape(source.symbol())
                        + "　Tick " + source.observedTick() + "</b>　"
                        + (evidence.sourceCurrentlyRetained() ? "來源仍保留" : "來源已離開目前保留範圍")
                        + "<br>" + escape(source.publicType()) + " / " + source.direction()
                        + "<br><small>" + escape(source.summary())
                        + (source.summaryComplete() ? "" : "（摘要不完整）")
                        + (evidence.note().isBlank() ? "" : "<br>玩家註記：" + escape(evidence.note()))
                        + "</small></html>");
                setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));
            }
            return this;
        }
    }

    private static final class EnumRenderer extends DefaultListCellRenderer
            implements javax.swing.ListCellRenderer<Object> {
        @Override public java.awt.Component getListCellRendererComponent(JList<?> list,
                Object value, int index, boolean selected, boolean focus) {
            super.getListCellRendererComponent(list, value, index, selected, focus);
            if (value instanceof PlayerHypothesisStatus status) setText(displayStatus(status));
            else if (value instanceof PlayerEvidenceRole role) setText(displayRole(role));
            return this;
        }

    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
