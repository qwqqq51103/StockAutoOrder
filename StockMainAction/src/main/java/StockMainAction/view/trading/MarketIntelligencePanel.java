package StockMainAction.view.trading;

import StockMainAction.application.intelligence.PlayerPublicTransitionCursor;
import StockMainAction.application.intelligence.PlayerPublicTransitionHistoryView;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.model.intelligence.activity.ParticipantActivityView;
import StockMainAction.view.formal.MarketIntelligencePresentationModel;
import StockMainAction.view.formal.MarketIntelligencePresentationModel.ActivityCard;
import StockMainAction.view.formal.MarketIntelligencePresentationModel.EvidenceItem;
import StockMainAction.view.formal.MarketIntelligencePresentationModel.MarketOverview;
import StockMainAction.view.formal.MarketIntelligencePresentationTimeline;
import StockMainAction.view.formal.MarketIntelligencePresentationTimeline.TimelineItem;
import StockMainAction.view.formal.MarketIntelligencePresentationModel.Semantic;
import StockMainAction.view.formal.MarketIntelligencePresentationModel.StatusTile;
import StockMainAction.view.ui.UiPresentationSupport;
import StockMainAction.view.ui.UiTokens;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.KeyboardFocusManager;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.AdjustmentEvent;
import java.awt.event.AdjustmentListener;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseWheelListener;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.BoundedRangeModel;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JScrollBar;
import javax.swing.Scrollable;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.JViewport;

/** Player-facing rendering of the detached public market intelligence view. */
public final class MarketIntelligencePanel extends JPanel {
    private static final int STATUS_TILE_SLOTS = 8;
    private static final int ACTIVITY_SLOTS = MarketIntelligencePresentationModel.PRIMARY_ACTIVITY_LIMIT;
    private static final int RECENT_CHANGE_SLOTS = MarketIntelligencePresentationModel.RECENT_CHANGE_LIMIT;
    private static final int HISTORY_SLOTS = MarketIntelligencePresentationTimeline.HISTORY_LIMIT;
    private static final int OVERVIEW_HEIGHT = 69;
    private static final int STATUS_TILE_HEIGHT = 72;
    private static final int ACTIVITY_SLOT_HEIGHT = 148;
    private static final int RECENT_CHANGE_SLOT_HEIGHT = 26;

    private final IntelligenceContentPanel content = new IntelligenceContentPanel();
    private final JScrollPane scroll = new JScrollPane(content);
    private final JScrollBar verticalScrollBar = scroll.getVerticalScrollBar();
    private final JLabel title = new JLabel("市場情報", SwingConstants.LEFT);
    private final JLabel subtitle = new JLabel(
            "根據公開市場資料整理，提供線索但不代表未來價格保證。", SwingConstants.LEFT);
    private final JPanel overviewBody = new JPanel(new BorderLayout(UiTokens.SPACE_3, 0));
    private final JLabel overviewIcon = new JLabel("…", SwingConstants.CENTER);
    private final JLabel overviewHeadline = new JLabel();
    private final JLabel overviewDetail = new JLabel();
    private final JPanel statusBody = new JPanel(new BorderLayout(0, UiTokens.SPACE_1));
    private final JPanel statusGrid = new JPanel();
    private final JLabel warmupLabel = new JLabel("", SwingConstants.LEFT);
    private final JPanel activityBody = new JPanel();
    private final JPanel recentBody = new JPanel();
    private final JPanel historyBody = new JPanel();
    private final JLabel historyIncompleteLabel = new JLabel("", SwingConstants.LEFT);
    private final StatusTileSlot[] statusSlots = new StatusTileSlot[STATUS_TILE_SLOTS];
    private final ActivitySlot[] activitySlots = new ActivitySlot[ACTIVITY_SLOTS];
    private final RecentChangeSlot[] recentChangeSlots =
            new RecentChangeSlot[RECENT_CHANGE_SLOTS];
    private final RecentChangeSlot[] historySlots = new RecentChangeSlot[HISTORY_SLOTS];
    private final JPanel overviewSection;
    private final JPanel statusSection;
    private final JPanel activitySection;
    private final JPanel recentSection;
    private final JPanel historySection;
    private MarketIntelligencePresentationModel latest;
    private PublicMarketIntelligenceView marketSource;
    private ParticipantActivityView activitySource;
    private final MarketIntelligencePresentationTimeline presentationTimeline =
            new MarketIntelligencePresentationTimeline();
    private MarketIntelligencePresentationTimeline.Snapshot timelineSnapshot =
            presentationTimeline.snapshot();
    private boolean timelineBound;
    private TradingDesktopLayoutPolicy.Mode responsiveMode = TradingDesktopLayoutPolicy.Mode.FULL;
    private TradingDesktopLayoutTrace layoutTrace;
    private Rectangle lastViewportBounds = new Rectangle();
    private Point lastViewPosition = new Point();
    private Dimension lastViewportExtent = new Dimension();
    private Dimension lastViewSize = new Dimension();
    private boolean viewportBaselineReady;
    private final AdjustmentListener scrollbarAdjustmentListener =
            this::observeScrollbarAdjustment;
    private final PropertyChangeListener scrollbarModelListener =
            this::observeScrollbarModelChange;
    private final PropertyChangeListener focusOwnerListener =
            event -> observeFocusOwnerChange("focusOwner", event);
    private final PropertyChangeListener permanentFocusOwnerListener =
            event -> observeFocusOwnerChange("permanentFocusOwner", event);
    private boolean traceListenersInstalled;
    private boolean scrollbarBaselineReady;
    private int lastScrollbarValue;
    private boolean lastScrollbarAdjusting;
    private boolean lastScrollbarAtTop;
    private long userNavigationGeneration;
    private int explicitUserNavigationY = -1;
    private long refreshGeneration;
    private long anchorContinuationSchedules;
    private RefreshAnchor pendingRefreshAnchor;
    private boolean anchorContinuationQueued;
    private boolean disposed;
    private final List<Component> userNavigationComponents = new ArrayList<>();
    private final MouseWheelListener userMouseWheelListener =
            event -> noteUserNavigation();
    private final KeyListener userKeyListener = new KeyListener() {
        @Override public void keyTyped(KeyEvent event) {
            // Scrolling is observed on keyPressed; text input is not navigation.
        }

        @Override public void keyPressed(KeyEvent event) {
            if (isScrollKey(event.getKeyCode())) noteUserNavigation();
        }

        @Override public void keyReleased(KeyEvent event) {
            // No state is retained for key releases.
        }
    };
    private final MouseListener userScrollBarMouseListener = new MouseAdapter() {
        @Override public void mousePressed(MouseEvent event) {
            noteUserNavigation();
        }
    };

