package StockMainAction.view.trading;

import StockMainAction.application.formal.FormalCommandResult;
import StockMainAction.application.formal.FormalCommandStatus;
import StockMainAction.application.formal.FormalTradingCommandGateway;
import StockMainAction.application.formal.FormalTradingQueryFacade;
import StockMainAction.application.formal.FormalTradingSaveFacade;
import StockMainAction.application.formal.FormalTradingWorkspaceView;
import StockMainAction.application.formal.FormalTradingViewSnapshot;
import StockMainAction.application.intelligence.PlayerPublicTransitionCursor;
import StockMainAction.application.research.PlayerEvidenceRole;
import StockMainAction.application.research.PlayerHypothesisId;
import StockMainAction.application.research.PlayerHypothesisStatus;
import StockMainAction.application.research.PlayerResearchDiscardToken;
import StockMainAction.application.research.PlayerResearchEvidenceOption;
import StockMainAction.application.research.PlayerResearchEvidenceView;
import StockMainAction.model.StockMarketModel;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import StockMainAction.view.formal.FormalTradingUiFormatter;
import StockMainAction.view.ui.UiPresentationSupport;
import StockMainAction.view.ui.UiTokens;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.LayoutManager2;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.plaf.basic.BasicSplitPaneDivider;
import javax.swing.plaf.basic.BasicSplitPaneUI;

/**
 * Production-capable composition of the standalone trading workspace.
 * Queries and commands cross the formal application boundary; this class owns
 * only presentation refresh, command scheduling, and session rebind lifetime.
 */