    public MarketIntelligencePanel() {
        setName("market-intelligence-panel");
        setLayout(new BorderLayout(UiTokens.SPACE_2, UiTokens.SPACE_2));
        setMinimumSize(new Dimension(0, 0));
        setPreferredSize(new Dimension(0, 0));
        title.setName("market-intelligence-title");
        title.setFont(UiTokens.SECTION_FONT);
        subtitle.setName("market-intelligence-disclaimer");
        subtitle.setFont(UiTokens.BODY_FONT);
        JPanel header = new JPanel(new BorderLayout(0, 2));
        header.setOpaque(false);
        header.add(title, BorderLayout.NORTH);
        header.add(subtitle, BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);

        content.setName("market-intelligence-content");
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBorder(BorderFactory.createEmptyBorder(2, 2, 8, 2));
        content.setMinimumSize(new Dimension(0, 0));
        content.setAlignmentX(LEFT_ALIGNMENT);

        configureOverview();
        configureStatus();
        configureActivities();
        configureRecentChanges();
        configureHistoryChanges();
        overviewSection = section("市場概況", overviewBody);
        statusSection = section("市場狀態", statusBody);
        activitySection = section("值得注意的活動", activityBody);
        recentSection = section("最近變化", recentBody);
        historySection = section("近期紀錄", historyBody);
        content.add(overviewSection);
        content.add(Box.createVerticalStrut(UiTokens.SPACE_2));
        content.add(statusSection);
        content.add(Box.createVerticalStrut(UiTokens.SPACE_2));
        content.add(activitySection);
        content.add(Box.createVerticalStrut(UiTokens.SPACE_2));
        content.add(recentSection);
        content.add(Box.createVerticalStrut(UiTokens.SPACE_2));
        content.add(historySection);

        scroll.setName("market-intelligence-scroll");
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        verticalScrollBar.setUnitIncrement(16);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        // The scroll viewport owns dynamic intelligence height.  Keep that
        // height from becoming the preferred size of the outer detail split.
        scroll.setMinimumSize(new Dimension(0, 0));
        scroll.setPreferredSize(new Dimension(0, 0));
        scroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
        add(scroll, BorderLayout.CENTER);
        scroll.getViewport().addChangeListener(event -> observeViewportChange());
        installUserNavigationListeners();
        rememberViewportState();
        render(null);
    }

    public void apply(PublicMarketIntelligenceView market, ParticipantActivityView activities) {
        RefreshAnchor anchor = beginOrdinaryRefresh();
        try {
            marketSource = market;
            activitySource = activities;
            timelineBound = false;
            timelineSnapshot = presentationTimeline.clear();
            latest = market == null || activities == null ? null
                    : MarketIntelligencePresentationModel.from(
                            market, activities, presentationMode());
            render(latest);
        } finally {
            finishOrdinaryRefresh(anchor);
        }
    }

    /** Applies one generation-bound workspace and its retained journal batch. */
    public void apply(
            PublicMarketIntelligenceView market,
            ParticipantActivityView activities,
            PlayerPublicTransitionHistoryView history,
            long generation,
            boolean marketIntelligenceTabSelected) {
        RefreshAnchor anchor = beginOrdinaryRefresh();
        try {
            marketSource = market;
            activitySource = activities;
            timelineBound = true;
            timelineSnapshot = presentationTimeline.ingest(
                    generation, market, activities, history, marketIntelligenceTabSelected);
            latest = market == null || activities == null ? null
                    : MarketIntelligencePresentationModel.from(
                            market, activities, presentationMode());
            render(latest);
        } finally {
            finishOrdinaryRefresh(anchor);
        }
    }

    public void setResponsiveMode(TradingDesktopLayoutPolicy.Mode mode) {
        TradingDesktopLayoutPolicy.Mode next = mode == null
                ? TradingDesktopLayoutPolicy.Mode.FULL : mode;
        if (responsiveMode == next) return;
        cancelPendingRefreshAnchor();
        responsiveMode = next;
        if (marketSource != null && activitySource != null) {
            latest = MarketIntelligencePresentationModel.from(
                    marketSource, activitySource, presentationMode());
        }
        render(latest);
    }

    public void clear() {
        cancelPendingRefreshAnchor();
        latest = null;
        marketSource = null;
        activitySource = null;
        timelineBound = false;
        timelineSnapshot = presentationTimeline.clear();
        render(null);
    }

    /** Clears visual state and parks all timeline state at a new generation. */
    public void resetForGeneration(long generation) {
        cancelPendingRefreshAnchor();
        latest = null;
        marketSource = null;
        activitySource = null;
        timelineBound = true;
        timelineSnapshot = presentationTimeline.resetForGeneration(generation);
        render(null);
    }

    /** Acknowledges the currently visible journal batch only. */
    public void acknowledge() {
        if (!timelineBound) return;
        timelineSnapshot = presentationTimeline.acknowledge();
        render(latest);
    }

    void setTabSelected(boolean selected) {
        if (!timelineBound) return;
        timelineSnapshot = presentationTimeline.setTabSelected(selected);
        render(latest);
    }

    PlayerPublicTransitionCursor presentationCursor() {
        return presentationTimeline.cursor();
    }

    int unreadCount() {
        return timelineSnapshot.unreadCount();
    }

    MarketIntelligencePresentationTimeline.Snapshot timelineSnapshot() {
        return timelineSnapshot;
    }

    public void applyPalette() {
        cancelPendingRefreshAnchor();
        render(latest);
    }

    /** Package-private evidence seam for presentation tests. */
    MarketIntelligencePresentationModel presentation() {
        return latest;
    }

    /** Package-private evidence seam for native-smoke and UI tests. */
    int primaryActivityCount() {
        return latest == null ? 0 : latest.primaryActivities().size();
    }

    int statusTileCount() {
        return latest == null ? 0 : latest.statusTiles().size();
    }

    int recentChangeCount() {
        return timelineBound ? timelineSnapshot.recent().size()
                : latest == null ? 0 : latest.recentChanges().size();
    }

    void setLayoutTrace(TradingDesktopLayoutTrace trace) {
        disposeTraceListeners();
        layoutTrace = trace;
        rememberViewportState();
        if (trace != null && trace.enabled()) installTraceListeners();
    }

    void disposeTraceListeners() {
        if (!traceListenersInstalled) return;
        verticalScrollBar.removeAdjustmentListener(scrollbarAdjustmentListener);
        verticalScrollBar.removePropertyChangeListener("model", scrollbarModelListener);
        KeyboardFocusManager focusManager =
                KeyboardFocusManager.getCurrentKeyboardFocusManager();
        focusManager.removePropertyChangeListener("focusOwner", focusOwnerListener);
        focusManager.removePropertyChangeListener(
                "permanentFocusOwner", permanentFocusOwnerListener);
        traceListenersInstalled = false;
        scrollbarBaselineReady = false;
    }

    void dispose() {
        if (disposed) return;
        disposed = true;
        cancelPendingRefreshAnchor();
        disposeTraceListeners();
        for (Component component : userNavigationComponents) {
            component.removeMouseWheelListener(userMouseWheelListener);
            component.removeKeyListener(userKeyListener);
        }
        userNavigationComponents.clear();
        verticalScrollBar.removeMouseListener(userScrollBarMouseListener);
    }

    /** Package-private seam for explicit player navigation and deterministic tests. */
    void noteExplicitUserNavigation() {
        noteUserNavigation();
        explicitUserNavigationY = currentViewY();
    }

    /** Package-private seam for the synthetic native-relocation fixture. */
    void completePendingRefreshAnchorForTest() {
        if (pendingRefreshAnchor != null) {
            completeOrdinaryRefreshAnchor(pendingRefreshAnchor);
        }
    }

    boolean hasPendingRefreshAnchorForTest() {
        return pendingRefreshAnchor != null || anchorContinuationQueued;
    }

    long anchorContinuationSchedulesForTest() {
        return anchorContinuationSchedules;
    }

    void cancelPendingRefreshAnchor() {
        if (pendingRefreshAnchor != null) {
            traceAnchor(TradingDesktopLayoutTrace.EventType.REFRESH_SCROLL_ANCHOR_STALE_SKIPPED,
                    pendingRefreshAnchor, currentViewY(), currentViewY(), maxScrollableY(),
                    "refresh anchor cancelled by semantic navigation boundary");
        }
        refreshGeneration++;
        pendingRefreshAnchor = null;
    }

    JScrollPane scrollPane() {
        return scroll;
    }

    TradingDesktopLayoutTrace.ContentSnapshot layoutTraceContent() {
        long sourceTick = latest != null ? latest.sourceTick()
                : marketSource != null ? marketSource.sourceTick()
                : activitySource != null ? activitySource.sourceTick() : 0L;
        return new TradingDesktopLayoutTrace.ContentSnapshot(
                sourceTick,
                marketSource == null ? 0 : marketSource.currentSignals().size(),
                marketSource == null ? 0 : marketSource.recentTransitions().size(),
                activitySource == null ? 0 : activitySource.currentActivities().size(),
                activitySource == null ? 0 : activitySource.recentTransitions().size(),
                primaryActivityCount(),
                recentChangeCount(),
                latest != null && latest.warmingUp(),
                latest != null && latest.overview().conflict());
    }

    TradingDesktopLayoutPolicy.Mode responsiveMode() {
        return responsiveMode;
    }

    /** Package-private evidence seam for raw-text and leak audits. */
    String renderedText() {
        return latest == null ? "" : latest.renderedText();
    }

    private MarketIntelligencePresentationModel.DisplayMode presentationMode() {
        return switch (responsiveMode) {
            case FULL -> MarketIntelligencePresentationModel.DisplayMode.FULL;
            case COMPACT -> MarketIntelligencePresentationModel.DisplayMode.COMPACT;
            case MINIMUM -> MarketIntelligencePresentationModel.DisplayMode.MINIMUM;
        };
    }

    private RefreshAnchor beginOrdinaryRefresh() {
        long nextRefreshGeneration = ++refreshGeneration;
        int capturedY = currentViewY();
        if (pendingRefreshAnchor != null
                && pendingRefreshAnchor.userNavigationGeneration()
                        == userNavigationGeneration) {
            // A queued continuation may have been overtaken by another tick.
            // Carry its original logical anchor forward instead of capturing
            // an unintended native relocation as the new anchor.
            capturedY = pendingRefreshAnchor.capturedY();
        }
        RefreshAnchor anchor = new RefreshAnchor(
                nextRefreshGeneration, userNavigationGeneration, capturedY);
        pendingRefreshAnchor = anchor;
        traceAnchor(TradingDesktopLayoutTrace.EventType.REFRESH_SCROLL_ANCHOR_CAPTURED,
                anchor, currentViewY(), capturedY, maxScrollableY(), "ordinary refresh began");
        return anchor;
    }

    private void finishOrdinaryRefresh(RefreshAnchor anchor) {
        if (anchor == null || disposed || anchor != pendingRefreshAnchor) return;
        if (anchorContinuationQueued) return;
        anchorContinuationQueued = true;
        anchorContinuationSchedules++;
        RefreshAnchor scheduledAnchor = anchor;
        // revalidate() schedules Swing's normal validation work.  This single
        // continuation is queued after the presentation mutation and is the
        // only production-owned point allowed to restore the logical anchor.
        SwingUtilities.invokeLater(() -> completeOrdinaryRefreshAnchor(scheduledAnchor));
    }

    private void completeOrdinaryRefreshAnchor(RefreshAnchor scheduledAnchor) {
        if (!SwingUtilities.isEventDispatchThread()) {
            return;
        }
        anchorContinuationQueued = false;
        if (scheduledAnchor == null || scheduledAnchor != pendingRefreshAnchor
                || scheduledAnchor.refreshGeneration() != refreshGeneration) {
            if (scheduledAnchor != null) {
                traceAnchor(TradingDesktopLayoutTrace.EventType.REFRESH_SCROLL_ANCHOR_STALE_SKIPPED,
                        scheduledAnchor, currentViewY(), currentViewY(), maxScrollableY(),
                        "queued restore no longer owns the latest refresh");
            }
            if (!disposed && pendingRefreshAnchor != null) {
                finishOrdinaryRefresh(pendingRefreshAnchor);
            }
            return;
        }
        pendingRefreshAnchor = null;
        if (disposed) return;

        int currentY = currentViewY();
        int maxY = maxScrollableY();
        if (scheduledAnchor.userNavigationGeneration() != userNavigationGeneration) {
            // A genuine player navigation supersedes this presentation refresh.
            // Do not validate/reflow first: a pending native validation can
            // clamp a legal user-selected position before the ownership gate
            // gets a chance to skip the restore.
            traceAnchor(TradingDesktopLayoutTrace.EventType.REFRESH_SCROLL_ANCHOR_SKIPPED_USER_NAVIGATION,
                    scheduledAnchor, currentY, scheduledAnchor.capturedY(), maxY,
                    "user navigation generation changed during refresh");
            if (explicitUserNavigationY >= 0) {
                int targetY = Math.min(Math.max(0, explicitUserNavigationY), maxY);
                if (currentY != targetY) {
                    Point current = scroll.getViewport().getViewPosition();
                    scroll.getViewport().setViewPosition(new Point(current.x, targetY));
                }
                explicitUserNavigationY = -1;
            }
            return;
        }

        // One explicit validation/settle pass makes the legality calculation
        // use the final view size/extent produced by this refresh transaction.
        revalidate();
        scroll.revalidate();
        content.revalidate();
        validate();
        scroll.validate();
        content.validate();

        currentY = currentViewY();
        maxY = maxScrollableY();

        int targetY = Math.min(Math.max(0, scheduledAnchor.capturedY()), maxY);
        if (targetY != scheduledAnchor.capturedY()) {
            traceAnchor(TradingDesktopLayoutTrace.EventType.REFRESH_SCROLL_ANCHOR_CLAMPED,
                    scheduledAnchor, currentY, targetY, maxY,
                    "captured anchor exceeds the new legal maximum");
        }
        traceAnchor(TradingDesktopLayoutTrace.EventType.REFRESH_SCROLL_ANCHOR_RESTORE_REQUESTED,
                scheduledAnchor, currentY, targetY, maxY,
                currentY == targetY ? "anchor already legal" : "restore logical Y anchor");
        if (currentY != targetY) {
            Point current = scroll.getViewport().getViewPosition();
            scroll.getViewport().setViewPosition(new Point(current.x, targetY));
        }
        traceAnchor(TradingDesktopLayoutTrace.EventType.REFRESH_SCROLL_ANCHOR_RESTORED,
                scheduledAnchor, currentViewY(), targetY, maxScrollableY(),
                "ordinary refresh owns no navigation beyond logical anchor restore");
    }