public final class TradingDesktopPanel extends JPanel
        implements GameSessionRuntime.SessionListener, AutoCloseable,
        SessionMenuCommand.Target, SaveManagerCommandTarget {
    private enum LayoutTrigger {
        INITIAL_REALIZATION,
        VIEWPORT_RESIZE,
        MODE_TRANSITION,
        TAB_SELECTION,
        SESSION_REBIND,
        PALETTE_REBIND,
        USER_DIVIDER,
        TEST
    }

    private enum DividerState {
        AUTO_LAYOUT,
        USER_OVERRIDE
    }

    /** Package-private, non-logging evidence seam for runtime layout tests. */
    record LayoutDiagnostics(
            int viewportWidth,
            int viewportHeight,
            String lastTrigger,
            TradingDesktopLayoutPolicy.Mode mode,
            Rectangle bodyBounds,
            int dividerLocation,
            Rectangle tradingBounds,
            Rectangle detailBounds,
            Rectangle chartBounds,
            Rectangle orderEntryBounds,
            Rectangle detailTabBounds,
            Dimension tradingMinimum,
            Dimension tradingPreferred,
            Dimension detailMinimum,
            Dimension detailPreferred,
            int detailViewportHeight,
            int intelligencePreferredHeight,
            int selectedDetailTab,
            boolean userOverride,
            int responsiveApplications,
            int dividerAssignments,
            int presentationRefreshes) {
    }

    private final GameSessionRuntime runtime;
    private final FormalTradingQueryFacade queryFacade;
    private final FormalTradingCommandGateway commandGateway;
    private final FormalTradingSaveFacade saveFacade;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "trading-desktop-ui-worker");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean refreshQueued = new AtomicBoolean();
    private final AtomicInteger pendingCommands = new AtomicInteger();
    private final AtomicLong bindingEpoch = new AtomicLong();
    private final TradingHeaderPanel header = new TradingHeaderPanel();
    private final MarketChartPanel chart = new MarketChartPanel();
    private final OrderBookPanel orderBook = new OrderBookPanel();
    private final PortfolioSummaryPanel portfolio = new PortfolioSummaryPanel();
    private final TradingStatusBar status = new TradingStatusBar();
    private final TradingDesktopLayoutTrace layoutTrace = new TradingDesktopLayoutTrace();
    private final TradingDetailPanel details;
    private final OrderEntryPanel orderEntry;
    private final Timer refreshTimer;
    private JSplitPane mainSplit;
    private JSplitPane bodySplit;
    private ResponsiveOrderSideLayout orderSideLayout;
    private TradingDesktopLayoutPolicy.Mode responsiveMode = TradingDesktopLayoutPolicy.Mode.FULL;
    private double userDividerRatio = Double.NaN;
    private DividerState dividerState = DividerState.AUTO_LAYOUT;
    private boolean dividerDragActive;
    private BasicSplitPaneDivider observedDivider;
    private MouseAdapter dividerMouseHandler;
    private boolean layoutRequestPending;
    private LayoutTrigger pendingLayoutTrigger;
    private boolean applyingResponsiveLayout;
    private boolean synchronousPreviewLayout;
    private boolean synchronousPreviewLayoutInProgress;
    private int lastSynchronousPreviewWidth = -1;
    private int lastSynchronousPreviewBodyHeight = -1;
    private boolean responsiveInitialized;
    private int lastAppliedViewportWidth = -1;
    private int lastAppliedViewportHeight = -1;
    private TradingDesktopLayoutPolicy.DetailPriority lastAppliedPriority;
    private int responsiveApplications;
    private int dividerAssignments;
    private int presentationRefreshes;
    private LayoutTrigger lastLayoutTrigger;
    private PlayerHypothesisId decisionResearchId;
    private final ResearchProjectionRevisionGate decisionResearchRevisionGate =
            new ResearchProjectionRevisionGate();
    private volatile FormalTradingViewSnapshot latestSnapshot;
    private volatile FormalTradingWorkspaceView latestWorkspace;
    private volatile boolean closed;

    public TradingDesktopPanel(GameSessionRuntime runtime,
            FormalTradingQueryFacade queryFacade,
            FormalTradingCommandGateway commandGateway) {
        this(runtime, queryFacade, commandGateway, null);
    }

    public TradingDesktopPanel(GameSessionRuntime runtime,
            FormalTradingQueryFacade queryFacade,
            FormalTradingCommandGateway commandGateway,
            FormalTradingSaveFacade saveFacade) {
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.queryFacade = Objects.requireNonNull(queryFacade, "queryFacade");
        this.commandGateway = Objects.requireNonNull(commandGateway, "commandGateway");
        this.saveFacade = saveFacade;
        this.orderEntry = new OrderEntryPanel(new OrderEntryPanel.Listener() {
            @Override public void onOrder(OrderEntryPanel.OrderRequest request) {
                submitOrder(request);
            }

            @Override public void onViewDecisionReference() {
                showDecisionReference();
            }

            @Override public void onClearDecisionReference() {
                clearDecisionResearch();
            }
        });
        this.details = new TradingDetailPanel(portfolio, new TradingDetailPanel.Listener() {
            @Override public void onCancel(String orderId) {
                cancelOrders(List.of(orderId));
            }

            @Override public void onCancelBatch(List<String> orderIds) {
                cancelOrders(orderIds);
            }

            @Override public void onResearchCreate(String target, String thesis, String notes) {
                SessionGeneration generation = currentResearchGeneration();
                if (generation == null) {
                    rejectResearchCommand();
                    return;
                }
                executeResearch(() -> commandGateway.createHypothesis(
                        generation, target, thesis, notes));
            }

            @Override public void onResearchUpdate(PlayerHypothesisId id, String target,
                    String thesis, String notes, int confidence, PlayerHypothesisStatus status,
                    String invalidationReason) {
                SessionGeneration generation = currentResearchGeneration();
                if (generation == null) {
                    rejectResearchCommand();
                    return;
                }
                executeResearch(() -> commandGateway.updateHypothesis(generation, id, target,
                        thesis, notes, confidence, status, invalidationReason));
            }

            @Override public void onResearchDelete(PlayerHypothesisId id) {
                SessionGeneration generation = currentResearchGeneration();
                if (generation == null) {
                    rejectResearchCommand();
                    return;
                }
                executeResearch(() -> commandGateway.deleteHypothesis(generation, id));
            }

            @Override public void onResearchAttach(PlayerHypothesisId id,
                    PlayerResearchEvidenceOption source, PlayerEvidenceRole role, String note) {
                SessionGeneration generation = currentResearchGeneration();
                if (generation == null) {
                    rejectResearchCommand();
                    return;
                }
                executeResearch(() -> commandGateway.attachEvidence(generation, id,
                        source.generation(), source.sequence(), role, note));
            }

            @Override public void onResearchRemove(PlayerHypothesisId id,
                    PlayerResearchEvidenceView evidence) {
                SessionGeneration generation = currentResearchGeneration();
                if (generation == null) {
                    rejectResearchCommand();
                    return;
                }
                executeResearch(() -> commandGateway.removeEvidence(generation, id,
                        evidence.source().sourceGeneration(), evidence.source().sourceSequence()));
            }

            @Override public void onResearchCarryToDecision(PlayerHypothesisId id) {
                carryResearchToDecision(id);
            }
        });
        this.details.setLayoutTrace(layoutTrace);
        this.layoutTrace.setSampleSupplier(this::captureTraceSample);
        buildUi();
        runtime.addSessionListener(this);
        refreshTimer = new Timer(250, event -> requestRefresh());
        refreshTimer.setCoalesce(true);
        refreshTimer.setRepeats(true);
        refreshTimer.start();
        requestRefresh();
    }

    public FormalTradingViewSnapshot latestSnapshot() {
        return latestSnapshot;
    }

    public FormalTradingWorkspaceView latestWorkspace() {
        return latestWorkspace;
    }

    public long bindingEpoch() {
        return bindingEpoch.get();
    }

    public TradingStatusBar statusBar() {
        return status;
    }

    PlayerResearchPanel playerResearchPanelForTest() {
        return details.playerResearchPanel();
    }

    PlayerHypothesisId decisionResearchIdForTest() {
        return decisionResearchId;
    }

    boolean decisionResearchPendingForTest() {
        return decisionResearchRevisionGate.isPending();
    }

    void stopRefreshTimerForTest() {
        refreshTimer.stop();
    }

    void markDecisionResearchProjectionPendingForTest(long committedRevision) {
        if (latestWorkspace == null) throw new IllegalStateException("workspace is not ready");
        decisionResearchRevisionGate.commandSucceeded(
                committedRevision, latestWorkspace.playerResearch().revision());
        applyDecisionResearch(latestWorkspace.playerResearch());
    }

    OrderEntryPanel orderEntryForTest() {
        return orderEntry;
    }

    String selectedDetailTabTitleForTest() {
        return details.selectedTabTitle();
    }

    boolean selectDetailTabForTest(String title) {
        return details.selectTabForTest(title);
    }

    PlayerResearchDecisionReferencePanel decisionReferencePanelForTest() {
        return details.decisionReferencePanelForTest();
    }

    /** Opens the shared game-style save manager; all disk work remains async. */
    public void openSaveManager(Window owner, SessionMenuCommand command) {
        Objects.requireNonNull(command, "command");
        if (saveFacade == null) {
            status.showWarning("存檔功能尚未啟用");
            return;
        }
        SaveGameManagerDialog.open(owner, command, saveFacade, this);
    }

    public int chartVisibleCandleCount() {
        return chart.visibleCandleCount();
    }

    public boolean layoutTraceEnabled() {
        return layoutTrace.enabled();
    }

    /** Explicit developer action; tracing never writes continuously. */
    public void exportLayoutTrace(Path target) throws IOException {
        layoutTrace.exportTo(target);
    }

    /** Explicit developer action; tracing never clears itself or writes continuously. */
    public void clearLayoutTrace() {
        layoutTrace.clear();
    }

    /** Package-private evidence seam for bounded native-trace tests. */
    String layoutTraceTextForTest() {
        return layoutTrace.asText();
    }

    TradingDesktopLayoutPolicy.Mode responsiveMode() {
        return responsiveMode;
    }

    JSplitPane bodySplitPane() {
        return bodySplit;
    }

    void applyResponsiveLayoutForTest() {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(this::applyResponsiveLayoutForTest);
            return;
        }
        applyResponsiveLayoutForPreview();
    }

    /**
     * Synchronously applies the responsive presentation policy for an
     * offscreen project preview renderer.  The normal window path remains
     * event-driven; this seam only removes the renderer's invokeLater race.
     */
    public void applyResponsiveLayoutForPreview() {
        if (!SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("preview layout must run on the EDT");
        }
        applyResponsiveLayoutNow(LayoutTrigger.TEST);
        if (bodySplit != null) {
            bodySplit.doLayout();
            reassertPreviewDividerAfterLayout();
        }
    }

    private void applySynchronousPreviewLayout() {
        if (synchronousPreviewLayoutInProgress) return;
        int viewportWidth = getWidth();
        int bodyHeight = bodySplit == null ? 0 : bodySplit.getHeight();
        boolean viewportChanged = viewportWidth != lastSynchronousPreviewWidth
                || bodyHeight != lastSynchronousPreviewBodyHeight;
        boolean priorityChanged = details.detailPriority() != lastAppliedPriority;
        boolean firstApplication = !responsiveInitialized;

        applyResponsiveLayoutNow(LayoutTrigger.TEST);
        if (!viewportChanged && !priorityChanged && !firstApplication) return;
        if (bodySplit == null) return;

        synchronousPreviewLayoutInProgress = true;
        try {
            // The generic renderer recursively lays out child containers after
            // this panel.  Do one bounded child layout here so the divider can
            // be corrected after JSplitPane has processed the new viewport.
            bodySplit.doLayout();
            reassertPreviewDividerAfterLayout();
        } finally {
            synchronousPreviewLayoutInProgress = false;
            lastSynchronousPreviewWidth = viewportWidth;
            lastSynchronousPreviewBodyHeight = bodyHeight;
        }
    }

    private void reassertPreviewDividerAfterLayout() {
        if (bodySplit == null || dividerState != DividerState.AUTO_LAYOUT
                || getWidth() <= 0 || bodySplit.getHeight() <= 0) return;
        TradingDesktopLayoutPolicy.LayoutPlan plan = TradingDesktopLayoutPolicy.planFor(
                getWidth(), getHeight(), details.detailPriority(), null);
        int desiredDivider = safeDividerLocation(plan, bodySplit.getHeight());
        if (bodySplit.getDividerLocation() == desiredDivider) return;
        applyingResponsiveLayout = true;
        try {
            bodySplit.setDividerLocation(desiredDivider);
        } finally {
            applyingResponsiveLayout = false;
        }
        bodySplit.doLayout();
    }

    /** Enables deterministic post-layout synchronization for offscreen preview rendering. */
    public void enableSynchronousPreviewLayout() {
        if (!SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("preview layout must be enabled on the EDT");
        }
        synchronousPreviewLayout = true;
    }

    /** Package-private deterministic seam for dynamic-content geometry tests. */
    void applyWorkspaceForTest(FormalTradingWorkspaceView workspace) {
        if (!SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("workspace test seam must run on EDT");
        }
        applyWorkspace(Objects.requireNonNull(workspace, "workspace"));
    }

    /** Package-private deterministic seam that represents an explicit user drag. */
    void setUserDividerLocationForTest(int dividerLocation) {
        if (!SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("divider test seam must run on EDT");
        }
        if (bodySplit == null || bodySplit.getHeight() <= 0) return;
        applyingResponsiveLayout = true;
        try {
            bodySplit.setDividerLocation(dividerLocation);
        } finally {
            applyingResponsiveLayout = false;
        }
        recordUserDividerOverride();
    }

    /** Package-private evidence seam; diagnostics are never printed in production. */
    LayoutDiagnostics layoutDiagnosticsForTest() {
        if (bodySplit == null || mainSplit == null) {
            return new LayoutDiagnostics(0, 0, "NONE", responsiveMode,
                    new Rectangle(), 0, new Rectangle(), new Rectangle(),
                    new Rectangle(), new Rectangle(), new Rectangle(),
                    new Dimension(), new Dimension(), new Dimension(), new Dimension(),
                    0, 0, -1, dividerState == DividerState.USER_OVERRIDE,
                    responsiveApplications, dividerAssignments, presentationRefreshes);
        }
        return new LayoutDiagnostics(
                getWidth(), getHeight(),
                lastLayoutTrigger == null ? "NONE" : lastLayoutTrigger.name(),
                responsiveMode,
                new Rectangle(bodySplit.getBounds()),
                bodySplit.getDividerLocation(),
                new Rectangle(mainSplit.getBounds()),
                new Rectangle(details.getBounds()),
                new Rectangle(chart.getBounds()),
                new Rectangle(orderEntry.getBounds()),
                details.tabBounds(),
                new Dimension(mainSplit.getMinimumSize()),
                new Dimension(mainSplit.getPreferredSize()),
                new Dimension(details.getMinimumSize()),
                new Dimension(details.getPreferredSize()),
                details.getHeight(),
                details.intelligencePreferredHeight(),
                details.selectedTabIndex(),
                dividerState == DividerState.USER_OVERRIDE,
                responsiveApplications,
                dividerAssignments,
                presentationRefreshes);
    }

    public void requestRefresh() {
        if (closed || !refreshQueued.compareAndSet(false, true)) return;
        long requestEpoch = bindingEpoch.get();
        PlayerPublicTransitionCursor transitionCursor = details.publicIntelligenceCursor();
        try {
            worker.execute(() -> {
                FormalTradingWorkspaceView captured = null;
                RuntimeException failure = null;
                try {
                    captured = queryFacade.readWorkspace(transitionCursor);
                } catch (RuntimeException exception) {
                    failure = exception;
                }
                FormalTradingWorkspaceView workspace = captured;
                RuntimeException error = failure;
                SwingUtilities.invokeLater(() -> {
                    refreshQueued.set(false);
                    if (closed) return;
                    boolean currentBinding = requestEpoch == bindingEpoch.get();
                    if (error != null) {
                        if (currentBinding) status.showError("市場資料暫時無法更新");
                    } else if (currentBinding && workspace != null && shouldApply(workspace.trading())) {
                        latestWorkspace = workspace;
                        latestSnapshot = workspace.trading();
                        applyWorkspace(workspace);
                    }
                    if (!currentBinding) requestRefresh();
                });
            });
        } catch (RejectedExecutionException ignored) {
            refreshQueued.set(false);
        }
    }

    public void applyPalette() {
        UiTokens.Palette palette = UiTokens.currentPalette();
        SwingUtilities.updateComponentTreeUI(this);
        UiPresentationSupport.applyTree(this, palette);
        setBackground(palette.surface());
        header.applyPalette();
        chart.applyPalette();
        orderBook.applyPalette();
        orderEntry.applyPalette();
        details.applyPalette();
        status.applyPalette();
        installDividerInteractionTracking();
        requestResponsiveLayout(LayoutTrigger.PALETTE_REBIND);
    }

    @Override
    public void onPublished(StockMarketModel oldSession, StockMarketModel newSession,
            SessionGeneration generation) {
        bindingEpoch.incrementAndGet();
        SwingUtilities.invokeLater(() -> {
            if (closed) return;
            latestSnapshot = null;
            latestWorkspace = null;
            header.clear();
            chart.clear();
            orderBook.clear();
            details.clearForGeneration(generation.value());
            decisionResearchId = null;
            decisionResearchRevisionGate.reset();
            orderEntry.applyDecisionResearch(null, false);
            status.showInfo("遊戲已載入，正在更新畫面…");
            requestRefresh();
            requestResponsiveLayout(LayoutTrigger.SESSION_REBIND);
        });
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        refreshTimer.stop();
        runtime.removeSessionListener(this);
        removeDividerInteractionTracking();
        details.disposeMarketIntelligence();
        worker.shutdownNow();
    }

    private void buildUi() {
        setName("trading-desktop-panel");
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(
                UiTokens.SPACE_2, UiTokens.SPACE_2, UiTokens.SPACE_2, UiTokens.SPACE_2));
        setMinimumSize(new Dimension(UiTokens.FORMAL_MIN_WIDTH, UiTokens.FORMAL_MIN_HEIGHT));

        orderSideLayout = new ResponsiveOrderSideLayout(orderBook, orderEntry);
        JPanel right = new JPanel(orderSideLayout);
        right.setName("trading-order-side");
        right.add(orderBook);
        right.add(orderEntry);
        Dimension rightMinimum = right.getMinimumSize();
        Dimension rightPreferred = right.getPreferredSize();
        right.setMinimumSize(new Dimension(Math.max(330, rightMinimum.width),
                0));
        right.setPreferredSize(new Dimension(Math.max(330, rightPreferred.width),
                rightPreferred.height));
        mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, chart, right);
        mainSplit.setName("trading-main-split");
        mainSplit.setResizeWeight(0.70);
        mainSplit.setDividerSize(7);
        mainSplit.setMinimumSize(new Dimension(0, 0));

        details.setMinimumSize(new Dimension(0, UiTokens.TABLE_HEADER_HEIGHT + 4));
        bodySplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, mainSplit, details);
        bodySplit.setName("trading-body-split");
        bodySplit.setResizeWeight(0.58);
        bodySplit.setDividerSize(TradingDesktopLayoutPolicy.splitDividerSize());
        bodySplit.setContinuousLayout(true);
        details.setPreferredSize(new Dimension(0, 0));
        details.addTabSelectionListener(event ->
                {
                    details.acknowledgeMarketIntelligenceIfSelected();
                    traceSnapshot(TradingDesktopLayoutTrace.EventType.TAB_SWITCH, null, true);
                    requestResponsiveLayout(LayoutTrigger.TAB_SELECTION);
                });
        addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent event) {
                details.cancelMarketIntelligenceRefreshAnchor();
                traceSnapshot(TradingDesktopLayoutTrace.EventType.WINDOW_RESIZE, null, false);
                requestResponsiveLayout(LayoutTrigger.VIEWPORT_RESIZE);
            }

            @Override public void componentShown(ComponentEvent event) {
                traceSnapshot(TradingDesktopLayoutTrace.EventType.INITIAL_REALIZATION, null, true);
                requestResponsiveLayout(LayoutTrigger.INITIAL_REALIZATION);
            }
        });
        add(header, BorderLayout.NORTH);
        add(bodySplit, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
        installDividerInteractionTracking();
    }

    @Override
    public void addNotify() {
        super.addNotify();
        details.cancelMarketIntelligenceRefreshAnchor();
        traceSnapshot(TradingDesktopLayoutTrace.EventType.INITIAL_REALIZATION, null, true);
        requestResponsiveLayout(LayoutTrigger.INITIAL_REALIZATION);
    }

    @Override
    public void doLayout() {
        super.doLayout();
        if (synchronousPreviewLayout) {
            applySynchronousPreviewLayout();
        }
        traceSnapshot(TradingDesktopLayoutTrace.EventType.COMPONENT_RESIZED, null, false);
    }

    private void requestResponsiveLayout(LayoutTrigger trigger) {
        if (closed || !SwingUtilities.isEventDispatchThread()) {
            if (!closed) SwingUtilities.invokeLater(() -> requestResponsiveLayout(trigger));
            return;
        }
        pendingLayoutTrigger = trigger;
        if (layoutRequestPending) return;
        layoutRequestPending = true;
        SwingUtilities.invokeLater(() -> {
            layoutRequestPending = false;
            LayoutTrigger requested = pendingLayoutTrigger == null
                    ? LayoutTrigger.TEST : pendingLayoutTrigger;
            pendingLayoutTrigger = null;
            applyResponsiveLayoutNow(requested);
        });
    }

    private void applyResponsiveLayoutNow(LayoutTrigger trigger) {
        if (!SwingUtilities.isEventDispatchThread() || bodySplit == null
                || getWidth() <= 0 || bodySplit.getHeight() <= 0 || dividerDragActive) return;
        int viewportWidth = getWidth();
        int viewportHeight = getHeight();
        int bodyHeight = bodySplit.getHeight();
        TradingDesktopLayoutPolicy.DetailPriority priority = details.detailPriority();
        boolean firstApplication = !responsiveInitialized;
        boolean viewportChanged = viewportWidth != lastAppliedViewportWidth
                || bodyHeight != lastAppliedViewportHeight;
        boolean priorityChanged = priority != lastAppliedPriority;
        TradingDesktopLayoutPolicy.LayoutPlan plan = TradingDesktopLayoutPolicy.planFor(
                viewportWidth, viewportHeight, priority,
                dividerState == DividerState.USER_OVERRIDE
                        && Double.isFinite(userDividerRatio) ? userDividerRatio : null);
        boolean modeChanged = responsiveMode != plan.mode();
        if (!firstApplication && !viewportChanged && !priorityChanged
                && !modeChanged && trigger != LayoutTrigger.SESSION_REBIND
                && trigger != LayoutTrigger.PALETTE_REBIND) return;

        TradingDesktopLayoutTrace.EventType layoutEvent = firstApplication
                ? TradingDesktopLayoutTrace.EventType.INITIAL_RESPONSIVE_LAYOUT
                : modeChanged
                        ? TradingDesktopLayoutTrace.EventType.RESPONSIVE_MODE_CHANGE
                        : TradingDesktopLayoutTrace.EventType.COMPONENT_RESIZED;
        if (firstApplication || modeChanged) {
            traceSnapshot(layoutEvent, null, true);
        }

        responsiveApplications++;
        lastLayoutTrigger = modeChanged ? LayoutTrigger.MODE_TRANSITION : trigger;
        responsiveMode = plan.mode();
        if (firstApplication || modeChanged) details.setResponsiveMode(responsiveMode);
        orderSideLayout.setForcedCompact(plan.compactControls());

        boolean minimumChanged = setMinimumHeight(mainSplit, plan.minimumTradingHeight())
                | setMinimumHeight(details, plan.minimumDetailHeight());
        boolean shouldAssignDivider = firstApplication || viewportChanged || modeChanged
                || dividerState == DividerState.AUTO_LAYOUT;
        if (shouldAssignDivider) {
            int desiredDivider = safeDividerLocation(plan, bodyHeight);
            if (bodySplit.getDividerLocation() != desiredDivider) {
                dividerAssignments++;
                applyingResponsiveLayout = true;
                try {
                    bodySplit.setDividerLocation(desiredDivider);
                } finally {
                    applyingResponsiveLayout = false;
                }
            }
        }
        responsiveInitialized = true;
        lastAppliedViewportWidth = viewportWidth;
        lastAppliedViewportHeight = bodyHeight;
        lastAppliedPriority = priority;
        if (minimumChanged || shouldAssignDivider) {
            bodySplit.revalidate();
        }
        if (firstApplication || modeChanged) {
            traceSnapshot(layoutEvent, null, true);
        }
    }

    private int safeDividerLocation(TradingDesktopLayoutPolicy.LayoutPlan plan, int bodyHeight) {
        int available = Math.max(0, bodyHeight - bodySplit.getDividerSize());
        int minimumTrading = Math.max(0, plan.minimumTradingHeight());
        int minimumDetail = Math.max(0, plan.minimumDetailHeight());
        int minimum = Math.min(available, minimumTrading);
        int maximum = Math.max(0, available - minimumDetail);
        int desired = plan.dividerLocation();
        if (maximum >= minimum) return Math.max(minimum, Math.min(maximum, desired));
        return minimum;
    }

    private boolean setMinimumHeight(Component component, int height) {
        Dimension current = component.getMinimumSize();
        if (current.height == height) return false;
        component.setMinimumSize(new Dimension(current.width, Math.max(0, height)));
        return true;
    }

    private void installDividerInteractionTracking() {
        removeDividerInteractionTracking();
        if (bodySplit == null || !(bodySplit.getUI() instanceof BasicSplitPaneUI splitUi)) return;
        BasicSplitPaneDivider divider = splitUi.getDivider();
        if (divider == null) return;
        observedDivider = divider;
        dividerMouseHandler = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent event) {
                dividerDragActive = true;
                traceSnapshot(TradingDesktopLayoutTrace.EventType.USER_DIVIDER_PRESS, null, true);
            }

            @Override public void mouseDragged(MouseEvent event) {
                if (dividerDragActive) {
                    traceSnapshot(TradingDesktopLayoutTrace.EventType.USER_DIVIDER_DRAG, null, true);
                }
            }

            @Override public void mouseReleased(MouseEvent event) {
                if (!dividerDragActive) return;
                dividerDragActive = false;
                recordUserDividerOverride();
                traceSnapshot(TradingDesktopLayoutTrace.EventType.USER_DIVIDER_RELEASE, null, true);
            }
        };
        divider.addMouseListener(dividerMouseHandler);
        divider.addMouseMotionListener(dividerMouseHandler);
    }

    private void removeDividerInteractionTracking() {
        if (observedDivider != null && dividerMouseHandler != null) {
            observedDivider.removeMouseListener(dividerMouseHandler);
            observedDivider.removeMouseMotionListener(dividerMouseHandler);
        }
        observedDivider = null;
        dividerMouseHandler = null;
        dividerDragActive = false;
    }

    private void recordUserDividerOverride() {
        if (bodySplit == null || bodySplit.getHeight() <= 0) return;
        userDividerRatio = bodySplit.getDividerLocation() / (double) bodySplit.getHeight();
        dividerState = DividerState.USER_OVERRIDE;
        lastLayoutTrigger = LayoutTrigger.USER_DIVIDER;
        responsiveInitialized = true;
    }

    private boolean shouldApply(FormalTradingViewSnapshot candidate) {
        FormalTradingViewSnapshot previous = latestSnapshot;
        if (previous == null) return true;
        return candidate.generation() > previous.generation()
                || candidate.generation() == previous.generation()
                        && candidate.tick() >= previous.tick();
    }

    private void applyWorkspace(FormalTradingWorkspaceView workspace) {
        traceSnapshot(TradingDesktopLayoutTrace.EventType.TICK_REFRESH_BEFORE, workspace, true);
        presentationRefreshes++;
        FormalTradingViewSnapshot snapshot = workspace.trading();
        header.apply(snapshot);
        chart.apply(snapshot.candles(), snapshot.market().price());
        orderBook.apply(snapshot);
        orderEntry.apply(snapshot);
        details.apply(snapshot, workspace.marketIntelligence(), workspace.participantActivity(),
                workspace.publicTransitionHistory(), workspace.playerResearch());
        applyDecisionResearch(workspace.playerResearch());
        if (status.text().isBlank() || status.text().equals("準備就緒")
                || status.text().equals("準備載入市場…")) {
            status.showInfo("市場資料已就緒");
        }
        traceSnapshot(TradingDesktopLayoutTrace.EventType.TICK_REFRESH_AFTER, workspace, false);
    }

    private void traceSnapshot(
            TradingDesktopLayoutTrace.EventType event,
            FormalTradingWorkspaceView workspace,
            boolean force) {
        if (!layoutTrace.enabled()) return;
        TradingDesktopLayoutTrace.LayoutSample sample = captureTraceSample(workspace);
        TradingDesktopLayoutTrace.LayoutSample previous = layoutTrace.lastSample();
        if (previous != null) {
            TradingDesktopLayoutTrace.ContentSnapshot before = previous.content();
            TradingDesktopLayoutTrace.ContentSnapshot after = sample.content();
            if (before.activeL2Activities() != after.activeL2Activities()
                    || before.visiblePrimaryActivities() != after.visiblePrimaryActivities()) {
                layoutTrace.snapshot(TradingDesktopLayoutTrace.EventType.ACTIVITY_COUNT_CHANGED,
                        TradingDesktopLayoutTrace.Phase.OBSERVATION, sample, true);
            }
            if (before.visibleRecentChanges() != after.visibleRecentChanges()
                    || before.recentL1Transitions() != after.recentL1Transitions()
                    || before.recentL2Transitions() != after.recentL2Transitions()) {
                layoutTrace.snapshot(TradingDesktopLayoutTrace.EventType.RECENT_CHANGES_COUNT_CHANGED,
                        TradingDesktopLayoutTrace.Phase.OBSERVATION, sample, true);
            }
        }
        layoutTrace.snapshot(event, tracePhase(event), sample, force);
    }

    private TradingDesktopLayoutTrace.LayoutSample captureTraceSample() {
        return captureTraceSample(latestWorkspace);
    }

    private TradingDesktopLayoutTrace.LayoutSample captureTraceSample(
            FormalTradingWorkspaceView workspace) {
        long tick = workspace == null
                ? latestSnapshot == null ? 0L : latestSnapshot.tick()
                : workspace.sourceTick();
        TradingDesktopLayoutTrace.ContentSnapshot content = workspace == null
                ? details.layoutTraceContent()
                : traceContent(workspace);
        return new TradingDesktopLayoutTrace.LayoutSample(
                tick,
                SwingUtilities.isEventDispatchThread(),
                details.selectedTabTitle(),
                responsiveMode.name(),
                getWidth(),
                getHeight(),
                captureGeometry(),
                content);
    }

    private TradingDesktopLayoutTrace.ContentSnapshot traceContent(
            FormalTradingWorkspaceView workspace) {
        TradingDesktopLayoutTrace.ContentSnapshot rendered = details.layoutTraceContent();
        return new TradingDesktopLayoutTrace.ContentSnapshot(
                workspace.sourceTick(),
                workspace.marketIntelligence().currentSignals().size(),
                workspace.marketIntelligence().recentTransitions().size(),
                workspace.participantActivity().currentActivities().size(),
                workspace.participantActivity().recentTransitions().size(),
                rendered.visiblePrimaryActivities(),
                rendered.visibleRecentChanges(),
                rendered.warmingUp(),
                rendered.conflict());
    }

    private TradingDesktopLayoutTrace.GeometrySnapshot captureGeometry() {
        JScrollPane intelligenceScroll = details.intelligenceScrollPane();
        JViewport viewport = intelligenceScroll == null ? null : intelligenceScroll.getViewport();
        return new TradingDesktopLayoutTrace.GeometrySnapshot(
                bounds(this),
                bounds(bodySplit),
                bodySplit == null ? 0 : bodySplit.getDividerLocation(),
                bounds(mainSplit),
                mainSplit == null ? 0 : mainSplit.getDividerLocation(),
                bounds(mainSplit == null ? null : mainSplit.getLeftComponent()),
                bounds(details),
                details.tabBounds(),
                details.selectedContentBounds(),
                details.intelligenceBounds(),
                bounds(intelligenceScroll),
                bounds(viewport),
                viewport == null ? new java.awt.Point() : viewport.getViewPosition(),
                viewport == null ? new Dimension() : viewport.getExtentSize(),
                viewport == null ? new Dimension() : viewport.getViewSize(),
                bounds(chart),
                new Rectangle(),
                bounds(orderBook),
                bounds(orderEntry),
                getMinimumSize(),
                getPreferredSize(),
                bodySplit == null ? new Dimension() : bodySplit.getMinimumSize(),
                bodySplit == null ? new Dimension() : bodySplit.getPreferredSize(),
                details.getMinimumSize(),
                details.getPreferredSize(),
                details.intelligenceMinimumSize(),
                details.intelligencePreferredSize());
    }

    private static Rectangle bounds(Component component) {
        return component == null ? new Rectangle() : new Rectangle(component.getBounds());
    }

    private static TradingDesktopLayoutTrace.Phase tracePhase(
            TradingDesktopLayoutTrace.EventType event) {
        return event == TradingDesktopLayoutTrace.EventType.TICK_REFRESH_BEFORE
                ? TradingDesktopLayoutTrace.Phase.BEFORE
                : event == TradingDesktopLayoutTrace.EventType.TICK_REFRESH_AFTER
                        ? TradingDesktopLayoutTrace.Phase.AFTER
                        : TradingDesktopLayoutTrace.Phase.OBSERVATION;
    }

    private void submitOrder(OrderEntryPanel.OrderRequest request) {
        FormalTradingViewSnapshot snapshot = latestSnapshot;
        if (snapshot == null) {
            status.showWarning("市場資料尚未就緒");
            return;
        }
        SessionGeneration generation = new SessionGeneration(snapshot.generation());
        runCommand(() -> request.market()
                ? (request.buy() ? commandGateway.marketBuy(generation, request.quantity())
                        : commandGateway.marketSell(generation, request.quantity()))
                : (request.buy() ? commandGateway.limitBuy(generation, request.quantity(), request.price())
                        : commandGateway.limitSell(generation, request.quantity(), request.price())));
    }

    private void carryResearchToDecision(PlayerHypothesisId id) {
        if (details.playerResearchPanel().hasUnsavedDraft()) {
            status.showWarning("請先儲存或取消研究草稿，再帶入交易決策。");
            return;
        }
        if (decisionResearchRevisionGate.isPending()) {
            status.showInfo("研究資料更新中，請稍候再帶入最新版本。");
            return;
        }
        FormalTradingWorkspaceView workspace = latestWorkspace;
        if (workspace == null || id == null || id.generation() != workspace.generation()) {
            status.showWarning("研究資料尚未就緒或已屬於舊場次。");
            return;
        }
        boolean exists = workspace.playerResearch().hypotheses().stream()
                .anyMatch(hypothesis -> hypothesis.id().equals(id));
        if (!exists) {
            status.showWarning("這份假設已更新或刪除，請重新整理後再選取。");
            return;
        }
        decisionResearchId = id;
        applyDecisionResearch(workspace.playerResearch());
        status.showInfo("已帶入玩家研究作為決策參考；下單仍由你手動輸入。");
    }

    private void clearDecisionResearch() {
        decisionResearchId = null;
        orderEntry.applyDecisionResearch(null, false);
        details.clearDecisionReference();
        status.showInfo("已清除交易決策參考；仍可直接手動交易或等待。");
    }

    private void showDecisionReference() {
        details.showDecisionReference();
    }

    private void applyDecisionResearch(
            StockMainAction.application.research.PlayerResearchWorkspaceView research) {
        if (research != null) decisionResearchRevisionGate.projectionArrived(research.revision());
        if (decisionResearchId == null) {
            orderEntry.applyDecisionResearch(null, false);
            details.clearDecisionReference();
            return;
        }
        if (research == null || research.generation() != decisionResearchId.generation()) {
            clearDecisionResearch();
            return;
        }
        var selected = research.hypotheses().stream()
                .filter(hypothesis -> hypothesis.id().equals(decisionResearchId))
                .findFirst().orElse(null);
        if (selected == null) {
            decisionResearchId = null;
            orderEntry.applyDecisionResearch(null, false);
            details.clearDecisionReference();
            return;
        }
        orderEntry.applyDecisionResearch(selected, decisionResearchRevisionGate.isPending());
        details.applyDecisionReference(selected, decisionResearchRevisionGate.isPending());
    }

    private void cancelOrders(List<String> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) return;
        FormalTradingViewSnapshot snapshot = latestSnapshot;
        if (snapshot == null) return;
        SessionGeneration generation = new SessionGeneration(snapshot.generation());
        List<String> requestedIds = List.copyOf(orderIds);
        status.showInfo("正在逐筆取消選取委託…");
        executeBatchCancel(generation, requestedIds);
    }

    /** Saves through the existing formal command/persistence boundary. */
    @Override
    public void saveSession(String slot) {
        saveSession(slot, slot, null);
    }

    @Override
    public void saveSession(String saveId, String displayName,
            Consumer<FormalCommandResult<?>> completion) {
        FormalTradingViewSnapshot snapshot = latestSnapshot;
        if (snapshot == null) {
            status.showWarning("市場資料尚未就緒");
            notifyImmediate(completion, FormalCommandStatus.REJECTED, "市場資料尚未就緒");
            return;
        }
        if (saveId == null || saveId.isBlank()) {
            status.showWarning("請輸入存檔名稱");
            notifyImmediate(completion, FormalCommandStatus.REJECTED, "請輸入存檔名稱");
            return;
        }
        SessionGeneration generation = new SessionGeneration(snapshot.generation());
        runCommand(() -> commandGateway.save(generation, saveId, displayName), completion);
    }

    /** Loads through the existing formal command/persistence boundary. */
    @Override
    public void loadSession(String slot) {
        loadSession(slot, null);
    }

    @Override
    public void loadSession(String slot, Consumer<FormalCommandResult<?>> completion) {
        PlayerResearchDiscardToken token = queryFacade.researchDiscardToken();
        boolean hasDraft = hasUnsubmittedResearchDraft();
        String warning = (token.hasResearch()
                ? "目前場次研究不包含在存檔中，載入後會遺失。\n" : "")
                + (hasDraft ? "尚未儲存的研究表單內容會在載入成功後捨棄。\n" : "");
        if ((token.hasResearch() || hasDraft)
                && javax.swing.JOptionPane.showConfirmDialog(this,
                warning + "確定繼續嗎？",
                "載入遊戲", javax.swing.JOptionPane.YES_NO_OPTION,
                javax.swing.JOptionPane.WARNING_MESSAGE) != javax.swing.JOptionPane.YES_OPTION) {
            notifyImmediate(completion, FormalCommandStatus.REJECTED, "已取消載入");
            return;
        }
        loadSession(slot, token, completion);
    }

    @Override
    public PlayerResearchDiscardToken captureResearchDiscardToken() {
        return queryFacade.researchDiscardToken();
    }

    @Override
    public boolean hasUnsubmittedResearchDraft() {
        return details.playerResearchPanel().hasUnsavedDraft();
    }

    @Override
    public void loadSession(String slot, PlayerResearchDiscardToken discardToken,
            Consumer<FormalCommandResult<?>> completion) {
        FormalTradingViewSnapshot snapshot = latestSnapshot;
        if (snapshot == null) {
            status.showWarning("市場資料尚未就緒");
            notifyImmediate(completion, FormalCommandStatus.REJECTED, "市場資料尚未就緒");
            return;
        }
        if (slot == null || slot.isBlank()) {
            status.showWarning("請輸入存檔名稱");
            notifyImmediate(completion, FormalCommandStatus.REJECTED, "請輸入存檔名稱");
            return;
        }
        SessionGeneration generation = new SessionGeneration(snapshot.generation());
        status.showInfo("正在載入遊戲…");
        execute(() -> commandGateway.load(generation, slot, discardToken), completion);
    }

    private SessionGeneration currentResearchGeneration() {
        FormalTradingViewSnapshot snapshot = latestSnapshot;
        if (snapshot == null) {
            status.showWarning("市場資料尚未就緒");
            return null;
        }
        return new SessionGeneration(snapshot.generation());
    }

    private void rejectResearchCommand() {
        details.researchCommandCompleted(new FormalCommandResult<>(
                FormalCommandStatus.REJECTED, runtime.currentGeneration(), null,
                "市場資料尚未就緒"));
    }

    private void runCommand(Supplier<FormalCommandResult<?>> command) {
        execute(command, null);
    }

    private void runCommand(Supplier<FormalCommandResult<?>> command,
            Consumer<FormalCommandResult<?>> completion) {
        execute(command, completion);
    }

    private void execute(Supplier<FormalCommandResult<?>> command,
            Consumer<FormalCommandResult<?>> completion) {
        execute(command, completion, false);
    }

    private void executeResearch(Supplier<FormalCommandResult<?>> command) {
        execute(command, details::researchCommandCompleted, true);
    }

    private void execute(Supplier<FormalCommandResult<?>> command,
            Consumer<FormalCommandResult<?>> completion, boolean researchCommand) {
        commandStarted();
        try {
            worker.execute(() -> {
                FormalCommandResult<?> result;
                try {
                    result = command.get();
                } catch (RuntimeException exception) {
                    result = new FormalCommandResult<>(FormalCommandStatus.FAILED,
                            runtime.currentGeneration(), null, exception.getMessage());
                }
                FormalCommandResult<?> completed = result;
                long committedResearchRevision = -1L;
                long committedResearchGeneration = -1L;
                if (researchCommand && completed.successful()) {
                    try {
                        var committedResearch = queryFacade.researchDiscardToken();
                        committedResearchRevision = committedResearch.revision();
                        committedResearchGeneration = committedResearch.generation();
                    } catch (RuntimeException ignored) {
                        // The follow-up workspace refresh remains the recovery path.
                    }
                }
                long appliedResearchRevision = committedResearchRevision;
                long appliedResearchGeneration = committedResearchGeneration;
                SwingUtilities.invokeLater(() -> {
                    commandFinished();
                    if (closed) return;
                    if (researchCommand && completed.successful()) {
                        long renderedRevision = latestWorkspace == null ? 0L
                                : latestWorkspace.playerResearch().revision();
                        if (latestWorkspace != null
                                && latestWorkspace.generation() != completed.generation().value()) {
                            decisionResearchRevisionGate.reset();
                        } else {
                            long minimumRevision = appliedResearchRevision >= 0L
                                    && appliedResearchGeneration == completed.generation().value()
                                    ? appliedResearchRevision : renderedRevision + 1L;
                            decisionResearchRevisionGate.commandSucceeded(
                                    minimumRevision, renderedRevision);
                        }
                        if (latestWorkspace != null) {
                            applyDecisionResearch(latestWorkspace.playerResearch());
                        }
                    }
                    String feedback = researchCommand && completed.successful()
                            ? "研究紀錄已更新；這項操作尚未送出委託。"
                            : FormalTradingUiFormatter.commandFeedback(completed);
                    if (completed.status() == FormalCommandStatus.FAILED) status.showError(feedback);
                    else if (completed.status() == FormalCommandStatus.REJECTED
                            || completed.status() == FormalCommandStatus.STALE_SESSION) {
                        status.showWarning(feedback);
                    } else if (completed.successful()) status.showSuccess(feedback);
                    else status.showInfo(feedback);
                    requestRefresh();
                    if (completion != null) completion.accept(completed);
                });
            });
        } catch (RejectedExecutionException ignored) {
            commandFinished();
            notifyImmediate(completion, FormalCommandStatus.FAILED, "操作已停止");
        }
    }

    private void notifyImmediate(Consumer<FormalCommandResult<?>> completion,
            FormalCommandStatus resultStatus, String message) {
        if (completion == null) return;
        FormalCommandResult<?> result = new FormalCommandResult<>(resultStatus,
                runtime.currentGeneration(), null, message);
        SwingUtilities.invokeLater(() -> completion.accept(result));
    }

    private void executeBatchCancel(SessionGeneration generation, List<String> orderIds) {
        commandStarted();
        try {
            worker.execute(() -> {
                BatchCancelSummary summary;
                try {
                    summary = cancelBatch(generation, orderIds);
                } catch (RuntimeException exception) {
                    summary = BatchCancelSummary.failed(orderIds.size(), exception.getMessage());
                }
                BatchCancelSummary completed = summary;
                SwingUtilities.invokeLater(() -> {
                    commandFinished();
                    if (closed) return;
                    if (completed.failed() > 0) {
                        status.showError(completed.toMessage());
                    } else if (completed.stale() > 0) {
                        status.showWarning(completed.toMessage());
                    } else {
                        status.showSuccess(completed.toMessage());
                    }
                    requestRefresh();
                });
            });
        } catch (RejectedExecutionException ignored) {
            commandFinished();
        }
    }

    private BatchCancelSummary cancelBatch(SessionGeneration generation, List<String> orderIds) {
        int cancelled = 0;
        int noLongerCancellable = 0;
        int stale = 0;
        int failed = 0;
        List<String> details = new ArrayList<>();
        for (String orderId : orderIds) {
            FormalCommandResult<Boolean> result = commandGateway.cancel(generation, orderId);
            switch (result.status()) {
                case CANCELLED -> cancelled++;
                case REJECTED -> noLongerCancellable++;
                case STALE_SESSION -> {
                    stale++;
                    details.add("畫面所屬 session 已變更");
                }
                case FAILED -> {
                    failed++;
                    details.add(FormalTradingUiFormatter.readableReason(result.message()));
                }
                default -> {
                    failed++;
                    details.add(FormalTradingUiFormatter.readableReason(result.message()));
                }
            }
            if (stale > 0) break;
        }
        int unattempted = orderIds.size() - cancelled - noLongerCancellable - stale - failed;
        if (unattempted > 0) stale += unattempted;
        return new BatchCancelSummary(cancelled, noLongerCancellable, stale, failed, details);
    }

    private record BatchCancelSummary(int cancelled, int noLongerCancellable,
            int stale, int failed, List<String> details) {
        private BatchCancelSummary {
            details = details == null ? List.of() : List.copyOf(details);
        }

        private static BatchCancelSummary failed(int requested, String detail) {
            return new BatchCancelSummary(0, 0, 0, requested, List.of(
                    FormalTradingUiFormatter.readableReason(detail)));
        }

        private String toMessage() {
            StringBuilder message = new StringBuilder("批次取消完成（逐筆處理，非原子）：已取消 ")
                    .append(cancelled).append(" 筆；已成交或不可取消 ")
                    .append(noLongerCancellable).append(" 筆");
            if (stale > 0) message.append("；畫面過期 ").append(stale).append(" 筆");
            if (failed > 0) message.append("；失敗 ").append(failed).append(" 筆");
            if (!details.isEmpty()) {
                String detail = details.stream().filter(value -> value != null && !value.isBlank())
                        .findFirst().orElse("");
                if (!detail.isBlank()) message.append("｜").append(detail);
            }
            return message.toString();
        }
    }

    private void commandStarted() {
        int count = pendingCommands.incrementAndGet();
        applyBusyState(count > 0);
    }

    private void commandFinished() {
        int count = pendingCommands.updateAndGet(value -> Math.max(0, value - 1));
        applyBusyState(count > 0);
    }

    private void applyBusyState(boolean busy) {
        Runnable update = () -> {
            if (closed) return;
            orderEntry.setBusy(busy);
            details.setBusy(busy);
        };
        if (SwingUtilities.isEventDispatchThread()) update.run();
        else SwingUtilities.invokeLater(update);
    }

    /** Presentation layout that keeps OrderBook and OrderEntry usable together. */
    private static final class ResponsiveOrderSideLayout implements LayoutManager2 {
        private static final int GAP = 6;
        private final OrderBookPanel orderBook;
        private final OrderEntryPanel orderEntry;
        private boolean forcedCompact;

        private ResponsiveOrderSideLayout(OrderBookPanel orderBook, OrderEntryPanel orderEntry) {
            this.orderBook = orderBook;
            this.orderEntry = orderEntry;
        }

        private void setForcedCompact(boolean forcedCompact) {
            this.forcedCompact = forcedCompact;
        }

        @Override
        public void addLayoutComponent(Component component, Object constraints) {
            // Components have fixed semantic positions: book above, entry below.
        }

        @Override
        public void addLayoutComponent(String name, Component component) {
            // Components have fixed semantic positions: book above, entry below.
        }

        @Override
        public void removeLayoutComponent(Component component) {
            // No cached state.
        }

        @Override
        public Dimension preferredLayoutSize(Container parent) {
            Insets insets = parent.getInsets();
            Dimension book = orderBook.getPreferredSize();
            Dimension entry = orderEntry.getPreferredSize();
            return new Dimension(insets.left + insets.right + Math.max(book.width, entry.width),
                    insets.top + insets.bottom + book.height + GAP + entry.height);
        }

        @Override
        public Dimension minimumLayoutSize(Container parent) {
            Insets insets = parent.getInsets();
            Dimension book = orderBook.getMinimumSize();
            Dimension entry = orderEntry.getMinimumSize();
            return new Dimension(insets.left + insets.right + Math.max(book.width, entry.width),
                    insets.top + insets.bottom + book.height + GAP + entry.height);
        }

        @Override
        public Dimension maximumLayoutSize(Container parent) {
            return new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE);
        }

        @Override
        public float getLayoutAlignmentX(Container parent) {
            return 0.5f;
        }

        @Override
        public float getLayoutAlignmentY(Container parent) {
            return 0.5f;
        }

        @Override
        public void invalidateLayout(Container target) {
            // No cached state.
        }

        @Override
        public void layoutContainer(Container parent) {
            Insets insets = parent.getInsets();
            int width = Math.max(0, parent.getWidth() - insets.left - insets.right);
            int height = Math.max(0, parent.getHeight() - insets.top - insets.bottom);
            int normalEntryHeight = orderEntry.getPreferredSize().height;
            int bookHeight = orderBook.getPreferredSize().height;
            boolean compact = forcedCompact || height < bookHeight + GAP + normalEntryHeight;
            orderEntry.setCompactLayout(compact);
            int entryHeight = orderEntry.getPreferredSize().height;
            int availableBookHeight = Math.max(0, height - GAP - entryHeight);
            orderBook.setBounds(insets.left, insets.top, width, availableBookHeight);
            orderEntry.setBounds(insets.left, insets.top + availableBookHeight + GAP,
                    width, Math.max(0, height - availableBookHeight - GAP));
        }
    }
}