    private int currentViewY() {
        return Math.max(0, scroll.getViewport().getViewPosition().y);
    }

    private int maxScrollableY() {
        JViewport viewport = scroll.getViewport();
        return Math.max(0, viewport.getViewSize().height - viewport.getExtentSize().height);
    }

    private void traceAnchor(
            TradingDesktopLayoutTrace.EventType event,
            RefreshAnchor anchor,
            int currentY,
            int targetY,
            int maxY,
            String reason) {
        if (layoutTrace == null || !layoutTrace.enabled() || anchor == null) return;
        layoutTrace.marker(event,
                "refreshGeneration=" + anchor.refreshGeneration()
                        + " capturedY=" + anchor.capturedY()
                        + " currentY=" + currentY
                        + " targetY=" + targetY
                        + " maxY=" + maxY
                        + " userGenerationBefore="
                        + anchor.userNavigationGeneration()
                        + " userGenerationAfter=" + userNavigationGeneration
                        + " reason=" + reason,
                layoutTraceContent());
    }

    private void installUserNavigationListeners() {
        if (!userNavigationComponents.isEmpty()) return;
        registerUserNavigationComponent(this);
        verticalScrollBar.addMouseListener(userScrollBarMouseListener);
    }

    private void registerUserNavigationComponent(Component component) {
        component.addMouseWheelListener(userMouseWheelListener);
        component.addKeyListener(userKeyListener);
        userNavigationComponents.add(component);
        if (component instanceof java.awt.Container container) {
            for (Component child : container.getComponents()) {
                registerUserNavigationComponent(child);
            }
        }
    }

    private void noteUserNavigation() {
        if (!disposed) userNavigationGeneration++;
    }

    private static boolean isScrollKey(int keyCode) {
        return keyCode == KeyEvent.VK_UP
                || keyCode == KeyEvent.VK_DOWN
                || keyCode == KeyEvent.VK_PAGE_UP
                || keyCode == KeyEvent.VK_PAGE_DOWN
                || keyCode == KeyEvent.VK_HOME
                || keyCode == KeyEvent.VK_END
                || keyCode == KeyEvent.VK_SPACE
                || keyCode == KeyEvent.VK_KP_UP
                || keyCode == KeyEvent.VK_KP_DOWN;
    }

    private record RefreshAnchor(
            long refreshGeneration,
            long userNavigationGeneration,
            int capturedY) {
    }

    private void render(MarketIntelligencePresentationModel model) {
        traceRender(TradingDesktopLayoutTrace.EventType.MARKET_INTELLIGENCE_RENDER_BEFORE,
                "about to update stable public intelligence component tree");
        updateStablePresentation(model);
        content.revalidate();
        content.repaint();
        UiTokens.Palette palette = UiTokens.currentPalette();
        UiPresentationSupport.applyTree(this, palette);
        setBackground(palette.panel());
        content.setBackground(palette.panel());
        scroll.setBackground(palette.surface());
        if (model != null) applySemanticColors(model, palette);
        traceRender(TradingDesktopLayoutTrace.EventType.MARKET_INTELLIGENCE_RENDER_AFTER,
                "stable component tree updated; revalidate and repaint requested");
    }

    private void traceRender(TradingDesktopLayoutTrace.EventType event, String detail) {
        if (layoutTrace != null && layoutTrace.enabled()) {
            layoutTrace.marker(event, detail, layoutTraceContent());
        }
    }

    private void observeViewportChange() {
        JViewport viewport = scroll.getViewport();
        Rectangle bounds = new Rectangle(viewport.getBounds());
        Point position = new Point(viewport.getViewPosition());
        Dimension extent = new Dimension(viewport.getExtentSize());
        Dimension viewSize = new Dimension(viewport.getViewSize());
        if (!viewportBaselineReady) {
            lastViewportBounds = bounds;
            lastViewPosition = position;
            lastViewportExtent = extent;
            lastViewSize = viewSize;
            viewportBaselineReady = true;
            return;
        }
        boolean boundsChanged = !lastViewportBounds.equals(bounds)
                || !lastViewportExtent.equals(extent)
                || !lastViewSize.equals(viewSize);
        boolean positionChanged = !lastViewPosition.equals(position);
        if (layoutTrace != null && layoutTrace.enabled()) {
            if (boundsChanged) {
                layoutTrace.marker(TradingDesktopLayoutTrace.EventType.VIEWPORT_CHANGED,
                        "JViewport bounds/extent/viewSize changed", layoutTraceContent());
            }
            if (positionChanged) {
                layoutTrace.marker(TradingDesktopLayoutTrace.EventType.VIEW_POSITION_CHANGED,
                        "JViewport.viewPosition changed from " + lastViewPosition
                                + " to " + position, layoutTraceContent());
            }
        }
        lastViewportBounds = bounds;
        lastViewPosition = position;
        lastViewportExtent = extent;
        lastViewSize = viewSize;
    }

    private void installTraceListeners() {
        if (traceListenersInstalled) return;
        lastScrollbarValue = verticalScrollBar.getValue();
        lastScrollbarAdjusting = verticalScrollBar.getValueIsAdjusting();
        lastScrollbarAtTop = lastScrollbarValue == verticalScrollBar.getMinimum();
        scrollbarBaselineReady = true;
        verticalScrollBar.addAdjustmentListener(scrollbarAdjustmentListener);
        verticalScrollBar.addPropertyChangeListener("model", scrollbarModelListener);
        KeyboardFocusManager focusManager =
                KeyboardFocusManager.getCurrentKeyboardFocusManager();
        focusManager.addPropertyChangeListener("focusOwner", focusOwnerListener);
        focusManager.addPropertyChangeListener(
                "permanentFocusOwner", permanentFocusOwnerListener);
        traceListenersInstalled = true;
    }

    private void observeScrollbarAdjustment(AdjustmentEvent event) {
        if (!traceListenersInstalled || layoutTrace == null || !layoutTrace.enabled()) return;
        BoundedRangeModel model = verticalScrollBar.getModel();
        int value = event.getValue();
        int oldValue = scrollbarBaselineReady ? lastScrollbarValue : value;
        boolean adjusting = event.getValueIsAdjusting();
        Point before = new Point(lastViewPosition);
        Point after = new Point(scroll.getViewport().getViewPosition());
        String detail = scrollbarDetail(oldValue, value, model, adjusting, before, after);
        if (!scrollbarBaselineReady || oldValue != value) {
            layoutTrace.marker(TradingDesktopLayoutTrace.EventType.SCROLLBAR_VALUE_CHANGED,
                    detail, layoutTraceContent());
        }
        if (!scrollbarBaselineReady || lastScrollbarAdjusting != adjusting) {
            layoutTrace.marker(adjusting
                    ? TradingDesktopLayoutTrace.EventType.SCROLLBAR_ADJUSTING_STARTED
                    : TradingDesktopLayoutTrace.EventType.SCROLLBAR_ADJUSTING_ENDED,
                    detail, layoutTraceContent());
        }
        boolean atTop = value == model.getMinimum();
        if ((!scrollbarBaselineReady || !lastScrollbarAtTop) && atTop) {
            layoutTrace.marker(TradingDesktopLayoutTrace.EventType.SCROLLBAR_REACHED_TOP,
                    detail, layoutTraceContent());
        }
        lastScrollbarValue = value;
        lastScrollbarAdjusting = adjusting;
        lastScrollbarAtTop = atTop;
        scrollbarBaselineReady = true;
    }

    private void observeScrollbarModelChange(PropertyChangeEvent event) {
        if (!traceListenersInstalled || layoutTrace == null || !layoutTrace.enabled()) return;
        BoundedRangeModel current = verticalScrollBar.getModel();
        layoutTrace.marker(TradingDesktopLayoutTrace.EventType.SCROLLBAR_MODEL_CHANGED,
                "oldModel=" + rangeModel(event.getOldValue())
                        + " newModel=" + rangeModel(event.getNewValue())
                        + " current=" + rangeModel(current)
                        + " viewPosition=" + point(scroll.getViewport().getViewPosition()),
                layoutTraceContent());
        lastScrollbarValue = verticalScrollBar.getValue();
        lastScrollbarAdjusting = verticalScrollBar.getValueIsAdjusting();
        lastScrollbarAtTop = lastScrollbarValue == verticalScrollBar.getMinimum();
        scrollbarBaselineReady = true;
    }

    private void observeFocusOwnerChange(String property, PropertyChangeEvent event) {
        if (!traceListenersInstalled || layoutTrace == null || !layoutTrace.enabled()) return;
        layoutTrace.marker(TradingDesktopLayoutTrace.EventType.FOCUS_OWNER_CHANGED,
                "property=" + property
                        + " oldOwner=" + focusComponent(event.getOldValue())
                        + " newOwner=" + focusComponent(event.getNewValue()),
                layoutTraceContent());
    }

    private String scrollbarDetail(
            int oldValue, int newValue, BoundedRangeModel model, boolean adjusting,
            Point before, Point after) {
        return "oldValue=" + oldValue
                + " newValue=" + newValue
                + " minimum=" + model.getMinimum()
                + " maximum=" + model.getMaximum()
                + " extent=" + model.getExtent()
                + " adjusting=" + adjusting
                + " viewPositionBefore=" + point(before)
                + " viewPositionAfter=" + point(after);
    }

    private static String rangeModel(Object value) {
        if (!(value instanceof BoundedRangeModel model)) return "null";
        return "{" + model.getClass().getSimpleName()
                + ",value=" + model.getValue()
                + ",minimum=" + model.getMinimum()
                + ",maximum=" + model.getMaximum()
                + ",extent=" + model.getExtent()
                + ",adjusting=" + model.getValueIsAdjusting() + "}";
    }

    private static String point(Point value) {
        return value == null ? "null" : value.x + "," + value.y;
    }

    private static String focusComponent(Object value) {
        if (!(value instanceof Component component)) return "null";
        StringBuilder path = new StringBuilder();
        Component current = component;
        int depth = 0;
        while (current != null && depth++ < 8) {
            if (path.length() > 0) path.append(" <- ");
            path.append(current.getClass().getSimpleName());
            String name = current.getName();
            if (name != null && !name.isBlank()) {
                path.append('#').append(name.replaceAll("\\s+", "_"));
            }
            current = current.getParent();
        }
        return path.toString();
    }

    private void rememberViewportState() {
        if (scroll == null) return;
        JViewport viewport = scroll.getViewport();
        lastViewportBounds = new Rectangle(viewport.getBounds());
        lastViewPosition = new Point(viewport.getViewPosition());
        lastViewportExtent = new Dimension(viewport.getExtentSize());
        lastViewSize = new Dimension(viewport.getViewSize());
        viewportBaselineReady = true;
    }

    private void configureOverview() {
        overviewBody.setName("market-intelligence-overview");
        overviewBody.setOpaque(false);
        overviewBody.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTokens.currentPalette().border()),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));
        overviewBody.setMinimumSize(new Dimension(0, OVERVIEW_HEIGHT));
        overviewBody.setPreferredSize(new Dimension(0, OVERVIEW_HEIGHT));
        overviewBody.setMaximumSize(new Dimension(Integer.MAX_VALUE, OVERVIEW_HEIGHT));
        overviewIcon.setName("market-intelligence-overview-icon");
        overviewIcon.setFont(UiTokens.MARKET_VALUE_FONT);
        overviewIcon.setPreferredSize(new Dimension(34, 34));
        overviewHeadline.setName("market-intelligence-overview-headline");
        overviewHeadline.setFont(UiTokens.MARKET_VALUE_FONT.deriveFont(18f));
        overviewDetail.setName("market-intelligence-overview-detail");
        overviewDetail.setFont(UiTokens.BODY_FONT);
        JPanel copy = new JPanel(new BorderLayout(0, 2));
        copy.setOpaque(false);
        copy.add(overviewHeadline, BorderLayout.NORTH);
        copy.add(overviewDetail, BorderLayout.SOUTH);
        overviewBody.add(overviewIcon, BorderLayout.WEST);
        overviewBody.add(copy, BorderLayout.CENTER);
    }

    private void configureStatus() {
        statusGrid.setName("market-intelligence-status-grid");
        statusGrid.setOpaque(false);
        statusGrid.setLayout(new GridLayout(0, 4, UiTokens.SPACE_2, UiTokens.SPACE_2));
        for (int index = 0; index < statusSlots.length; index++) {
            statusSlots[index] = new StatusTileSlot(index);
            statusGrid.add(statusSlots[index]);
        }
        statusBody.setName("market-intelligence-status-body");
        statusBody.setOpaque(false);
        warmupLabel.setName("market-intelligence-warmup");
        warmupLabel.setFont(UiTokens.BODY_FONT);
        warmupLabel.setBorder(BorderFactory.createEmptyBorder(4, 2, 2, 2));
        warmupLabel.setMinimumSize(new Dimension(0, 26));
        warmupLabel.setPreferredSize(new Dimension(0, 26));
        warmupLabel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
        statusBody.add(statusGrid, BorderLayout.CENTER);
        statusBody.add(warmupLabel, BorderLayout.SOUTH);
    }

    private void configureActivities() {
        activityBody.setName("market-intelligence-activity-body");
        activityBody.setOpaque(false);
        configureActivityLayout();
        for (int index = 0; index < activitySlots.length; index++) {
            activitySlots[index] = new ActivitySlot(index);
            activityBody.add(activitySlots[index]);
        }
    }

    private void configureRecentChanges() {
        recentBody.setName("market-intelligence-recent-body");
        recentBody.setOpaque(false);
        recentBody.setLayout(new BoxLayout(recentBody, BoxLayout.Y_AXIS));
        for (int index = 0; index < recentChangeSlots.length; index++) {
            recentChangeSlots[index] = new RecentChangeSlot(index);
            recentBody.add(recentChangeSlots[index]);
        }
    }

    private void configureHistoryChanges() {
        historyBody.setName("market-intelligence-history-body");
        historyBody.setOpaque(false);
        historyBody.setLayout(new BorderLayout(0, 4));
        historyIncompleteLabel.setName("market-intelligence-history-incomplete");
        historyIncompleteLabel.setFont(UiTokens.BODY_FONT);
        historyIncompleteLabel.setForeground(UiTokens.WARNING);
        fixedHeight(historyIncompleteLabel, 24);
        JPanel rows = new JPanel();
        rows.setName("market-intelligence-history-rows");
        rows.setOpaque(false);
        rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
        for (int index = 0; index < historySlots.length; index++) {
            historySlots[index] = new RecentChangeSlot(index);
            rows.add(historySlots[index]);
        }
        historyBody.add(rows, BorderLayout.CENTER);
        historyBody.add(historyIncompleteLabel, BorderLayout.SOUTH);
    }

    private void configureActivityLayout() {
        activityBody.setLayout(new GridLayout(0,
                responsiveMode == TradingDesktopLayoutPolicy.Mode.FULL ? 2 : 1,
                UiTokens.SPACE_2, UiTokens.SPACE_2));
    }

    private void updateStablePresentation(MarketIntelligencePresentationModel model) {
        updateSectionBorders();
        if (model == null) {
            updateOverview(null);
            for (StatusTileSlot slot : statusSlots) slot.update(null, responsiveMode);
            warmupLabel.setText("市場情報載入中…");
            for (int index = 0; index < activitySlots.length; index++) {
                activitySlots[index].update(null, index == 0 ? "市場情報載入中…" : "",
                        evidenceLimit());
            }
            for (int index = 0; index < recentChangeSlots.length; index++) {
                recentChangeSlots[index].update(index == 0 ? "目前沒有新的公開訊號變化" : "");
            }
            clearHistoryPresentation();
            return;
        }

        updateOverview(model.overview());
        List<StatusTile> tiles = model.statusTiles();
        for (int index = 0; index < statusSlots.length; index++) {
            statusSlots[index].update(index < tiles.size() ? tiles.get(index) : null, responsiveMode);
        }
        warmupLabel.setText(model.warmingUp()
                ? "正在觀察市場…　需要更多成交資料才能形成市場判斷。" : "");

        List<ActivityCard> activities = model.primaryActivities();
        for (int index = 0; index < activitySlots.length; index++) {
            activitySlots[index].update(index < activities.size() ? activities.get(index) : null,
                    index == 0 ? model.activityEmptyMessage() : "", evidenceLimit());
        }

        if (timelineBound) {
            List<TimelineItem> recent = timelineSnapshot.recent();
            for (int index = 0; index < recentChangeSlots.length; index++) {
                recentChangeSlots[index].update(index < recent.size() ? recent.get(index) : null,
                        "market-timeline-recent-change");
            }
            List<TimelineItem> history = timelineSnapshot.history();
            for (int index = 0; index < historySlots.length; index++) {
                historySlots[index].update(index < history.size() ? history.get(index) : null,
                        "market-timeline-history-change");
            }
            historyIncompleteLabel.setText(timelineSnapshot.historyComplete()
                    ? ""
                    : "部分較早的公開紀錄已超出保留範圍，無法完整回溯。" );
        } else {
            List<MarketIntelligencePresentationModel.ChangeRow> changes = model.recentChanges();
            for (int index = 0; index < recentChangeSlots.length; index++) {
                String text = index < changes.size() ? changes.get(index).text()
                        : index == 0 ? "目前沒有新的公開訊號變化" : "";
                recentChangeSlots[index].update(text);
            }
            clearHistoryPresentation();
        }
    }

    private void clearHistoryPresentation() {
        for (RecentChangeSlot slot : historySlots) slot.update(null, "");
        historyIncompleteLabel.setText("");
    }

    private void updateOverview(MarketOverview overview) {
        if (overview == null) {
            overviewIcon.setText("…");
            overviewHeadline.setText("市場情報載入中…");
            overviewDetail.setText("等待公開市場資料。");
            overviewIcon.putClientProperty("market-intelligence-semantic", Semantic.NEUTRAL);
            overviewHeadline.putClientProperty("market-intelligence-semantic", Semantic.NEUTRAL);
        } else {
            overviewIcon.setText(overviewIcon(overview));
            overviewHeadline.setText(overview.headline());
            overviewDetail.setText(overview.detail());
            overviewIcon.putClientProperty("market-intelligence-semantic", overview.semantic());
            overviewHeadline.putClientProperty("market-intelligence-semantic", overview.semantic());
        }
    }

    private int evidenceLimit() {
        return switch (responsiveMode) {
            case FULL -> 4;
            case COMPACT -> 3;
            case MINIMUM -> 2;
        };
    }

    private void updateSectionBorders() {
        UiTokens.Palette palette = UiTokens.currentPalette();
        for (JPanel section : List.of(
                overviewSection, statusSection, activitySection, recentSection, historySection)) {
            section.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(palette.border()),
                    BorderFactory.createEmptyBorder(8, 8, 8, 8)));
        }
        overviewBody.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(palette.border()),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));
    }

    private static void fixedHeight(JComponent component, int height) {
        component.setMinimumSize(new Dimension(0, height));
        component.setPreferredSize(new Dimension(0, height));
        component.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
    }

    private static final class IntelligenceContentPanel extends JPanel implements Scrollable {
        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(
                Rectangle visibleRect, int orientation, int direction) {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(
                Rectangle visibleRect, int orientation, int direction) {
            return orientation == SwingConstants.VERTICAL
                    ? Math.max(visibleRect.height - 16, 16)
                    : Math.max(visibleRect.width - 16, 16);
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    private static final class StatusTileSlot extends JPanel {
        private final int index;
        private final JLabel icon = new JLabel();
        private final JLabel label = new JLabel();
        private final JLabel value = new JLabel();
        private final JLabel detail = new JLabel();

        private StatusTileSlot(int index) {
            super(new BorderLayout(6, 2));
            this.index = index;
            setName("market-status-tile-slot-" + index);
            setOpaque(false);
            JPanel heading = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 0));
            heading.setOpaque(false);
            icon.setFont(UiTokens.BODY_BOLD_FONT);
            label.setFont(UiTokens.BODY_BOLD_FONT);
            heading.add(icon);
            heading.add(label);
            add(heading, BorderLayout.NORTH);
            value.setName("market-status-value-slot-" + index);
            value.setFont(UiTokens.BODY_BOLD_FONT);
            add(value, BorderLayout.CENTER);
            detail.setFont(UiTokens.BODY_FONT.deriveFont(11f));
            add(detail, BorderLayout.SOUTH);
            fixedHeight(this, STATUS_TILE_HEIGHT);
        }

        private void update(StatusTile tile, TradingDesktopLayoutPolicy.Mode mode) {
            UiTokens.Palette palette = UiTokens.currentPalette();
            boolean minimum = mode == TradingDesktopLayoutPolicy.Mode.MINIMUM;
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(palette.border()),
                    BorderFactory.createEmptyBorder(minimum ? 5 : 7, 8, minimum ? 5 : 7, 8)));
            if (tile == null) {
                setName("market-status-tile-slot-" + index);
                icon.setText("•");
                label.setText("待觀察");
                value.setText("待觀察");
                detail.setText("等待更多公開資料");
                icon.putClientProperty("market-intelligence-semantic", Semantic.NEUTRAL);
                value.putClientProperty("market-intelligence-semantic", Semantic.NEUTRAL);
            } else {
                setName("market-status-tile-" + tile.label());
                icon.setText(tile.icon());
                label.setText(tile.label());
                value.setText(tile.value());
                detail.setText(tile.detail());
                icon.putClientProperty("market-intelligence-semantic", tile.semantic());
                value.putClientProperty("market-intelligence-semantic", tile.semantic());
            }
            detail.setForeground(palette.mutedText());
        }
    }

    private static final class ActivitySlot extends JPanel {
        private final JPanel card = new JPanel(new BorderLayout(6, 3));
        private final JLabel icon = new JLabel();
        private final JLabel title = new JLabel();
        private final JLabel direction = new JLabel();
        private final JLabel segments = new JLabel();
        private final JTextArea summary = new JTextArea();
        private final JLabel footer = new JLabel();
        private final JLabel[] evidenceLabels = new JLabel[4];
        private final JLabel moreEvidence = new JLabel();

        private ActivitySlot(int index) {
            super();
            setName("market-activity-slot-" + index);
            setLayout(new BorderLayout());
            setOpaque(false);

            card.setName("market-activity-card");
            card.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(UiTokens.currentPalette().border()),
                    BorderFactory.createEmptyBorder(9, 10, 9, 10)));
            JPanel heading = new JPanel(new BorderLayout(6, 0));
            heading.setOpaque(false);
            JPanel titleLine = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 0));
            titleLine.setOpaque(false);
            icon.setFont(UiTokens.BODY_BOLD_FONT);
            title.setFont(UiTokens.BODY_BOLD_FONT);
            titleLine.add(icon);
            titleLine.add(title);
            heading.add(titleLine, BorderLayout.CENTER);
            direction.setFont(UiTokens.BODY_BOLD_FONT);
            heading.add(direction, BorderLayout.EAST);
            card.add(heading, BorderLayout.NORTH);

            JPanel body = new JPanel();
            body.setOpaque(false);
            body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
            JPanel strength = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 0));
            strength.setOpaque(false);
            JLabel strengthTitle = new JLabel("活動強度");
            strengthTitle.setFont(UiTokens.BODY_FONT);
            segments.setName("market-activity-strength");
            segments.setToolTipText("活動跡象強度，不代表勝率或買賣建議");
            segments.setFont(UiTokens.BODY_BOLD_FONT);
            strength.add(strengthTitle);
            strength.add(segments);
            body.add(strength);

            summary.setName("market-activity-summary");
            summary.setEditable(false);
            summary.setFocusable(false);
            summary.setLineWrap(true);
            summary.setWrapStyleWord(true);
            summary.setOpaque(false);
            summary.setBorder(BorderFactory.createEmptyBorder(4, 0, 4, 0));
            fixedHeight(summary, 42);
            body.add(summary);

            JPanel chips = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 2));
            chips.setOpaque(false);
            fixedHeight(chips, 28);
            for (int indexOfChip = 0; indexOfChip < evidenceLabels.length; indexOfChip++) {
                JLabel evidence = new JLabel();
                evidenceLabels[indexOfChip] = evidence;
                chips.add(evidence);
            }
            chips.add(moreEvidence);
            body.add(chips);
            card.add(body, BorderLayout.CENTER);

            footer.setName("market-activity-attribution");
            footer.setFont(UiTokens.BODY_FONT.deriveFont(11f));
            card.add(footer, BorderLayout.SOUTH);
            // Keep one stable child tree for the entire lifetime of a slot.
            // Switching CardLayout cards or changing child visibility during a
            // refresh can make Swing relocate a JViewport in a small window.
            add(card, BorderLayout.CENTER);
            // Keep the existing slot height while leaving enough inner space
            // for the fixed summary and evidence rows without clipping them.
            fixedHeight(this, ACTIVITY_SLOT_HEIGHT);
        }

        private void update(ActivityCard model, String emptyText, int evidenceLimit) {
            UiTokens.Palette palette = UiTokens.currentPalette();
            if (model == null) {
                icon.setText("");
                title.setText("");
                direction.setText("");
                direction.putClientProperty("market-intelligence-uncertain", Boolean.FALSE);
                segments.setText("");
                summary.setText(emptyText == null ? "" : emptyText);
                footer.setText("");
                clearEvidence();
                return;
            }
            card.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(palette.border()),
                    BorderFactory.createEmptyBorder(9, 10, 9, 10)));
            icon.setText(activityIcon(model));
            title.setText(model.title());
            direction.setText(model.direction());
            direction.putClientProperty("market-intelligence-uncertain", model.uncertain());
            segments.setText(strengthSegments(model.strengthLevel()) + "  " + model.strength());
            summary.setText(model.summary());
            footer.setText(model.freshness() + "　" + model.attribution());
            footer.setForeground(palette.mutedText());
            int visible = Math.min(Math.max(0, evidenceLimit), model.evidence().size());
            for (int index = 0; index < evidenceLabels.length; index++) {
                JLabel evidence = evidenceLabels[index];
                if (index < visible) {
                    EvidenceItem item = model.evidence().get(index);
                    evidence.setName("market-evidence-chip");
                    evidence.setText(item.label());
                    evidence.setToolTipText(item.detail());
                    evidence.setBorder(BorderFactory.createCompoundBorder(
                            BorderFactory.createLineBorder(palette.border()),
                            BorderFactory.createEmptyBorder(2, 6, 2, 6)));
                    evidence.setOpaque(true);
                    evidence.setBackground(palette.elevated());
                } else {
                    evidence.setName(null);
                    evidence.setText("");
                    evidence.setToolTipText(null);
                    evidence.setBorder(null);
                    evidence.setOpaque(false);
                }
            }
            if (model.evidence().size() > visible) {
                moreEvidence.setName("market-evidence-more");
                moreEvidence.setText("+" + (model.evidence().size() - visible));
                moreEvidence.setToolTipText("還有更多公開線索");
            } else {
                moreEvidence.setName(null);
                moreEvidence.setText("");
                moreEvidence.setToolTipText(null);
                moreEvidence.setBorder(null);
                moreEvidence.setOpaque(false);
            }
        }

        private void clearEvidence() {
            for (JLabel evidence : evidenceLabels) {
                evidence.setName(null);
                evidence.setText("");
                evidence.setToolTipText(null);
                evidence.setBorder(null);
                evidence.setOpaque(false);
            }
            moreEvidence.setName(null);
            moreEvidence.setText("");
            moreEvidence.setToolTipText(null);
            moreEvidence.setBorder(null);
            moreEvidence.setOpaque(false);
        }
    }

    private static String formatTimelineItem(TimelineItem item) {
        String status = item.currentlyActive() ? "目前" : item.intermittent() ? "間歇" : "已結束";
        String occurrences = item.occurrenceCount() > 1
                ? "，共出現 " + item.occurrenceCount() + " 次" : "";
        String start = item.startTickKnown()
                ? "起始 Tick " + item.firstTick() : "起始 Tick 未知";
        return publicTypeLabel(item.publicType()) + "・"
                + directionLabel(item.direction()) + "・" + status + occurrences
                + "（" + start + "）";
    }

    private static String publicTypeLabel(String value) {
        if (value == null || value.isBlank()) return "公開訊號";
        return switch (value) {
            case "PRICE_TREND" -> "價格趨勢";
            case "VOLUME_SURGE" -> "成交量放大";
            case "VOLATILITY_EXPANSION" -> "波動擴張";
            case "LIQUIDITY_TIGHTENING" -> "流動性收緊";
            case "LARGE_CAPITAL_ACTIVITY" -> "大額資金活動";
            case "DIRECTIONAL_PRESSURE" -> "方向性壓力";
            default -> value.replace('_', ' ');
        };
    }

    private static String directionLabel(Object direction) {
        if (direction == null) return "方向未知";
        return switch (direction.toString()) {
            case "UP" -> "偏多";
            case "DOWN" -> "偏空";
            case "BUY_PRESSURE", "BUY_SIDE" -> "買方壓力";
            case "SELL_PRESSURE", "SELL_SIDE" -> "賣方壓力";
            case "TWO_SIDED" -> "雙向";
            case "MIXED" -> "混合";
            case "BALANCED" -> "平衡";
            default -> "方向未知";
        };
    }

    private static final class RecentChangeSlot extends JPanel {
        private final int index;
        private final JLabel label = new JLabel();

        private RecentChangeSlot(int index) {
            super(new BorderLayout());
            this.index = index;
            setName("market-recent-change-slot-" + index);
            setOpaque(false);
            label.setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 2));
            add(label, BorderLayout.CENTER);
            fixedHeight(this, RECENT_CHANGE_SLOT_HEIGHT);
        }

        private void update(String text) {
            boolean present = text != null && !text.isBlank();
            label.setText(present ? "• " + text : "");
            label.setName(present && !text.equals("目前沒有新的公開訊號變化")
                    ? "market-recent-change" : "market-intelligence-empty");
        }

        private void update(TimelineItem item, String componentName) {
            if (item == null) {
                update("");
                return;
            }
            label.setText("• " + formatTimelineItem(item));
            label.setName(componentName == null || componentName.isBlank()
                    ? "market-recent-change" : componentName);
        }
    }

    private JPanel section(String sectionTitle, JPanel body) {
        JPanel panel = new JPanel(new BorderLayout(0, 6));
        panel.setName("market-intelligence-section-" + sectionTitle);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTokens.currentPalette().border()),
                BorderFactory.createEmptyBorder(8, 8, 8, 8)));
        JLabel heading = new JLabel(sectionTitle);
        heading.setFont(UiTokens.SECTION_FONT);
        panel.add(heading, BorderLayout.NORTH);
        panel.add(body, BorderLayout.CENTER);
        return panel;
    }

    private void applySemanticColors(
            MarketIntelligencePresentationModel model, UiTokens.Palette palette) {
        for (ComponentWithSemantic component : semanticComponents()) {
            component.label().setForeground(semanticColor(component.semantic(), palette));
        }
        for (var component : findComponents(this)) {
            Object value = component.getClientProperty("market-intelligence-uncertain");
            if (Boolean.TRUE.equals(value) && component instanceof JLabel label) {
                label.setForeground(UiTokens.WARNING);
            }
        }
    }

    private List<ComponentWithSemantic> semanticComponents() {
        List<ComponentWithSemantic> result = new ArrayList<>();
        for (var component : findComponents(this)) {
            Object semantic = component.getClientProperty("market-intelligence-semantic");
            if (semantic instanceof Semantic value && component instanceof JLabel label) {
                result.add(new ComponentWithSemantic(label, value));
            }
        }
        return result;
    }

    private static List<javax.swing.JComponent> findComponents(javax.swing.JComponent root) {
        List<javax.swing.JComponent> result = new ArrayList<>();
        result.add(root);
        for (Component child : root.getComponents()) {
            if (child instanceof javax.swing.JComponent component) result.addAll(findComponents(component));
        }
        return result;
    }

    private record ComponentWithSemantic(JLabel label, Semantic semantic) {
    }

    private static Color semanticColor(Semantic semantic, UiTokens.Palette palette) {
        return switch (semantic) {
            case UP -> UiTokens.MARKET_UP;
            case DOWN -> UiTokens.MARKET_DOWN;
            case WARNING -> UiTokens.WARNING;
            case INFO -> UiTokens.INFO;
            case NEUTRAL -> palette.text();
        };
    }

    private static String overviewIcon(MarketOverview overview) {
        return overview.warmingUp() ? "…" : overview.conflict() ? "⚠" : switch (overview.semantic()) {
            case UP -> "↗";
            case DOWN -> "↘";
            case WARNING -> "⚠";
            case INFO -> "●";
            case NEUTRAL -> "─";
        };
    }

    private static String activityIcon(ActivityCard card) {
        if (card.title().contains("流動性")) return "⇄";
        if (card.title().contains("吸收") || card.title().contains("承接")) return "●";
        if (card.title().contains("賣壓")) return "↓";
        if (card.title().contains("追價")) return "↗";
        return "◆";
    }

    private static String strengthSegments(int level) {
        int safe = Math.max(1, Math.min(3, level));
        return "●".repeat(safe) + "○".repeat(3 - safe);
    }
}
