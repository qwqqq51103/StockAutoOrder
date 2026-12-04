package StockMainAction.model.core;

import StockMainAction.controller.listeners.OrderBookListener;
import StockMainAction.model.InstitutionalTraderAI;
import StockMainAction.model.MainForceStrategyWithOrderBook;
import StockMainAction.model.MarketBehavior;
import StockMainAction.model.NoiseTraderAI;
import StockMainAction.model.PersonalAI;
import StockMainAction.model.RetailInvestorAI;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.CareerCapturePermit;
import StockMainAction.model.CareerOrderBookAccountCaptureCut;
import StockMainAction.model.CareerCommittedTradeOrderBookAccountCaptureCut;
import StockMainAction.model.CareerCommittedTradeOrderBookAccountCapturePermit;
import StockMainAction.model.CareerLimitHistoryFourOwnerCaptureCut;
import StockMainAction.model.CareerOrderBookOwnerSnapshot;
import StockMainAction.model.CareerPublicMarketActivityCapturePermit;
import StockMainAction.model.CareerPublicMarketActivityOwnerSnapshot;
import StockMainAction.model.CareerTransactionHistoryCapturePermit;
import StockMainAction.model.CareerTransactionHistoryOwnerSnapshot;
import StockMainAction.model.CareerCommittedPlayerTradeHistoryCapturePermit;
import StockMainAction.model.CareerCommittedPlayerTradeHistoryOwnerSnapshot;
import StockMainAction.model.CareerPlayerLimitOrderOwnerSnapshot;
import StockMainAction.model.CareerPlayerLimitOrderContinuationOwnerSnapshot;
import StockMainAction.model.CareerParticipantAccountCapturePermit;
import StockMainAction.model.CareerParticipantAccountOwnerSnapshot;
import StockMainAction.model.intelligence.PublicMarketOrderBookFacts;
import StockMainAction.model.CareerOwnerBootstrapPermit;
import StockMainAction.model.agent.ActorIdentityResolver;
import StockMainAction.model.agent.ImportantActorRegistry;
import StockMainAction.model.agent.NamedAgentAdapter;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.account.AccountLedger;
import StockMainAction.model.user.UserAccount;
import StockMainAction.util.logging.AsyncMarketLogger;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Predicate;
import java.util.function.Function;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

/**
 * Price-time-priority matching engine. The engine lock owns every order-book
 * mutation and account settlement; callbacks and Swing notifications run only
 * after committed state has been unlocked.
 */
public class OrderBook implements AutoCloseable {
    private record CareerPlayerLimitOrderKey(String orderId, long sequence) { }

    /** Owner-free price/volume input used only by the Career quote-history projector. */
    public record CareerQuoteDepthOrder(double price, int volume) { }

    /** Detached quote-history input that deliberately contains no order or actor identity. */
    public record CareerQuoteDepthOrderBookSnapshot(
            List<CareerQuoteDepthOrder> buyOrders,
            List<CareerQuoteDepthOrder> sellOrders) {
        public CareerQuoteDepthOrderBookSnapshot {
            buyOrders = List.copyOf(buyOrders);
            sellOrders = List.copyOf(sellOrders);
        }
    }

    private static final int CAREER_WARNING_CAPACITY = 256;
    private static final int CAREER_WARNING_CATEGORY_MAX_LENGTH = 64;
    private static final int CAREER_WARNING_MESSAGE_MAX_LENGTH = 512;
    private static final Set<String> CAREER_WARNING_CATEGORIES = Set.of(
            "ORDER_SUBMIT", "ORDER_INVARIANT", "ORDER_CALLBACK", "ORDER_RECORDING");

    private enum CareerFillOwnerKind {
        PERSONAL,
        MAIN_FORCE,
        MARKET_MAKER,
        INSTITUTIONAL,
        RETAIL,
        NOISE
    }

    private final ReentrantLock engineLock = new ReentrantLock(true) {
        @Override
        public void unlock() {
            if (!isHeldByCurrentThread() || getHoldCount() != 1) {
                super.unlock();
                return;
            }
            try {
                finishCareerQuoteDepthOperationLocked();
            } finally {
                super.unlock();
            }
        }
    };
    /** Reflection-only focused-test seam for post-commit reentrancy and fatal propagation. */
    private volatile Runnable careerClosePostCommitTestHook;
    /** Reflection-only focused-test seam for observing the typed close result. */
    private volatile Consumer<CareerCloseCancellationOutcome> careerCloseOutcomeTestObserver;
    /** Reflection-only focused-test seam for the confirmed-not-committed failure path. */
    private volatile Error careerCloseNotCommittedTestError;
    /** Reflection-only focused-test seam for reservation-release cleanup failure. */
    private volatile Runnable careerCloseBeforeNotCommittedReservationReleaseTestHook;
    private final NavigableMap<Double, Deque<Order>> buyLevels =
            new TreeMap<>(Comparator.reverseOrder());
    private final NavigableMap<Double, Deque<Order>> sellLevels = new TreeMap<>();
    private final Map<String, Order> ordersById = new HashMap<>();
    private final Map<Long, String> activeOrderIdsBySequence = new HashMap<>();
    private final PublicMarketActivityJournal publicMarketActivityJournal =
            new PublicMarketActivityJournal();
    private CareerOrderBookPublicActivityHistoryOwner careerPublicActivityHistoryOwner;
    private CareerOrderBookQuoteDepthHistoryOwner careerQuoteDepthHistoryOwner;
    private CareerOrderBookQueryHistoryOwner careerOrderBookQueryHistoryOwner;
    private CareerOrderBookSlot9LifecycleHandle careerSlot9Handle;
    private final ThreadLocal<CareerPublicActivityStampScope> careerPublicActivityStampScope =
            new ThreadLocal<>();
    private final ThreadLocal<CareerOrderBookQueryScope> careerOrderBookQueryScope =
            new ThreadLocal<>();
    private final CopyOnWriteArrayList<OrderBookListener> listeners = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<TradeExecutedListener> tradeListeners = new CopyOnWriteArrayList<>();
    private final StockMarketModel model;
    private final Clock clock;
    private final OrderSequenceAllocator orderSequenceAllocator;
    private final Consumer<Throwable> careerPublicationFailureHandler;
    private final StockMarketModel.CareerMarketAnalyzerRecorder careerMarketAnalyzerRecorder;
    private final StockMarketModel.CareerOrderBookStockPriceReader careerOrderBookStockPriceReader;
    private final StockMarketModel.CareerOrderBookCommittedPriceWriter
            careerOrderBookCommittedPriceWriter;
    private final StockMarketModel.CareerOrderBookTradePublicationAuthority
            careerOrderBookTradePublicationAuthority;
    private final ExecutorService publicationExecutor;

    /** Model-lifecycle stamp installed before a trusted Career call acquires the engine lock. */
    public final class CareerPublicActivityStampScope implements AutoCloseable {
        private record Reservation(CareerOrderBookPublicActivityHistoryOwner owner,
                CareerOrderBookPublicActivityHistoryOwner.PreparedAppend append) { }

        private final CareerPublicActivityLifecycleStamp stamp;
        private final Thread ownerThread = Thread.currentThread();
        private final List<Reservation> reservations = new ArrayList<>();
        private final ArrayList<PublicMarketActivityEvent.Kind> committedActivityKinds =
                new ArrayList<>();
        private CareerOrderBookQuoteDepthHistoryOwner.PreparedAppend quoteDepthAppend;
        private long firstCommittedActivitySequence = -1;
        private long lastCommittedActivitySequence = -1;
        private int committedTradeActivityCount;
        private int completedTradeMutationCount;
        private boolean completedNonTradeMutation;
        private boolean bookMutationStarted;
        private int failureLatchDeferralDepth;
        private CareerOrderBookPublicActivityHistoryOwner deferredFailureOwner;
        private CareerOrderBookPublicActivityHistoryOwner.PreparedAppend deferredFailureAppend;
        private Throwable deferredFailure;
        private Error deferredFatal;
        private boolean closed;

        private CareerPublicActivityStampScope(CareerPublicActivityLifecycleStamp stamp) {
            this.stamp = java.util.Objects.requireNonNull(stamp, "stamp");
        }

        private void register(CareerOrderBookPublicActivityHistoryOwner owner,
                CareerOrderBookPublicActivityHistoryOwner.PreparedAppend append) {
            if (closed || ownerThread != Thread.currentThread()
                    || careerPublicActivityStampScope.get() != this
                    || !engineLock.isHeldByCurrentThread()) {
                throw new IllegalStateException("Career activity stamp scope is inactive");
            }
            reservations.add(new Reservation(owner, append));
        }

        private void registerBatch(CareerOrderBookPublicActivityHistoryOwner owner,
                CareerOrderBookPublicActivityHistoryOwner.PreparedAppend[] appends) {
            for (CareerOrderBookPublicActivityHistoryOwner.PreparedAppend append : appends) {
                register(owner, append);
            }
        }

        private void reserveQuoteDepthAppend(long firstActivitySequence, int capacity) {
            if (closed || ownerThread != Thread.currentThread()
                    || careerPublicActivityStampScope.get() != this
                    || !engineLock.isHeldByCurrentThread()) {
                throw new IllegalStateException("Career quote/depth operation is inactive");
            }
            if (capacity <= 0) throw new IllegalArgumentException("activity capacity must be positive");
            committedActivityKinds.ensureCapacity(
                    Math.addExact(committedActivityKinds.size(), capacity));
            if (quoteDepthAppend == null) {
                CareerOrderBookQuoteDepthHistoryOwner owner = careerQuoteDepthHistoryOwner;
                if (owner == null) {
                    throw new IllegalStateException("Career quote/depth owner is unavailable");
                }
                quoteDepthAppend = owner.prepare(stamp, firstActivitySequence);
                firstCommittedActivitySequence = -1;
                lastCommittedActivitySequence = -1;
                committedTradeActivityCount = 0;
                completedTradeMutationCount = 0;
                completedNonTradeMutation = false;
                bookMutationStarted = false;
            }
        }

        private void noteCommittedActivity(PublicMarketActivityJournal.PreparedEvent event) {
            if (quoteDepthAppend == null || event == null || event.kind() == null) {
                throw new IllegalStateException("Career quote/depth source event was not reserved");
            }
            if (firstCommittedActivitySequence < 0) {
                firstCommittedActivitySequence = event.sequence();
            } else if (event.sequence() != lastCommittedActivitySequence + 1) {
                throw new IllegalStateException("Career quote/depth source sequence is not contiguous");
            }
            lastCommittedActivitySequence = event.sequence();
            committedActivityKinds.add(event.kind());
            if (event.kind() == PublicMarketActivityEvent.Kind.TRADE_SETTLED) {
                committedTradeActivityCount = Math.addExact(committedTradeActivityCount, 1);
            }
        }

        private void markTradeMutationCompleted() {
            if (quoteDepthAppend != null) {
                completedTradeMutationCount = Math.addExact(completedTradeMutationCount, 1);
            }
        }

        private void markNonTradeMutationCompleted() {
            if (quoteDepthAppend != null) completedNonTradeMutation = true;
        }

        private void markBookMutationStarted() {
            bookMutationStarted = true;
        }

        private CareerOrderBookQuoteDepthHistoryOwner.PreparedAppend takeQuoteDepthAppend() {
            CareerOrderBookQuoteDepthHistoryOwner.PreparedAppend result = quoteDepthAppend;
            quoteDepthAppend = null;
            return result;
        }

        private long firstCommittedActivitySequence() { return firstCommittedActivitySequence; }
        private long lastCommittedActivitySequence() { return lastCommittedActivitySequence; }
        private List<PublicMarketActivityEvent.Kind> committedActivityKinds() {
            return List.copyOf(committedActivityKinds);
        }
        private boolean bookMutationCompleted() {
            return committedTradeActivityCount == completedTradeMutationCount
                    && (committedTradeActivityCount > 0 || completedNonTradeMutation);
        }
        private boolean bookMutationStarted() { return bookMutationStarted; }

        private void resetQuoteDepthOperation() {
            firstCommittedActivitySequence = -1;
            lastCommittedActivitySequence = -1;
            committedActivityKinds.clear();
            committedTradeActivityCount = 0;
            completedTradeMutationCount = 0;
            completedNonTradeMutation = false;
            bookMutationStarted = false;
        }

        private CareerPublicActivityLifecycleStamp stamp() { return stamp; }

        private void deferFailure(CareerOrderBookPublicActivityHistoryOwner owner,
                CareerOrderBookPublicActivityHistoryOwner.PreparedAppend append,
                Throwable failure) {
            if (failureLatchDeferralDepth <= 0) {
                throw new IllegalStateException("Career activity failure is not deferred");
            }
            if (deferredFailure == null) {
                deferredFailureOwner = owner;
                deferredFailureAppend = append;
                deferredFailure = failure;
            }
        }

        private void deferFatal(Error failure) {
            if (failureLatchDeferralDepth > 0 && deferredFatal == null) {
                deferredFatal = failure;
            }
        }

        private void recordFatalAfterPublication(Error failure) {
            if (deferredFatal == null) {
                deferredFatal = failure;
            } else if (deferredFatal != failure) {
                deferredFatal.addSuppressed(failure);
            }
        }

        private void flushDeferredFailure() {
            if (failureLatchDeferralDepth != 0 || deferredFailure == null) return;
            CareerOrderBookPublicActivityHistoryOwner owner = deferredFailureOwner;
            CareerOrderBookPublicActivityHistoryOwner.PreparedAppend append =
                    deferredFailureAppend;
            Throwable failure = deferredFailure;
            deferredFailureOwner = null;
            deferredFailureAppend = null;
            deferredFailure = null;
            failCareerPublicActivityHistoryLocked(owner, append, failure);
        }

        private Error takeDeferredFatal() {
            if (failureLatchDeferralDepth != 0) return null;
            Error failure = deferredFatal;
            deferredFatal = null;
            return failure;
        }

        @Override
        public void close() {
            if (closed) return;
            if (ownerThread != Thread.currentThread()
                    || careerPublicActivityStampScope.get() != this) {
                throw new IllegalStateException("Career activity stamp scope closed out of order");
            }
            closed = true;
            Throwable failure = null;
            Error fatal = null;
            engineLock.lock();
            try {
                flushDeferredFailure();
                for (Reservation reservation : reservations) {
                    try {
                        reservation.owner().release(reservation.append());
                    } catch (RuntimeException | Error releaseFailure) {
                        failCareerPublicActivityHistoryLocked(
                                reservation.owner(), reservation.append(), releaseFailure);
                        if (failure == null) failure = releaseFailure;
                        else if (failure != releaseFailure) failure.addSuppressed(releaseFailure);
                    }
                }
                finishCareerQuoteDepthOperationLocked();
                fatal = takeDeferredFatal();
            } finally {
                careerPublicActivityStampScope.remove();
                engineLock.unlock();
            }
            if (fatal != null) throw fatal;
            if (failure instanceof Error releaseFatal) throw releaseFatal;
            if (failure instanceof RuntimeException runtimeFailure) throw runtimeFailure;
        }
    }

    private final class CareerPublicActivityFailureDeferral implements AutoCloseable {
        private final CareerPublicActivityStampScope scope;
        private boolean closed;

        private CareerPublicActivityFailureDeferral(CareerPublicActivityStampScope scope) {
            this.scope = scope;
            if (scope != null) scope.failureLatchDeferralDepth++;
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            if (scope == null) return;
            if (!engineLock.isHeldByCurrentThread()
                    || scope.ownerThread != Thread.currentThread()
                    || careerPublicActivityStampScope.get() != scope
                    || scope.failureLatchDeferralDepth <= 0) {
                throw new IllegalStateException(
                        "Career activity failure deferral closed outside its engine frame");
            }
            scope.failureLatchDeferralDepth--;
            scope.flushDeferredFailure();
            if (scope.failureLatchDeferralDepth == 0 && scope.deferredFatal != null) {
                throw scope.deferredFatal;
            }
        }
    }

    private CareerPublicActivityFailureDeferral deferCareerPublicActivityFailureLatch() {
        CareerPublicActivityStampScope scope = careerPublicActivityStampScope.get();
        if (scope == null || careerPublicActivityHistoryOwner == null) {
            return new CareerPublicActivityFailureDeferral(null);
        }
        if (!engineLock.isHeldByCurrentThread()) {
            throw new IllegalStateException(
                    "Career activity failure deferral requires the engine lock");
        }
        return new CareerPublicActivityFailureDeferral(scope);
    }

    /** Finalizes one outer engine-lock mutation before another thread can observe the book. */
    private void finishCareerQuoteDepthOperationLocked() {
        if (!engineLock.isHeldByCurrentThread()) {
            throw new IllegalStateException("Career quote/depth finalization requires the engine lock");
        }
        CareerPublicActivityStampScope scope = careerPublicActivityStampScope.get();
        if (scope == null || (scope.quoteDepthAppend == null
                && !scope.bookMutationStarted())) return;
        CareerOrderBookQuoteDepthHistoryOwner owner = careerQuoteDepthHistoryOwner;
        CareerOrderBookPublicActivityHistoryOwner activityOwner =
                careerPublicActivityHistoryOwner;
        CareerOrderBookQuoteDepthHistoryOwner.PreparedAppend append =
                scope.takeQuoteDepthAppend();
        try {
            if (append == null) {
                throw new IllegalStateException(
                        "Career OrderBook mutation has no reserved quote/depth append");
            }
            if (scope.committedActivityKinds().isEmpty()) {
                if (scope.bookMutationStarted()
                        || (activityOwner != null && activityOwner.isInDoubt())) {
                    throw new IllegalStateException(
                            "Career book mutation has no confirmed activity source");
                }
                owner.release(append);
                return;
            }
            if (activityOwner == null || activityOwner.isInDoubt()
                    || !scope.bookMutationCompleted()) {
                throw new IllegalStateException(
                        "Career quote/depth source mutation has no confirmed final book state");
            }
            PublicMarketOrderBookFacts facts =
                    careerOrderBookStockPriceReader.capturePublicQuoteDepth(this);
            double quotePrice = careerOrderBookStockPriceReader.currentPrice(this);
            CareerOrderBookQuoteDepthHistorySnapshot.OperationKind operationKind =
                    quoteDepthOperationKind(scope.committedActivityKinds());
            owner.commit(append, operationKind,
                    scope.firstCommittedActivitySequence(),
                    scope.lastCommittedActivitySequence(),
                    scope.committedActivityKinds(), quotePrice, facts,
                    captureRetailQuoteDepthLocked());
            if (publicMarketActivityJournal.latestSequence()
                    != scope.lastCommittedActivitySequence()) {
                throw new IllegalStateException(
                        "Career quote/depth event does not match activity high-water");
            }
        } catch (RuntimeException failure) {
            failCareerQuoteDepthHistoryLocked(owner, append, failure);
        } catch (Error fatal) {
            failCareerQuoteDepthHistoryLocked(owner, append, fatal);
            scope.recordFatalAfterPublication(fatal);
        } finally {
            scope.resetQuoteDepthOperation();
        }
    }

    private static CareerOrderBookQuoteDepthHistorySnapshot.OperationKind
            quoteDepthOperationKind(List<PublicMarketActivityEvent.Kind> kinds) {
        PublicMarketActivityEvent.Kind first = kinds.get(0);
        if (kinds.stream().anyMatch(kind -> kind != first)) {
            return CareerOrderBookQuoteDepthHistorySnapshot.OperationKind.MIXED;
        }
        return switch (first) {
            case LIMIT_ORDER_ACCEPTED ->
                    CareerOrderBookQuoteDepthHistorySnapshot.OperationKind.ORDER_ACCEPTANCE;
            case LIMIT_ORDER_CANCELLED ->
                    CareerOrderBookQuoteDepthHistorySnapshot.OperationKind.ORDER_CANCELLATION;
            case TRADE_SETTLED ->
                    CareerOrderBookQuoteDepthHistorySnapshot.OperationKind.TRADE_SETTLEMENT;
        };
    }

    private CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth
            captureRetailQuoteDepthLocked() {
        if (!engineLock.isHeldByCurrentThread()) {
            throw new IllegalStateException("Career retail quote depth requires engine lock");
        }
        return new CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth(
                topOrderDepthsLocked(buyLevels), topOrderDepthsLocked(sellLevels));
    }

    private static List<CareerOrderBookQuoteDepthHistorySnapshot.TopOrderDepth>
            topOrderDepthsLocked(NavigableMap<Double, Deque<Order>> levels) {
        List<CareerOrderBookQuoteDepthHistorySnapshot.TopOrderDepth> result = new ArrayList<>(5);
        outer:
        for (Deque<Order> queue : levels.values()) {
            for (Order order : queue) {
                result.add(new CareerOrderBookQuoteDepthHistorySnapshot.TopOrderDepth(
                        order.getPrice(), order.getVolume()));
                if (result.size() == 5) break outer;
            }
        }
        return List.copyOf(result);
    }

    private void failCareerQuoteDepthHistoryLocked(
            CareerOrderBookQuoteDepthHistoryOwner owner,
            CareerOrderBookQuoteDepthHistoryOwner.PreparedAppend append,
            Throwable failure) {
        Throwable recordedFailure = failure == null
                ? new IllegalStateException("Career quote/depth history is in doubt") : failure;
        if (owner != null) owner.markInDoubt(append, recordedFailure);
        CareerOrderBookPublicActivityHistoryOwner activityOwner =
                careerPublicActivityHistoryOwner;
        if (activityOwner != null) {
            failCareerPublicActivityHistoryLocked(activityOwner, null, recordedFailure);
        }
    }

    /** Installs a lifecycle stamp before entering the matching-engine lock. */
    public CareerPublicActivityStampScope enterCareerPublicActivityStampScope(
            StockMarketModel.CareerPublicActivityStampPermit permit) {
        if (model == null || careerPublicActivityHistoryOwner == null
                || careerPublicActivityHistoryOwner.isRestoreOnlyQuarantined()) {
            throw new IllegalStateException("Career activity-history owner is unavailable");
        }
        if (careerPublicActivityStampScope.get() != null) {
            throw new IllegalStateException("Career activity stamp scope is already active");
        }
        CareerPublicActivityLifecycleStamp stamp =
                java.util.Objects.requireNonNull(permit, "permit").consumeFor(this);
        CareerPublicActivityStampScope scope = new CareerPublicActivityStampScope(stamp);
        careerPublicActivityStampScope.set(scope);
        return scope;
    }

    public boolean hasCareerPublicActivityStampScopeOnCurrentThread() {
        CareerPublicActivityStampScope scope = careerPublicActivityStampScope.get();
        return scope != null && !scope.closed;
    }
    private final AtomicBoolean closed = new AtomicBoolean();
    private final CareerOrderBookWarningBuffer careerWarningBuffer =
            new CareerOrderBookWarningBuffer();
    private volatile Thread publicationThread;
    private volatile Map<Trader, CareerFillOwnerKind> careerFillOwners;

    private volatile MatchingMode matchingMode = MatchingMode.TWSE_STRICT;
    private volatile double maxMarketSlippageRatio = 0.10;

    /** Internal E3A core frame; not a complete Career continuation or UI projection. */
    public record CareerCoreCaptureFrame(
            OrderBookSnapshot orderBook,
            OrderSequenceState orderSequence,
            List<AccountSnapshot> participantAccounts) {
        public CareerCoreCaptureFrame {
            java.util.Objects.requireNonNull(orderBook, "orderBook");
            java.util.Objects.requireNonNull(orderSequence, "orderSequence");
            participantAccounts = List.copyOf(participantAccounts);
        }
    }

    /** Internal source callsites for retail decision queries with identical projections. */
    public enum CareerOrderBookQueryCallsite {
        RETAIL_DECISION_STALE_CANCEL_BUY,
        RETAIL_DECISION_STALE_CANCEL_SELL,
        RETAIL_DECISION_REFRESH_OWN_BUY,
        RETAIL_DECISION_REFRESH_OWN_SELL,
        RETAIL_DECISION_PENDING_BUY
    }

    /** Restores the previous callsite tag after a single source operation. */
    public final class CareerOrderBookQueryCallsiteScope implements AutoCloseable {
        private final CareerOrderBookQueryScope queryScope;
        private final String callsite;
        private final String previous;
        private final Thread ownerThread = Thread.currentThread();
        private boolean closed;

        private CareerOrderBookQueryCallsiteScope(CareerOrderBookQueryScope queryScope,
                String callsite, String previous) {
            this.queryScope = queryScope;
            this.callsite = callsite;
            this.previous = previous;
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            if (queryScope == null) return;
            if (ownerThread != Thread.currentThread()) {
                IllegalStateException failure = new IllegalStateException(
                        "Career OrderBook query callsite scope is invalid");
                failCareerOrderBookQueryScope(queryScope, failure);
                throw failure;
            }
            if (careerOrderBookQueryScope.get() != queryScope) return;
            if (!queryScope.activeCallsite.equals(callsite)) {
                IllegalStateException failure = new IllegalStateException(
                        "Career OrderBook query callsite scope is invalid");
                failCareerOrderBookQueryScope(queryScope, failure);
                throw failure;
            }
            queryScope.activeCallsite = previous;
        }
    }

    /** One root-tick consumer boundary for private Career quote/depth query evidence. */
    public final class CareerOrderBookQueryScope implements AutoCloseable {
        private final CareerOrderBookQueryHistoryOwner owner;
        private final CareerOrderBookQueryHistoryOwner.PreparedConsumer prepared;
        private final Thread ownerThread = Thread.currentThread();
        private String activeCallsite = "";
        private boolean completed;
        private boolean closed;

        private CareerOrderBookQueryScope(CareerOrderBookQueryHistoryOwner owner,
                CareerOrderBookQueryHistoryOwner.PreparedConsumer prepared) {
            this.owner = owner;
            this.prepared = prepared;
        }

        public void complete() {
            complete("NONE");
        }

        /** Completes the scope with the selected private source grammar, if applicable. */
        public void complete(String sourceProfile) {
            if (closed || completed || ownerThread != Thread.currentThread()
                    || careerOrderBookQueryScope.get() != this) {
                throw new IllegalStateException("Career OrderBook query scope is not active");
            }
            try {
                if (!activeCallsite.isEmpty()) {
                    throw new IllegalStateException(
                            "Career OrderBook query callsite scope is still active");
                }
                owner.complete(prepared, sourceProfile);
                completed = true;
                careerOrderBookQueryScope.remove();
            } catch (RuntimeException | Error failure) {
                failCareerOrderBookQueryScope(this, failure);
                throw failure;
            }
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            if (ownerThread != Thread.currentThread()) {
                IllegalStateException failure = new IllegalStateException(
                        "Career OrderBook query scope closed on another thread");
                failCareerOrderBookQueryScope(this, failure);
                throw failure;
            }
            if (!completed) {
                failCareerOrderBookQueryScope(this, new IllegalStateException(
                        "Career OrderBook query consumer did not complete"));
            }
        }
    }

    public CareerOrderBookQueryCallsiteScope beginCareerOrderBookQueryCallsite(
            CareerOrderBookQueryCallsite callsite) {
        CareerOrderBookQueryScope scope = careerOrderBookQueryScope.get();
        if (scope == null) return new CareerOrderBookQueryCallsiteScope(null, "", "");
        String value = java.util.Objects.requireNonNull(callsite, "callsite").name();
        if (scope.ownerThread != Thread.currentThread()
                || !scope.owner.isRetailDecisionConsumer(scope.prepared)
                || !scope.activeCallsite.isEmpty()) {
            IllegalStateException failure = new IllegalStateException(
                    "Career OrderBook query callsite is not admitted for this consumer");
            failCareerOrderBookQueryScope(scope, failure);
            throw failure;
        }
        String previous = scope.activeCallsite;
        scope.activeCallsite = value;
        return new CareerOrderBookQueryCallsiteScope(scope, value, previous);
    }

    public CareerOrderBookQueryScope beginCareerOrderBookQueryScope(long passStamp,
            CareerPublicActivityLifecycleStamp lifecycleStamp, String consumerKind,
            int reservedQueryCapacity) {
        if (model == null || !model.isCareerInformationRestricted()
                || !model.isCareerOrderBookQueryCaptureAdmitted()) {
            throw new IllegalStateException(
                    "Career OrderBook query scope requires the active trusted root tick");
        }
        if (careerOrderBookQueryScope.get() != null) {
            throw new IllegalStateException("Career OrderBook query scope cannot be nested");
        }
        engineLock.lock();
        try {
            CareerOrderBookQueryHistoryOwner owner = careerOrderBookQueryHistoryOwner;
            if (owner == null) {
                throw new IllegalStateException("Career OrderBook query owner is unavailable");
            }
            CareerOrderBookQueryScope scope = new CareerOrderBookQueryScope(owner,
                    owner.begin(passStamp, lifecycleStamp, consumerKind,
                            reservedQueryCapacity));
            careerOrderBookQueryScope.set(scope);
            return scope;
        } finally {
            engineLock.unlock();
        }
    }

    public void beginCareerOrderBookQueryPass(long passStamp,
            List<String> expectedConsumerKinds) {
        if (model == null || !model.isCareerInformationRestricted()
                || !model.isCareerOrderBookQueryCaptureAdmitted()) {
            throw new IllegalStateException(
                    "Career OrderBook query pass requires the active trusted root tick");
        }
        engineLock.lock();
        try {
            CareerOrderBookQueryHistoryOwner owner = careerOrderBookQueryHistoryOwner;
            if (owner == null) {
                throw new IllegalStateException("Career OrderBook query owner is unavailable");
            }
            owner.beginPass(passStamp, expectedConsumerKinds);
        } finally {
            engineLock.unlock();
        }
    }

    public void appendCareerOrderBookQueryPassConsumers(long passStamp,
            List<String> consumerKinds) {
        if (model == null || !model.isCareerOrderBookQueryCaptureAdmitted()) {
            throw new IllegalStateException(
                    "Career OrderBook query pass append requires the active trusted root tick");
        }
        engineLock.lock();
        try {
            CareerOrderBookQueryHistoryOwner owner = careerOrderBookQueryHistoryOwner;
            if (owner == null) {
                throw new IllegalStateException("Career OrderBook query owner is unavailable");
            }
            owner.appendExpectedConsumers(passStamp, consumerKinds);
        } finally {
            engineLock.unlock();
        }
    }

    public void completeCareerOrderBookQueryPass(long passStamp) {
        if (model == null || !model.isCareerOrderBookQueryCaptureAdmitted()) {
            throw new IllegalStateException(
                    "Career OrderBook query pass close requires the active trusted root tick");
        }
        engineLock.lock();
        try {
            CareerOrderBookQueryHistoryOwner owner = careerOrderBookQueryHistoryOwner;
            if (owner == null) {
                throw new IllegalStateException("Career OrderBook query owner is unavailable");
            }
            owner.completePass(passStamp);
        } finally {
            engineLock.unlock();
        }
    }

    public void failCareerOrderBookQueryHistory(Throwable failure) {
        engineLock.lock();
        try {
            CareerOrderBookQueryHistoryOwner owner = careerOrderBookQueryHistoryOwner;
            if (owner != null) owner.markInDoubt(null, failure);
        } finally {
            engineLock.unlock();
        }
    }

    private void failCareerOrderBookQueryScope(CareerOrderBookQueryScope scope,
            Throwable failure) {
        if (scope != null) {
            scope.owner.markInDoubt(scope.prepared, failure);
            if (careerOrderBookQueryScope.get() == scope) careerOrderBookQueryScope.remove();
        }
        if (model != null) model.failCareerOrderBookQueryCapture(failure);
    }

    public OrderBook(StockMarketModel model) {
        this(model, Clock.systemUTC(), new OrderSequenceAllocator(), null);
    }

    /** Read-only lock-state check used by the model-owned Stock mutation guard. */
    public boolean isEngineMutationLockedByCurrentThread() {
        return engineLock.isHeldByCurrentThread();
    }

    public OrderBook(StockMarketModel model, Clock clock) {
        this(model, clock, new OrderSequenceAllocator(), null);
    }

    /**
     * Creates an order book with its one world-owned order sequence allocator.
     * The injected allocator is intended for a reconstruction boundary or a
     * controlled test; normal worlds use the two-argument constructor.
     */
    public OrderBook(StockMarketModel model, Clock clock,
            OrderSequenceAllocator orderSequenceAllocator) {
        this(model, clock, orderSequenceAllocator, null);
    }

    public OrderBook(StockMarketModel model, Clock clock,
            OrderSequenceAllocator orderSequenceAllocator,
            Consumer<Throwable> careerPublicationFailureHandler) {
        this(model, clock, orderSequenceAllocator,
                careerPublicationFailureHandler, null);
    }

    public OrderBook(StockMarketModel model, Clock clock,
            OrderSequenceAllocator orderSequenceAllocator,
            Consumer<Throwable> careerPublicationFailureHandler,
            StockMarketModel.CareerMarketAnalyzerRecorder careerMarketAnalyzerRecorder) {
        this(model, clock, orderSequenceAllocator, careerPublicationFailureHandler,
                careerMarketAnalyzerRecorder, null);
    }

    public OrderBook(StockMarketModel model, Clock clock,
            OrderSequenceAllocator orderSequenceAllocator,
            Consumer<Throwable> careerPublicationFailureHandler,
            StockMarketModel.CareerMarketAnalyzerRecorder careerMarketAnalyzerRecorder,
            StockMarketModel.CareerOrderBookStockPriceReader careerOrderBookStockPriceReader) {
        this(model, clock, orderSequenceAllocator, careerPublicationFailureHandler,
                careerMarketAnalyzerRecorder, careerOrderBookStockPriceReader, null);
    }

    public OrderBook(StockMarketModel model, Clock clock,
            OrderSequenceAllocator orderSequenceAllocator,
            Consumer<Throwable> careerPublicationFailureHandler,
            StockMarketModel.CareerMarketAnalyzerRecorder careerMarketAnalyzerRecorder,
            StockMarketModel.CareerOrderBookStockPriceReader careerOrderBookStockPriceReader,
            StockMarketModel.CareerOrderBookCommittedPriceWriter
                    careerOrderBookCommittedPriceWriter) {
        this(model, clock, orderSequenceAllocator, careerPublicationFailureHandler,
                careerMarketAnalyzerRecorder, careerOrderBookStockPriceReader,
                careerOrderBookCommittedPriceWriter, null);
    }

    public OrderBook(StockMarketModel model, Clock clock,
            OrderSequenceAllocator orderSequenceAllocator,
            Consumer<Throwable> careerPublicationFailureHandler,
            StockMarketModel.CareerMarketAnalyzerRecorder careerMarketAnalyzerRecorder,
            StockMarketModel.CareerOrderBookStockPriceReader careerOrderBookStockPriceReader,
            StockMarketModel.CareerOrderBookCommittedPriceWriter
                    careerOrderBookCommittedPriceWriter,
            StockMarketModel.CareerOrderBookTradePublicationAuthority
                    careerOrderBookTradePublicationAuthority) {
        this.model = model;
        this.clock = java.util.Objects.requireNonNull(clock, "clock");
        this.orderSequenceAllocator = java.util.Objects.requireNonNull(
                orderSequenceAllocator, "orderSequenceAllocator");
        if (model != null && model.isCareerInformationRestricted()) {
            if (careerMarketAnalyzerRecorder == null
                    || !careerMarketAnalyzerRecorder.authorizesOrderBookConstruction(model)) {
                throw new IllegalStateException(
                        "Career OrderBook requires its model-owned analyzer recorder");
            }
            if (careerOrderBookStockPriceReader == null
                    || !careerOrderBookStockPriceReader.authorizesOrderBookConstruction(model)) {
                throw new IllegalStateException(
                        "Career OrderBook requires its model-owned stock price reader");
            }
            if (careerOrderBookCommittedPriceWriter == null
                    || !careerOrderBookCommittedPriceWriter.authorizesOrderBookConstruction(model)) {
                throw new IllegalStateException(
                        "Career OrderBook requires its model-owned committed price writer");
            }
            if (careerOrderBookTradePublicationAuthority == null
                    || !careerOrderBookTradePublicationAuthority
                            .authorizesOrderBookConstruction(model)) {
                throw new IllegalStateException(
                        "Career OrderBook requires its model-owned trade publication authority");
            }
        } else if (careerMarketAnalyzerRecorder != null || careerOrderBookStockPriceReader != null
                || careerOrderBookCommittedPriceWriter != null
                || careerOrderBookTradePublicationAuthority != null) {
            throw new IllegalArgumentException(
                    "Career OrderBook capabilities can only be bound to their Career model");
        }
        this.careerMarketAnalyzerRecorder = careerMarketAnalyzerRecorder;
        this.careerOrderBookStockPriceReader = careerOrderBookStockPriceReader;
        this.careerOrderBookCommittedPriceWriter = careerOrderBookCommittedPriceWriter;
        this.careerOrderBookTradePublicationAuthority = careerOrderBookTradePublicationAuthority;
        this.careerPublicationFailureHandler = careerPublicationFailureHandler;
        this.publicationExecutor = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "order-book-publication");
            thread.setDaemon(true);
            publicationThread = thread;
            return thread;
        });
    }

    /** Retained for source/binary compatibility; Career callers can only inspect initialization. */
    @Deprecated
    public void validateCareerFillOwners() {
        if (model == null || !model.isCareerSession()) return;
        if (careerFillOwners == null) {
            throw new IllegalStateException(
                    "Career fill-owner inventory must be supplied by model initialization");
        }
    }

    /** Legacy compatibility route; Career owner initialization requires a bootstrap permit. */
    public void validateCareerFillOwners(
            StockMarketModel.CareerOrderBookOwnerInventory inventory) {
        if (model == null || !model.isCareerSession()) return;
        java.util.Objects.requireNonNull(inventory, "inventory");
        throw new IllegalStateException(
                "Career fill-owner validation requires a model bootstrap permit");
    }

    /** Binds Career fill owners using the one-use authority issued during model bootstrap. */
    public void bindCareerFillOwnersFromBootstrap(CareerOwnerBootstrapPermit permit) {
        java.util.Objects.requireNonNull(permit, "permit");
        CareerOwnerBootstrapPermit.ValidationInputs inputs = permit.consumeFor(model, this);
        if (model == null || !model.isCareerSession()) {
            throw new IllegalStateException("Career owner bootstrap requires a Career model");
        }
        synchronized (this) {
            if (careerFillOwners != null) {
                throw new IllegalStateException("Career fill owners were already initialized");
            }
            Map<Trader, CareerFillOwnerKind> bindings = buildCareerFillOwnerBindings(inputs);
            careerFillOwners = bindings;
        }
    }

    /** Returns a new limit order already bound to this world's sequence. */
    public Order createLimitOrder(OrderSide side, double price, int volume, Trader trader) {
        ensureOpen();
        if (model != null && model.isCareerSession()) {
            engineLock.lock();
            try {
                ensureOpen();
                StockMainAction.model.StockMarketModel.CareerOrderMutation mutation =
                        side == OrderSide.BUY
                                ? StockMainAction.model.StockMarketModel.CareerOrderMutation.CREATE_LIMIT_BUY
                                : StockMainAction.model.StockMarketModel.CareerOrderMutation.CREATE_LIMIT_SELL;
                assertCareerMutationAdmitted(mutation, null, trader);
                Order order = new Order(side, price, volume, trader, false, OrderType.LIMIT, clock);
                order.bindLogicalPlacementTick(model.getTimeStep());
                order.assignSequence(orderSequenceAllocator.nextSequence());
                return order;
            } finally {
                engineLock.unlock();
            }
        }
        Order order = new Order(side, price, volume, trader, false, OrderType.LIMIT, clock);
        engineLock.lock();
        try {
            ensureOpen();
            assertCareerMutationAdmitted(null, null, trader);
            if (model != null) order.bindLogicalPlacementTick(model.getTimeStep());
            order.assignSequence(orderSequenceAllocator.nextSequence());
            return order;
        } finally {
            engineLock.unlock();
        }
    }

    public long currentOrderSequence() {
        engineLock.lock();
        try {
            return orderSequenceAllocator.currentSequence();
        } finally {
            engineLock.unlock();
        }
    }

    public OrderSequenceState captureOrderSequenceState() {
        engineLock.lock();
        try {
            return orderSequenceAllocator.captureState();
        } finally {
            engineLock.unlock();
        }
    }

    /**
     * Atomically captures all working orders under the engine lock. The
     * resolver functions only translate already-existing identities to stable
     * strings; they must not mutate the owner world.
     */
    public List<WorkingOrderState> captureWorkingOrderStates(
            Function<Trader, String> ownerIdResolver,
            Function<UserAccount, String> accountIdResolver,
            String symbol,
            long currentTick) {
        java.util.Objects.requireNonNull(ownerIdResolver, "ownerIdResolver");
        java.util.Objects.requireNonNull(accountIdResolver, "accountIdResolver");
        if (symbol == null || symbol.isBlank()) throw new IllegalArgumentException("symbol is required");
        if (currentTick < 0) throw new IllegalArgumentException("currentTick must not be negative");
        engineLock.lock();
        try {
            List<WorkingOrderState> result = new ArrayList<>();
            captureWorkingLevels(buyLevels, result, ownerIdResolver, accountIdResolver,
                    symbol, currentTick);
            captureWorkingLevels(sellLevels, result, ownerIdResolver, accountIdResolver,
                    symbol, currentTick);
            result.sort(Comparator
                    .comparing(WorkingOrderState::side)
                    .thenComparing(WorkingOrderState::price)
                    .thenComparingLong(WorkingOrderState::sequence)
                    .thenComparing(WorkingOrderState::orderId));
            return List.copyOf(result);
        } finally {
            engineLock.unlock();
        }
    }

    private void captureWorkingLevels(
            NavigableMap<Double, Deque<Order>> levels,
            List<WorkingOrderState> result,
            Function<Trader, String> ownerIdResolver,
            Function<UserAccount, String> accountIdResolver,
            String symbol,
            long currentTick) {
        for (Deque<Order> level : levels.values()) {
            for (Order order : level) {
                long placementTick = order.getLogicalPlacementTick();
                long logicalAge = placementTick < 0
                        ? 0 : Math.max(0, currentTick - placementTick);
                long reserved = order.getSide() == OrderSide.BUY
                        ? toCents(order.getPrice()) * (long) order.getVolume()
                        : order.getVolume();
                result.add(new WorkingOrderState(
                        order.getId(),
                        requireStableId(ownerIdResolver.apply(order.getTrader()), "ownerId"),
                        requireStableId(accountIdResolver.apply(order.getTraderAccount()), "accountId"),
                        symbol,
                        order.getSide(),
                        order.getOrderType(),
                        order.getPrice(),
                        order.getOriginalVolume(),
                        order.getVolume(),
                        order.getStatus(),
                        order.getSequence(),
                        placementTick,
                        logicalAge,
                        order.getSide() == OrderSide.BUY ? "FROZEN_CASH_CENTS" : "FROZEN_SHARES",
                        reserved,
                        order.isSimulation()));
            }
        }
    }

    private static String requireStableId(String value, String field) {
        if (value == null || value.isBlank()) throw new IllegalStateException(field + " resolver returned blank");
        return value;
    }

    /** Detached working-order data; never contains Trader/UserAccount/Order references. */
    public record WorkingOrderState(
            String orderId,
            String ownerId,
            String accountId,
            String symbol,
            OrderSide side,
            OrderType orderType,
            double price,
            int originalVolume,
            int remainingVolume,
            OrderStatus status,
            long sequence,
            long logicalPlacementTick,
            long logicalAgeTicks,
            String reservationKind,
            long reservedAmount,
            boolean simulation) {
        public WorkingOrderState {
            if (orderId == null || orderId.isBlank() || ownerId == null || ownerId.isBlank()
                    || accountId == null || accountId.isBlank() || symbol == null || symbol.isBlank()
                    || side == null || orderType == null || status == null || !Double.isFinite(price)
                    || originalVolume <= 0 || remainingVolume <= 0 || remainingVolume > originalVolume
                    || sequence <= 0 || logicalPlacementTick < -1 || logicalAgeTicks < 0
                    || reservedAmount < 0 || reservationKind == null || reservationKind.isBlank()) {
                throw new IllegalArgumentException("invalid working order state");
            }
            orderId = orderId.strip();
            ownerId = ownerId.strip();
            accountId = accountId.strip();
            symbol = symbol.strip();
            reservationKind = reservationKind.strip();
        }
    }

    /** Restores the allocator against the currently registered working orders. */
    public void restoreOrderSequenceState(OrderSequenceState state) {
        assertRestoreMutationAllowed();
        java.util.Objects.requireNonNull(state, "state");
        engineLock.lock();
        try {
            long maxLive = validateRestoredOrdersLocked(state, ordersById.values(),
                    new HashSet<>(), new HashSet<>());
            orderSequenceAllocator.restoreState(state, maxLive);
        } finally {
            engineLock.unlock();
        }
    }

    /**
     * Sequence-only restore validation for a future queue reconstruction.
     * The supplied orders are checked but not inserted into the book.
     */
    public void restoreOrderSequenceState(OrderSequenceState state,
            Iterable<Order> restoredWorkingOrders) {
        assertRestoreMutationAllowed();
        java.util.Objects.requireNonNull(state, "state");
        java.util.Objects.requireNonNull(restoredWorkingOrders, "restoredWorkingOrders");
        engineLock.lock();
        try {
            Set<Long> sequences = new HashSet<>();
            Set<String> ids = new HashSet<>();
            long maxLive = validateRestoredOrdersLocked(state, ordersById.values(), sequences, ids);
            maxLive = Math.max(maxLive,
                    validateRestoredOrdersLocked(state, restoredWorkingOrders, sequences, ids));
            orderSequenceAllocator.restoreState(state, maxLive);
        } finally {
            engineLock.unlock();
        }
    }

    /**
     * Restore-only reconstruction of working orders into a fresh book.
     * Account reservations are expected to have been restored before this
     * method; this method never freezes, submits, allocates, matches, or
     * publishes an order.
     */
    public void restoreWorkingOrders(List<Order> restoredWorkingOrders,
            OrderSequenceState state) {
        assertRestoreMutationAllowed();
        java.util.Objects.requireNonNull(restoredWorkingOrders, "restoredWorkingOrders");
        java.util.Objects.requireNonNull(state, "state");
        engineLock.lock();
        List<Order> inserted = new ArrayList<>();
        try {
            ensureOpen();
            if (!ordersById.isEmpty() || !buyLevels.isEmpty() || !sellLevels.isEmpty()) {
                throw new IllegalStateException("working-order restore requires a fresh empty book");
            }
            List<Order> orders = List.copyOf(restoredWorkingOrders);
            Set<Long> sequences = new HashSet<>();
            Set<String> ids = new HashSet<>();
            validateRestoredOrdersLocked(state, orders, sequences, ids);
            for (Order order : orders) {
                if (order.getOrderType() != OrderType.LIMIT) {
                    throw new IllegalArgumentException("only limit orders can be working in the book");
                }
                addOrderLocked(order);
                inserted.add(order);
            }
            long maxLive = orders.stream().mapToLong(Order::getSequence).max()
                    .orElse(OrderSequenceState.INITIAL_LAST_ALLOCATED_SEQUENCE);
            orderSequenceAllocator.restoreState(state, maxLive);
        } catch (RuntimeException exception) {
            for (Order order : inserted) removeOrderLocked(order);
            throw exception;
        } finally {
            engineLock.unlock();
        }
    }

    /** Restores a Career owner cut with its exact book configuration and active orders. */
    public void restoreCareerOwnerState(CareerOrderBookOwnerSnapshot snapshot,
            List<Order> restoredWorkingOrders, OrderSequenceState state,
            StockMarketModel.CareerOrderBookRestorePermit permit) {
        java.util.Objects.requireNonNull(snapshot, "snapshot");
        java.util.Objects.requireNonNull(restoredWorkingOrders, "restoredWorkingOrders");
        java.util.Objects.requireNonNull(state, "state");
        java.util.Objects.requireNonNull(permit, "permit");
        if (model == null || !model.isCareerSession()) {
            throw new IllegalStateException("Career OrderBook restore requires its model owner");
        }
        model.assertRestoreMutationAllowed();
        List<Order> orders = List.copyOf(restoredWorkingOrders);
        List<CareerOrderBookOwnerSnapshot.WorkingOrder> expected = new ArrayList<>();
        appendCareerOrders(snapshot.buyLevels(), expected);
        appendCareerOrders(snapshot.sellLevels(), expected);
        if (orders.size() != expected.size()
                || state.lastAllocatedSequence() != snapshot.lastAllocatedOrderSequence()) {
            throw new IllegalArgumentException("Career OrderBook restore manifest differs");
        }
        for (int index = 0; index < orders.size(); index++) {
            Order order = orders.get(index);
            CareerOrderBookOwnerSnapshot.WorkingOrder saved = expected.get(index);
            if (order == null || !saved.orderId().equals(order.getId())
                    || order.getSide() != saved.side() || order.getOrderType() != saved.orderType()
                    || Double.compare(order.getPrice(), saved.price()) != 0
                    || order.getOriginalVolume() != saved.originalQuantity()
                    || order.getVolume() != saved.remainingQuantity()
                    || order.getStatus() != saved.status()
                    || order.getSequence() != saved.sequence()
                    || order.getTimestamp() != saved.timestamp()
                    || order.getLogicalPlacementTick() != saved.logicalPlacementTick()
                    || order.isSimulation() != saved.simulation()
                    || order.getTrader() == null
                    || order.getTraderAccount() != order.getTrader().getAccount()) {
                throw new IllegalArgumentException(
                        "Career OrderBook restored order differs from its owner snapshot");
            }
        }

        engineLock.lock();
        try {
            model.assertRestoreMutationAllowed();
            permit.consumeFor(model, this, snapshot);
            if (!ordersById.isEmpty() || !buyLevels.isEmpty() || !sellLevels.isEmpty()) {
                throw new IllegalStateException("Career OrderBook restore requires a fresh empty book");
            }
            restoreWorkingOrders(orders, state);
            matchingMode = snapshot.matchingMode();
            maxMarketSlippageRatio = snapshot.maxMarketSlippageRatio();
            if (!careerRestoredOwnerStateMatches(snapshot, orders)) {
                throw new IllegalStateException("Career OrderBook target readback failed");
            }
        } finally {
            engineLock.unlock();
        }
    }

    private boolean careerRestoredOwnerStateMatches(
            CareerOrderBookOwnerSnapshot snapshot, List<Order> restoredOrders) {
        if (matchingMode != snapshot.matchingMode()
                || Double.compare(maxMarketSlippageRatio,
                        snapshot.maxMarketSlippageRatio()) != 0
                || !orderSequenceAllocator.captureState().equals(
                        new OrderSequenceState(snapshot.lastAllocatedOrderSequence()))
                || ordersById.size() != restoredOrders.size()
                || activeOrderIdsBySequence.size() != restoredOrders.size()) {
            return false;
        }
        for (Order order : restoredOrders) {
            if (ordersById.get(order.getId()) != order
                    || !order.getId().equals(
                            activeOrderIdsBySequence.get(order.getSequence()))) {
                return false;
            }
        }
        int[] next = { 0 };
        return careerRestoredLevelsMatch(buyLevels, OrderSide.BUY, restoredOrders, next)
                && careerRestoredLevelsMatch(sellLevels, OrderSide.SELL, restoredOrders, next)
                && next[0] == restoredOrders.size();
    }

    private static boolean careerRestoredLevelsMatch(
            NavigableMap<Double, Deque<Order>> levels, OrderSide expectedSide,
            List<Order> restoredOrders, int[] next) {
        for (Map.Entry<Double, Deque<Order>> level : levels.entrySet()) {
            if (level.getKey() == null || level.getValue() == null || level.getValue().isEmpty()) {
                return false;
            }
            for (Order order : level.getValue()) {
                if (next[0] >= restoredOrders.size() || order == null
                        || order != restoredOrders.get(next[0]++)
                        || order.getSide() != expectedSide
                        || Double.compare(order.getPrice(), level.getKey()) != 0) {
                    return false;
                }
            }
        }
        return true;
    }

    private static void appendCareerOrders(
            List<CareerOrderBookOwnerSnapshot.PriceLevel> levels,
            List<CareerOrderBookOwnerSnapshot.WorkingOrder> target) {
        for (CareerOrderBookOwnerSnapshot.PriceLevel level : levels) {
            for (CareerOrderBookOwnerSnapshot.WorkingOrder order : level.orders()) {
                if (Double.compare(level.price(), order.price()) != 0) {
                    throw new IllegalArgumentException(
                            "Career OrderBook order price differs from its level");
                }
                target.add(order);
            }
        }
    }

    public double adjustPriceToUnit(double price) {
        if (!Double.isFinite(price) || price <= 0) {
            return 0.0;
        }
        double tick = getTickSize(price);
        return Math.round(Math.round(price / tick) * tick * 100.0) / 100.0;
    }

    public void submitBuyOrder(Order order, double currentPrice) {
        submitBuyOrderResult(order, currentPrice);
    }

    public void submitSellOrder(Order order, double currentPrice) {
        submitSellOrderResult(order, currentPrice);
    }

    public OrderSubmissionResult submitBuyOrderResult(Order order, double currentPrice) {
        return submitLimitOrder(order, OrderSide.BUY);
    }

    public OrderSubmissionResult submitSellOrderResult(Order order, double currentPrice) {
        return submitLimitOrder(order, OrderSide.SELL);
    }

    private OrderSubmissionResult submitLimitOrder(Order order, OrderSide expectedSide) {
        ensureOpen();
        if (careerOrderBookTradePublicationAuthority != null
                && careerOrderBookTradePublicationAuthority.hasPlayerLimitOrderHistory()) {
            return submitTrustedCareerLimitOrder(order, expectedSide);
        }
        boolean accepted = false;
        boolean reservationAcquired = false;
        boolean addedToBook = false;
        boolean careerAdmissionPassed = false;
        String failureReason = null;
        engineLock.lock();
        try {
            ensureOpen();
            StockMainAction.model.StockMarketModel.CareerOrderMutation mutation =
                    expectedSide == OrderSide.BUY
                            ? StockMainAction.model.StockMarketModel.CareerOrderMutation.SUBMIT_LIMIT_BUY
                            : StockMainAction.model.StockMarketModel.CareerOrderMutation.SUBMIT_LIMIT_SELL;
            assertCareerMutationAdmitted(mutation, null, order == null ? null : order.getTrader());
            careerAdmissionPassed = true;
            requireLimitOrder(order, expectedSide);
            double adjusted = adjustPriceToUnit(order.getPrice());
            if (adjusted <= 0) {
                order.markRejected();
                failureReason = "invalid adjusted price";
            } else {
                order.setPrice(adjusted);
                PublicMarketActivityJournal.PreparedEvent activity =
                        preparePublicActivityLocked(
                                PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED,
                                expectedSide, adjusted, order.getVolume());
                UserAccount account = order.getTraderAccount();
                reservationAcquired = expectedSide == OrderSide.BUY
                        ? account.freezeFunds(adjusted * order.getVolume())
                        : account.freezeStocks(order.getVolume());
                if (!reservationAcquired) {
                    order.markRejected();
                    failureReason = expectedSide == OrderSide.BUY
                            ? "insufficient funds" : "insufficient stocks";
                } else {
                    assignSequenceForAcceptanceLocked(order);
                    if (model != null) order.bindLogicalPlacementTick(model.getTimeStep());
                    addOrderLocked(order);
                    addedToBook = true;
                    order.markOpen();
                    accepted = true;
                    commitPublicActivityLocked(activity);
                }
            }
        } catch (RuntimeException ex) {
            if (model != null && model.isCareerSession() && !careerAdmissionPassed) {
                throw ex;
            }
            if (addedToBook) {
                removeOrderLocked(order);
            }
            if (reservationAcquired) {
                releaseReservation(order, expectedSide);
            }
            accepted = false;
            if (order != null) {
                order.markRejected();
            }
            failureReason = isCareerInformationRoute()
                    ? CareerTradeFailureMessages.INTERNAL_FAILURE : ex.getMessage();
            safeLog("Order rejected: " + ex.getMessage(), "ORDER_SUBMIT");
        } finally {
            engineLock.unlock();
        }
        if (accepted) {
            notifyBookChanged();
        }
        return new OrderSubmissionResult(order == null ? null : order.getId(), accepted,
                playerFacingFailureReason(failureReason));
    }

    private OrderSubmissionResult submitTrustedCareerLimitOrder(
            Order order, OrderSide expectedSide) {
        ensureOpen();
        boolean accepted = false;
        boolean accountMutationStarted = false;
        boolean accountReserved = false;
        boolean accountRollbackProven = false;
        boolean bookMutationStarted = false;
        boolean failureLatched = false;
        String failureReason = null;
        StockMarketModel.CareerPlayerLimitOrderIntent intent = null;
        engineLock.lock();
        try {
            ensureOpen();
            StockMainAction.model.StockMarketModel.CareerOrderMutation mutation =
                    expectedSide == OrderSide.BUY
                            ? StockMainAction.model.StockMarketModel.CareerOrderMutation.SUBMIT_LIMIT_BUY
                            : StockMainAction.model.StockMarketModel.CareerOrderMutation.SUBMIT_LIMIT_SELL;
            assertCareerMutationAdmitted(mutation, null, order == null ? null : order.getTrader());
            intent = careerOrderBookTradePublicationAuthority.currentPlayerLimitOrderIntent(
                    this, order, expectedSide);
            requireLimitOrder(order, expectedSide);
            double adjusted = adjustPriceToUnit(order.getPrice());
            if (adjusted <= 0.0) {
                if (intent != null) {
                    careerOrderBookTradePublicationAuthority.publishPlayerLimitOrderRejected(
                            this, intent,
                            StockMarketModel.CareerPlayerLimitOrderRejectionCategory.PRICE_NOT_TRADEABLE);
                }
                failureReason = "invalid adjusted price";
            } else {
                order.setPrice(adjusted);
                PublicMarketActivityJournal.PreparedEvent activity = preparePublicActivityLocked(
                        PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED,
                        expectedSide, adjusted, order.getVolume());
                StockMainAction.model.account.AccountLedger.CareerMutationOutcome outcome;
                accountMutationStarted = true;
                outcome = expectedSide == OrderSide.BUY
                        ? careerOrderBookTradePublicationAuthority.reserveCareerOrderFunds(
                                this, order.getTrader(), adjusted * order.getVolume())
                        : careerOrderBookTradePublicationAuthority.reserveCareerOrderStocks(
                                this, order.getTrader(), order.getVolume());
                if (outcome.status()
                        == StockMainAction.model.account.AccountLedger.TradeSettlementStatus.NOT_COMMITTED) {
                    if (intent != null) {
                        careerOrderBookTradePublicationAuthority.publishPlayerLimitOrderRejected(
                                this, intent, classifyCareerOrderRejection(
                                        outcome.mutation() == null ? null
                                                : outcome.mutation().failureReason(), expectedSide));
                    }
                    failureReason = careerAccountFailureReason(outcome, expectedSide);
                    accountRollbackProven = true;
                } else if (outcome.status()
                        != StockMainAction.model.account.AccountLedger.TradeSettlementStatus.SUCCESS) {
                    accountReserved = outcome.status()
                            == StockMainAction.model.account.AccountLedger.TradeSettlementStatus
                                    .COMMITTED_WITH_AUDIT_FAILURE;
                    Throwable failure = outcome.failure() == null
                            ? new IllegalStateException("Career account outcome is unknown")
                            : outcome.failure();
                    if (intent != null) {
                        careerOrderBookTradePublicationAuthority.markPlayerLimitIntentInDoubt(
                                this, intent, failure);
                    } else {
                        careerOrderBookTradePublicationAuthority.failCareerOrderMutation(
                                this, failure);
                    }
                    failureLatched = true;
                    throw new IllegalStateException(CareerTradeFailureMessages.INTERNAL_FAILURE);
                } else {
                    accountReserved = true;
                    assignSequenceForAcceptanceLocked(order);
                    if (model != null) order.bindLogicalPlacementTick(model.getTimeStep());
                    bookMutationStarted = true;
                    addOrderLocked(order);
                    order.markOpen();
                    if (intent != null) {
                        careerOrderBookTradePublicationAuthority.publishPlayerLimitOrderAccepted(
                                this, intent, order, adjusted);
                    }
                    commitPublicActivityLocked(activity);
                    accepted = true;
                    failureReason = null;
                }
            }
        } catch (RuntimeException | Error failure) {
            if (!failureLatched) {
                if (accepted || bookMutationStarted) {
                    if (intent != null) {
                        careerOrderBookTradePublicationAuthority.markPlayerLimitIntentInDoubt(
                                this, intent, failure);
                    } else {
                        careerOrderBookTradePublicationAuthority.failCareerOrderMutation(
                                this, failure);
                    }
                    failureLatched = true;
                } else if (accountMutationStarted && accountReserved) {
                    try {
                        StockMainAction.model.account.AccountLedger.CareerMutationOutcome release =
                                expectedSide == OrderSide.BUY
                                        ? careerOrderBookTradePublicationAuthority.releaseCareerOrderFunds(
                                                this, order.getTrader(),
                                                order.getPrice() * order.getVolume())
                                        : careerOrderBookTradePublicationAuthority.releaseCareerOrderStocks(
                                                this, order.getTrader(), order.getVolume());
                        if (release.status()
                                == StockMainAction.model.account.AccountLedger.TradeSettlementStatus.SUCCESS) {
                            accountReserved = false;
                            accountRollbackProven = true;
                        } else {
                            Throwable releaseFailure = release.failure() == null
                                    ? failure : release.failure();
                            if (intent != null) {
                                careerOrderBookTradePublicationAuthority.markPlayerLimitIntentInDoubt(
                                        this, intent, releaseFailure);
                            } else {
                                careerOrderBookTradePublicationAuthority.failCareerOrderMutation(
                                        this, releaseFailure);
                            }
                            failureLatched = true;
                        }
                    } catch (RuntimeException | Error releaseFailure) {
                        if (releaseFailure != failure) failure.addSuppressed(releaseFailure);
                        if (intent != null) {
                            careerOrderBookTradePublicationAuthority.markPlayerLimitIntentInDoubt(
                                    this, intent, failure);
                        } else {
                            careerOrderBookTradePublicationAuthority.failCareerOrderMutation(
                                    this, failure);
                        }
                        failureLatched = true;
                    }
                }
            }
            if (accepted || accountReserved || bookMutationStarted || failureLatched) {
                throw failure;
            }
            if (accountMutationStarted && !accountRollbackProven) throw failure;
            failureReason = model != null && model.isCareerSession()
                    ? CareerTradeFailureMessages.INTERNAL_FAILURE : failure.getMessage();
        } finally {
            engineLock.unlock();
        }
        if (accepted) notifyBookChanged();
        return new OrderSubmissionResult(order == null ? null : order.getId(), accepted,
                playerFacingFailureReason(failureReason));
    }

    private static StockMainAction.model.StockMarketModel.CareerPlayerLimitOrderRejectionCategory
            classifyCareerOrderRejection(String reason, OrderSide side) {
        if (reason != null && reason.toLowerCase(java.util.Locale.ROOT).contains("insufficient")) {
            return side == OrderSide.BUY
                    ? StockMainAction.model.StockMarketModel.CareerPlayerLimitOrderRejectionCategory.INSUFFICIENT_FUNDS
                    : StockMainAction.model.StockMarketModel.CareerPlayerLimitOrderRejectionCategory.INSUFFICIENT_STOCKS;
        }
        return StockMainAction.model.StockMarketModel.CareerPlayerLimitOrderRejectionCategory.ORDER_BOOK_REJECTED;
    }

    private static String careerAccountFailureReason(
            StockMainAction.model.account.AccountLedger.CareerMutationOutcome outcome,
            OrderSide side) {
        if (outcome.mutation() != null && outcome.mutation().failureReason() != null) {
            String reason = outcome.mutation().failureReason();
            if (reason.toLowerCase(java.util.Locale.ROOT).contains("insufficient")) {
                return side == OrderSide.BUY ? "insufficient funds" : "insufficient stocks";
            }
        }
        return CareerTradeFailureMessages.INTERNAL_FAILURE;
    }

    public boolean submitFokBuyOrder(double price, int volume, Trader trader) {
        return submitFokBuyOrderResult(price, volume, trader).isFilled();
    }

    public boolean submitFokSellOrder(double price, int volume, Trader trader) {
        return submitFokSellOrderResult(price, volume, trader).isFilled();
    }

    public ExecutionResult submitFokBuyOrderResult(double price, int volume, Trader trader) {
        ensureOpen();
        return executeFok(OrderSide.BUY, price, volume, trader);
    }

    public ExecutionResult submitFokSellOrderResult(double price, int volume, Trader trader) {
        ensureOpen();
        return executeFok(OrderSide.SELL, price, volume, trader);
    }

    private ExecutionResult executeFok(OrderSide side, double price, int volume, Trader trader) {
        if (model == null || !model.isCareerSession()) {
            validateImmediateOrder(price, volume, trader);
        }
        double limitPrice = adjustPriceToUnit(price);
        List<CommittedTrade> trades = new ArrayList<>();
        CompletableFuture<Void> publication = CompletableFuture.completedFuture(null);
        boolean committed = false;
        Throwable committedEngineFailure = null;
        AccountLedger.TradeSettlementStatus settlementFailureStatus = null;
        Throwable settlementFailureCause = null;
        StockMarketModel.CareerOrderBookTradePublicationAuthority settlementAuthority =
                careerHistoryAuthority();
        long totalCents = 0;
        String failureReason = null;
        engineLock.lock();
        try {
            ensureOpen();
            StockMainAction.model.StockMarketModel.CareerOrderMutation mutation =
                    side == OrderSide.BUY
                            ? StockMainAction.model.StockMarketModel.CareerOrderMutation.FOK_BUY
                            : StockMainAction.model.StockMarketModel.CareerOrderMutation.FOK_SELL;
            assertCareerMutationAdmitted(mutation, null, trader);
            if (model != null && model.isCareerSession()) {
                validateImmediateOrder(price, volume, trader);
            }
            ExecutionPlan plan = buildFokPlanLocked(side, limitPrice, volume);
            if (!plan.isComplete()) {
                failureReason = plan.rejectionReason();
            } else if (!counterpartyReservationsCoverPlan(plan)) {
                failureReason = "counterparty reservation invariant failed";
            } else {
                long plannedTotalCents = 0;
                for (ExecutionPlan.Fill fill : plan.fills()) {
                    plannedTotalCents = Math.addExact(plannedTotalCents,
                            Math.multiplyExact(toCents(fill.executionPrice()), fill.quantity()));
                }
                List<PlannedCommit> commits = new ArrayList<>(plan.fills().size());
                List<UserAccount.TradeSettlement> settlements = new ArrayList<>(plan.fills().size());
                List<StockMarketModel.CareerOrderBookTradePublicationAuthority.SettlementPlanEntry>
                        settlementPlanEntries = new ArrayList<>(plan.fills().size());
                List<PublicMarketActivityJournal.Draft> activityDrafts =
                        new ArrayList<>(plan.fills().size());
                List<AccountLedger.TradePositionReceipt> positionReceipts = List.of();
                for (ExecutionPlan.Fill fill : plan.fills()) {
                    Order resting = fill.restingOrder();
                    int quantity = fill.quantity();
                    double executionPrice = fill.executionPrice();
                    Order synthetic = side == OrderSide.BUY
                            ? model != null && model.isCareerSession()
                                    ? Order.createFokBuyOrder(limitPrice, quantity, trader, clock)
                                    : Order.createFokBuyOrder(limitPrice, quantity, trader)
                            : model != null && model.isCareerSession()
                                    ? Order.createFokSellOrder(limitPrice, quantity, trader, clock)
                                    : Order.createFokSellOrder(limitPrice, quantity, trader);
                    Order buy = side == OrderSide.BUY ? synthetic : resting;
                    Order sell = side == OrderSide.SELL ? synthetic : resting;
                    commits.add(new PlannedCommit(buy, sell, executionPrice, quantity,
                            side == OrderSide.BUY, OrderType.FOK));
                    settlements.add(new UserAccount.TradeSettlement(
                            buy.getTraderAccount(), sell.getTraderAccount(),
                            buy.getPrice() * quantity, executionPrice * quantity,
                            quantity, true, true));
                    settlementPlanEntries.add(
                            new StockMarketModel.CareerOrderBookTradePublicationAuthority
                                    .SettlementPlanEntry(
                                            new StockMarketModel.CareerOrderBookTradePublicationAuthority
                                                    .TradePair(buy, sell),
                                            executionPrice, quantity, true, true,
                                            buy.getSequence(), sell.getSequence()));
                    activityDrafts.add(new PublicMarketActivityJournal.Draft(
                            PublicMarketActivityEvent.Kind.TRADE_SETTLED,
                            side == OrderSide.BUY ? OrderSide.BUY : OrderSide.SELL,
                            executionPrice, quantity));
                }
                CareerSettlementPlanProof trustedSettlementPlanProof = null;
                boolean careerSettlement = settlementAuthority != null;
                if (careerSettlement) {
                    try {
                        trustedSettlementPlanProof = createCareerFokSettlementPlanProof(
                                plan, trader, limitPrice, commits, settlements,
                                settlementPlanEntries);
                    } catch (RuntimeException | Error preflightFailure) {
                        safeLog("FOK settlement plan was not accepted", "ORDER_INVARIANT");
                        return executionResult(volume, 0, 0,
                                CareerTradeFailureMessages.INTERNAL_FAILURE);
                    }
                }
                PublicMarketActivityJournal.PreparedEvent[] preparedActivities =
                        preparePublicActivityBatchLocked(activityDrafts);
                StockMarketModel.CareerPlayerTradeHistoryReservation[] historyReservations = null;
                boolean playerTradeHistory = settlementAuthority != null
                        && settlementAuthority.hasCommittedPlayerTradeHistory();
                boolean trustedLimitOrderHistory = settlementAuthority != null
                        && settlementAuthority.hasPlayerLimitOrderHistory();
                if (trustedLimitOrderHistory && !playerTradeHistory) {
                    IllegalStateException missingTradeOwner = new IllegalStateException(
                            "Career player limit-order history requires the trade-history owner");
                    settlementAuthority.failCareerOrderMutation(this, missingTradeOwner);
                    throw missingTradeOwner;
                }
                trades = new ArrayList<>(commits.size());
                List<List<StockMarketModel.CareerPlayerLimitOrderReservation>>
                        limitOrderReservationsByTrade = new ArrayList<>(commits.size());
                if (careerSettlement) {
                    List<StockMarketModel.CareerOrderBookTradePublicationAuthority.TradePair> pairs =
                            commits.stream().map(commit ->
                                    new StockMarketModel.CareerOrderBookTradePublicationAuthority.TradePair(
                                            commit.buy(), commit.sell())).toList();
                    historyReservations = settlementAuthority.preparePlayerTradeHistoryBatch(this, pairs);
                }
                if (trustedLimitOrderHistory) {
                    try {
                        for (PlannedCommit commit : commits) {
                            limitOrderReservationsByTrade.add(
                                    prepareCareerPlayerLimitOrderFillReservations(
                                            settlementAuthority, commit.buy(), commit.sell(),
                                            commit.volume()));
                        }
                    } catch (RuntimeException | Error reservationFailure) {
                        Throwable failureToLatch = reservationFailure;
                        try {
                            for (int tradeIndex = limitOrderReservationsByTrade.size() - 1;
                                    tradeIndex >= 0; tradeIndex--) {
                                List<StockMarketModel.CareerPlayerLimitOrderReservation> prepared =
                                        limitOrderReservationsByTrade.get(tradeIndex);
                                try {
                                    releaseCareerPlayerLimitOrderReservations(
                                            settlementAuthority, prepared);
                                } catch (RuntimeException | Error releaseFailure) {
                                    failureToLatch = mergeCloseFailure(
                                            failureToLatch, releaseFailure);
                                    for (int reservationIndex = 0;
                                            reservationIndex < prepared.size(); reservationIndex++) {
                                        StockMarketModel.CareerPlayerLimitOrderReservation reservation =
                                                prepared.get(reservationIndex);
                                        try {
                                            settlementAuthority
                                                    .markPlayerLimitOrderReservationInDoubtIfPrepared(
                                                            this, reservation);
                                        } catch (RuntimeException | Error doubtFailure) {
                                            failureToLatch = mergeCloseFailure(
                                                    failureToLatch, doubtFailure);
                                        }
                                    }
                                }
                            }
                            if (careerSettlement) {
                                try {
                                    releaseCareerHistoryReservations(
                                            settlementAuthority, historyReservations);
                                } catch (RuntimeException | Error releaseFailure) {
                                    failureToLatch = mergeCloseFailure(
                                            failureToLatch, releaseFailure);
                                    if (historyReservations != null) {
                                        for (int reservationIndex = 0;
                                                reservationIndex < historyReservations.length;
                                                reservationIndex++) {
                                            StockMarketModel.CareerPlayerTradeHistoryReservation reservation =
                                                    historyReservations[reservationIndex];
                                        try {
                                                settlementAuthority
                                                        .markPlayerTradeHistoryReservationInDoubtIfPrepared(
                                                                this, reservation);
                                        } catch (RuntimeException | Error doubtFailure) {
                                                failureToLatch = mergeCloseFailure(
                                                        failureToLatch, doubtFailure);
                                            }
                                        }
                                    }
                                }
                            }
                        } catch (RuntimeException | Error cleanupFailure) {
                            failureToLatch = mergeCloseFailure(failureToLatch, cleanupFailure);
                        } finally {
                            try {
                                settlementAuthority.failCareerOrderMutation(
                                        this, failureToLatch);
                            } catch (RuntimeException | Error latchFailure) {
                                addCloseSuppressed(failureToLatch, latchFailure);
                            }
                        }
                        throw reservationFailure;
                    }
                }
                UserAccount initiator = trader.getAccount();
                boolean reserved = false;
                boolean reservationsResolved = false;
                boolean initiatorReservationAttempted = false;
                try {
                    if (trustedLimitOrderHistory) {
                        initiatorReservationAttempted = true;
                        AccountLedger.CareerMutationOutcome reservationOutcome = side == OrderSide.BUY
                                ? settlementAuthority.reserveCareerOrderFunds(
                                        this, trader, limitPrice * volume)
                                : settlementAuthority.reserveCareerOrderStocks(
                                        this, trader, volume);
                        if (reservationOutcome.status()
                                == AccountLedger.TradeSettlementStatus.SUCCESS) {
                            reserved = true;
                        } else if (reservationOutcome.status()
                                == AccountLedger.TradeSettlementStatus.NOT_COMMITTED) {
                            try {
                                releaseCareerHistoryReservations(
                                        settlementAuthority, historyReservations);
                                releaseAllCareerPlayerLimitOrderReservations(
                                        settlementAuthority, limitOrderReservationsByTrade);
                                reservationsResolved = true;
                            } catch (RuntimeException | Error releaseFailure) {
                                reservationsResolved = true;
                                markCareerOrderReservationsInDoubtAndFailClosed(
                                        settlementAuthority, historyReservations,
                                        limitOrderReservationsByTrade, releaseFailure);
                                throw new IllegalStateException(
                                        CareerTradeFailureMessages.INTERNAL_FAILURE,
                                        releaseFailure);
                            }
                            failureReason = careerAccountFailureReason(reservationOutcome, side);
                        } else {
                            Throwable cause = reservationOutcome.failure() == null
                                    ? new IllegalStateException(
                                            "FOK initiator reservation outcome is unknown")
                                    : reservationOutcome.failure();
                            markCareerOrderReservationsInDoubtAndFailClosed(
                                    settlementAuthority, historyReservations,
                                    limitOrderReservationsByTrade, cause);
                            reservationsResolved = true;
                            throw new IllegalStateException(
                                    CareerTradeFailureMessages.INTERNAL_FAILURE, cause);
                        }
                    } else {
                        reserved = side == OrderSide.BUY
                                ? initiator.freezeFunds(limitPrice * volume)
                                : initiator.freezeStocks(volume);
                    }
                } catch (RuntimeException | Error failure) {
                    try {
                        if (trustedLimitOrderHistory && !reservationsResolved) {
                            if (initiatorReservationAttempted) {
                                markCareerOrderReservationsInDoubtAndFailClosed(
                                        settlementAuthority, historyReservations,
                                        limitOrderReservationsByTrade, failure);
                            } else {
                                try {
                                    releaseCareerHistoryReservations(
                                            settlementAuthority, historyReservations);
                                    releaseAllCareerPlayerLimitOrderReservations(
                                            settlementAuthority, limitOrderReservationsByTrade);
                                    reservationsResolved = true;
                                } catch (RuntimeException | Error cleanupFailure) {
                                    addCloseSuppressed(failure, cleanupFailure);
                                    markCareerOrderReservationsInDoubtAndFailClosed(
                                            settlementAuthority, historyReservations,
                                            limitOrderReservationsByTrade, failure);
                                }
                            }
                        } else if (careerSettlement && !reservationsResolved) {
                            try {
                                releaseCareerHistoryReservations(
                                        settlementAuthority, historyReservations);
                                reservationsResolved = true;
                            } catch (RuntimeException | Error cleanupFailure) {
                                addCloseSuppressed(failure, cleanupFailure);
                            markCareerOrderReservationsInDoubtAndFailClosed(
                                    settlementAuthority, historyReservations, null, failure);
                            }
                        }
                    } catch (RuntimeException | Error cleanupFailure) {
                        addCloseSuppressed(failure, cleanupFailure);
                    } finally {
                        if (trustedLimitOrderHistory) {
                            try {
                                settlementAuthority.failCareerOrderMutation(this, failure);
                            } catch (RuntimeException | Error latchFailure) {
                                addCloseSuppressed(failure, latchFailure);
                            }
                        }
                    }
                    throw failure;
                }
                if (!reserved) {
                    if (careerSettlement && !trustedLimitOrderHistory) {
                        releaseCareerHistoryReservations(settlementAuthority, historyReservations);
                    }
                    if (!trustedLimitOrderHistory) {
                        failureReason = side == OrderSide.BUY
                                ? "insufficient funds" : "insufficient stocks";
                    }
                } else {
                    if (careerSettlement) {
                        AccountLedger.TradeSettlementOutcome outcome = null;
                        Throwable settlementAttemptFailure = null;
                        try {
                            outcome = settlementAuthority.settleCareerTrades(
                                    this, settlements, settlementPlanEntries, historyReservations,
                                    trustedSettlementPlanProof);
                        } catch (RuntimeException | Error unknownFailure) {
                            settlementAttemptFailure = unknownFailure;
                        }
                        AccountLedger.TradeSettlementStatus outcomeStatus = outcome == null
                                ? AccountLedger.TradeSettlementStatus.UNKNOWN : outcome.status();
                        settlementFailureCause = outcome == null
                                ? settlementAttemptFailure : outcome.failure();
                        if (outcomeStatus == AccountLedger.TradeSettlementStatus.NOT_COMMITTED) {
                            try {
                                releaseCareerHistoryReservations(
                                        settlementAuthority, historyReservations);
                                releaseAllCareerPlayerLimitOrderReservations(
                                        settlementAuthority, limitOrderReservationsByTrade);
                                reservationsResolved = true;
                            } catch (RuntimeException | Error releaseFailure) {
                                reservationsResolved = true;
                                markCareerOrderReservationsInDoubtAndFailClosed(
                                        settlementAuthority, historyReservations,
                                        limitOrderReservationsByTrade, releaseFailure);
                                throw new IllegalStateException(
                                        CareerTradeFailureMessages.INTERNAL_FAILURE,
                                        releaseFailure);
                            }
                            if (trustedLimitOrderHistory) {
                                AccountLedger.CareerMutationOutcome released;
                                try {
                                    released = side == OrderSide.BUY
                                            ? settlementAuthority.releaseCareerOrderFunds(
                                                    this, trader, limitPrice * volume)
                                            : settlementAuthority.releaseCareerOrderStocks(
                                                    this, trader, volume);
                                } catch (RuntimeException | Error releaseFailure) {
                                    markCareerOrderReservationsInDoubtAndFailClosed(
                                            settlementAuthority, historyReservations,
                                            limitOrderReservationsByTrade, releaseFailure);
                                    throw new IllegalStateException(
                                            CareerTradeFailureMessages.INTERNAL_FAILURE,
                                            releaseFailure);
                                }
                                if (released.status()
                                        != AccountLedger.TradeSettlementStatus.SUCCESS) {
                                    Throwable releaseFailure = released.failure() == null
                                            ? new IllegalStateException(
                                                    "FOK initiator reservation release is unproven")
                                            : released.failure();
                                    markCareerOrderReservationsInDoubtAndFailClosed(
                                            settlementAuthority, historyReservations,
                                            limitOrderReservationsByTrade, releaseFailure);
                                    throw new IllegalStateException(
                                            CareerTradeFailureMessages.INTERNAL_FAILURE,
                                            releaseFailure);
                                }
                            } else {
                                releaseImmediateReservation(initiator, side, limitPrice, volume);
                            }
                            failureReason = CareerTradeFailureMessages.INTERNAL_FAILURE;
                            safeLog("FOK settlement was not committed", "ORDER_INVARIANT");
                        } else if (outcomeStatus == AccountLedger.TradeSettlementStatus.UNKNOWN) {
                            try {
                                settlementFailureCause = markCareerOrderReservationsInDoubtBestEffort(
                                        settlementAuthority, historyReservations,
                                        limitOrderReservationsByTrade, settlementFailureCause);
                            } catch (RuntimeException | Error markerProcessingFailure) {
                                settlementFailureCause = mergeCloseFailure(
                                        settlementFailureCause, markerProcessingFailure);
                            }
                            try {
                                settlementAuthority.beginCareerSettlementFailure(
                                        this, outcomeStatus, settlementFailureCause);
                            } catch (RuntimeException | Error beginFailure) {
                                Throwable failureToLatch = mergeCloseFailure(
                                        settlementFailureCause, beginFailure);
                                try {
                                    settlementAuthority.failCareerOrderMutation(
                                            this, failureToLatch);
                                } catch (RuntimeException | Error latchFailure) {
                                    addCloseSuppressed(failureToLatch, latchFailure);
                                }
                                throw beginFailure;
                            }
                            settlementFailureStatus = outcomeStatus;
                        } else {
                            committed = true;
                            totalCents = plannedTotalCents;
                            positionReceipts = outcome.positionReceipts();
                            settlementAuthority.markPlayerTradeHistorySettled(this, historyReservations);
                            if (outcomeStatus
                                    == AccountLedger.TradeSettlementStatus.COMMITTED_WITH_AUDIT_FAILURE) {
                                settlementFailureStatus = outcomeStatus;
                            }
                        }
                    } else {
                        try {
                            positionReceipts = UserAccount.settleTradesWithPositionReceipts(settlements);
                            committed = true;
                            totalCents = plannedTotalCents;
                        } catch (RuntimeException ex) {
                            releaseImmediateReservation(initiator, side, limitPrice, volume);
                            failureReason = isCareerInformationRoute()
                                    ? CareerTradeFailureMessages.INTERNAL_FAILURE
                                    : "FOK settlement failed: " + ex.getMessage();
                            safeLog("FOK settlement failed: " + ex.getMessage(), "ORDER_INVARIANT");
                        }
                    }
                    if (committed) {
                        positionReceipts = requirePositionReceipts(
                                positionReceipts, commits.size());
                        for (int index = 0; index < commits.size(); index++) {
                            PlannedCommit commit = commits.get(index);
                            CommittedTrade committedTrade = committedTrade(commit.buy(), commit.sell(),
                                    commit.price(), commit.volume(), commit.buyerInitiated(),
                                    commit.type(), commit.price(), careerSettlement
                                            ? historyReservations[index] : null,
                                    trustedLimitOrderHistory
                                            ? limitOrderReservationsByTrade.get(index) : List.of());
                            trades.add(committedTrade.withPositionReceipt(
                                    positionReceipts.get(index)));
                        }
                        try (CareerPublicActivityFailureDeferral ignored =
                                     deferCareerPublicActivityFailureLatch()) {
                            for (int index = 0; index < commits.size(); index++) {
                                commitPublicActivityLocked(preparedActivities[index]);
                            }
                            for (int index = 0; index < commits.size(); index++) {
                                PlannedCommit commit = commits.get(index);
                                applyBookFillLocked(commit.buy(), commit.sell(),
                                        commit.price(), commit.volume(), commit.buyerInitiated(),
                                        commit.type(), commit.price(), null);
                                if (careerSettlement) {
                                    CommittedTrade base = trades.get(index);
                                    String transactionId = UUID.randomUUID().toString();
                                    TradeExecuted event = tradeExecuted(base, transactionId);
                                    Transaction transaction = createTransaction(base, transactionId);
                                    CareerTransactionHistoryOwnerSnapshot.TransactionValue
                                            immutableValue = settlementAuthority
                                                    .prepareTransactionHistoryValue(
                                                            this, transaction,
                                                            base.logicalTick());
                                    trades.set(index, base.withCareerPublication(
                                            event, transaction, immutableValue));
                                }
                            }
                            if (settlementFailureStatus
                                    == AccountLedger.TradeSettlementStatus.COMMITTED_WITH_AUDIT_FAILURE) {
                                settlementAuthority.beginCareerSettlementFailure(this,
                                        settlementFailureStatus, settlementFailureCause);
                            }
                        }
                        publication = enqueueCommittedTradesLocked(trades);
                    }
                }
            }
        } catch (RuntimeException | Error failure) {
            if (model != null && model.isCareerSession() && committed) {
                committedEngineFailure = failure;
            } else {
                throw failure;
            }
        } finally {
            engineLock.unlock();
        }
        if (committedEngineFailure != null) {
            failClosedAfterCommittedEngineFailure(trades, committedEngineFailure);
        }
        if (settlementFailureStatus != null) {
            finishCareerSettlementFailure(trades, publication, settlementAuthority,
                    settlementFailureStatus);
        }
        if (committed) {
            finishCommittedTrades(trades, publication);
            notifyBookChanged();
        }
        return executionResult(volume, committed ? volume : 0,
                committed ? totalCents : 0, failureReason);
    }

    public void processOrders(Stock stock) {
        ensureOpen();
        List<CommittedTrade> trades = new ArrayList<>();
        CompletableFuture<Void> publication = CompletableFuture.completedFuture(null);
        Throwable committedEngineFailure = null;
        SettlementCommitMarker settlementCommitMarker = new SettlementCommitMarker();
        AccountLedger.TradeSettlementStatus settlementFailureStatus = null;
        StockMarketModel.CareerOrderBookTradePublicationAuthority settlementAuthority =
                careerHistoryAuthority();
        engineLock.lock();
        try {
            ensureOpen();
            assertCareerMutationAdmitted(
                    StockMainAction.model.StockMarketModel.CareerOrderMutation.PROCESS_ORDERS,
                    stock, null);
            while (!buyLevels.isEmpty() && !sellLevels.isEmpty()) {
                Order buy = firstOrder(buyLevels);
                Order sell = firstOrder(sellLevels);
                if (buy == null || sell == null || buy.getPrice() < sell.getPrice()) {
                    break;
                }
                int quantity = Math.min(buy.getVolume(), sell.getVolume());
                double price = adjustPriceToUnit(
                        buy.getSequence() < sell.getSequence() ? buy.getPrice() : sell.getPrice());
                if (!reservationsCover(buy, sell, quantity)) {
                    safeLog("Settlement reservation invariant failed", "ORDER_INVARIANT");
                    break;
                }

                AccountLedger.TradeSettlementStatus settlementStatus = commitFillLocked(buy, sell, price, quantity,
                        true, true, buy.getSequence() > sell.getSequence(),
                        OrderType.LIMIT, price, stock, trades, settlementCommitMarker);
                if (settlementStatus == AccountLedger.TradeSettlementStatus.UNKNOWN
                        || settlementStatus
                                == AccountLedger.TradeSettlementStatus.COMMITTED_WITH_AUDIT_FAILURE) {
                    settlementFailureStatus = settlementStatus;
                    break;
                }
                if (settlementStatus == AccountLedger.TradeSettlementStatus.NOT_COMMITTED) break;
            }
            publication = enqueueCommittedTradesLocked(trades);
        } catch (RuntimeException | Error failure) {
            if (model != null && model.isCareerSession()
                    && (settlementCommitMarker.committed || !trades.isEmpty())) {
                committedEngineFailure = failure;
            } else {
                throw failure;
            }
        } finally {
            engineLock.unlock();
        }
        if (committedEngineFailure != null) {
            failClosedAfterCommittedEngineFailure(trades, committedEngineFailure);
        }
        if (settlementFailureStatus != null) {
            finishCareerSettlementFailure(trades, publication, settlementAuthority,
                    settlementFailureStatus);
        }
        if (!trades.isEmpty()) {
            finishCommittedTrades(trades, publication);
            notifyBookChanged();
        }
    }

    public ExecutionResult marketBuy(Trader trader, int quantity) {
        ensureOpen();
        if (model == null || !model.isCareerSession()) validateMarketRequest(trader, quantity);
        List<CommittedTrade> trades = new ArrayList<>();
        CompletableFuture<Void> publication = CompletableFuture.completedFuture(null);
        int filled = 0;
        long totalCents = 0;
        String reason = null;
        Throwable committedEngineFailure = null;
        SettlementCommitMarker settlementCommitMarker = new SettlementCommitMarker();
        AccountLedger.TradeSettlementStatus settlementFailureStatus = null;
        StockMarketModel.CareerOrderBookTradePublicationAuthority settlementAuthority =
                careerHistoryAuthority();
        engineLock.lock();
        try {
            ensureOpen();
            assertCareerMutationAdmitted(
                    StockMainAction.model.StockMarketModel.CareerOrderMutation.MARKET_BUY,
                    null, trader);
            if (model != null && model.isCareerSession()) validateMarketRequest(trader, quantity);
            double reference = modelStockPriceOrBest(false);
            double maximumPrice = reference * (1 + maxMarketSlippageRatio);
            while (filled < quantity && !sellLevels.isEmpty()) {
                Order sell = firstOrder(sellLevels);
                if (sell.getPrice() > maximumPrice) {
                    reason = "slippage limit reached";
                    break;
                }
                int desired = Math.min(quantity - filled, sell.getVolume());
                long priceCents = toCents(sell.getPrice());
                long availableCents = trader.getAccount().snapshot().availableCashCents();
                int affordable = (int) Math.min(Integer.MAX_VALUE, availableCents / priceCents);
                int fill = Math.min(desired, affordable);
                if (fill <= 0) {
                    reason = "insufficient funds";
                    break;
                }
                if (sell.getTraderAccount().snapshot().frozenStocks() < fill) {
                    reason = "counterparty reservation invariant failed";
                    break;
                }
                Order marketBuy = model != null && model.isCareerSession()
                        ? Order.createMarketBuyOrder(fill, trader, clock)
                        : Order.createMarketBuyOrder(fill, trader);
                AccountLedger.TradeSettlementStatus settlementStatus = commitFillLocked(
                        marketBuy, sell, sell.getPrice(), fill,
                        false, true, true, OrderType.MARKET, reference, null, trades,
                        settlementCommitMarker);
                if (settlementStatus == AccountLedger.TradeSettlementStatus.UNKNOWN
                        || settlementStatus
                                == AccountLedger.TradeSettlementStatus.COMMITTED_WITH_AUDIT_FAILURE) {
                    settlementFailureStatus = settlementStatus;
                    break;
                }
                if (settlementStatus == AccountLedger.TradeSettlementStatus.NOT_COMMITTED) {
                    reason = CareerTradeFailureMessages.INTERNAL_FAILURE;
                    break;
                }
                filled += fill;
                totalCents = Math.addExact(totalCents, Math.multiplyExact(priceCents, fill));
            }
            if (filled < quantity && reason == null) {
                reason = "insufficient sell liquidity";
            }
            publication = enqueueCommittedTradesLocked(trades);
        } catch (RuntimeException | Error failure) {
            if (model != null && model.isCareerSession()
                    && (settlementCommitMarker.committed || !trades.isEmpty())) {
                committedEngineFailure = failure;
            } else {
                throw failure;
            }
        } finally {
            engineLock.unlock();
        }
        if (committedEngineFailure != null) {
            failClosedAfterCommittedEngineFailure(trades, committedEngineFailure);
        }
        if (settlementFailureStatus != null) {
            finishCareerSettlementFailure(trades, publication, settlementAuthority,
                    settlementFailureStatus);
        }
        finishCommittedTrades(trades, publication);
        if (!trades.isEmpty()) {
            notifyBookChanged();
        }
        return executionResult(quantity, filled, totalCents, reason);
    }

    public ExecutionResult marketSell(Trader trader, int quantity) {
        ensureOpen();
        if (model == null || !model.isCareerSession()) validateMarketRequest(trader, quantity);
        List<CommittedTrade> trades = new ArrayList<>();
        CompletableFuture<Void> publication = CompletableFuture.completedFuture(null);
        int filled = 0;
        long totalCents = 0;
        String reason = null;
        Throwable committedEngineFailure = null;
        SettlementCommitMarker settlementCommitMarker = new SettlementCommitMarker();
        AccountLedger.TradeSettlementStatus settlementFailureStatus = null;
        StockMarketModel.CareerOrderBookTradePublicationAuthority settlementAuthority =
                careerHistoryAuthority();
        engineLock.lock();
        try {
            ensureOpen();
            assertCareerMutationAdmitted(
                    StockMainAction.model.StockMarketModel.CareerOrderMutation.MARKET_SELL,
                    null, trader);
            if (model != null && model.isCareerSession()) validateMarketRequest(trader, quantity);
            if (trader.getAccount().snapshot().availableStocks() < quantity) {
                return new ExecutionResult(quantity, 0, 0, 0,
                        playerFacingFailureReason("insufficient stocks"));
            }
            double reference = modelStockPriceOrBest(true);
            double minimumPrice = reference * (1 - maxMarketSlippageRatio);
            while (filled < quantity && !buyLevels.isEmpty()) {
                Order buy = firstOrder(buyLevels);
                if (buy.getPrice() < minimumPrice) {
                    reason = "slippage limit reached";
                    break;
                }
                int fill = Math.min(quantity - filled, buy.getVolume());
                if (buy.getTraderAccount().snapshot().frozenCashCents()
                        < Math.multiplyExact(toCents(buy.getPrice()), fill)) {
                    reason = "counterparty reservation invariant failed";
                    break;
                }
                Order marketSell = model != null && model.isCareerSession()
                        ? Order.createMarketSellOrder(fill, trader, clock)
                        : Order.createMarketSellOrder(fill, trader);
                AccountLedger.TradeSettlementStatus settlementStatus = commitFillLocked(
                        buy, marketSell, buy.getPrice(), fill,
                        true, false, false, OrderType.MARKET, reference, null, trades,
                        settlementCommitMarker);
                if (settlementStatus == AccountLedger.TradeSettlementStatus.UNKNOWN
                        || settlementStatus
                                == AccountLedger.TradeSettlementStatus.COMMITTED_WITH_AUDIT_FAILURE) {
                    settlementFailureStatus = settlementStatus;
                    break;
                }
                if (settlementStatus == AccountLedger.TradeSettlementStatus.NOT_COMMITTED) {
                    reason = CareerTradeFailureMessages.INTERNAL_FAILURE;
                    break;
                }
                filled += fill;
                totalCents = Math.addExact(totalCents,
                        Math.multiplyExact(toCents(buy.getPrice()), fill));
            }
            if (filled < quantity && reason == null) {
                reason = "insufficient buy liquidity";
            }
            publication = enqueueCommittedTradesLocked(trades);
        } catch (RuntimeException | Error failure) {
            if (model != null && model.isCareerSession()
                    && (settlementCommitMarker.committed || !trades.isEmpty())) {
                committedEngineFailure = failure;
            } else {
                throw failure;
            }
        } finally {
            engineLock.unlock();
        }
        if (committedEngineFailure != null) {
            failClosedAfterCommittedEngineFailure(trades, committedEngineFailure);
        }
        if (settlementFailureStatus != null) {
            finishCareerSettlementFailure(trades, publication, settlementAuthority,
                    settlementFailureStatus);
        }
        finishCommittedTrades(trades, publication);
        if (!trades.isEmpty()) {
            notifyBookChanged();
        }
        return executionResult(quantity, filled, totalCents, reason);
    }

    public boolean cancelOrder(String orderId) {
        ensureOpen();
        if (orderId == null || orderId.isBlank()) {
            return false;
        }
        if (careerOrderBookTradePublicationAuthority != null
                && careerOrderBookTradePublicationAuthority.hasPlayerLimitOrderHistory()) {
            return cancelTrustedCareerOrder(orderId);
        }
        Order cancelled;
        engineLock.lock();
        try {
            ensureOpen();
            cancelled = ordersById.get(orderId);
            assertCareerMutationAdmitted(
                    StockMainAction.model.StockMarketModel.CareerOrderMutation.CANCEL_ORDER,
                    null, cancelled == null ? null : cancelled.getTrader(), orderId);
            if (cancelled == null) {
                return false;
            }
            PublicMarketActivityJournal.PreparedEvent activity = preparePublicActivityLocked(
                    PublicMarketActivityEvent.Kind.LIMIT_ORDER_CANCELLED,
                    cancelled.getSide(), cancelled.getPrice(), cancelled.getVolume());
            removeOrderLocked(cancelled);
            boolean released = cancelled.getSide() == OrderSide.BUY
                    ? cancelled.getTraderAccount().unfreezeFunds(
                            cancelled.getPrice() * cancelled.getVolume())
                    : releaseStocks(cancelled.getTraderAccount(), cancelled.getVolume());
            if (!released) {
                addOrderLocked(cancelled);
                safeLog("Cancellation release invariant failed for " + orderId, "ORDER_INVARIANT");
                return false;
            }
            cancelled.markCancelled();
            commitPublicActivityLocked(activity);
        } finally {
            engineLock.unlock();
        }
        notifyOrderCancelled(cancelled);
        notifyBookChanged();
        return true;
    }

    /** Career close-only cancellation route with per-scope commit evidence. */
    public CareerCloseCancellationOutcome cancelCareerCloseOrder(String orderId,
            StockMarketModel.CareerCloseCancellationAuthority authority) {
        java.util.Objects.requireNonNull(authority, "authority");
        if (orderId == null || orderId.isBlank()) {
            throw new IllegalArgumentException("Career close order id is required");
        }

        CareerCloseCancellationOutcome.Scope accountScope =
                CareerCloseCancellationOutcome.Scope.NOT_STARTED;
        CareerCloseCancellationOutcome.Scope orderBookScope =
                CareerCloseCancellationOutcome.Scope.NOT_STARTED;
        CareerCloseCancellationOutcome.Scope activityScope =
                CareerCloseCancellationOutcome.Scope.NOT_STARTED;
        CareerCloseCancellationOutcome.Scope historyScope =
                CareerCloseCancellationOutcome.Scope.NOT_REQUIRED;
        CareerCloseCancellationOutcome.Scope reservationScope =
                CareerCloseCancellationOutcome.Scope.NOT_REQUIRED;
        CareerCloseCancellationOutcome outcome = null;
        StockMarketModel.CareerPlayerLimitOrderReservation historyReservation = null;
        Order cancelled = null;
        Throwable failure = null;
        boolean locked = false;
        boolean routeConsumed = false;
        boolean accountReleaseMayHaveCommitted = false;
        boolean orderBookMutationStarted = false;
        boolean historyReservationPreparationStarted = false;
        boolean playerLimitOrder = false;
        boolean playerHistoryRequired = false;

        try {
            engineLock.lock();
            locked = true;
            ensureOpen();
            cancelled = ordersById.get(orderId);
            authority.consumeForOrderBook(this, orderId, cancelled);
            routeConsumed = true;
            playerLimitOrder = authority.isPlayerLimitOrder(this, cancelled);
            playerHistoryRequired = authority.requiresPlayerLimitHistory(this, cancelled);
            if (playerLimitOrder) {
                historyScope = playerHistoryRequired
                        ? CareerCloseCancellationOutcome.Scope.NOT_STARTED
                        : CareerCloseCancellationOutcome.Scope.NOT_PROVIDED;
                reservationScope = playerHistoryRequired
                        ? CareerCloseCancellationOutcome.Scope.NOT_STARTED
                        : CareerCloseCancellationOutcome.Scope.NOT_PROVIDED;
            }
            orderBookScope = CareerCloseCancellationOutcome.Scope.CONFIRMED_NOT_COMMITTED;

            if (playerHistoryRequired) {
                historyReservationPreparationStarted = true;
                historyReservation = careerOrderBookTradePublicationAuthority
                        .preparePlayerLimitOrderCancellation(this, cancelled);
                if (historyReservation == null) {
                    throw new IllegalStateException(
                            "Career player limit cancellation has no history reservation");
                }
                historyScope = CareerCloseCancellationOutcome.Scope.PREPARED;
                reservationScope = CareerCloseCancellationOutcome.Scope.PREPARED;
            }

            PublicMarketActivityJournal.PreparedEvent activity = preparePublicActivityLocked(
                    PublicMarketActivityEvent.Kind.LIMIT_ORDER_CANCELLED,
                    cancelled.getSide(), cancelled.getPrice(), cancelled.getVolume());
            accountReleaseMayHaveCommitted = true;
            AccountLedger.CareerMutationOutcome release = cancelled.getSide() == OrderSide.BUY
                    ? cancelled.getTraderAccount().releaseFundsForCareerCloseOrder(
                            cancelled.getPrice() * cancelled.getVolume(),
                            authority, this, cancelled)
                    : cancelled.getTraderAccount().releaseStocksForCareerCloseOrder(
                            cancelled.getVolume(), authority, this, cancelled);
            if (release.status() == AccountLedger.TradeSettlementStatus.NOT_COMMITTED) {
                Error injectedFatal = careerCloseNotCommittedTestError;
                if (injectedFatal != null) {
                    careerCloseNotCommittedTestError = null;
                    release = new AccountLedger.CareerMutationOutcome(
                            release.status(), release.mutation(), injectedFatal);
                }
                accountReleaseMayHaveCommitted = false;
                accountScope = CareerCloseCancellationOutcome.Scope.CONFIRMED_NOT_COMMITTED;
                if (release.failure() instanceof Error fatal) failure = fatal;
                if (historyReservation != null) {
                    Runnable cleanupTestHook =
                            careerCloseBeforeNotCommittedReservationReleaseTestHook;
                    if (cleanupTestHook != null) {
                        careerCloseBeforeNotCommittedReservationReleaseTestHook = null;
                        cleanupTestHook.run();
                    }
                    careerOrderBookTradePublicationAuthority.releasePlayerLimitOrderReservation(
                            this, historyReservation);
                    historyScope = CareerCloseCancellationOutcome.Scope.CONFIRMED_NOT_COMMITTED;
                    reservationScope = CareerCloseCancellationOutcome.Scope.CONFIRMED_RELEASED;
                }
                outcome = closeCancellationOutcome(
                        CareerCloseCancellationOutcome.Status.NOT_COMMITTED,
                        accountScope, orderBookScope, activityScope, historyScope,
                        reservationScope, release.failure());
            } else if (release.status() != AccountLedger.TradeSettlementStatus.SUCCESS) {
                accountScope = release.status()
                        == AccountLedger.TradeSettlementStatus.COMMITTED_WITH_AUDIT_FAILURE
                        ? CareerCloseCancellationOutcome.Scope.CONFIRMED_COMMITTED
                        : CareerCloseCancellationOutcome.Scope.IN_DOUBT;
                failure = release.failure() == null
                        ? new IllegalStateException("Career close account release is unknown")
                        : release.failure();
                if (historyReservation != null) {
                    careerOrderBookTradePublicationAuthority.markPlayerLimitOrderReservationInDoubt(
                            this, historyReservation);
                    historyScope = CareerCloseCancellationOutcome.Scope.IN_DOUBT;
                    reservationScope = CareerCloseCancellationOutcome.Scope.IN_DOUBT;
                }
            } else {
                accountReleaseMayHaveCommitted = true;
                accountScope = CareerCloseCancellationOutcome.Scope.CONFIRMED_COMMITTED;
                orderBookMutationStarted = true;
                removeOrderLocked(cancelled);
                if (ordersById.get(orderId) == cancelled) {
                    throw new IllegalStateException(
                            "Career close did not remove the active order");
                }
                cancelled.markCancelled();
                if (cancelled.getStatus() != OrderStatus.CANCELLED) {
                    throw new IllegalStateException(
                            "Career close did not confirm terminal cancellation state");
                }
                orderBookScope = CareerCloseCancellationOutcome.Scope.CONFIRMED_COMMITTED;

                PublicMarketActivityJournal.CommitEvidence activityEvidence =
                        commitPublicActivityWithEvidenceLocked(activity);
                activityScope = switch (activityEvidence.status()) {
                    case COMMITTED -> CareerCloseCancellationOutcome.Scope.CONFIRMED_COMMITTED;
                    case NOT_COMMITTED ->
                            CareerCloseCancellationOutcome.Scope.CONFIRMED_NOT_COMMITTED;
                    case UNKNOWN -> CareerCloseCancellationOutcome.Scope.IN_DOUBT;
                };
                if (activityEvidence.failure() != null) {
                    failure = activityEvidence.failure();
                } else if (activityEvidence.status()
                        == PublicMarketActivityJournal.CommitStatus.UNKNOWN) {
                    failure = new IllegalStateException(
                            "Career close public activity commit scope is unknown");
                }

                if (failure == null && activityEvidence.status()
                        != PublicMarketActivityJournal.CommitStatus.UNKNOWN) {
                    if (historyReservation != null) {
                        careerOrderBookTradePublicationAuthority
                                .publishPlayerLimitOrderCancellation(this, historyReservation);
                        historyScope = CareerCloseCancellationOutcome.Scope.CONFIRMED_COMMITTED;
                        reservationScope = CareerCloseCancellationOutcome.Scope.CONFIRMED_PUBLISHED;
                    }
                    CareerCloseCancellationOutcome.Status status =
                            activityEvidence.status()
                                    == PublicMarketActivityJournal.CommitStatus.NOT_COMMITTED
                            ? CareerCloseCancellationOutcome.Status.COMMITTED_WITH_AUDIT_FAILURE
                            : CareerCloseCancellationOutcome.Status.SUCCESS;
                    outcome = closeCancellationOutcome(status, accountScope, orderBookScope,
                            activityScope, historyScope, reservationScope,
                            activityEvidence.failure());
                } else if (historyReservation != null) {
                    careerOrderBookTradePublicationAuthority.markPlayerLimitOrderReservationInDoubt(
                            this, historyReservation);
                    historyScope = CareerCloseCancellationOutcome.Scope.IN_DOUBT;
                    reservationScope = CareerCloseCancellationOutcome.Scope.IN_DOUBT;
                }
            }
        } catch (RuntimeException | Error thrown) {
            failure = mergeCloseFailure(failure, thrown);
            if (routeConsumed && historyReservationPreparationStarted
                    && historyReservation == null) {
                historyScope = CareerCloseCancellationOutcome.Scope.IN_DOUBT;
                reservationScope = CareerCloseCancellationOutcome.Scope.IN_DOUBT;
            }
            if (routeConsumed && !accountReleaseMayHaveCommitted
                    && !orderBookMutationStarted && historyReservation != null) {
                try {
                    careerOrderBookTradePublicationAuthority.releasePlayerLimitOrderReservation(
                            this, historyReservation);
                    historyScope = CareerCloseCancellationOutcome.Scope.CONFIRMED_NOT_COMMITTED;
                    reservationScope = CareerCloseCancellationOutcome.Scope.CONFIRMED_RELEASED;
                } catch (RuntimeException | Error cleanupFailure) {
                    failure = mergeCloseFailure(failure, cleanupFailure);
                    try {
                        careerOrderBookTradePublicationAuthority
                                .markPlayerLimitOrderReservationInDoubt(this, historyReservation);
                    } catch (RuntimeException | Error markFailure) {
                        failure = mergeCloseFailure(failure, markFailure);
                    }
                    historyScope = CareerCloseCancellationOutcome.Scope.IN_DOUBT;
                    reservationScope = CareerCloseCancellationOutcome.Scope.IN_DOUBT;
                }
            } else if (historyReservation != null && routeConsumed) {
                try {
                    careerOrderBookTradePublicationAuthority.markPlayerLimitOrderReservationInDoubt(
                            this, historyReservation);
                } catch (RuntimeException | Error markFailure) {
                    failure = mergeCloseFailure(failure, markFailure);
                }
                historyScope = CareerCloseCancellationOutcome.Scope.IN_DOUBT;
                reservationScope = CareerCloseCancellationOutcome.Scope.IN_DOUBT;
            }
            if (routeConsumed && (accountReleaseMayHaveCommitted || orderBookMutationStarted
                    || reservationScope == CareerCloseCancellationOutcome.Scope.IN_DOUBT)) {
                try {
                    authority.markInDoubt(this, cancelled, failure);
                } catch (RuntimeException | Error latchFailure) {
                    failure = mergeCloseFailure(failure, latchFailure);
                }
            }
            if (routeConsumed && !accountReleaseMayHaveCommitted && !orderBookMutationStarted
                    && !historyReservationPreparationStarted
                    || routeConsumed && !accountReleaseMayHaveCommitted
                    && !orderBookMutationStarted && historyReservation != null
                    && reservationScope != CareerCloseCancellationOutcome.Scope.IN_DOUBT) {
                accountScope = CareerCloseCancellationOutcome.Scope.NOT_STARTED;
                if (orderBookScope == CareerCloseCancellationOutcome.Scope.NOT_STARTED) {
                    orderBookScope = CareerCloseCancellationOutcome.Scope.CONFIRMED_NOT_COMMITTED;
                }
                outcome = closeCancellationOutcome(
                        CareerCloseCancellationOutcome.Status.NOT_COMMITTED,
                        accountScope, orderBookScope, activityScope, historyScope,
                        reservationScope, failure);
            } else {
                if (accountReleaseMayHaveCommitted
                        && accountScope == CareerCloseCancellationOutcome.Scope.NOT_STARTED) {
                    accountScope = CareerCloseCancellationOutcome.Scope.IN_DOUBT;
                }
                if (orderBookMutationStarted
                        && orderBookScope != CareerCloseCancellationOutcome.Scope.CONFIRMED_COMMITTED) {
                    orderBookScope = CareerCloseCancellationOutcome.Scope.IN_DOUBT;
                }
                outcome = closeCancellationOutcome(CareerCloseCancellationOutcome.Status.UNKNOWN,
                        accountScope, orderBookScope, activityScope, historyScope,
                        reservationScope, failure);
            }
        }

        if (routeConsumed && (outcome == null
                || outcome.status() == CareerCloseCancellationOutcome.Status.UNKNOWN
                || outcome.status()
                        == CareerCloseCancellationOutcome.Status.COMMITTED_WITH_AUDIT_FAILURE)) {
            try {
                authority.markInDoubt(this, cancelled, failure == null
                        ? outcome == null ? null : outcome.failure() : failure);
            } catch (RuntimeException | Error latchFailure) {
                failure = mergeCloseFailure(failure, latchFailure);
            }
        }

        boolean unlockFailed = false;
        if (locked) {
            try {
                engineLock.unlock();
            } catch (RuntimeException | Error unlockFailure) {
                failure = mergeCloseFailure(failure, unlockFailure);
                unlockFailed = true;
            }
        }

        if (outcome == null || unlockFailed) {
            outcome = closeCancellationOutcome(CareerCloseCancellationOutcome.Status.UNKNOWN,
                    accountScope, orderBookScope, activityScope, historyScope,
                    reservationScope, failure);
        }
        if (failure instanceof Error fatal) throw fatal;
        Consumer<CareerCloseCancellationOutcome> outcomeObserver =
                careerCloseOutcomeTestObserver;
        if (outcomeObserver != null) {
            outcomeObserver.accept(outcome);
        }
        if (outcome.status() == CareerCloseCancellationOutcome.Status.SUCCESS) {
            try {
                Runnable closeTestHook = careerClosePostCommitTestHook;
                if (closeTestHook != null) {
                    careerClosePostCommitTestHook = null;
                    closeTestHook.run();
                }
                notifyOrderCancelled(cancelled);
                notifyBookChanged();
            } catch (Error fatal) {
                try {
                    authority.markInDoubt(this, cancelled, fatal);
                } catch (RuntimeException | Error latchFailure) {
                    addCloseSuppressed(fatal, latchFailure);
                }
                throw fatal;
            }
        }
        return outcome;
    }

    private static void addCloseSuppressed(Throwable primary, Throwable secondary) {
        if (primary == null || secondary == null || primary == secondary) return;
        try {
            primary.addSuppressed(secondary);
        } catch (RuntimeException | Error ignored) {
            // Keep the original close failure observable.
        }
    }

    private static Throwable mergeCloseFailure(Throwable primary, Throwable secondary) {
        if (primary == null) return secondary;
        if (secondary == null || primary == secondary) return primary;
        if (primary instanceof Error) {
            addCloseSuppressed(primary, secondary);
            return primary;
        }
        if (secondary instanceof Error) {
            addCloseSuppressed(secondary, primary);
            return secondary;
        }
        addCloseSuppressed(primary, secondary);
        return primary;
    }

    private static CareerCloseCancellationOutcome closeCancellationOutcome(
            CareerCloseCancellationOutcome.Status status,
            CareerCloseCancellationOutcome.Scope account,
            CareerCloseCancellationOutcome.Scope orderBook,
            CareerCloseCancellationOutcome.Scope activity,
            CareerCloseCancellationOutcome.Scope history,
            CareerCloseCancellationOutcome.Scope reservation,
            Throwable failure) {
        return new CareerCloseCancellationOutcome(status, account, orderBook,
                activity, history, reservation, failure);
    }

    private boolean cancelTrustedCareerOrder(String orderId) {
        Order cancelled = null;
        StockMarketModel.CareerPlayerLimitOrderReservation historyReservation = null;
        boolean accountMutationStarted = false;
        boolean accountReleaseCommitted = false;
        boolean orderBookMutationStarted = false;
        boolean historyResolved = false;
        engineLock.lock();
        try {
            ensureOpen();
            cancelled = ordersById.get(orderId);
            assertCareerMutationAdmitted(
                    StockMainAction.model.StockMarketModel.CareerOrderMutation.CANCEL_ORDER,
                    null, cancelled == null ? null : cancelled.getTrader(), orderId);
            if (cancelled == null) return false;

            if (careerOrderBookTradePublicationAuthority.isPlayerLimitOrder(this, cancelled)) {
                historyReservation = careerOrderBookTradePublicationAuthority
                        .preparePlayerLimitOrderCancellation(this, cancelled);
                if (historyReservation == null) {
                    throw new IllegalStateException(
                            "Career player limit order has no cancellation reservation");
                }
            }
            PublicMarketActivityJournal.PreparedEvent activity = preparePublicActivityLocked(
                    PublicMarketActivityEvent.Kind.LIMIT_ORDER_CANCELLED,
                    cancelled.getSide(), cancelled.getPrice(), cancelled.getVolume());
            accountMutationStarted = true;
            AccountLedger.CareerMutationOutcome release = cancelled.getSide() == OrderSide.BUY
                    ? careerOrderBookTradePublicationAuthority.releaseCareerOrderFunds(
                            this, cancelled.getTrader(),
                            cancelled.getPrice() * cancelled.getVolume())
                    : careerOrderBookTradePublicationAuthority.releaseCareerOrderStocks(
                            this, cancelled.getTrader(), cancelled.getVolume());
            if (release.status() == AccountLedger.TradeSettlementStatus.NOT_COMMITTED) {
                if (historyReservation != null) {
                    careerOrderBookTradePublicationAuthority.releasePlayerLimitOrderReservation(
                            this, historyReservation);
                    historyResolved = true;
                }
                return false;
            }
            if (release.status() != AccountLedger.TradeSettlementStatus.SUCCESS) {
                Throwable failure = release.failure() == null
                        ? new IllegalStateException("Career cancellation release outcome is unknown")
                        : release.failure();
                markTrustedCareerCancellationInDoubt(historyReservation, failure);
                historyResolved = true;
                throw new CareerCancellationResultUnknownException();
            }
            accountReleaseCommitted = true;
            orderBookMutationStarted = true;
            removeOrderLocked(cancelled);
            if (ordersById.containsKey(orderId)) {
                throw new IllegalStateException("Career cancellation did not remove the active order");
            }
            cancelled.markCancelled();
            commitPublicActivityLocked(activity);
            if (historyReservation != null) {
                careerOrderBookTradePublicationAuthority.publishPlayerLimitOrderCancellation(
                        this, historyReservation);
                historyResolved = true;
            }
        } catch (RuntimeException | Error failure) {
            if (!historyResolved && historyReservation != null) {
                if (accountReleaseCommitted || orderBookMutationStarted || accountMutationStarted) {
                    markTrustedCareerCancellationInDoubt(historyReservation, failure);
                    historyResolved = true;
                } else {
                    try {
                        careerOrderBookTradePublicationAuthority.releasePlayerLimitOrderReservation(
                                this, historyReservation);
                        historyResolved = true;
                    } catch (RuntimeException | Error releaseFailure) {
                        addCloseSuppressed(failure, releaseFailure);
                        markTrustedCareerCancellationInDoubt(historyReservation, failure);
                        historyResolved = true;
                    }
                }
            }
            if (accountMutationStarted || accountReleaseCommitted || orderBookMutationStarted) {
                if (failure instanceof Error fatal) {
                    try {
                        careerOrderBookTradePublicationAuthority.failCareerOrderMutation(
                                this, failure);
                    } catch (RuntimeException | Error latchFailure) {
                        addCloseSuppressed(failure, latchFailure);
                    }
                    throw fatal;
                }
                try {
                    careerOrderBookTradePublicationAuthority.failCareerOrderMutation(this, failure);
                } catch (RuntimeException | Error latchFailure) {
                    addCloseSuppressed(failure, latchFailure);
                }
                throw new CareerCancellationResultUnknownException();
            }
            throw failure;
        } finally {
            engineLock.unlock();
        }
        notifyOrderCancelled(cancelled);
        notifyBookChanged();
        return true;
    }

    private void markTrustedCareerCancellationInDoubt(
            StockMarketModel.CareerPlayerLimitOrderReservation reservation,
            Throwable failure) {
        Throwable failureToLatch = failure;
        try {
            if (reservation != null) {
                careerOrderBookTradePublicationAuthority.markPlayerLimitOrderReservationInDoubtIfPrepared(
                        this, reservation);
            }
        } catch (RuntimeException | Error markerFailure) {
            failureToLatch = mergeCloseFailure(failureToLatch, markerFailure);
        } finally {
            try {
                careerOrderBookTradePublicationAuthority.failCareerOrderMutation(
                        this, failureToLatch);
            } catch (RuntimeException | Error latchFailure) {
                addCloseSuppressed(failureToLatch, latchFailure);
            }
        }
    }

    private void notifyOrderCancelled(Order cancelled) {
        if (!(cancelled.getTrader() instanceof PersonalAI personalAI)) return;
        Runnable callback = () -> {
            try {
                personalAI.onOrderCancelled(cancelled);
            } catch (RuntimeException ex) {
                safeLog("Cancellation callback failed: " + ex.getMessage(), "ORDER_CALLBACK");
            }
        };
        if (model != null && model.shouldDeferCareerCancellationObservers()) {
            try {
                SwingUtilities.invokeLater(callback);
            } catch (RuntimeException ex) {
                safeLog("Cancellation observer dispatch failed", "ORDER_CALLBACK");
            }
        } else {
            callback.run();
        }
    }

    public void addOrderBookListener(OrderBookListener listener) {
        if (listener != null) listeners.addIfAbsent(listener);
    }

    public void removeOrderBookListener(OrderBookListener listener) {
        listeners.remove(listener);
    }

    public void addTradeExecutedListener(TradeExecutedListener listener) {
        if (listener != null) tradeListeners.addIfAbsent(listener);
    }

    public void removeTradeExecutedListener(TradeExecutedListener listener) {
        tradeListeners.remove(listener);
    }

    /**
     * Captures owner-free quote inputs while the Career engine lock is held.
     * This is reserved for the bound quote-history capability; regular consumer
     * reads must continue through the receipt-checked query methods below.
     */
    public CareerQuoteDepthOrderBookSnapshot captureCareerQuoteDepthOrderBookSnapshot(
            StockMarketModel.CareerOrderBookStockPriceReader reader) {
        if (!engineLock.isHeldByCurrentThread()
                || model == null
                || !model.isCareerInformationRestricted()
                || reader == null
                || careerOrderBookStockPriceReader != reader) {
            throw new IllegalStateException(
                    "Career quote/depth input is outside its locked book boundary");
        }
        CareerPublicActivityStampScope scope = careerPublicActivityStampScope.get();
        if (careerPublicActivityHistoryOwner != null
                && (scope == null || !scope.bookMutationCompleted()
                || scope.committedActivityKinds().isEmpty())) {
            throw new IllegalStateException(
                    "Career quote/depth input has no completed activity mutation");
        }
        return new CareerQuoteDepthOrderBookSnapshot(
                snapshotCareerQuoteDepthOrdersLocked(buyLevels),
                snapshotCareerQuoteDepthOrdersLocked(sellLevels));
    }

    private static List<CareerQuoteDepthOrder> snapshotCareerQuoteDepthOrdersLocked(
            NavigableMap<Double, Deque<Order>> levels) {
        List<CareerQuoteDepthOrder> result = new ArrayList<>();
        for (Deque<Order> queue : levels.values()) {
            for (Order order : queue) {
                result.add(new CareerQuoteDepthOrder(order.getPrice(), order.getVolume()));
            }
        }
        return List.copyOf(result);
    }

    public List<Order> getBuyOrders() {
        return snapshotOrders(buyLevels, Integer.MAX_VALUE, OrderSide.BUY,
                CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_ORDERS);
    }
    public List<Order> getSellOrders() {
        return snapshotOrders(sellLevels, Integer.MAX_VALUE, OrderSide.SELL,
                CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_ORDERS);
    }

    /** Returns the detached, owner-free public activity retained by this book. */
    public PublicMarketActivityFrame publicMarketActivityFrame() {
        engineLock.lock();
        try {
            if (careerPublicActivityHistoryOwner != null
                    && careerPublicActivityHistoryOwner.isRestoreOnlyQuarantined()) {
                throw new IllegalStateException(
                        "Career public activity is unavailable during detached restore");
            }
            return publicMarketActivityJournal.snapshot();
        } finally {
            engineLock.unlock();
        }
    }

    public List<Order> getTopBuyOrders(int count) {
        return snapshotOrders(buyLevels, validCount(count), OrderSide.BUY,
                CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_BUY_ORDERS);
    }

    public List<Order> getTopSellOrders(int count) {
        return snapshotOrders(sellLevels, validCount(count), OrderSide.SELL,
                CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_SELL_ORDERS);
    }

    public List<Order> getBuyOrdersByTraderType(String type) {
        return snapshotOrdersByTraderType(buyLevels, OrderSide.BUY,
                CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_ORDERS_BY_TRADER_TYPE, type);
    }

    public List<Order> getSellOrdersByTraderType(String type) {
        return snapshotOrdersByTraderType(sellLevels, OrderSide.SELL,
                CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_ORDERS_BY_TRADER_TYPE, type);
    }

    public int getAvailableBuyVolume(double price) {
        return sumVolume(buyLevels, order -> order.getPrice() >= price, OrderSide.BUY,
                CareerOrderBookQueryHistorySnapshot.QueryKind.AVAILABLE_BUY_VOLUME,
                price, 0.0);
    }

    public int getAvailableSellVolume(double price) {
        return sumVolume(sellLevels, order -> order.getPrice() <= price, OrderSide.SELL,
                CareerOrderBookQueryHistorySnapshot.QueryKind.AVAILABLE_SELL_VOLUME,
                price, 0.0);
    }

    public int getBuyVolumeAtPrice(double targetPrice, double tolerance) {
        return sumVolume(buyLevels,
                order -> Math.abs(order.getPrice() - targetPrice) <= tolerance,
                OrderSide.BUY,
                CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_VOLUME_AT_PRICE,
                targetPrice, tolerance);
    }

    public int getSellVolumeAtPrice(double targetPrice, double tolerance) {
        return sumVolume(sellLevels,
                order -> Math.abs(order.getPrice() - targetPrice) <= tolerance,
                OrderSide.SELL,
                CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_VOLUME_AT_PRICE,
                targetPrice, tolerance);
    }

    public OrderBookVolumeSnapshot getVolumesAtPrices(
            double[] buyPrices, double[] sellPrices, double tolerance) {
        if (buyPrices == null || sellPrices == null) {
            throw new IllegalArgumentException("Price arrays are required");
        }
        if (!Double.isFinite(tolerance) || tolerance < 0) {
            throw new IllegalArgumentException("Tolerance must be finite and non-negative");
        }
        double[] buyTargets = buyPrices.clone();
        double[] sellTargets = sellPrices.clone();
        engineLock.lock();
        try {
            requireCareerOrderBookQueryReceiptLocked("VOLUMES_AT_PRICES", false);
            return new OrderBookVolumeSnapshot(
                    volumesAtPricesLocked(buyLevels, buyTargets, tolerance),
                    volumesAtPricesLocked(sellLevels, sellTargets, tolerance));
        } finally {
            engineLock.unlock();
        }
    }

    public OrderBookSnapshot snapshot() {
        engineLock.lock();
        try {
            requireCareerOrderBookQueryReceiptLocked("SNAPSHOT", false);
            return new OrderBookSnapshot(toOrderSnapshotsLocked(buyLevels),
                    toOrderSnapshotsLocked(sellLevels));
        } finally {
            engineLock.unlock();
        }
    }

    /**
     * Captures the fixed Career book/account core while holding engineLock and
     * the account exclusive gate in the adopted order. Wrong thread/book/generation
     * preconditions do not consume the permit; once exclusive admission is attempted,
     * the permit is consumed even if admission or the probe fails. This frame is not
     * a checkpoint or persistence payload.
     */
    public CareerCoreCaptureFrame captureCareerCore(
            CareerCapturePermit permit, long generation) {
        if (model == null || !model.isCareerSession()) {
            throw new IllegalStateException("Career core capture requires a Career OrderBook");
        }
        java.util.Objects.requireNonNull(permit, "permit");
        engineLock.lock();
        try (CareerCapturePermit.AccountCaptureLease accountLease =
                     permit.acquireAccountCaptureLease(this, generation)) {
            OrderBookSnapshot orderSnapshot = new OrderBookSnapshot(
                    toOrderSnapshotsLocked(buyLevels), toOrderSnapshotsLocked(sellLevels));
            OrderSequenceState sequence = orderSequenceAllocator.captureState();
            List<AccountSnapshot> accounts = accountLease.captureAccountSnapshots();
            return new CareerCoreCaptureFrame(orderSnapshot, sequence, accounts);
        } finally {
            engineLock.unlock();
        }
    }

    /** Internal permit check; it reveals lock ownership but no lock alias. */
    public boolean isCareerCaptureEngineLockHeldByCurrentThread(CareerCapturePermit permit) {
        return model != null && permit != null && permit.isBoundTo(model, this)
                && engineLock.isHeldByCurrentThread();
    }

    /** Separate E3B account-owner route; it does not capture or return the book. */
    public CareerParticipantAccountOwnerSnapshot captureCareerParticipantAccountOwner(
            CareerParticipantAccountCapturePermit permit) {
        if (model == null || !model.isCareerSession()) {
            throw new IllegalStateException("Career account owner capture requires a Career OrderBook");
        }
        java.util.Objects.requireNonNull(permit, "permit");
        engineLock.lock();
        try {
            return permit.captureUnderEngineLock(this);
        } finally {
            engineLock.unlock();
        }
    }

    /** Identity-only engine-lock check for the separate E3B account-owner permit. */
    public boolean isCareerParticipantAccountCaptureEngineLockHeldByCurrentThread(
            CareerParticipantAccountCapturePermit permit) {
        return model != null && permit != null && permit.isBoundTo(model, this)
                && engineLock.isHeldByCurrentThread();
    }

    /** Joint E3B order/account capture; the account lease remains held through reservation checks. */
    public CareerOrderBookAccountCaptureCut captureCareerOrderBookAccountCut(
            CareerParticipantAccountCapturePermit permit) {
        if (model == null || !model.isCareerSession()) {
            throw new IllegalStateException("Career OrderBook owner capture requires a Career book");
        }
        java.util.Objects.requireNonNull(permit, "permit");
        engineLock.lock();
        try {
            return permit.captureOrderBookAccountCutUnderEngineLock(this);
        } finally {
            engineLock.unlock();
        }
    }

    /** Captures the committed-trade owner before the existing joint account/book cut. */
    public CareerCommittedTradeOrderBookAccountCaptureCut
            captureCareerCommittedTradeOrderBookAccountCut(
                    CareerCommittedTradeOrderBookAccountCapturePermit permit) {
        if (model == null || !model.isCareerSession()) {
            throw new IllegalStateException("Career composite owner capture requires a Career book");
        }
        java.util.Objects.requireNonNull(permit, "permit");
        engineLock.lock();
        try {
            return permit.captureUnderEngineLock(this);
        } finally {
            engineLock.unlock();
        }
    }

    /** Restores player LIMIT history only after matching the actual detached target book. */
    public void restoreCareerPlayerLimitOrderHistoryOwner(
            CareerPlayerLimitOrderContinuationOwnerSnapshot snapshot,
            StockMainAction.persistence.session.GameSessionRuntime
                    .CareerPlayerLimitOrderHistoryRestorePermit permit,
            Trader targetPlayer) {
        restoreCareerPlayerLimitOrderHistoryOwner(snapshot, snapshot, permit, targetPlayer);
    }

    /** Keeps authority bound to the source while reconciling and installing decoded LIMIT data. */
    public void restoreCareerPlayerLimitOrderHistoryOwner(
            CareerPlayerLimitOrderContinuationOwnerSnapshot sourceSnapshot,
            CareerPlayerLimitOrderContinuationOwnerSnapshot decodedSnapshot,
            StockMainAction.persistence.session.GameSessionRuntime
                    .CareerPlayerLimitOrderHistoryRestorePermit permit,
            Trader targetPlayer) {
        java.util.Objects.requireNonNull(sourceSnapshot, "sourceSnapshot");
        java.util.Objects.requireNonNull(decodedSnapshot, "decodedSnapshot");
        java.util.Objects.requireNonNull(permit, "permit");
        java.util.Objects.requireNonNull(targetPlayer, "targetPlayer");
        if (model == null || !model.isCareerInformationRestricted()) {
            throw new IllegalStateException(
                    "Career player LIMIT restore requires its restricted model");
        }
        model.assertRestoreMutationAllowed();
        engineLock.lock();
        try {
            permit.assertUsableFor(model, this, sourceSnapshot);
            validateCareerPlayerLimitActiveOrders(decodedSnapshot, targetPlayer);
            model.restoreCareerPlayerLimitOrderHistoryOwnerAfterBookValidation(
                    sourceSnapshot, decodedSnapshot, permit, this);
        } finally {
            engineLock.unlock();
        }
    }

    private void validateCareerPlayerLimitActiveOrders(
            CareerPlayerLimitOrderContinuationOwnerSnapshot snapshot, Trader targetPlayer) {
        Map<CareerPlayerLimitOrderKey, Order> activeByKey = new HashMap<>();
        addCareerPlayerLimitOrders(activeByKey, buyLevels, OrderSide.BUY, targetPlayer);
        addCareerPlayerLimitOrders(activeByKey, sellLevels, OrderSide.SELL, targetPlayer);
        if (activeByKey.size() != snapshot.activeOrders().size()) {
            throw new IllegalStateException(
                    "Career target active player LIMIT order count differs from source");
        }
        for (CareerPlayerLimitOrderContinuationOwnerSnapshot.ActiveOrder expected
                : snapshot.activeOrders()) {
            CareerPlayerLimitOrderKey key = new CareerPlayerLimitOrderKey(
                    expected.orderId(), expected.orderBookSequence());
            Order actual = activeByKey.get(key);
            if (actual == null || actual.getOrderType() != OrderType.LIMIT
                    || actual.getTrader() != targetPlayer
                    || actual.getSide() != expected.side()
                    || Double.compare(actual.getPrice(), expected.adjustedPrice()) != 0
                    || actual.getOriginalVolume() != expected.originalQuantity()) {
                throw new IllegalStateException(
                        "Career target active player LIMIT order differs from source metadata");
            }
        }
    }

    private void addCareerPlayerLimitOrders(
            Map<CareerPlayerLimitOrderKey, Order> target,
            NavigableMap<Double, Deque<Order>> levels, OrderSide expectedSide,
            Trader targetPlayer) {
        for (Map.Entry<Double, Deque<Order>> level : levels.entrySet()) {
            for (Order order : level.getValue()) {
                if (order.getTrader() != targetPlayer
                        || order.getOrderType() != OrderType.LIMIT) continue;
                if (order.getSide() != expectedSide
                        || Double.compare(order.getPrice(), level.getKey()) != 0) {
                    throw new IllegalStateException(
                            "Career target player LIMIT order is in an inconsistent book level");
                }
                CareerPlayerLimitOrderKey key = new CareerPlayerLimitOrderKey(
                        order.getId(), order.getSequence());
                if (target.put(key, order) != null) {
                    throw new IllegalStateException(
                            "Career target book repeats an active player LIMIT key");
                }
            }
        }
    }

    /** E3B.36D four-owner cut; all owner copies share this continuous engine-lock scope. */
    public CareerLimitHistoryFourOwnerCaptureCut
            captureCareerLimitHistoryFourOwnerCut(
                    CareerCommittedTradeOrderBookAccountCapturePermit permit) {
        if (model == null || !model.isCareerSession()) {
            throw new IllegalStateException("Career four-owner capture requires a Career book");
        }
        java.util.Objects.requireNonNull(permit, "permit");
        engineLock.lock();
        try {
            return permit.captureFourOwnerUnderEngineLock(this);
        } finally {
            engineLock.unlock();
        }
    }

    /** Separate E3B.6 owner route; it does not capture the active book or participant accounts. */
    public CareerPublicMarketActivityOwnerSnapshot
            captureCareerPublicMarketActivityOwnerSnapshot(
                    CareerPublicMarketActivityCapturePermit permit) {
        if (model == null || !model.isCareerSession()) {
            throw new IllegalStateException(
                    "Career public activity owner capture requires a Career OrderBook");
        }
        java.util.Objects.requireNonNull(permit, "permit");
        engineLock.lock();
        try {
            return permit.captureUnderEngineLock(this);
        } finally {
            engineLock.unlock();
        }
    }

    /** Restores the bounded journal into a fresh, unpublished Career target only. */
    public void restoreCareerPublicMarketActivityJournal(
            CareerPublicMarketActivityOwnerSnapshot snapshot,
            StockMarketModel.CareerPublicActivityJournalRestorePermit permit) {
        java.util.Objects.requireNonNull(snapshot, "snapshot");
        java.util.Objects.requireNonNull(permit, "permit");
        if (model == null || !model.isCareerInformationRestricted()) {
            throw new IllegalStateException(
                    "Career bounded activity restore requires its model owner");
        }
        model.assertRestoreMutationAllowed();
        engineLock.lock();
        try {
            if (careerPublicActivityHistoryOwner != null
                    || careerQuoteDepthHistoryOwner != null
                    || careerOrderBookQueryHistoryOwner != null
                    || !publicMarketActivityJournal.isFreshForCareerRestore()) {
                throw new IllegalStateException(
                        "Career bounded activity restore requires a fresh journal and owners");
            }
            permit.consumeFor(model, this, snapshot);
            boolean restored = publicMarketActivityJournal.restoreCareerOwnerState(
                    snapshot.events(), snapshot.latestSequence(), snapshot.droppedEventCount(),
                    snapshot.lastDroppedTick(), snapshot.lastRecordedTick(),
                    snapshot.earliestCompleteTick());
            if (!restored) {
                throw new IllegalStateException(
                        "Career bounded activity journal readback did not match its source");
            }
        } finally {
            engineLock.unlock();
        }
    }

    /** Attaches only the detached generation-N+1 36J.1 owner, still quarantined. */
    public void restoreCareerPublicActivityHistoryOwner(
            CareerOrderBookPublicActivityHistorySnapshot snapshot,
            CareerPublicMarketActivityOwnerSnapshot boundedSnapshot, long targetGeneration,
            StockMarketModel.CareerPublicActivityOwnerRestorePermit permit) {
        java.util.Objects.requireNonNull(snapshot, "snapshot");
        java.util.Objects.requireNonNull(boundedSnapshot, "boundedSnapshot");
        java.util.Objects.requireNonNull(permit, "permit");
        CareerOrderBookPublicActivityHistorySnapshot decodedSnapshot =
                CareerOrderBookPublicActivityHistoryBinaryCodec.roundTrip(snapshot);
        if (!CareerOrderBookPublicActivityHistoryBinaryCodec.hasSameEncoding(
                snapshot, decodedSnapshot)) {
            throw new IllegalStateException(
                    "Career activity-history binary round-trip changed its source");
        }
        if (model == null || !model.isCareerInformationRestricted()) {
            throw new IllegalStateException(
                    "Career public-activity owner restore requires its model owner");
        }
        model.assertRestoreMutationAllowed();
        engineLock.lock();
        try {
            if (careerPublicActivityHistoryOwner != null
                    || careerQuoteDepthHistoryOwner != null
                    || careerOrderBookQueryHistoryOwner != null
                    || careerSlot9Handle != null) {
                throw new IllegalStateException(
                        "Career public-activity restore requires empty 36J owner slots");
            }
            PublicMarketActivityJournal.CareerOwnerState boundedState =
                    publicMarketActivityJournal.captureCareerOwnerState();
            if (!boundedState.events().equals(boundedSnapshot.events())
                    || boundedState.latestSequence() != boundedSnapshot.latestSequence()
                    || boundedState.droppedEventCount() != boundedSnapshot.droppedEventCount()
                    || boundedState.lastDroppedTick() != boundedSnapshot.lastDroppedTick()
                    || boundedState.lastRecordedTick() != boundedSnapshot.lastRecordedTick()
                    || boundedState.earliestCompleteTick()
                            != boundedSnapshot.earliestCompleteTick()
                    || snapshot.sourceHighWater() != boundedSnapshot.latestSequence()
                    || snapshot.ownerHighWater() != boundedSnapshot.latestSequence()
                    || snapshot.pendingEventCount() != 0) {
                throw new IllegalStateException(
                        "Career public-activity source differs from the restored bounded journal");
            }
            permit.consumeFor(model, this, boundedSnapshot, snapshot, targetGeneration);
            CareerOrderBookPublicActivityHistoryOwner restored =
                    CareerOrderBookPublicActivityHistoryOwner.restoreQuarantined(
                            decodedSnapshot, targetGeneration);
            permit.bindRestoredOwner(restored, this, snapshot, targetGeneration);
            if (!restored.matchesRestoredSnapshot(
                    snapshot, targetGeneration, permit, this)) {
                throw new IllegalStateException(
                        "Career public-activity owner readback did not match its source");
            }
            careerSlot9Handle = null;
            careerPublicActivityHistoryOwner = restored;
        } finally {
            engineLock.unlock();
        }
    }

    /** Attaches the generation-N+1 quote/depth and query owners behind restore quarantine. */
    public void restoreCareerQuoteDepthQueryOwners(
            CareerOrderBookPublicActivityHistorySnapshot activitySnapshot,
            CareerPublicMarketActivityOwnerSnapshot boundedSnapshot,
            CareerOrderBookQuoteDepthHistorySnapshot quoteSnapshot,
            CareerOrderBookQueryHistorySnapshot querySnapshot,
            long targetGeneration,
            StockMarketModel.CareerQuoteDepthQueryOwnersRestorePermit permit) {
        java.util.Objects.requireNonNull(activitySnapshot, "activitySnapshot");
        java.util.Objects.requireNonNull(boundedSnapshot, "boundedSnapshot");
        java.util.Objects.requireNonNull(quoteSnapshot, "quoteSnapshot");
        java.util.Objects.requireNonNull(querySnapshot, "querySnapshot");
        java.util.Objects.requireNonNull(permit, "permit");
        if (model == null || !model.isCareerInformationRestricted()) {
            throw new IllegalStateException(
                    "Career quote/depth owner restore requires its model owner");
        }
        model.assertRestoreMutationAllowed();
        if (quoteSnapshot.queryHistory() != querySnapshot) {
            throw new IllegalArgumentException(
                    "Career quote/depth restore requires the nested source query snapshot");
        }
        CareerOrderBookSlot9LifecycleBudget sourceSlot9Pool = querySnapshot.lifecycleBudget();
        if (sourceSlot9Pool == null
                || !sourceSlot9Pool.careerId().equals(quoteSnapshot.careerId())) {
            throw new IllegalArgumentException(
                    "Career quote/depth source snapshot has no matching slot-9 pool");
        }
        CareerOrderBookQuoteDepthHistorySnapshot decodedQuoteSnapshot =
                CareerOrderBookQuoteDepthHistoryBinaryCodec.roundTrip(
                        quoteSnapshot, sourceSlot9Pool);
        CareerOrderBookQueryHistorySnapshot decodedQuerySnapshot =
                decodedQuoteSnapshot.queryHistory();
        if (!CareerOrderBookQuoteDepthHistoryBinaryCodec.hasSameEncoding(
                    quoteSnapshot, decodedQuoteSnapshot)
                || !CareerOrderBookQueryHistoryBinaryCodec.hasSameEncoding(
                        querySnapshot, decodedQuerySnapshot)) {
            throw new IllegalArgumentException(
                    "Career quote/depth decoded values differ from their source owners");
        }
        engineLock.lock();
        try {
            CareerOrderBookPublicActivityHistoryOwner activityOwner =
                    careerPublicActivityHistoryOwner;
            if (activityOwner == null || !activityOwner.isRestoreOnlyQuarantined()
                    || activityOwner.latestSequence() != activitySnapshot.ownerHighWater()
                    || careerQuoteDepthHistoryOwner != null
                    || careerOrderBookQueryHistoryOwner != null
                    || quoteSnapshot.queryHistory() != querySnapshot) {
                throw new IllegalStateException(
                        "Career quote/depth restore requires the exact quarantined activity owner");
            }
            PublicMarketActivityJournal.CareerOwnerState boundedState =
                    publicMarketActivityJournal.captureCareerOwnerState();
            if (!boundedState.events().equals(boundedSnapshot.events())
                    || boundedState.latestSequence() != boundedSnapshot.latestSequence()
                    || boundedState.droppedEventCount() != boundedSnapshot.droppedEventCount()
                    || boundedState.lastDroppedTick() != boundedSnapshot.lastDroppedTick()
                    || boundedState.lastRecordedTick() != boundedSnapshot.lastRecordedTick()
                    || boundedState.earliestCompleteTick()
                            != boundedSnapshot.earliestCompleteTick()
                    || activitySnapshot.sourceHighWater() != boundedSnapshot.latestSequence()
                    || activitySnapshot.ownerHighWater() != boundedSnapshot.latestSequence()
                    || quoteSnapshot.activityHighWater() != activitySnapshot.ownerHighWater()
                    || quoteSnapshot.baselineActivitySequence()
                            != activitySnapshot.baselineSourceSequence()
                    || querySnapshot.quoteDepthSourceHighWater()
                            != quoteSnapshot.ownerHighWater()
                    || quoteSnapshot.pendingCount() != 0 || querySnapshot.pendingCount() != 0) {
                throw new IllegalStateException(
                        "Career quote/depth source high-waters differ from restored owners");
            }
            permit.consumeFor(model, this, boundedSnapshot, activitySnapshot,
                    quoteSnapshot, querySnapshot, targetGeneration);
            Object sourceSlot9Handle = permit.slot9SourceHandleForTarget(
                    model, this, quoteSnapshot.careerId(), targetGeneration);
            CareerOrderBookSlot9LifecycleHandle slot9Handle = sourceSlot9Handle == null
                    ? CareerOrderBookSlot9LifecycleHandle.standalone(
                            quoteSnapshot.careerId(), targetGeneration,
                            new CareerOrderBookSlot9LifecycleBudget(quoteSnapshot.careerId()))
                    : CareerOrderBookSlot9LifecycleHandle.restoreTarget(sourceSlot9Handle,
                            quoteSnapshot.careerId(), targetGeneration, this, permit);
            if ((sourceSlot9Handle != null
                            && (!slot9Handle.isBoundTo(this)
                                    || !slot9Handle.isAuthorizedBy(permit)))
                    || (sourceSlot9Handle == null
                            && slot9Handle.role()
                                    != CareerOrderBookSlot9LifecycleHandle.Role.STANDALONE)) {
                throw new IllegalStateException(
                        "Career slot-9 target handle did not bind to its restore permit");
            }
            CareerOrderBookQueryHistoryOwner restoredQuery = null;
            boolean attached = false;
            try {
                CareerOrderBookQuoteDepthHistoryOwner restoredQuote =
                        CareerOrderBookQuoteDepthHistoryOwner.restoreQuarantined(
                                decodedQuoteSnapshot, targetGeneration, slot9Handle);
                restoredQuery = CareerOrderBookQueryHistoryOwner.restoreQuarantined(
                        decodedQuerySnapshot, targetGeneration,
                        decodedQuoteSnapshot.installSimulationTick(), slot9Handle);
                permit.bindRestoredOwners(restoredQuote, restoredQuery, this,
                        activitySnapshot, quoteSnapshot, querySnapshot, targetGeneration);
                if (!restoredQuote.matchesRestoredSnapshot(quoteSnapshot, targetGeneration)
                        || !restoredQuery.matchesRestoredSnapshot(querySnapshot,
                                targetGeneration, quoteSnapshot.installSimulationTick())) {
                    throw new IllegalStateException(
                            "Career quote/depth and query owner readback did not match their sources");
                }
                permit.assertReadbackAllowed(restoredQuote, restoredQuery, this,
                        activitySnapshot, quoteSnapshot, querySnapshot, targetGeneration);
                careerQuoteDepthHistoryOwner = restoredQuote;
                careerOrderBookQueryHistoryOwner = restoredQuery;
                careerSlot9Handle = slot9Handle;
                attached = true;
            } finally {
                if (!attached && restoredQuery != null) restoredQuery.close();
            }
        } finally {
            engineLock.unlock();
        }
    }

    /** Installs the trusted fresh-Career append-only owner at the source high-water. */
    public void installCareerPublicActivityHistoryOwner(
            StockMarketModel.CareerPublicActivityHistoryInstallPermit permit) {
        if (model == null || !model.isCareerInformationRestricted()) {
            throw new IllegalStateException(
                    "Career activity-history owner requires a Career OrderBook");
        }
        java.util.Objects.requireNonNull(permit, "permit");
        engineLock.lock();
        try {
            if (careerPublicActivityHistoryOwner != null) {
                throw new IllegalStateException(
                        "Career activity-history owner is already installed");
            }
            if (!publicMarketActivityJournal.isPristineBeforeCareerOwnerInstall()
                    || !ordersById.isEmpty() || !buyLevels.isEmpty() || !sellLevels.isEmpty()
                    || orderSequenceAllocator.currentSequence()
                            != OrderSequenceState.INITIAL_LAST_ALLOCATED_SEQUENCE) {
                throw new IllegalStateException(
                        "Career activity history cannot start after an unowned OrderBook prefix");
            }
            StockMainAction.model.game.CareerId careerId = permit.consumeFor(this);
            long baselineActivitySequence = publicMarketActivityJournal.latestSequence();
            double baselineQuotePrice = careerOrderBookStockPriceReader.currentPrice(this);
            PublicMarketOrderBookFacts baselineFacts =
                    careerOrderBookStockPriceReader.capturePublicQuoteDepth(this);
            CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth baselineRetailQuoteDepth =
                    captureRetailQuoteDepthLocked();
            CareerPublicActivityLifecycleStamp installStamp =
                    new CareerPublicActivityLifecycleStamp(
                            permit.dayState().day(), permit.dayState().phase(),
                            permit.dayState().tradingTicksCompleted(),
                            permit.dayState().phaseEpoch(), permit.simulationTick());
            CareerOrderBookPublicActivityHistoryOwner activityOwner =
                    new CareerOrderBookPublicActivityHistoryOwner(
                    careerId, permit.generation(), installStamp,
                    baselineActivitySequence);
            CareerOrderBookSlot9LifecycleBudget slot9Pool =
                    new CareerOrderBookSlot9LifecycleBudget(careerId);
            CareerOrderBookSlot9LifecycleHandle slot9Handle =
                    CareerOrderBookSlot9LifecycleHandle.source(
                            careerId, permit.generation(), this, slot9Pool);
            CareerOrderBookQuoteDepthHistoryOwner quoteDepthOwner =
                    new CareerOrderBookQuoteDepthHistoryOwner(careerId, permit.generation(),
                            installStamp, permit.simulationTick(), baselineActivitySequence,
                            baselineQuotePrice, baselineFacts, baselineRetailQuoteDepth,
                            slot9Handle);
            CareerOrderBookQueryHistoryOwner queryHistoryOwner =
                    new CareerOrderBookQueryHistoryOwner(careerId, permit.generation(),
                            permit.simulationTick(), slot9Handle);
            careerPublicActivityHistoryOwner = activityOwner;
            careerQuoteDepthHistoryOwner = quoteDepthOwner;
            careerOrderBookQueryHistoryOwner = queryHistoryOwner;
            careerSlot9Handle = slot9Handle;
        } finally {
            engineLock.unlock();
        }
    }

    /** Opaque source authority passed only through the detached restore permit chain. */
    public Object careerSlot9SourceHandleForRestorePermit() {
        engineLock.lock();
        try {
            CareerOrderBookSlot9LifecycleHandle handle = careerSlot9Handle;
            CareerOrderBookPublicActivityHistoryOwner activity =
                    careerPublicActivityHistoryOwner;
            if (closed.get() || handle == null
                    || handle.role() != CareerOrderBookSlot9LifecycleHandle.Role.SOURCE
                    || !handle.isBoundTo(this)
                    || activity == null || activity.isRestoreOnlyQuarantined()
                    || activity.isInDoubt()
                    || careerQuoteDepthHistoryOwner == null
                    || careerQuoteDepthHistoryOwner.isRestoreOnlyQuarantined()
                    || careerQuoteDepthHistoryOwner.isInDoubt()
                    || careerOrderBookQueryHistoryOwner == null
                    || careerOrderBookQueryHistoryOwner.isInDoubt()
                    || careerOrderBookQueryHistoryOwner.isRestoreOnlyQuarantined()) {
                throw new IllegalStateException(
                        "Career slot-9 source handle is unavailable for restore");
            }
            return handle;
        } finally {
            engineLock.unlock();
        }
    }

    /** Reads the last committed Career projection and its sequence under the engine lock. */
    public CareerCurrentQuoteDepthSource captureCareerCurrentQuoteDepthSource() {
        if (model == null || !model.isCareerInformationRestricted()) {
            return CareerCurrentQuoteDepthSource.unknown();
        }
        engineLock.lock();
        try {
            CareerOrderBookQuoteDepthHistoryOwner owner = careerQuoteDepthHistoryOwner;
            return owner == null || careerPublicActivityHistoryOwner == null
                    || careerPublicActivityHistoryOwner.isInDoubt()
                            ? CareerCurrentQuoteDepthSource.unknown()
                            : owner.currentSource();
        } finally {
            engineLock.unlock();
        }
    }

    /** Detached install-after history copy; the bounded E3B.6 frame remains unchanged. */
    public CareerOrderBookPublicActivityHistorySnapshot
            captureCareerPublicActivityHistorySnapshot(
                    CareerPublicMarketActivityCapturePermit permit) {
        if (model == null || !model.isCareerInformationRestricted()) {
            throw new IllegalStateException(
                    "Career activity-history capture requires a Career OrderBook");
        }
        java.util.Objects.requireNonNull(permit, "permit");
        engineLock.lock();
        try {
            return permit.captureHistoryUnderEngineLock(this);
        } finally {
            engineLock.unlock();
        }
    }

    /** Detached install-after quote/depth history copy under the shared Career activity gate. */
    public CareerOrderBookQuoteDepthHistorySnapshot
            captureCareerQuoteDepthHistorySnapshot(
                    CareerPublicMarketActivityCapturePermit permit) {
        if (model == null || !model.isCareerInformationRestricted()) {
            throw new IllegalStateException(
                    "Career quote/depth history capture requires a Career OrderBook");
        }
        java.util.Objects.requireNonNull(permit, "permit");
        engineLock.lock();
        try {
            return permit.captureQuoteDepthHistoryUnderEngineLock(this);
        } finally {
            engineLock.unlock();
        }
    }

    /** Bound callback used only after the root and book permits are consumed. */
    public CareerOrderBookPublicActivityHistorySnapshot
            captureCareerPublicActivityHistorySnapshot(
                    CareerPublicMarketActivityCapturePermit permit,
                    StockMainAction.persistence.session.GameSessionRuntime
                            .CareerPublicMarketActivityCapturePermit.CaptureIdentity identity) {
        if (model == null || !model.isCareerInformationRestricted()
                || permit == null || !engineLock.isHeldByCurrentThread()) {
            throw new IllegalStateException(
                    "Career activity-history copy requires its engine-lock boundary");
        }
        permit.assertHistorySnapshotCaptureAllowed(this, identity);
        CareerOrderBookPublicActivityHistoryOwner owner =
                careerPublicActivityHistoryOwner;
        if (owner == null || owner.isInDoubt()) {
            throw new IllegalStateException(
                    "Career OrderBook activity history is unavailable");
        }
        return owner.snapshot(permit.dayState(), permit.simulationTick(),
                publicMarketActivityJournal.latestSequence());
    }

    /** Bound callback used only after the root and book permits are consumed. */
    public CareerOrderBookQuoteDepthHistorySnapshot
            captureCareerQuoteDepthHistorySnapshot(
                    CareerPublicMarketActivityCapturePermit permit,
                    StockMainAction.persistence.session.GameSessionRuntime
                            .CareerPublicMarketActivityCapturePermit.CaptureIdentity identity) {
        if (model == null || !model.isCareerInformationRestricted()
                || permit == null || !engineLock.isHeldByCurrentThread()) {
            throw new IllegalStateException(
                    "Career quote/depth copy requires its engine-lock boundary");
        }
        permit.assertHistorySnapshotCaptureAllowed(this, identity);
        CareerOrderBookQuoteDepthHistoryOwner owner = careerQuoteDepthHistoryOwner;
        CareerOrderBookQueryHistoryOwner queryOwner = careerOrderBookQueryHistoryOwner;
        if (owner == null || owner.isInDoubt()
                || queryOwner == null
                || careerPublicActivityHistoryOwner == null
                || owner.isRestoreOnlyQuarantined()
                || queryOwner.isRestoreOnlyQuarantined()
                || careerPublicActivityHistoryOwner.isRestoreOnlyQuarantined()
                || careerPublicActivityHistoryOwner.isInDoubt()) {
            throw new IllegalStateException("Career quote/depth history is unavailable");
        }
        CareerCurrentQuoteDepthSource currentSource = owner.currentSource();
        if (currentSource.status() != CareerCurrentQuoteDepthSource.Status.EXACT) {
            throw new IllegalStateException("Career OrderBook query source is unavailable");
        }
        CareerOrderBookQueryHistorySnapshot querySnapshot = queryOwner.snapshot(
                permit.dayState(), permit.simulationTick(), currentSource.ownerSequence());
        return owner.snapshot(permit.dayState(), permit.simulationTick(),
                publicMarketActivityJournal.latestSequence(), querySnapshot);
    }

    /** Identity-only engine-lock check for the trusted activity-history capture permit. */
    public boolean isCareerPublicActivityHistoryCaptureEngineLockHeldByCurrentThread(
            CareerPublicMarketActivityCapturePermit permit) {
        return model != null && permit != null && permit.isBoundTo(model, this)
                && engineLock.isHeldByCurrentThread();
    }

    /** Identity-only engine-lock check for the separate E3B.6 activity permit. */
    public boolean isCareerPublicMarketActivityCaptureEngineLockHeldByCurrentThread(
            CareerPublicMarketActivityCapturePermit permit) {
        return model != null && permit != null && permit.isBoundTo(model, this)
                && engineLock.isHeldByCurrentThread();
    }

    /** Separate E3B.14 owner route; it captures only model-owned retained history. */
    public CareerTransactionHistoryOwnerSnapshot
            captureCareerTransactionHistoryOwnerSnapshot(
                    CareerTransactionHistoryCapturePermit permit) {
        if (model == null || !model.isCareerSession()) {
            throw new IllegalStateException(
                    "Career transaction-history owner capture requires a Career OrderBook");
        }
        java.util.Objects.requireNonNull(permit, "permit");
        engineLock.lock();
        try {
            return permit.captureUnderEngineLock(
                    this, careerTransactionHistoryActiveOrdersLocked());
        } finally {
            engineLock.unlock();
        }
    }

    /** Returns active Order identities only to the one-use same-cut capture permit. */
    private java.util.Set<Order> careerTransactionHistoryActiveOrdersLocked() {
        if (!engineLock.isHeldByCurrentThread()) {
            throw new IllegalStateException("Career active-order identity capture requires the engine lock");
        }
        java.util.Set<Order> active =
                java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Map.Entry<String, Order> entry : ordersById.entrySet()) {
            Order order = entry.getValue();
            if (order == null || !entry.getKey().equals(order.getId()) || !active.add(order)) {
                throw new IllegalStateException(
                        "Career active order identity index is inconsistent");
            }
        }
        return active;
    }

    /** Restores detached Career transactions without matching or changing the book. */
    public void restoreCareerTransactionHistoryOwner(
            CareerTransactionHistoryOwnerSnapshot snapshot,
            StockMainAction.persistence.session.GameSessionRuntime
                    .CareerTransactionHistoryRestorePermit permit,
            Map<String, Trader> targetParticipants, java.time.Clock targetClock) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(permit, "permit");
        Objects.requireNonNull(targetParticipants, "targetParticipants");
        Objects.requireNonNull(targetClock, "targetClock");
        if (model == null || !model.isCareerInformationRestricted()) {
            throw new IllegalStateException(
                    "Career transaction-history restore requires a restricted model");
        }
        model.assertRestoreMutationAllowed();
        engineLock.lock();
        try {
            permit.assertUsableFor(model, this, snapshot);
            if (snapshot.revision() != CareerTransactionHistoryOwnerSnapshot.REVISION
                    || snapshot.transactionJournalCapacity() != 1_000
                    || snapshot.attributionCapacity() != 1_000
                    || snapshot.transactions().size() > snapshot.transactionJournalCapacity()
                    || snapshot.attributions().size() > snapshot.attributionCapacity()) {
                throw new IllegalStateException(
                        "Career transaction-history capacity or revision differs");
            }

            Map<Integer, CareerTransactionHistoryOwnerSnapshot.OrderValue> groupValues =
                    new HashMap<>();
            Map<Integer, Trader> groupParticipants = new HashMap<>();
            Set<Integer> seenGroups = new HashSet<>();
            for (int index = 0; index < snapshot.transactions().size(); index++) {
                CareerTransactionHistoryOwnerSnapshot.TransactionValue transaction =
                        snapshot.runtimeTransactions().get(index).value();
                bindCareerTransactionOrderGroup(snapshot, permit, targetParticipants,
                        index, true, transaction.buyOrder(), groupValues,
                        groupParticipants, seenGroups);
                bindCareerTransactionOrderGroup(snapshot, permit, targetParticipants,
                        index, false, transaction.sellOrder(), groupValues,
                        groupParticipants, seenGroups);
            }

            int groupCount = permit.identityGroupCount(this, snapshot);
            if (seenGroups.size() != groupCount) {
                throw new IllegalStateException(
                        "Career transaction order identity group count differs");
            }
            Order[] ordersByGroup = new Order[groupCount];
            IdentityHashMap<Order, Integer> activeOrderGroups = new IdentityHashMap<>();
            for (int groupId = 0; groupId < groupCount; groupId++) {
                CareerTransactionHistoryOwnerSnapshot.OrderValue value =
                        groupValues.get(groupId);
                Trader participant = groupParticipants.get(groupId);
                if (value == null || participant == null) {
                    throw new IllegalStateException(
                            "Career transaction identity group lacks a captured order");
                }
                if (permit.isActiveBookIdentityGroup(model, this, snapshot, groupId)) {
                    Order active = ordersById.get(value.orderId());
                    if (!matchesCareerTransactionOrder(active, value, participant)
                            || !isActiveOrderStatus(value.status())
                            || value.orderType() != OrderType.LIMIT
                            || value.sequence() <= 0 || value.remainingVolume() <= 0
                            || activeOrderGroups.put(active, groupId) != null) {
                        throw new IllegalStateException(
                                "Career active transaction order alias differs from the restored book");
                    }
                    ordersByGroup[groupId] = active;
                } else {
                    Order historical = Order.restoreCareerHistoryOrder(
                            value.orderId(), value.side(), value.orderType(), value.price(),
                            value.originalVolume(), value.remainingVolume(), participant,
                            value.simulation(), value.timestamp(), value.sequence(),
                            value.logicalPlacementTick(), value.status());
                    if (!matchesCareerTransactionOrder(historical, value, participant)) {
                        throw new IllegalStateException(
                                "Career historical transaction order readback differs");
                    }
                    ordersByGroup[groupId] = historical;
                }
            }

            List<Transaction> restoredTransactions = new ArrayList<>(
                    snapshot.runtimeTransactions().size());
            for (int index = 0; index < snapshot.transactions().size(); index++) {
                CareerTransactionHistoryOwnerSnapshot.TransactionValue value =
                        snapshot.runtimeTransactions().get(index).value();
                int buyGroup = permit.identityGroupIdAt(model, this, snapshot, index, true);
                int sellGroup = permit.identityGroupIdAt(model, this, snapshot, index, false);
                Order buyOrder = ordersByGroup[buyGroup];
                Order sellOrder = ordersByGroup[sellGroup];
                Transaction transaction = Transaction.restoreCareerHistoryValue(
                        value, buyOrder, sellOrder, targetClock);
                if (!Transaction.matchesCareerHistoryValue(
                        transaction, value, buyOrder, sellOrder, targetClock)) {
                    throw new IllegalStateException(
                            "Career transaction detached reconstruction readback differs");
                }
                restoredTransactions.add(transaction);
            }
            model.restoreCareerTransactionHistoryOwnerAfterBookValidation(
                    snapshot, permit, this, List.copyOf(restoredTransactions));
        } finally {
            engineLock.unlock();
        }
    }

    private void bindCareerTransactionOrderGroup(
            CareerTransactionHistoryOwnerSnapshot snapshot,
            StockMainAction.persistence.session.GameSessionRuntime
                    .CareerTransactionHistoryRestorePermit permit,
            Map<String, Trader> targetParticipants, int transactionIndex, boolean buyOrder,
            CareerTransactionHistoryOwnerSnapshot.OrderValue value,
            Map<Integer, CareerTransactionHistoryOwnerSnapshot.OrderValue> groupValues,
            Map<Integer, Trader> groupParticipants, Set<Integer> seenGroups) {
        CareerTransactionHistoryOwnerSnapshot.ParticipantReference reference =
                value.participant();
        Trader participant = targetParticipants.get(reference.participantInstanceId());
        if (participant == null || participant.getAccount() == null
                || !reference.accountInstanceId().equals(
                        "ACCOUNT:" + reference.participantInstanceId())
                || !participant.getTraderType().equals(value.traderType())
                || !participant.getDisplayName().equals(value.traderDisplayName())) {
            throw new IllegalStateException(
                    "Career transaction order references a different target roster entry");
        }
        int groupId = permit.identityGroupIdAt(
                model, this, snapshot, transactionIndex, buyOrder);
        CareerTransactionHistoryOwnerSnapshot.OrderValue priorValue =
                groupValues.putIfAbsent(groupId, value);
        Trader priorParticipant = groupParticipants.putIfAbsent(groupId, participant);
        if ((priorValue != null && !priorValue.equals(value))
                || (priorParticipant != null && priorParticipant != participant)) {
            throw new IllegalStateException(
                    "Career source orders in one identity group have conflicting values");
        }
        seenGroups.add(groupId);
    }

    private static boolean matchesCareerTransactionOrder(Order actual,
            CareerTransactionHistoryOwnerSnapshot.OrderValue expected, Trader participant) {
        return actual != null && actual.getTrader() == participant
                && actual.getTraderAccount() == participant.getAccount()
                && actual.getId().equals(expected.orderId())
                && actual.getSide() == expected.side()
                && actual.getOrderType() == expected.orderType()
                && Double.compare(actual.getPrice(), expected.price()) == 0
                && actual.getOriginalVolume() == expected.originalVolume()
                && actual.getVolume() == expected.remainingVolume()
                && actual.getTimestamp() == expected.timestamp()
                && actual.getSequence() == expected.sequence()
                && actual.getLogicalPlacementTick() == expected.logicalPlacementTick()
                && actual.isSimulation() == expected.simulation()
                && actual.getStatus() == expected.status()
                && actual.getTrader().getTraderType().equals(expected.traderType())
                && actual.getTrader().getDisplayName().equals(expected.traderDisplayName());
    }

    private static boolean isActiveOrderStatus(OrderStatus status) {
        return status == OrderStatus.NEW || status == OrderStatus.OPEN
                || status == OrderStatus.PARTIALLY_FILLED;
    }

    /** Identity-only engine-lock check for the E3B.14 history permit. */
    public boolean isCareerTransactionHistoryCaptureEngineLockHeldByCurrentThread(
            CareerTransactionHistoryCapturePermit permit) {
        return model != null && permit != null && permit.isBoundTo(model, this)
                && engineLock.isHeldByCurrentThread();
    }

    /** E3B.36A detached copy of the trusted E3B.2 player committed-trade owner. */
    public CareerCommittedPlayerTradeHistoryOwnerSnapshot
            captureCareerCommittedPlayerTradeHistoryOwnerSnapshot(
                    CareerCommittedPlayerTradeHistoryCapturePermit permit) {
        if (model == null || !model.isCareerSession() || permit == null
                || !permit.isBoundTo(model, this)) {
            throw new IllegalStateException(
                    "Career committed player-trade capture requires its trusted model permit");
        }
        engineLock.lock();
        try {
            return permit.captureUnderEngineLock(this);
        } finally {
            engineLock.unlock();
        }
    }

    /** Identity-only engine-lock check for the E3B.36A owner permit. */
    public boolean isCareerCommittedPlayerTradeHistoryCaptureEngineLockHeldByCurrentThread(
            CareerCommittedPlayerTradeHistoryCapturePermit permit) {
        return model != null && permit != null && permit.isBoundTo(model, this)
                && engineLock.isHeldByCurrentThread();
    }

    /** Identity-only engine-lock check for the E3B.36D player LIMIT permit. */
    public boolean isCareerPlayerLimitOrderCaptureEngineLockHeldByCurrentThread(
            StockMarketModel.CareerPlayerLimitOrderCapturePermit permit) {
        return model != null && permit != null && permit.isBoundTo(model)
                && engineLock.isHeldByCurrentThread();
    }

    /** E3B.3 detached owner copy; no active book or account state is exposed. */
    public CareerPlayerLimitOrderOwnerSnapshot
            captureCareerPlayerLimitOrderOwnerSnapshot(
                    StockMarketModel.CareerPlayerLimitOrderCapturePermit permit) {
        if (model == null || !model.isCareerSession() || permit == null
                || !permit.isBoundTo(model)) {
            throw new IllegalStateException(
                    "Career player limit-order owner capture requires its trusted model permit");
        }
        engineLock.lock();
        try {
            return permit.consumeForOwnerSnapshot(this);
        } finally {
            permit.revoke();
            engineLock.unlock();
        }
    }

    /** Called only by the bound activity permit while the owning engine lock remains held. */
    public CareerPublicMarketActivityOwnerSnapshot captureCareerPublicMarketActivityOwnerSnapshot(
            CareerPublicMarketActivityCapturePermit permit,
            StockMainAction.persistence.session.GameSessionRuntime
                    .CareerPublicMarketActivityCapturePermit.CaptureIdentity identity) {
        if (model == null || !model.isCareerSession() || permit == null
                || !engineLock.isHeldByCurrentThread()) {
            throw new IllegalStateException(
                    "Career public activity owner copy requires its engine lock");
        }
        permit.assertOwnerSnapshotCaptureAllowed(this, identity);
        if (identity == null || identity.simulationTick() != model.getTimeStep()) {
            throw new IllegalStateException("Career public activity owner stamp is stale");
        }
        PublicMarketActivityJournal.CareerOwnerState state =
                publicMarketActivityJournal.captureCareerOwnerState();
        return CareerPublicMarketActivityOwnerSnapshot.captureFromBook(this, permit, identity,
                state.events(), state.latestSequence(), state.droppedEventCount(),
                state.lastDroppedTick(), state.lastRecordedTick(), state.earliestCompleteTick());
    }

    /** Called only by the bound account permit while both capture locks remain held. */
    public CareerOrderBookOwnerSnapshot captureCareerOrderBookOwnerSnapshot(
            CareerParticipantAccountCapturePermit permit,
            StockMainAction.persistence.session.GameSessionRuntime
                    .CareerParticipantAccountOwnerCapturePermit.CaptureIdentity identity,
            int simulationTick) {
        if (model == null || !model.isCareerSession() || permit == null
                || !engineLock.isHeldByCurrentThread()) {
            throw new IllegalStateException("Career OrderBook owner copy requires its engine lock");
        }
        permit.assertOrderBookCaptureAllowed(this);
        if (identity == null || identity.simulationTick() != simulationTick
                || simulationTick != model.getTimeStep()) {
            throw new IllegalStateException("Career OrderBook owner stamp is stale");
        }
        OrderSequenceState allocatorState = orderSequenceAllocator.captureState();
        Map<String, Order> seenById = new HashMap<>(ordersById.size());
        Map<Long, String> seenBySequence = new HashMap<>(activeOrderIdsBySequence.size());
        List<CareerOrderBookOwnerSnapshot.PriceLevel> capturedBuys = new ArrayList<>(buyLevels.size());
        List<CareerOrderBookOwnerSnapshot.PriceLevel> capturedSells = new ArrayList<>(sellLevels.size());
        captureCareerLevelsLocked(buyLevels, OrderSide.BUY, permit, capturedBuys,
                seenById, seenBySequence);
        captureCareerLevelsLocked(sellLevels, OrderSide.SELL, permit, capturedSells,
                seenById, seenBySequence);
        if (seenById.size() != ordersById.size()
                || seenBySequence.size() != activeOrderIdsBySequence.size()) {
            throw new IllegalStateException("Career OrderBook active indexes differ from queues");
        }
        for (Map.Entry<String, Order> entry : ordersById.entrySet()) {
            Order order = entry.getValue();
            if (order == null || !entry.getKey().equals(order.getId())
                    || seenById.get(entry.getKey()) != order) {
                throw new IllegalStateException("Career OrderBook ID index differs from queues");
            }
        }
        for (Map.Entry<Long, String> entry : activeOrderIdsBySequence.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null
                    || !entry.getValue().equals(seenBySequence.get(entry.getKey()))) {
                throw new IllegalStateException("Career OrderBook sequence index differs from queues");
            }
        }
        return CareerOrderBookOwnerSnapshot.captureFromBook(this, permit, identity, matchingMode,
                maxMarketSlippageRatio, allocatorState.lastAllocatedSequence(),
                capturedBuys, capturedSells, simulationTick);
    }

    private void captureCareerLevelsLocked(
            NavigableMap<Double, Deque<Order>> source, OrderSide expectedSide,
            CareerParticipantAccountCapturePermit permit,
            List<CareerOrderBookOwnerSnapshot.PriceLevel> output,
            Map<String, Order> seenById, Map<Long, String> seenBySequence) {
        for (Map.Entry<Double, Deque<Order>> levelEntry : source.entrySet()) {
            Double levelPrice = levelEntry.getKey();
            Deque<Order> queue = levelEntry.getValue();
            if (levelPrice == null || queue == null || queue.isEmpty()
                    || !Double.isFinite(levelPrice) || levelPrice <= 0.0) {
                throw new IllegalStateException("Career OrderBook contains an invalid price level");
            }
            List<CareerOrderBookOwnerSnapshot.WorkingOrder> capturedQueue =
                    new ArrayList<>(queue.size());
            for (Order order : queue) {
                if (order == null || order.getSide() != expectedSide
                        || Double.compare(order.getPrice(), levelPrice) != 0
                        || order.getId() == null || order.getId().isBlank()
                        || order.getOrderType() != OrderType.LIMIT
                        || (order.getStatus() != OrderStatus.OPEN
                                && order.getStatus() != OrderStatus.PARTIALLY_FILLED)
                        || order.getVolume() <= 0 || order.getOriginalVolume() < order.getVolume()
                        || order.getSequence() <= 0
                        || seenById.putIfAbsent(order.getId(), order) != null
                        || seenBySequence.putIfAbsent(order.getSequence(), order.getId()) != null) {
                    throw new IllegalStateException("Career OrderBook active queue contains invalid state");
                }
                String participantId = permit.participantInstanceIdForOrder(this, order);
                capturedQueue.add(new CareerOrderBookOwnerSnapshot.WorkingOrder(
                        order.getId(), participantId, order.getSide(), order.getOrderType(),
                        order.getPrice(), order.getOriginalVolume(), order.getVolume(),
                        order.getStatus(), order.getSequence(), order.getTimestamp(),
                        order.getLogicalPlacementTick(), order.isSimulation()));
            }
            output.add(new CareerOrderBookOwnerSnapshot.PriceLevel(levelPrice, capturedQueue));
        }
    }

    public void setMatchingMode(MatchingMode mode) {
        if (mode == null) throw new IllegalArgumentException("Matching mode is required");
        if (model != null && model.isCareerSession()) {
            model.assertCareerOrderBookConfigurationMutationAllowed();
        }
        this.matchingMode = mode;
    }

    public MatchingMode getMatchingMode() { return matchingMode; }

    public double getMaxMarketSlippageRatio() { return maxMarketSlippageRatio; }

    public void setMaxMarketSlippageRatio(double ratio) {
        if (!Double.isFinite(ratio)) throw new IllegalArgumentException("Invalid slippage ratio");
        if (model != null && model.isCareerSession()) {
            model.assertCareerOrderBookConfigurationMutationAllowed();
        }
        maxMarketSlippageRatio = Math.max(0, Math.min(0.5, ratio));
    }

    public double getTickSize(double price) {
        if (!Double.isFinite(price) || price <= 0) return 0.01;
        if (price < 10) return 0.01;
        if (price < 50) return 0.05;
        if (price < 100) return 0.10;
        if (price < 500) return 0.50;
        if (price < 1000) return 1.00;
        return 5.00;
    }

    public double[][] generateFiveLevelPrices(double currentPrice) {
        double[] buys = new double[5];
        double[] sells = new double[5];
        double buy = currentPrice;
        double sell = currentPrice;
        for (int i = 0; i < 5; i++) {
            buys[i] = adjustPriceToUnit(Math.max(0.01, buy));
            sells[i] = adjustPriceToUnit(sell);
            buy = Math.max(0.01, buy - getTickSize(buy));
            sell += getTickSize(sell);
        }
        return new double[][]{buys, sells};
    }

    public double getCurrentStockPrice() {
        if (model != null && model.isCareerInformationRestricted()) {
            return careerOrderBookStockPriceReader.currentPrice(this);
        }
        if (model != null && model.getStock() != null) return model.getStock().getPrice();
        return 10.0;
    }

    private CareerSettlementPlanProof createCareerFokSettlementPlanProof(
            ExecutionPlan sourcePlan, Trader initiator, double limitPrice,
            List<PlannedCommit> commits,
            List<UserAccount.TradeSettlement> settlements,
            List<StockMarketModel.CareerOrderBookTradePublicationAuthority.SettlementPlanEntry>
                    planEntries) {
        if (!engineLock.isHeldByCurrentThread() || sourcePlan == null
                || sourcePlan.orderType() != OrderType.FOK || !sourcePlan.isComplete()
                || initiator == null || !Double.isFinite(limitPrice) || limitPrice <= 0.0) {
            throw new IllegalStateException("Career FOK settlement has no complete active execution plan");
        }
        List<ExecutionPlan.Fill> fills = sourcePlan.fills();
        if (fills.isEmpty() || commits.size() != fills.size()
                || settlements.size() != fills.size() || planEntries.size() != fills.size()) {
            throw new IllegalStateException("Career FOK settlement omitted an execution-plan fill");
        }
        List<UserAccount.TradeSettlement> expectedSettlements = new ArrayList<>(fills.size());
        List<StockMarketModel.CareerOrderBookTradePublicationAuthority.SettlementPlanEntry>
                expectedEntries = new ArrayList<>(fills.size());
        int plannedQuantity = 0;
        for (int index = 0; index < fills.size(); index++) {
            ExecutionPlan.Fill fill = fills.get(index);
            PlannedCommit commit = commits.get(index);
            Order buy = commit.buy();
            Order sell = commit.sell();
            Order resting = sourcePlan.aggressorSide() == OrderSide.BUY ? sell : buy;
            Order aggressor = sourcePlan.aggressorSide() == OrderSide.BUY ? buy : sell;
            boolean buyerInitiated = sourcePlan.aggressorSide() == OrderSide.BUY;
            int quantity = fill.quantity();
            if (resting != fill.restingOrder()
                    || commit.volume() != quantity
                    || Double.compare(commit.price(), fill.executionPrice()) != 0
                    || commit.buyerInitiated() != buyerInitiated
                    || commit.type() != OrderType.FOK
                    || aggressor.getTrader() != initiator
                    || aggressor.getOrderType() != OrderType.FOK
                    || aggressor.getOriginalVolume() != quantity
                    || Double.compare(aggressor.getPrice(), limitPrice) != 0) {
                throw new IllegalStateException(
                        "Career FOK commit differs from its actual execution-plan fill");
            }
            plannedQuantity = Math.addExact(plannedQuantity, quantity);
            StockMarketModel.CareerOrderBookTradePublicationAuthority.TradePair pair =
                    new StockMarketModel.CareerOrderBookTradePublicationAuthority.TradePair(
                            buy, sell);
            expectedSettlements.add(new UserAccount.TradeSettlement(
                    buy.getTraderAccount(), sell.getTraderAccount(),
                    buy.getPrice() * quantity, fill.executionPrice() * quantity,
                    quantity, true, true));
            expectedEntries.add(
                    new StockMarketModel.CareerOrderBookTradePublicationAuthority
                            .SettlementPlanEntry(pair, fill.executionPrice(), quantity,
                                    true, true, buy.getSequence(), sell.getSequence()));
        }
        if (plannedQuantity != sourcePlan.requestedQuantity()
                || !CareerSettlementPlanProof.sameSettlements(
                        expectedSettlements, settlements)
                || !CareerSettlementPlanProof.samePlanEntries(expectedEntries, planEntries)) {
            throw new IllegalStateException(
                    "Career FOK settlement batch is incomplete or differs from the actual plan");
        }
        return new CareerSettlementPlanProof(
                this, sourcePlan, sourcePlan.requestedQuantity(),
                expectedSettlements, expectedEntries);
    }

    private CareerSettlementPlanProof createCareerSingleFillSettlementPlanProof(
            Order buy, Order sell, double executionPrice, int quantity,
            boolean buyerUsesReservation, boolean sellerUsesReservation,
            UserAccount.TradeSettlement suppliedSettlement) {
        if (!engineLock.isHeldByCurrentThread() || buy == null || sell == null
                || buy.getSide() != OrderSide.BUY || sell.getSide() != OrderSide.SELL
                || quantity <= 0 || quantity > buy.getVolume() || quantity > sell.getVolume()
                || !Double.isFinite(executionPrice) || executionPrice <= 0.0) {
            throw new IllegalStateException("Career fill settlement has no valid active fill");
        }
        StockMarketModel.CareerOrderBookTradePublicationAuthority.TradePair pair =
                new StockMarketModel.CareerOrderBookTradePublicationAuthority.TradePair(buy, sell);
        StockMarketModel.CareerOrderBookTradePublicationAuthority.SettlementPlanEntry entry =
                new StockMarketModel.CareerOrderBookTradePublicationAuthority.SettlementPlanEntry(
                        pair, executionPrice, quantity, buyerUsesReservation,
                        sellerUsesReservation, buy.getSequence(), sell.getSequence());
        UserAccount.TradeSettlement expectedSettlement = new UserAccount.TradeSettlement(
                buy.getTraderAccount(), sell.getTraderAccount(),
                buyerUsesReservation ? buy.getPrice() * quantity : 0.0,
                executionPrice * quantity, quantity,
                buyerUsesReservation, sellerUsesReservation);
        if (!CareerSettlementPlanProof.sameSettlements(
                List.of(expectedSettlement), List.of(suppliedSettlement))) {
            throw new IllegalStateException(
                    "Career single-fill settlement differs from the active fill");
        }
        return new CareerSettlementPlanProof(this,
                new CareerSingleFillSettlementSource(buy, sell, executionPrice, quantity,
                        buyerUsesReservation, sellerUsesReservation),
                quantity, List.of(expectedSettlement), List.of(entry));
    }

    private ExecutionPlan buildFokPlanLocked(OrderSide side, double limitPrice, int volume) {
        NavigableMap<Double, Deque<Order>> levels = side == OrderSide.BUY ? sellLevels : buyLevels;
        List<ExecutionPlan.Fill> fills = new ArrayList<>();
        int remaining = volume;
        for (Map.Entry<Double, Deque<Order>> level : levels.entrySet()) {
            boolean eligible = side == OrderSide.BUY
                    ? level.getKey() <= limitPrice : level.getKey() >= limitPrice;
            if (!eligible) break;
            for (Order order : level.getValue()) {
                int fill = Math.min(remaining, order.getVolume());
                if (fill > 0) fills.add(new ExecutionPlan.Fill(order, fill, order.getPrice()));
                remaining -= fill;
                if (remaining == 0) {
                    return new ExecutionPlan(side, OrderType.FOK, volume, fills, null);
                }
            }
        }
        return new ExecutionPlan(side, OrderType.FOK, volume, fills,
                "insufficient eligible liquidity");
    }

    private boolean counterpartyReservationsCoverPlan(ExecutionPlan plan) {
        Map<UserAccount, Long> funds = new HashMap<>();
        Map<UserAccount, Integer> stocks = new HashMap<>();
        for (ExecutionPlan.Fill fill : plan.fills()) {
            UserAccount account = fill.restingOrder().getTraderAccount();
            if (plan.aggressorSide() == OrderSide.BUY) {
                stocks.merge(account, fill.quantity(), Math::addExact);
            } else {
                long amount = Math.multiplyExact(toCents(fill.restingOrder().getPrice()), fill.quantity());
                funds.merge(account, amount, Math::addExact);
            }
        }
        return funds.entrySet().stream().allMatch(e -> e.getKey().snapshot().frozenCashCents() >= e.getValue())
                && stocks.entrySet().stream().allMatch(e -> e.getKey().snapshot().frozenStocks() >= e.getValue());
    }

    private boolean reservationsCover(Order buy, Order sell, int quantity) {
        long required = Math.multiplyExact(toCents(buy.getPrice()), quantity);
        return buy.getTraderAccount().snapshot().frozenCashCents() >= required
                && sell.getTraderAccount().snapshot().frozenStocks() >= quantity;
    }

    private AccountLedger.TradeSettlementStatus commitFillLocked(Order buy, Order sell, double executionPrice,
            int quantity, boolean buyerUsesReservation, boolean sellerUsesReservation,
            boolean buyerInitiated, OrderType type, double referencePrice, Stock stock,
            List<CommittedTrade> committedTrades, SettlementCommitMarker settlementCommitMarker) {
        PublicMarketActivityJournal.PreparedEvent activity = preparePublicActivityLocked(
                PublicMarketActivityEvent.Kind.TRADE_SETTLED,
                buyerInitiated ? OrderSide.BUY : OrderSide.SELL,
                executionPrice, quantity);
        double value = executionPrice * quantity;
        UserAccount.TradeSettlement settlement = new UserAccount.TradeSettlement(
                buy.getTraderAccount(), sell.getTraderAccount(),
                buyerUsesReservation ? buy.getPrice() * quantity : 0,
                value, quantity, buyerUsesReservation, sellerUsesReservation);
        StockMarketModel.CareerOrderBookTradePublicationAuthority authority =
                careerHistoryAuthority();
        StockMarketModel.CareerPlayerTradeHistoryReservation historyReservation = null;
        List<StockMarketModel.CareerPlayerLimitOrderReservation> limitOrderReservations = List.of();
        AccountLedger.TradeSettlementStatus settlementStatus = AccountLedger.TradeSettlementStatus.SUCCESS;
        Throwable settlementFailure = null;
        AccountLedger.TradePositionReceipt positionReceipt = null;
        if (authority != null) {
            StockMarketModel.CareerPlayerTradeHistoryReservation[] reservations =
                    authority.preparePlayerTradeHistoryBatch(this, List.of(
                            new StockMarketModel.CareerOrderBookTradePublicationAuthority.TradePair(
                                    buy, sell)));
            historyReservation = reservations[0];
            try {
                limitOrderReservations = prepareCareerPlayerLimitOrderFillReservations(
                        authority, buy, sell, quantity);
            } catch (RuntimeException | Error reservationFailure) {
                if (historyReservation != null) {
                    try {
                        authority.releasePlayerTradeHistoryReservation(this, historyReservation);
                    } catch (RuntimeException | Error releaseFailure) {
                        addCloseSuppressed(reservationFailure, releaseFailure);
                        try {
                            authority.markPlayerTradeHistoryReservationInDoubtIfPrepared(
                                    this, historyReservation);
                        } catch (RuntimeException | Error doubtFailure) {
                            addCloseSuppressed(reservationFailure, doubtFailure);
                        }
                    }
                }
                authority.failCareerOrderMutation(this, reservationFailure);
                throw reservationFailure;
            }
            CareerSettlementPlanProof settlementPlanProof = null;
            List<UserAccount.TradeSettlement> settlementBatch = null;
            List<StockMarketModel.CareerOrderBookTradePublicationAuthority.SettlementPlanEntry>
                    settlementPlanEntries = null;
            AccountLedger.TradeSettlementOutcome outcome = null;
            try {
                settlementPlanProof = createCareerSingleFillSettlementPlanProof(
                        buy, sell, executionPrice, quantity,
                        buyerUsesReservation, sellerUsesReservation, settlement);
                settlementBatch = List.of(settlement);
                settlementPlanEntries = List.of(
                        new StockMarketModel.CareerOrderBookTradePublicationAuthority
                                .SettlementPlanEntry(
                                        new StockMarketModel.CareerOrderBookTradePublicationAuthority
                                                .TradePair(buy, sell),
                                        executionPrice, quantity,
                                        buyerUsesReservation, sellerUsesReservation,
                                        buy.getSequence(), sell.getSequence()));
            } catch (RuntimeException | Error preflightFailure) {
                settlementStatus = AccountLedger.TradeSettlementStatus.NOT_COMMITTED;
                settlementFailure = preflightFailure;
            }
            if (outcome == null
                    && settlementStatus != AccountLedger.TradeSettlementStatus.NOT_COMMITTED) {
                try {
                    outcome = authority.settleCareerTrades(this,
                            settlementBatch, settlementPlanEntries,
                            new StockMarketModel.CareerPlayerTradeHistoryReservation[] {
                                historyReservation
                            },
                            settlementPlanProof);
                } catch (RuntimeException | Error unknownFailure) {
                    settlementStatus = AccountLedger.TradeSettlementStatus.UNKNOWN;
                    settlementFailure = unknownFailure;
                }
            }
            if (outcome != null) {
                settlementStatus = outcome.status();
                settlementFailure = outcome.failure();
            } else if (settlementStatus == AccountLedger.TradeSettlementStatus.SUCCESS) {
                settlementStatus = AccountLedger.TradeSettlementStatus.UNKNOWN;
            }
            if (settlementStatus == AccountLedger.TradeSettlementStatus.NOT_COMMITTED) {
                try {
                    authority.releasePlayerTradeHistoryReservation(this, historyReservation);
                    releaseCareerPlayerLimitOrderReservations(authority, limitOrderReservations);
                } catch (RuntimeException | Error releaseFailure) {
                    markCareerSingleFillReservationsInDoubtAndFailClosed(
                            authority, reservations, limitOrderReservations, releaseFailure);
                    throw new IllegalStateException(
                            CareerTradeFailureMessages.INTERNAL_FAILURE, releaseFailure);
                }
                return settlementStatus;
            }
            if (settlementStatus == AccountLedger.TradeSettlementStatus.UNKNOWN) {
                Throwable unknownFailure = settlementFailure;
                try {
                    if (historyReservation != null) {
                        try {
                            authority.markPlayerTradeHistoryReservationInDoubtIfPrepared(
                                    this, historyReservation);
                        } catch (RuntimeException | Error markerFailure) {
                            unknownFailure = mergeCloseFailure(unknownFailure, markerFailure);
                        }
                    }
                    for (int reservationIndex = 0;
                            reservationIndex < limitOrderReservations.size(); reservationIndex++) {
                        StockMarketModel.CareerPlayerLimitOrderReservation reservation =
                                limitOrderReservations.get(reservationIndex);
                        try {
                            authority.markPlayerLimitOrderReservationInDoubtIfPrepared(
                                    this, reservation);
                        } catch (RuntimeException | Error markerFailure) {
                            unknownFailure = mergeCloseFailure(unknownFailure, markerFailure);
                        }
                    }
                } catch (RuntimeException | Error markerProcessingFailure) {
                    unknownFailure = mergeCloseFailure(unknownFailure, markerProcessingFailure);
                }
                settlementFailure = unknownFailure;
                try {
                    authority.beginCareerSettlementFailure(
                            this, settlementStatus, unknownFailure);
                } catch (RuntimeException | Error beginFailure) {
                    Throwable failureToLatch = mergeCloseFailure(unknownFailure, beginFailure);
                    try {
                        authority.failCareerOrderMutation(this, failureToLatch);
                    } catch (RuntimeException | Error latchFailure) {
                        addCloseSuppressed(failureToLatch, latchFailure);
                    }
                    throw beginFailure;
                }
                return settlementStatus;
            }
            positionReceipt = requirePositionReceipt(
                    outcome == null ? List.of() : outcome.positionReceipts(), 0);
            settlementCommitMarker.committed = true;
            authority.markPlayerTradeHistorySettled(this, reservations);
        } else {
            positionReceipt = UserAccount.settleTradeWithPositionReceipt(
                    settlement.buyer(), settlement.seller(),
                    settlement.buyerReservedAmount(), settlement.executionAmount(),
                    settlement.quantity(), settlement.buyerUsesReservation(),
                    settlement.sellerUsesReservation());
            settlementCommitMarker.committed = true;
        }

        CommittedTrade committed = committedTrade(buy, sell, executionPrice, quantity,
                buyerInitiated, type, referencePrice, historyReservation,
                limitOrderReservations).withPositionReceipt(positionReceipt);
        int committedIndex = committedTrades.size();
        committedTrades.add(committed);
        try (CareerPublicActivityFailureDeferral ignored =
                     deferCareerPublicActivityFailureLatch()) {
            commitPublicActivityLocked(activity);
            applyBookFillLocked(buy, sell, executionPrice, quantity,
                    buyerInitiated, type, referencePrice, stock);
            if (settlementStatus
                    == AccountLedger.TradeSettlementStatus.COMMITTED_WITH_AUDIT_FAILURE) {
                authority.beginCareerSettlementFailure(this, settlementStatus, settlementFailure);
            }
        }
        if (historyReservation != null) {
            if (authority == null || model == null || !model.isCareerInformationRestricted()) {
                throw new IllegalStateException(
                        "Career transaction reservation has no restricted model publication");
            }
            String transactionId = UUID.randomUUID().toString();
            TradeExecuted event = tradeExecuted(committed, transactionId);
            Transaction transaction = createTransaction(committed, transactionId);
            CareerTransactionHistoryOwnerSnapshot.TransactionValue immutableValue =
                    authority.prepareTransactionHistoryValue(
                            this, transaction, committed.logicalTick());
            committedTrades.set(committedIndex,
                    committed.withCareerPublication(event, transaction, immutableValue));
        }
        return settlementStatus;
    }

    private PublicMarketActivityJournal.PreparedEvent preparePublicActivityLocked(
            PublicMarketActivityEvent.Kind kind,
            OrderSide side, double price, long quantity) {
        CareerOrderBookPublicActivityHistoryOwner owner =
                careerPublicActivityHistoryOwner;
        if (owner != null && owner.isRestoreOnlyQuarantined()) {
            throw new IllegalStateException(
                    "Career activity owner is restore-only quarantined");
        }
        PublicMarketActivityJournal.PreparedEvent prepared =
                publicMarketActivityJournal.prepare(kind, side, price, quantity);
        if (owner != null) {
            CareerPublicActivityStampScope scope = careerPublicActivityStampScope.get();
            if (scope == null) {
                throw new IllegalStateException(
                        "Career activity mutation has no lifecycle stamp scope");
            }
            scope.reserveQuoteDepthAppend(prepared.sequence(), 1);
            CareerOrderBookPublicActivityHistoryOwner.PreparedAppend append =
                    owner.prepare(prepared, scope.stamp());
            try {
                scope.register(owner, append);
                prepared.careerHistoryAppend(append);
            } catch (RuntimeException | Error failure) {
                owner.release(append);
                throw failure;
            }
        }
        return prepared;
    }

    private PublicMarketActivityJournal.PreparedEvent[] preparePublicActivityBatchLocked(
            List<PublicMarketActivityJournal.Draft> drafts) {
        CareerOrderBookPublicActivityHistoryOwner owner =
                careerPublicActivityHistoryOwner;
        if (owner != null && owner.isRestoreOnlyQuarantined()) {
            throw new IllegalStateException(
                    "Career activity owner is restore-only quarantined");
        }
        PublicMarketActivityJournal.PreparedEvent[] prepared =
                publicMarketActivityJournal.prepareBatch(drafts);
        if (owner != null) {
            CareerPublicActivityStampScope scope = careerPublicActivityStampScope.get();
            if (scope == null) {
                throw new IllegalStateException(
                        "Career activity batch has no lifecycle stamp scope");
            }
            if (prepared.length > 0) {
                scope.reserveQuoteDepthAppend(prepared[0].sequence(), prepared.length);
            }
            CareerOrderBookPublicActivityHistoryOwner.PreparedAppend[] appends =
                    owner.prepareBatch(prepared, scope.stamp());
            try {
                scope.registerBatch(owner, appends);
                for (int index = 0; index < prepared.length; index++) {
                    prepared[index].careerHistoryAppend(appends[index]);
                }
            } catch (RuntimeException | Error failure) {
                for (CareerOrderBookPublicActivityHistoryOwner.PreparedAppend append : appends) {
                    owner.release(append);
                }
                throw failure;
            }
        }
        return prepared;
    }

    private void commitPublicActivityLocked(
            PublicMarketActivityJournal.PreparedEvent prepared) {
        if (careerPublicActivityHistoryOwner == null) {
            long committedTick = model == null ? 0L : model.getTimeStep();
            publicMarketActivityJournal.commitPrepared(prepared, committedTick);
            return;
        }
        PublicMarketActivityJournal.CommitEvidence evidence =
                commitPublicActivityWithEvidenceLocked(prepared);
        // The source mutation already crossed its commit point. Finish that committed
        // OrderBook operation even when history evidence is uncertain; the owner/model
        // latch freezes every later Career operation while preserving publication order.
        if (evidence.failure() instanceof Error fatal) {
            CareerPublicActivityStampScope scope = careerPublicActivityStampScope.get();
            if (scope != null && scope.failureLatchDeferralDepth > 0) {
                scope.deferFatal(fatal);
            } else {
                throw fatal;
            }
        }
    }

    private PublicMarketActivityJournal.CommitEvidence commitPublicActivityWithEvidenceLocked(
            PublicMarketActivityJournal.PreparedEvent prepared) {
        CareerOrderBookPublicActivityHistoryOwner owner =
                careerPublicActivityHistoryOwner;
        CareerOrderBookPublicActivityHistoryOwner.PreparedAppend append =
                prepared.careerHistoryAppend();
        long committedTick = owner == null
                ? (model == null ? 0L : model.getTimeStep())
                : append == null ? -1L : append.lifecycleStamp().simulationTick();
        PublicMarketActivityJournal.CommitEvidence evidence;
        try {
            evidence = publicMarketActivityJournal.commitPreparedWithEvidence(
                    prepared, committedTick);
        } catch (RuntimeException | Error sourceFailure) {
            if (owner != null) {
                failCareerPublicActivityHistoryLocked(owner, append, sourceFailure);
            }
            return new PublicMarketActivityJournal.CommitEvidence(
                    PublicMarketActivityJournal.CommitStatus.UNKNOWN, sourceFailure);
        }
        if (owner == null) return evidence;

        Throwable failure = evidence.failure();
        Throwable latchFailure = failure;
        boolean reservationReleaseFailed = false;
        if (evidence.status() == PublicMarketActivityJournal.CommitStatus.COMMITTED) {
            try {
                if (append == null) {
                    throw new IllegalStateException(
                            "Career activity source commit has no reserved history append");
                }
                owner.commit(append, prepared.immutableSnapshot());
            } catch (RuntimeException | Error appendFailure) {
                failCareerPublicActivityHistoryLocked(owner, append, appendFailure);
                return new PublicMarketActivityJournal.CommitEvidence(
                        PublicMarketActivityJournal.CommitStatus.UNKNOWN, appendFailure);
            }
            try {
                CareerPublicActivityStampScope scope = careerPublicActivityStampScope.get();
                if (scope == null) {
                    throw new IllegalStateException(
                            "Career quote/depth event has no lifecycle operation scope");
                }
                scope.noteCommittedActivity(prepared);
                if (prepared.kind() != PublicMarketActivityEvent.Kind.TRADE_SETTLED) {
                    scope.markNonTradeMutationCompleted();
                }
            } catch (RuntimeException | Error linkageFailure) {
                failCareerPublicActivityHistoryLocked(owner, append, linkageFailure);
                return new PublicMarketActivityJournal.CommitEvidence(
                        PublicMarketActivityJournal.CommitStatus.UNKNOWN, linkageFailure);
            }
        } else {
            if (evidence.status() == PublicMarketActivityJournal.CommitStatus.NOT_COMMITTED) {
                try {
                    owner.release(append);
                } catch (RuntimeException | Error releaseFailure) {
                    reservationReleaseFailed = true;
                    if (latchFailure == null || releaseFailure instanceof Error) {
                        latchFailure = releaseFailure;
                    }
                }
            }
        }

        if (evidence.status() != PublicMarketActivityJournal.CommitStatus.COMMITTED
                || latchFailure != null) {
            if (latchFailure == null) {
                latchFailure = new IllegalStateException(
                        "Career public activity source commit was not confirmed");
            }
            failCareerPublicActivityHistoryLocked(owner, append, latchFailure);
        }
        if (evidence.status() == PublicMarketActivityJournal.CommitStatus.NOT_COMMITTED) {
            return reservationReleaseFailed
                    ? new PublicMarketActivityJournal.CommitEvidence(
                            evidence.status(), latchFailure)
                    : evidence;
        }
        return new PublicMarketActivityJournal.CommitEvidence(evidence.status(), latchFailure);
    }

    private void failCareerPublicActivityHistoryLocked(
            CareerOrderBookPublicActivityHistoryOwner owner,
            CareerOrderBookPublicActivityHistoryOwner.PreparedAppend append,
            Throwable failure) {
        Throwable recordedFailure = failure == null
                ? new IllegalStateException("Career public activity history is in doubt")
                : failure;
        CareerPublicActivityStampScope scope = careerPublicActivityStampScope.get();
        boolean deferLatch = scope != null && scope.failureLatchDeferralDepth > 0;
        try {
            owner.markInDoubt(append, recordedFailure);
        } catch (RuntimeException | Error ignoredOwnerFailure) {
        } finally {
            if (deferLatch) {
                scope.deferFailure(owner, append, recordedFailure);
            } else {
                try {
                    careerOrderBookTradePublicationAuthority.failCareerPublicActivityHistory(
                            this, recordedFailure);
                } catch (RuntimeException | Error ignoredLatchFailure) {
                }
            }
        }
    }

    /**
     * Restore-only history boundary. Activity before this tick is absent from
     * the newly reconstructed OrderBook journal and must not be called complete.
     */
    public void restorePublicMarketActivityHistoryAtTick(long tick) {
        assertRestoreMutationAllowed();
        engineLock.lock();
        try {
            publicMarketActivityJournal.beginAtTick(tick);
        } finally {
            engineLock.unlock();
        }
    }

    private void assertRestoreMutationAllowed() {
        if (model != null) model.assertRestoreMutationAllowed();
    }

    private CommittedTrade applyBookFillLocked(Order buy, Order sell, double executionPrice,
            int quantity, boolean buyerInitiated, OrderType type, double referencePrice, Stock stock) {
        if (ordersById.containsKey(buy.getId())) reduceOrderLocked(buy, quantity);
        if (ordersById.containsKey(sell.getId())) reduceOrderLocked(sell, quantity);
        if (model != null && model.isCareerInformationRestricted()) {
            careerOrderBookCommittedPriceWriter.commitCommittedFillPrice(this, executionPrice);
        } else if (stock == null) {
            updateStockPriceLocked(executionPrice);
        } else {
            stock.setPrice(executionPrice);
        }
        CareerPublicActivityStampScope scope = careerPublicActivityStampScope.get();
        if (scope != null) scope.markTradeMutationCompleted();
        return committedTrade(buy, sell, executionPrice, quantity,
                buyerInitiated, type, referencePrice);
    }

    private CommittedTrade committedTrade(Order buy, Order sell, double executionPrice,
            int quantity, boolean buyerInitiated, OrderType type, double referencePrice) {
        return committedTrade(buy, sell, executionPrice, quantity, buyerInitiated,
                type, referencePrice, null);
    }

    private CommittedTrade committedTrade(Order buy, Order sell, double executionPrice,
            int quantity, boolean buyerInitiated, OrderType type, double referencePrice,
            StockMarketModel.CareerPlayerTradeHistoryReservation historyReservation) {
        return committedTrade(buy, sell, executionPrice, quantity, buyerInitiated,
                type, referencePrice, historyReservation, List.of());
    }

    private CommittedTrade committedTrade(Order buy, Order sell, double executionPrice,
            int quantity, boolean buyerInitiated, OrderType type, double referencePrice,
            StockMarketModel.CareerPlayerTradeHistoryReservation historyReservation,
            List<StockMarketModel.CareerPlayerLimitOrderReservation> limitOrderReservations) {
        int logicalTick = model == null ? -1 : model.getTimeStep();
        return new CommittedTrade(buy, sell, executionPrice, quantity, buyerInitiated,
                type, referencePrice, logicalTick, historyReservation,
                List.copyOf(limitOrderReservations), null, null, null, null);
    }

    private static List<AccountLedger.TradePositionReceipt> requirePositionReceipts(
            List<AccountLedger.TradePositionReceipt> receipts, int expectedCount) {
        if (receipts == null || receipts.size() != expectedCount) {
            throw new IllegalStateException("settlement position receipt count does not match fills");
        }
        List<AccountLedger.TradePositionReceipt> immutable = List.copyOf(receipts);
        for (int index = 0; index < immutable.size(); index++) {
            if (immutable.get(index).requestIndex() != index) {
                throw new IllegalStateException("settlement position receipt index mismatch");
            }
        }
        return immutable;
    }

    private static AccountLedger.TradePositionReceipt requirePositionReceipt(
            List<AccountLedger.TradePositionReceipt> receipts, int expectedIndex) {
        List<AccountLedger.TradePositionReceipt> exact =
                requirePositionReceipts(receipts, expectedIndex + 1);
        return exact.get(expectedIndex);
    }

    private List<StockMarketModel.CareerPlayerLimitOrderReservation>
            prepareCareerPlayerLimitOrderFillReservations(
                    StockMarketModel.CareerOrderBookTradePublicationAuthority authority,
                    Order buy, Order sell, int quantity) {
        if (authority == null || !authority.hasPlayerLimitOrderHistory()) return List.of();
        List<StockMarketModel.CareerPlayerLimitOrderReservation> prepared = new ArrayList<>(2);
        try {
            prepareCareerPlayerLimitOrderFillReservation(authority, buy, quantity, prepared);
            prepareCareerPlayerLimitOrderFillReservation(authority, sell, quantity, prepared);
            return List.copyOf(prepared);
        } catch (RuntimeException | Error failure) {
            Throwable cleanupFailure = null;
            try {
                for (int index = prepared.size() - 1; index >= 0; index--) {
                    StockMarketModel.CareerPlayerLimitOrderReservation reservation =
                            prepared.get(index);
                    try {
                        authority.releasePlayerLimitOrderReservation(this, reservation);
                    } catch (RuntimeException | Error releaseFailure) {
                        cleanupFailure = mergeCloseFailure(cleanupFailure, releaseFailure);
                        try {
                            authority.markPlayerLimitOrderReservationInDoubtIfPrepared(
                                    this, reservation);
                        } catch (RuntimeException | Error doubtFailure) {
                            cleanupFailure = mergeCloseFailure(cleanupFailure, doubtFailure);
                        }
                    }
                }
            } catch (RuntimeException | Error cleanupIterationFailure) {
                cleanupFailure = mergeCloseFailure(cleanupFailure, cleanupIterationFailure);
            }
            addCloseSuppressed(failure, cleanupFailure);
            throw failure;
        }
    }

    private void prepareCareerPlayerLimitOrderFillReservation(
            StockMarketModel.CareerOrderBookTradePublicationAuthority authority,
            Order order, int quantity,
            List<StockMarketModel.CareerPlayerLimitOrderReservation> prepared) {
        if (order == null || order.getOrderType() != OrderType.LIMIT
                || authority == null || !authority.isPlayerLimitOrder(this, order)) return;
        StockMarketModel.CareerPlayerLimitOrderReservation reservation =
                authority.preparePlayerLimitOrderFill(this, order, quantity,
                        Math.subtractExact(order.getVolume(), quantity));
        if (reservation == null) {
            throw new IllegalStateException("Career player resting order has no fill reservation");
        }
        prepared.add(reservation);
    }

    private void releaseCareerPlayerLimitOrderReservations(
            StockMarketModel.CareerOrderBookTradePublicationAuthority authority,
            List<StockMarketModel.CareerPlayerLimitOrderReservation> reservations) {
        if (authority == null || reservations == null) return;
        for (StockMarketModel.CareerPlayerLimitOrderReservation reservation : reservations) {
            authority.releasePlayerLimitOrderReservation(this, reservation);
        }
    }

    private void markCareerPlayerLimitOrderReservationsInDoubt(
            StockMarketModel.CareerOrderBookTradePublicationAuthority authority,
            List<StockMarketModel.CareerPlayerLimitOrderReservation> reservations) {
        if (authority == null || reservations == null) return;
        for (StockMarketModel.CareerPlayerLimitOrderReservation reservation : reservations) {
            authority.markPlayerLimitOrderReservationInDoubt(this, reservation);
        }
    }

    private void releaseAllCareerPlayerLimitOrderReservations(
            StockMarketModel.CareerOrderBookTradePublicationAuthority authority,
            List<List<StockMarketModel.CareerPlayerLimitOrderReservation>> reservationsByTrade) {
        if (reservationsByTrade == null) return;
        for (List<StockMarketModel.CareerPlayerLimitOrderReservation> reservations
                : reservationsByTrade) {
            releaseCareerPlayerLimitOrderReservations(authority, reservations);
        }
    }

    private void markAllCareerPlayerLimitOrderReservationsInDoubt(
            StockMarketModel.CareerOrderBookTradePublicationAuthority authority,
            List<List<StockMarketModel.CareerPlayerLimitOrderReservation>> reservationsByTrade) {
        if (reservationsByTrade == null) return;
        for (List<StockMarketModel.CareerPlayerLimitOrderReservation> reservations
                : reservationsByTrade) {
            markCareerPlayerLimitOrderReservationsInDoubt(authority, reservations);
        }
    }

    private static void releaseImmediateReservation(UserAccount account, OrderSide side,
            double limitPrice, int volume) {
        if (side == OrderSide.BUY) {
            if (!account.unfreezeFunds(limitPrice * volume)) {
                throw new IllegalStateException("failed to release rejected FOK funds");
            }
        } else {
            account.unfreezeStocks(volume);
        }
    }

    private void addOrderLocked(Order order) {
        if (order.getSequence() <= 0) {
            throw new IllegalArgumentException(
                    "working orders require a positive world-owned sequence");
        }
        if (ordersById.containsKey(order.getId())) {
            throw new IllegalArgumentException("duplicate active order id");
        }
        String duplicateId = activeOrderIdsBySequence.get(order.getSequence());
        if (duplicateId != null && !duplicateId.equals(order.getId())) {
            throw new IllegalArgumentException("duplicate active order sequence");
        }
        CareerPublicActivityStampScope scope = careerPublicActivityStampScope.get();
        if (scope != null) scope.markBookMutationStarted();
        NavigableMap<Double, Deque<Order>> levels =
                order.getSide() == OrderSide.BUY ? buyLevels : sellLevels;
        Deque<Order> queue = levels.computeIfAbsent(order.getPrice(), ignored -> new ArrayDeque<>());
        if (queue.isEmpty() || queue.peekLast().getSequence() < order.getSequence()) {
            queue.addLast(order);
        } else {
            List<Order> sorted = new ArrayList<>(queue);
            sorted.add(order);
            sorted.sort(Comparator.comparingLong(Order::getSequence));
            queue.clear();
            queue.addAll(sorted);
        }
        ordersById.put(order.getId(), order);
        activeOrderIdsBySequence.put(order.getSequence(), order.getId());
    }

    private void reduceOrderLocked(Order order, int quantity) {
        CareerPublicActivityStampScope scope = careerPublicActivityStampScope.get();
        if (scope != null) scope.markBookMutationStarted();
        order.setVolume(order.getVolume() - quantity);
        if (order.getVolume() == 0) removeOrderLocked(order);
    }

    private void removeOrderLocked(Order order) {
        NavigableMap<Double, Deque<Order>> levels =
                order.getSide() == OrderSide.BUY ? buyLevels : sellLevels;
        Deque<Order> queue = levels.get(order.getPrice());
        CareerPublicActivityStampScope scope = careerPublicActivityStampScope.get();
        if (scope != null) scope.markBookMutationStarted();
        if (queue != null) {
            queue.remove(order);
            if (queue.isEmpty()) levels.remove(order.getPrice());
        }
        ordersById.remove(order.getId());
        if (order.getSequence() > 0) {
            activeOrderIdsBySequence.remove(order.getSequence(), order.getId());
        }
    }

    private void assignSequenceForAcceptanceLocked(Order order) {
        long sequence = order.getSequence();
        if (sequence < 0) {
            throw new IllegalArgumentException("order sequence must not be negative");
        }
        if (sequence > 0 && order.getStatus() != OrderStatus.NEW) {
            throw new IllegalArgumentException(
                    "an order with an assigned sequence cannot be resubmitted");
        }
        if (sequence == 0) {
            order.assignSequence(orderSequenceAllocator.nextSequence());
            return;
        }
        if (sequence > orderSequenceAllocator.currentSequence()) {
            throw new IllegalArgumentException(
                    "assigned order sequence is ahead of the world allocator");
        }
        String duplicateId = activeOrderIdsBySequence.get(sequence);
        if (duplicateId != null && !duplicateId.equals(order.getId())) {
            throw new IllegalArgumentException("duplicate active order sequence");
        }
    }

    private static long validateRestoredOrdersLocked(OrderSequenceState state,
            Iterable<Order> restoredOrders, Set<Long> seenSequences, Set<String> seenIds) {
        long maxLiveSequence = OrderSequenceState.INITIAL_LAST_ALLOCATED_SEQUENCE;
        for (Order order : restoredOrders) {
            if (order == null) {
                throw new IllegalArgumentException("restored working order must not be null");
            }
            if (order.getVolume() <= 0
                    || (order.getStatus() != OrderStatus.NEW
                    && order.getStatus() != OrderStatus.OPEN
                    && order.getStatus() != OrderStatus.PARTIALLY_FILLED)) {
                throw new IllegalArgumentException(
                        "restored order must be active with remaining quantity");
            }
            long sequence = order.getSequence();
            if (sequence < OrderSequenceState.FIRST_SEQUENCE) {
                throw new IllegalArgumentException(
                        "restored working order must have a positive sequence");
            }
            if (sequence > state.lastAllocatedSequence()) {
                throw new IllegalArgumentException(
                        "persisted order sequence state is behind a working order");
            }
            if (!seenSequences.add(sequence)) {
                throw new IllegalArgumentException("duplicate active order sequence");
            }
            if (!seenIds.add(order.getId())) {
                throw new IllegalArgumentException("duplicate restored active order id");
            }
            maxLiveSequence = Math.max(maxLiveSequence, sequence);
        }
        return maxLiveSequence;
    }

    private static Order firstOrder(NavigableMap<Double, Deque<Order>> levels) {
        return levels.isEmpty() ? null : levels.firstEntry().getValue().peekFirst();
    }

    private List<Order> snapshotOrders(NavigableMap<Double, Deque<Order>> levels,
            int maximumCount, OrderSide side,
            CareerOrderBookQueryHistorySnapshot.QueryKind queryKind) {
        engineLock.lock();
        try {
            requireCareerSnapshotQueryAllowedLocked(queryKind, maximumCount);
            if (maximumCount == 0) return List.of();
            List<Order> result = new ArrayList<>(Math.min(maximumCount, ordersById.size()));
            outer:
            for (Deque<Order> queue : levels.values()) {
                for (Order order : queue) {
                    result.add(order.detachedCopy());
                    if (result.size() == maximumCount) break outer;
                }
            }
            List<Order> detached = List.copyOf(result);
            recordCareerOrderBookQueryLocked(queryKind, side,
                    maximumCount == Integer.MAX_VALUE ? 0 : maximumCount,
                    0.0, 0.0, "", detached);
            return detached;
        } finally {
            engineLock.unlock();
        }
    }

    private void requireCareerSnapshotQueryAllowedLocked(
            CareerOrderBookQueryHistorySnapshot.QueryKind queryKind, int maximumCount) {
        requireCareerOrderBookQueryReceiptLocked(queryKind.name(), true);
        CareerOrderBookQueryScope scope = careerOrderBookQueryScope.get();
        if (scope == null) return;
        String reason = null;
        if (maximumCount == 0) {
            reason = "Career OrderBook zero-depth query has no source callsite";
        } else if (scope.owner.isInstitutionalConsumer(scope.prepared)
                && (queryKind == CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_BUY_ORDERS
                || queryKind == CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_SELL_ORDERS)
                && maximumCount != 1) {
            reason = "Career institutional query requires exactly one top level";
        }
        if (reason != null) {
            IllegalStateException failure = new IllegalStateException(reason);
            failCareerOrderBookQueryScope(scope, failure);
            throw failure;
        }
    }

    private List<Order> snapshotOrdersByTraderType(NavigableMap<Double, Deque<Order>> levels,
            OrderSide side, CareerOrderBookQueryHistorySnapshot.QueryKind queryKind,
            String traderType) {
        engineLock.lock();
        try {
            requireCareerOrderBookQueryReceiptLocked(queryKind.name(), true);
            List<Order> result = new ArrayList<>();
            if (traderType != null && !traderType.isBlank()) {
                for (Deque<Order> queue : levels.values()) {
                    for (Order order : queue) {
                        if (traderType.equalsIgnoreCase(order.getTrader().getTraderType())) {
                            result.add(order.detachedCopy());
                        }
                    }
                }
            }
            List<Order> detached = List.copyOf(result);
            recordCareerOrderBookQueryLocked(queryKind, side, 0,
                    0.0, 0.0, traderType, detached);
            return detached;
        } finally {
            engineLock.unlock();
        }
    }

    private static int[] volumesAtPricesLocked(
            NavigableMap<Double, Deque<Order>> levels, double[] targetPrices, double tolerance) {
        int[] result = new int[targetPrices.length];
        for (Map.Entry<Double, Deque<Order>> entry : levels.entrySet()) {
            int levelVolume = 0;
            for (Order order : entry.getValue()) {
                levelVolume += order.getVolume();
            }
            for (int i = 0; i < targetPrices.length; i++) {
                double target = targetPrices[i];
                if (Double.isFinite(target) && Math.abs(entry.getKey() - target) <= tolerance) {
                    result[i] += levelVolume;
                }
            }
        }
        return result;
    }

    private int sumVolume(NavigableMap<Double, Deque<Order>> levels, Predicate<Order> filter,
            OrderSide side, CareerOrderBookQueryHistorySnapshot.QueryKind queryKind,
            double predicatePrice, double tolerance) {
        engineLock.lock();
        try {
            requireCareerOrderBookQueryReceiptLocked(queryKind.name(), true);
            int total = 0;
            CareerOrderBookQueryScope queryScope = careerOrderBookQueryScope.get();
            List<Order> matched = queryScope == null ? List.of() : new ArrayList<>();
            for (Deque<Order> queue : levels.values()) {
                for (Order order : queue) {
                    if (filter.test(order)) {
                        total += order.getVolume();
                        if (queryScope != null) matched.add(order.detachedCopy());
                    }
                }
            }
            recordCareerOrderBookVolumeQueryLocked(queryKind, side, predicatePrice,
                    tolerance, matched, total);
            return total;
        } finally {
            engineLock.unlock();
        }
    }

    private void recordCareerOrderBookQueryLocked(
            CareerOrderBookQueryHistorySnapshot.QueryKind kind, OrderSide side,
            int countLimit, double predicatePrice, double tolerance, String traderType,
            List<Order> returnedOrders) {
        CareerOrderBookQueryScope scope = careerOrderBookQueryScope.get();
        if (scope == null) {
            requireCareerOrderBookQueryReceiptLocked(kind.name(), true);
            return;
        }
        if (!engineLock.isHeldByCurrentThread()) {
            throw new IllegalStateException("Career OrderBook query capture lost its lock");
        }
        try {
            CareerCurrentQuoteDepthSource source = careerQuoteDepthHistoryOwner == null
                    ? CareerCurrentQuoteDepthSource.unknown()
                    : careerQuoteDepthHistoryOwner.currentSource();
            if (source.status() != CareerCurrentQuoteDepthSource.Status.EXACT) {
                throw new IllegalStateException("Career OrderBook quote/depth source is unknown");
            }
            scope.owner.recordOrders(scope.prepared, source.ownerSequence(), kind, side,
                    countLimit, predicatePrice, tolerance, traderType,
                    scope.activeCallsite, returnedOrders);
        } catch (RuntimeException | Error failure) {
            failCareerOrderBookQueryScope(scope, failure);
            throw failure;
        }
    }

    private void recordCareerOrderBookVolumeQueryLocked(
            CareerOrderBookQueryHistorySnapshot.QueryKind kind, OrderSide side,
            double predicatePrice, double tolerance, List<Order> returnedOrders, int result) {
        CareerOrderBookQueryScope scope = careerOrderBookQueryScope.get();
        if (scope == null) {
            requireCareerOrderBookQueryReceiptLocked(kind.name(), true);
            return;
        }
        if (!engineLock.isHeldByCurrentThread()) {
            throw new IllegalStateException("Career OrderBook query capture lost its lock");
        }
        try {
            CareerCurrentQuoteDepthSource source = careerQuoteDepthHistoryOwner == null
                    ? CareerCurrentQuoteDepthSource.unknown()
                    : careerQuoteDepthHistoryOwner.currentSource();
            if (source.status() != CareerCurrentQuoteDepthSource.Status.EXACT) {
                throw new IllegalStateException("Career OrderBook quote/depth source is unknown");
            }
            scope.owner.recordVolume(scope.prepared, source.ownerSequence(), kind, side,
                    predicatePrice, tolerance, returnedOrders, result);
        } catch (RuntimeException | Error failure) {
            failCareerOrderBookQueryScope(scope, failure);
            throw failure;
        }
    }

    /**
     * Prevents a trusted Career tick from consuming an OrderBook projection outside its
     * admitted consumer receipt. Multi-price and aggregate snapshots currently have no
     * private provenance representation, so they remain unavailable during a captured tick.
     */
    private void requireCareerOrderBookQueryReceiptLocked(String queryKind,
            boolean receiptSupported) {
        if (!engineLock.isHeldByCurrentThread()) {
            throw new IllegalStateException("Career OrderBook query guard lost its lock");
        }
        CareerOrderBookQuoteDepthHistoryOwner quoteOwner = careerQuoteDepthHistoryOwner;
        CareerOrderBookQueryHistoryOwner queryOwner = careerOrderBookQueryHistoryOwner;
        if ((quoteOwner != null && quoteOwner.isRestoreOnlyQuarantined())
                || (queryOwner != null && queryOwner.isRestoreOnlyQuarantined())) {
            throw new IllegalStateException(
                    "Career OrderBook query is unavailable during detached restore");
        }
        if (model == null || !model.isCareerOrderBookQueryCaptureAdmitted()) return;
        CareerOrderBookQueryScope scope = careerOrderBookQueryScope.get();
        if (receiptSupported && scope != null) return;

        String reason = scope == null
                ? "Career OrderBook query has no consumer receipt: " + queryKind
                : "Career OrderBook query projection is not captured: " + queryKind;
        IllegalStateException failure = new IllegalStateException(reason);
        model.failCareerOrderBookQueryCapture(failure);
        throw failure;
    }

    private static int validCount(int count) {
        if (count < 0) throw new IllegalArgumentException("Count must not be negative");
        return count;
    }

    private List<OrderSnapshot> toOrderSnapshotsLocked(NavigableMap<Double, Deque<Order>> levels) {
        List<OrderSnapshot> result = new ArrayList<>();
        levels.values().forEach(queue -> queue.forEach(order -> result.add(new OrderSnapshot(
                order.getId(), order.getSide(), order.getOrderType(), order.getStatus(),
                order.getPrice(), order.getOriginalVolume(), order.getVolume(),
                order.getSequence(), order.getTrader().getTraderType()))));
        return List.copyOf(result);
    }

    private CompletableFuture<Void> enqueueCommittedTradesLocked(List<CommittedTrade> trades) {
        if (trades.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        List<CommittedTrade> committed = List.copyOf(trades);
        if (model != null && model.isCareerSession()) {
            return CompletableFuture.completedFuture(null);
        }
        CompletableFuture<Void> completion = new CompletableFuture<>();
        try {
            publicationExecutor.execute(() -> {
                engineLock.lock();
                engineLock.unlock();
                try {
                    publishCommittedTrades(committed);
                    completion.complete(null);
                } catch (RuntimeException | Error ex) {
                    completion.completeExceptionally(ex);
                }
            });
        } catch (RejectedExecutionException ex) {
            completion.completeExceptionally(ex);
        }
        return completion;
    }

    private void awaitPublication(CompletableFuture<Void> publication) {
        if (Thread.currentThread() == publicationThread) {
            return;
        }
        try {
            publication.join();
        } catch (RuntimeException ex) {
            safeLog("Trade publication failed: " + ex.getMessage(), "ORDER_CALLBACK");
            if (model != null && model.isCareerSession()) {
                freezeCareerAfterCommittedPublicationFailure(ex);
                throw new CommittedTradePublicationException(
                        "publication executor failed", ex);
            }
        }
    }

    private void finishCommittedTrades(List<CommittedTrade> trades,
            CompletableFuture<Void> publication) {
        if (trades.isEmpty()) return;
        if (model == null || !model.isCareerSession()) {
            awaitPublication(publication);
            return;
        }
        try {
            publishCommittedTrades(trades, true);
        } catch (RuntimeException | Error ex) {
            markPlayerLimitOrderReservationsInDoubt(trades, ex);
            freezeCareerAfterCommittedPublicationFailure(ex);
            if (ex instanceof CommittedTradePublicationException committedFailure) {
                throw committedFailure;
            }
            throw new CommittedTradePublicationException(
                    "authoritative fill publication failed", ex);
        }
    }

    private void releaseCareerHistoryReservations(
            StockMarketModel.CareerOrderBookTradePublicationAuthority authority,
            StockMarketModel.CareerPlayerTradeHistoryReservation[] reservations) {
        if (authority == null || reservations == null) return;
        for (int index = reservations.length - 1; index >= 0; index--) {
            StockMarketModel.CareerPlayerTradeHistoryReservation reservation =
                    reservations[index];
            authority.releasePlayerTradeHistoryReservation(this, reservation);
        }
    }

    private void markCareerHistoryReservationsInDoubt(
            StockMarketModel.CareerOrderBookTradePublicationAuthority authority,
            StockMarketModel.CareerPlayerTradeHistoryReservation[] reservations) {
        if (authority == null || reservations == null) return;
        for (StockMarketModel.CareerPlayerTradeHistoryReservation reservation : reservations) {
            if (reservation != null) {
                authority.markPlayerTradeHistoryReservationInDoubt(this, reservation);
            }
        }
    }

    private void markCareerOrderReservationsInDoubtAndFailClosed(
            StockMarketModel.CareerOrderBookTradePublicationAuthority authority,
            StockMarketModel.CareerPlayerTradeHistoryReservation[] historyReservations,
            List<List<StockMarketModel.CareerPlayerLimitOrderReservation>> limitReservations,
            Throwable originalFailure) {
        if (authority == null || originalFailure == null) return;
        Throwable failureToLatch = originalFailure;
        try {
            failureToLatch = markCareerOrderReservationsInDoubtBestEffort(
                    authority, historyReservations, limitReservations, failureToLatch);
        } finally {
            try {
                authority.failCareerOrderMutation(this, failureToLatch);
            } catch (RuntimeException | Error latchFailure) {
                addCloseSuppressed(failureToLatch, latchFailure);
            }
        }
    }

    private Throwable markCareerOrderReservationsInDoubtBestEffort(
            StockMarketModel.CareerOrderBookTradePublicationAuthority authority,
            StockMarketModel.CareerPlayerTradeHistoryReservation[] historyReservations,
            List<List<StockMarketModel.CareerPlayerLimitOrderReservation>> limitReservations,
            Throwable originalFailure) {
        if (authority == null) return originalFailure;
        Throwable failure = originalFailure;
        if (historyReservations != null) {
            for (int index = 0; index < historyReservations.length; index++) {
                try {
                    authority.markPlayerTradeHistoryReservationInDoubtIfPrepared(
                            this, historyReservations[index]);
                } catch (RuntimeException | Error doubtFailure) {
                    failure = mergeCloseFailure(failure, doubtFailure);
                }
            }
        }
        if (limitReservations != null) {
            for (int listIndex = 0; listIndex < limitReservations.size(); listIndex++) {
                List<StockMarketModel.CareerPlayerLimitOrderReservation> reservations =
                        limitReservations.get(listIndex);
                if (reservations == null) continue;
                for (int reservationIndex = 0;
                        reservationIndex < reservations.size(); reservationIndex++) {
                    try {
                        authority.markPlayerLimitOrderReservationInDoubtIfPrepared(
                                this, reservations.get(reservationIndex));
                    } catch (RuntimeException | Error doubtFailure) {
                        failure = mergeCloseFailure(failure, doubtFailure);
                    }
                }
            }
        }
        return failure;
    }

    private void markCareerSingleFillReservationsInDoubtAndFailClosed(
            StockMarketModel.CareerOrderBookTradePublicationAuthority authority,
            StockMarketModel.CareerPlayerTradeHistoryReservation[] historyReservations,
            List<StockMarketModel.CareerPlayerLimitOrderReservation> limitReservations,
            Throwable originalFailure) {
        if (authority == null || originalFailure == null) return;
        Throwable failureToLatch = originalFailure;
        try {
            if (historyReservations != null) {
                for (int index = 0; index < historyReservations.length; index++) {
                    try {
                        authority.markPlayerTradeHistoryReservationInDoubtIfPrepared(
                                this, historyReservations[index]);
                    } catch (RuntimeException | Error markerFailure) {
                        failureToLatch = mergeCloseFailure(failureToLatch, markerFailure);
                    }
                }
            }
            if (limitReservations != null) {
                for (int index = 0; index < limitReservations.size(); index++) {
                    try {
                        authority.markPlayerLimitOrderReservationInDoubtIfPrepared(
                                this, limitReservations.get(index));
                    } catch (RuntimeException | Error markerFailure) {
                        failureToLatch = mergeCloseFailure(failureToLatch, markerFailure);
                    }
                }
            }
        } catch (RuntimeException | Error cleanupFailure) {
            failureToLatch = mergeCloseFailure(failureToLatch, cleanupFailure);
        } finally {
            try {
                authority.failCareerOrderMutation(this, failureToLatch);
            } catch (RuntimeException | Error latchFailure) {
                addCloseSuppressed(failureToLatch, latchFailure);
            }
        }
    }

    private void finishCareerSettlementFailure(List<CommittedTrade> trades,
            CompletableFuture<Void> publication,
            StockMarketModel.CareerOrderBookTradePublicationAuthority authority,
            AccountLedger.TradeSettlementStatus status) {
        if (authority == null
                || (status != AccountLedger.TradeSettlementStatus.UNKNOWN
                && status != AccountLedger.TradeSettlementStatus.COMMITTED_WITH_AUDIT_FAILURE)) {
            throw new IllegalStateException("Career settlement failure has no trusted authority");
        }
        if (!trades.isEmpty()) {
            finishCommittedTrades(trades, publication);
        }
        authority.finishCareerSettlementFailure(this);
        if (!trades.isEmpty()) notifyBookChanged();
        if (status == AccountLedger.TradeSettlementStatus.UNKNOWN) {
            throw CareerSettlementOutcomeUnknownException.forCareerPlayerBoundary();
        }
        throw CommittedTradePublicationException.forCareerPlayerBoundary(
                CommittedTradePublicationException.FailureKind.COMMITTED_TRADE_FAILURE);
    }

    private void failClosedAfterCommittedEngineFailure(
            List<CommittedTrade> trades, Throwable engineFailure) {
        CareerPublicActivityStampScope scope = careerPublicActivityStampScope.get();
        Error deferredFatal = scope == null ? null : scope.takeDeferredFatal();
        Error fatal = engineFailure instanceof Error originalError
                ? originalError : deferredFatal;
        if (fatal != null) {
            try {
                finishCommittedTrades(trades, CompletableFuture.completedFuture(null));
            } catch (RuntimeException | Error ignoredPublicationFailure) {
            } finally {
                try {
                    markPlayerLimitOrderReservationsInDoubt(trades, engineFailure);
                } catch (RuntimeException | Error ignoredHistoryFailure) {
                } finally {
                    try {
                        freezeCareerAfterCommittedPublicationFailure(engineFailure);
                    } catch (RuntimeException | Error ignoredFreezeFailure) {
                    }
                }
            }
            throw fatal;
        }
        CommittedTradePublicationException failure = new CommittedTradePublicationException(
                "OrderBook failed after account settlement committed; Career session frozen",
                engineFailure,
                CommittedTradePublicationException.FailureKind.POST_COMMIT_ENGINE_FAILURE);
        try {
            finishCommittedTrades(trades, CompletableFuture.completedFuture(null));
        } catch (RuntimeException | Error publicationFailure) {
            failure = new CommittedTradePublicationException(
                    "OrderBook and authoritative publication failed after settlement committed",
                    engineFailure,
                    CommittedTradePublicationException.FailureKind.POST_COMMIT_ENGINE_FAILURE);
            failure.addSuppressed(publicationFailure);
        } finally {
            markPlayerLimitOrderReservationsInDoubt(trades, failure);
            freezeCareerAfterCommittedPublicationFailure(failure);
        }
        throw failure;
    }

    private void markPlayerLimitOrderReservationsInDoubt(
            List<CommittedTrade> trades, Throwable failure) {
        StockMarketModel.CareerOrderBookTradePublicationAuthority authority =
                careerOrderBookTradePublicationAuthority;
        if (authority == null || trades == null || failure == null) return;
        for (CommittedTrade trade : trades) {
            if (trade == null) continue;
            for (StockMarketModel.CareerPlayerLimitOrderReservation reservation
                    : trade.limitOrderReservations()) {
                try {
                    authority.markPlayerLimitOrderPublicationInDoubt(
                            this, reservation, failure);
                } catch (RuntimeException | Error markFailure) {
                    if (markFailure != failure) failure.addSuppressed(markFailure);
                }
            }
        }
    }

    private void freezeCareerAfterCommittedPublicationFailure(Throwable failure) {
        if (model == null || !model.isCareerSession()) return;
        Consumer<Throwable> handler = careerPublicationFailureHandler;
        if (handler == null) {
            throw new IllegalStateException(
                    "Career OrderBook has no model-owned committed-failure handler", failure);
        }
        handler.accept(failure);
    }

    private void publishCommittedTrades(List<CommittedTrade> trades) {
        publishCommittedTrades(trades, false);
    }

    private void publishCommittedTrades(List<CommittedTrade> trades, boolean careerInline) {
        boolean careerPublication = model != null && model.isCareerInformationRestricted();
        if (careerPublication) {
            for (CommittedTrade trade : trades) {
                if (trade.tradeExecuted() == null || trade.transaction() == null
                        || trade.immutableValue() == null
                        || trade.positionReceipt() == null
                        || !trade.tradeExecuted().id().equals(trade.transaction().getId())
                        || !trade.transaction().getId().equals(
                                trade.immutableValue().transactionId())) {
                    throw new CommittedTradePublicationException(
                            "Career trade batch lacks pre-callback immutable values", null);
                }
            }
        }
        for (CommittedTrade trade : trades) {
            if (trade.positionReceipt() == null) {
                throw new CommittedTradePublicationException(
                        "committed trade has no settlement position receipt", null);
            }
            TradeExecuted event = careerPublication
                    ? trade.tradeExecuted()
                    : tradeExecuted(trade, UUID.randomUUID().toString());
            notifyTrader(trade.buy().getTrader(), "buy", trade.volume(), trade.price(),
                    trade.type(), trade.positionReceipt(), true);
            notifyTrader(trade.sell().getTrader(), "sell", trade.volume(), trade.price(),
                    trade.type(), trade.positionReceipt(), false);
            recordTransaction(trade, event.id());
            notifyTradeListeners(event, careerInline);
        }
    }

    private TradeExecuted tradeExecuted(CommittedTrade trade, String transactionId) {
        return new TradeExecuted(transactionId, trade.buy().getId(), trade.sell().getId(),
                trade.buy().getTrader().getTraderType(), trade.sell().getTrader().getTraderType(),
                trade.price(), trade.volume(), trade.buyerInitiated(), trade.type(), clock.millis());
    }

    private void notifyTradeListeners(TradeExecuted event, boolean asynchronous) {
        Runnable notification = () -> {
            for (TradeExecutedListener listener : tradeListeners) {
                try { listener.onTradeExecuted(event); }
                catch (RuntimeException ex) {
                    safeLog("Trade listener failed: " + ex.getMessage(), "ORDER_CALLBACK");
                }
            }
        };
        if (!asynchronous) {
            notification.run();
            return;
        }
        try {
            publicationExecutor.execute(notification);
        } catch (RejectedExecutionException ex) {
            safeLog("Trade observer dispatch rejected: " + ex.getMessage(), "ORDER_CALLBACK");
        }
    }

    private void releaseReservation(Order order, OrderSide side) {
        UserAccount account = order.getTraderAccount();
        if (side == OrderSide.BUY) {
            if (!account.unfreezeFunds(order.getPrice() * order.getVolume())) {
                throw new IllegalStateException("failed to roll back reserved funds");
            }
        } else {
            account.unfreezeStocks(order.getVolume());
        }
    }

    private void notifyTrader(Trader trader, String side, int volume, double price,
            OrderType type, AccountLedger.TradePositionReceipt positionReceipt,
            boolean buyerSide) {
        try {
            if (model != null && model.isCareerSession()) {
                CareerFillOwnerKind ownerKind = careerFillOwnerBindings().get(trader);
                if (ownerKind == null) {
                    throw new IllegalStateException(
                            "Career fill owner is not in the validated model inventory");
                }
                dispatchCareerTraderHook(trader, ownerKind, side, volume, price, type,
                        positionReceipt, buyerSide);
            } else {
                invokeTraderHookWithPositionReceipt(
                        trader, side, volume, price, type, positionReceipt, buyerSide);
            }
        } catch (RuntimeException | Error ex) {
            safeLog("Trader callback failed: " + ex.getMessage(), "ORDER_CALLBACK");
            if (model != null && model.isCareerSession()) {
                throw new CommittedTradePublicationException(
                        "authoritative Trader fill handler failed", ex);
            }
        }
    }

    private Map<Trader, CareerFillOwnerKind> careerFillOwnerBindings() {
        Map<Trader, CareerFillOwnerKind> current = careerFillOwners;
        if (current == null) {
            throw new IllegalStateException(
                    "Career fill-owner inventory was not validated during model initialization");
        }
        return current;
    }

    private Map<Trader, CareerFillOwnerKind> buildCareerFillOwnerBindings(
            CareerOwnerBootstrapPermit.ValidationInputs inputs) {
        if (model == null || !model.isCareerSession()) {
            throw new IllegalStateException("Career fill owners require a Career model");
        }
        StockMarketModel.CareerOrderBookOwnerInventory inventory = inputs.ownerInventory();
        IdentityHashMap<Trader, CareerFillOwnerKind> owners = new IdentityHashMap<>();
        bindCareerFillOwner(owners, inventory.player(), CareerFillOwnerKind.PERSONAL,
                PersonalAI.class);
        bindCareerFillOwner(owners, inventory.mainForce(), CareerFillOwnerKind.MAIN_FORCE,
                MainForceStrategyWithOrderBook.class);
        for (MarketBehavior owner : inventory.marketMakers()) {
            bindCareerFillOwner(owners, owner, CareerFillOwnerKind.MARKET_MAKER,
                    MarketBehavior.class);
        }
        for (InstitutionalTraderAI owner : inventory.institutionalInvestors()) {
            bindCareerFillOwner(owners, owner, CareerFillOwnerKind.INSTITUTIONAL,
                    InstitutionalTraderAI.class);
        }
        for (RetailInvestorAI owner : inventory.retailInvestors()) {
            bindCareerFillOwner(owners, owner, CareerFillOwnerKind.RETAIL,
                    RetailInvestorAI.class);
        }
        for (NoiseTraderAI owner : inventory.noiseTraders()) {
            bindCareerFillOwner(owners, owner, CareerFillOwnerKind.NOISE,
                    NoiseTraderAI.class);
        }

        ImportantActorRegistry registry = inputs.registry();
        List<NamedAgentAdapter> namedActors = inputs.namedActors();
        ActorIdentityResolver resolver = inputs.resolver();
        if (namedActors.size() != registry.descriptors().size()) {
            throw new IllegalStateException("Career named actor inventory is incomplete");
        }
        for (ImportantActorRegistry.Descriptor descriptor : registry.descriptors()) {
            NamedAgentAdapter adapter = resolver
                    .findAdapter(descriptor.identity().agentId())
                    .orElseThrow(() -> new IllegalStateException(
                            "Career named actor binding is missing: "
                                    + descriptor.identity().agentId()));
            if (!descriptor.identity().equals(adapter.getIdentity())
                    || !descriptor.binding().legacyTraderId().equals(adapter.getLegacyTraderId())
                    || !descriptor.binding().legacyTraderType().equals(
                            adapter.getDelegate().getTraderType())) {
                throw new IllegalStateException("Career named actor binding mismatch: "
                        + descriptor.identity().agentId());
            }
            CareerFillOwnerKind expectedKind = switch (descriptor.binding().kind()) {
                case MAIN_FORCE -> CareerFillOwnerKind.MAIN_FORCE;
                case MARKET_MAKER -> CareerFillOwnerKind.MARKET_MAKER;
                case INSTITUTIONAL -> CareerFillOwnerKind.INSTITUTIONAL;
                case RETAIL -> CareerFillOwnerKind.RETAIL;
            };
            if (owners.get(adapter.getDelegate()) != expectedKind
                    || resolver.resolve(adapter.getDelegate())
                            .filter(descriptor.identity()::equals).isEmpty()) {
                throw new IllegalStateException("Career named actor delegate type mismatch: "
                        + descriptor.identity().agentId());
            }
        }
        return Collections.unmodifiableMap(owners);
    }

    private static void bindCareerFillOwner(
            IdentityHashMap<Trader, CareerFillOwnerKind> owners,
            Trader owner,
            CareerFillOwnerKind ownerKind,
            Class<? extends Trader> expectedType) {
        if (owner == null || owner.getClass() != expectedType) {
            throw new IllegalStateException("Career fill owner has an unsupported runtime type: "
                    + (owner == null ? "null" : owner.getClass().getName()));
        }
        if (owners.put(owner, ownerKind) != null) {
            throw new IllegalStateException("Career Trader appears in multiple owner groups");
        }
    }

    private static void dispatchCareerTraderHook(
            Trader trader,
            CareerFillOwnerKind ownerKind,
            String side,
            int volume,
            double price,
            OrderType type,
            AccountLedger.TradePositionReceipt positionReceipt,
            boolean buyerSide) {
        switch (ownerKind) {
            case PERSONAL -> invokeTraderHookWithPositionReceipt(
                    (PersonalAI) trader, side, volume, price, type, positionReceipt, buyerSide);
            case MAIN_FORCE -> invokeTraderHookWithPositionReceipt(
                    (MainForceStrategyWithOrderBook) trader, side, volume, price, type,
                    positionReceipt, buyerSide);
            case MARKET_MAKER -> invokeTraderHook((MarketBehavior) trader, side, volume, price, type);
            case INSTITUTIONAL -> invokeTraderHook(
                    (InstitutionalTraderAI) trader, side, volume, price, type);
            case RETAIL -> invokeTraderHookWithPositionReceipt(
                    (RetailInvestorAI) trader, side, volume, price, type,
                    positionReceipt, buyerSide);
            case NOISE -> invokeTraderHook((NoiseTraderAI) trader, side, volume, price, type);
        }
    }

    private static void invokeTraderHookWithPositionReceipt(
            Trader trader, String side, int volume, double price, OrderType type,
            AccountLedger.TradePositionReceipt receipt, boolean buyerSide) {
        AccountLedger.PositionTransition position = buyerSide
                ? receipt.buyerTransition() : receipt.sellerTransition();
        boolean marketOrder = type == OrderType.MARKET;
        if (trader.getClass() == PersonalAI.class) {
            ((PersonalAI) trader).onCommittedFillWithPositionReceipt(
                    side, volume, price, position.before(), position.after(), marketOrder,
                    receipt.sameAccount());
        } else if (trader.getClass() == RetailInvestorAI.class) {
            ((RetailInvestorAI) trader).onCommittedFillWithPositionReceipt(
                    side, volume, price, position.before(), position.after(), marketOrder,
                    receipt.sameAccount());
        } else if (trader.getClass() == MainForceStrategyWithOrderBook.class) {
            ((MainForceStrategyWithOrderBook) trader).onCommittedFillWithPositionReceipt(
                    side, volume, price, position.before(), position.after(), marketOrder,
                    receipt.sameAccount());
        } else {
            invokeTraderHook(trader, side, volume, price, type);
        }
    }

    private static void invokeTraderHook(
            Trader trader, String side, int volume, double price, OrderType type) {
        if (type == OrderType.MARKET) trader.updateAverageCostPrice(side, volume, price);
        else trader.updateAfterTransaction(side, volume, price);
    }

    private void recordTransaction(CommittedTrade trade, String id) {
        if (model == null) return;
        // Publication is awaited by the synchronous order path while a tick
        // may still hold the model lifecycle lock.  Do not acquire that lock
        // here; the retired flag is a non-blocking stale-callback gate.
        if (model.isSessionRetired() || model.isDetachedSession()) return;
        if (trade.transaction() != null) {
            recordTransactionActive(
                    trade, id, trade.transaction(), trade.immutableValue());
        } else {
            recordTransactionActive(trade, id);
        }
    }

    private void recordTransactionActive(CommittedTrade trade, String id) {
        recordTransactionActive(trade, id, createTransaction(trade, id), null);
    }

    private Transaction createTransaction(CommittedTrade trade, String id) {
        Transaction transaction;
        if (trade.type() == OrderType.MARKET) {
            String orderType = trade.buyerInitiated() ? "MARKET_BUY" : "MARKET_SELL";
            String initiator = trade.buyerInitiated()
                    ? trade.buy().getTrader().getTraderType()
                    : trade.sell().getTrader().getTraderType();
            String counterparty = trade.buyerInitiated()
                    ? trade.sell().getTrader().getTraderType()
                    : trade.buy().getTrader().getTraderType();
            double estimatedPrice = Double.isFinite(trade.referencePrice())
                    && trade.referencePrice() > 0 ? trade.referencePrice() : trade.price();
            transaction = new Transaction(id, initiator, orderType,
                    trade.volume(), estimatedPrice, estimatedPrice, clock);
            transaction.addFillRecord(trade.price(), trade.volume(), counterparty, 1);
            transaction.completeMarketOrderTransaction(trade.price(), 1, null);
        } else {
            transaction = new Transaction(id, trade.buy(), trade.sell(),
                    trade.price(), trade.volume(), clock.millis(), clock);
        }
        transaction.captureParticipants(trade.buy(), trade.sell());
        transaction.setMatchingMode(matchingMode.toString());
        transaction.setBuyerInitiated(trade.buyerInitiated());
        return transaction;
    }

    private void recordTransactionActive(CommittedTrade trade, String id,
            Transaction transaction,
            CareerTransactionHistoryOwnerSnapshot.TransactionValue immutableValue) {
        try {
            if (model.isCareerInformationRestricted()) {
                StockMarketModel.CareerOrderBookTradePublicationAuthority authority =
                        careerOrderBookTradePublicationAuthority;
                if (authority == null) {
                    throw new IllegalStateException(
                            "Career OrderBook has no committed-trade publication authority");
                }
                try (StockMarketModel.CareerCommittedTradePublicationScope ignored =
                             authority.openScope(this, transaction, trade.logicalTick(),
                                      trade.historyReservation(), trade.limitOrderReservations(),
                                      immutableValue)) {
                    model.addTransaction(transaction, trade.logicalTick());
                    if (!model.isSessionRetired() && !model.isDetachedSession()) {
                        StockMarketModel.CareerMarketAnalyzerRecorder recorder =
                                careerMarketAnalyzerRecorder;
                        if (recorder == null) {
                            throw new IllegalStateException(
                                    "Career OrderBook has no model-owned analyzer recorder");
                        }
                        recorder.recordCommittedFill(this, trade.price(), trade.volume());
                    }
                }
            } else {
                model.addTransaction(transaction);
                if (!model.isSessionRetired() && !model.isDetachedSession()) {
                    if (model.isCareerInformationRestricted()) {
                        StockMarketModel.CareerMarketAnalyzerRecorder recorder =
                                careerMarketAnalyzerRecorder;
                        if (recorder == null) {
                            throw new IllegalStateException(
                                    "Career OrderBook has no model-owned analyzer recorder");
                        }
                        recorder.recordCommittedFill(this, trade.price(), trade.volume());
                    } else if (model.getMarketAnalyzer() != null) {
                        model.getMarketAnalyzer().addTransaction(trade.price(), trade.volume());
                        model.getMarketAnalyzer().addPrice(trade.price());
                    }
                }
            }
            if (model.isSessionRetired() || model.isDetachedSession()) return;
        } catch (RuntimeException | Error ex) {
            safeLog("Post-trade recording failed: " + ex.getMessage(), "ORDER_RECORDING");
            if (model != null && model.isCareerSession()) {
                markPlayerLimitOrderReservationsInDoubt(List.of(trade), ex);
                throw new CommittedTradePublicationException(
                        "authoritative trade recording failed", ex);
            }
        }
        if (model.isCareerSession()) {
            try {
                model.updateVolumeChart(trade.volume());
            } catch (RuntimeException ex) {
                safeLog("Volume chart observer dispatch failed: " + ex.getMessage(), "ORDER_CALLBACK");
            }
        } else {
            model.updateVolumeChart(trade.volume());
        }
    }

    private void notifyBookChanged() {
        if (listeners.isEmpty() && model == null) {
            return;
        }
        Runnable notification = () -> {
            for (OrderBookListener listener : listeners) {
                try { listener.onOrderBookUpdated(); }
                catch (RuntimeException ex) { safeLog("Book listener failed: " + ex.getMessage(), "ORDER_CALLBACK"); }
            }
            if (model != null) {
                try {
                    model.updateLabels();
                    model.updateOrderBookDisplay();
                } catch (RuntimeException ex) {
                    safeLog("Model UI notification failed: " + ex.getMessage(), "ORDER_CALLBACK");
                }
            }
        };
        if (model != null && model.isCareerSession()) {
            SwingUtilities.invokeLater(notification);
        } else if (SwingUtilities.isEventDispatchThread()) {
            notification.run();
        } else {
            SwingUtilities.invokeLater(notification);
        }
    }

    private void updateStockPriceLocked(double price) {
        if (model != null && model.getStock() != null) model.getStock().setPrice(price);
    }

    private double modelStockPriceOrBest(boolean buySide) {
        if (model != null && model.isCareerInformationRestricted()) {
            double currentPrice = careerOrderBookStockPriceReader.currentPrice(this);
            if (currentPrice > 0) return currentPrice;
        } else if (model != null && model.getStock() != null && model.getStock().getPrice() > 0) {
            return model.getStock().getPrice();
        }
        Order best = firstOrder(buySide ? buyLevels : sellLevels);
        return best == null ? 10.0 : best.getPrice();
    }

    private static void requireLimitOrder(Order order, OrderSide expectedSide) {
        if (order == null || order.getSide() != expectedSide || order.getOrderType() != OrderType.LIMIT) {
            throw new IllegalArgumentException("Expected a matching-side limit order");
        }
    }

    private static void validateImmediateOrder(double price, int volume, Trader trader) {
        if (!Double.isFinite(price) || price <= 0 || volume <= 0
                || trader == null || trader.getAccount() == null) {
            throw new IllegalArgumentException("Invalid immediate order");
        }
    }

    private static void validateMarketRequest(Trader trader, int quantity) {
        if (trader == null || trader.getAccount() == null || quantity <= 0) {
            throw new IllegalArgumentException("Invalid market order");
        }
    }

    private static boolean releaseStocks(UserAccount account, int quantity) {
        try {
            account.unfreezeStocks(quantity);
            return true;
        } catch (IllegalStateException ex) {
            return false;
        }
    }

    private ExecutionResult executionResult(
            int requested, int filled, long totalCents, String failureReason) {
        double total = totalCents / 100.0;
        double average = filled == 0 ? 0 : total / filled;
        return new ExecutionResult(requested, filled, average, total,
                filled == requested ? null : playerFacingFailureReason(failureReason));
    }

    private boolean isCareerInformationRoute() {
        return model != null && model.isCareerInformationRestricted();
    }

    private String playerFacingFailureReason(String failureReason) {
        return isCareerInformationRoute()
                ? CareerTradeFailureMessages.fromKnownOrderBookReason(failureReason)
                : failureReason;
    }

    private static long toCents(double amount) {
        return BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP)
                .movePointRight(2).longValueExact();
    }

    private void safeLog(String message, String category) {
        if (model != null && model.isCareerInformationRestricted()) {
            try {
                careerWarningBuffer.append(message, category);
            } catch (Throwable failure) {
                rethrowFatalDiagnosticFailure(failure);
                careerWarningBuffer.markIncomplete();
            }
            return;
        }
        generalLogger().warn(message, category);
    }

    private static AsyncMarketLogger generalLogger() {
        return GeneralLoggerHolder.INSTANCE;
    }

    private static void rethrowFatalDiagnosticFailure(Throwable failure) {
        if (failure instanceof VirtualMachineError) {
            throw (VirtualMachineError) failure;
        }
        if (failure instanceof ThreadDeath) {
            throw (ThreadDeath) failure;
        }
    }

    private record CareerOrderBookWarning(long sequence, String category, String message) { }

    private static final class CareerOrderBookWarningBuffer {
        private final ReentrantLock lock = new ReentrantLock();
        private final ArrayDeque<CareerOrderBookWarning> warnings = new ArrayDeque<>();
        private final java.util.concurrent.atomic.AtomicLong droppedRecords =
                new java.util.concurrent.atomic.AtomicLong();
        private volatile boolean complete = true;
        private long nextSequence = 1L;

        private void append(String message, String category) {
            if (!lock.tryLock()) {
                markIncomplete();
                return;
            }
            try {
                if (category == null
                        || category.isEmpty()
                        || category.length() > CAREER_WARNING_CATEGORY_MAX_LENGTH
                        || !CAREER_WARNING_CATEGORIES.contains(category)
                        || message == null
                        || message.isEmpty()
                        || message.length() > CAREER_WARNING_MESSAGE_MAX_LENGTH
                        || warnings.size() >= CAREER_WARNING_CAPACITY
                        || nextSequence == Long.MAX_VALUE) {
                    markIncomplete();
                    return;
                }
                warnings.addLast(new CareerOrderBookWarning(nextSequence++, category, message));
            } finally {
                lock.unlock();
            }
        }

        private void markIncomplete() {
            complete = false;
            droppedRecords.incrementAndGet();
        }
    }

    private static final class GeneralLoggerHolder {
        private static final AsyncMarketLogger INSTANCE = new AsyncMarketLogger(1_024);
    }

    private StockMarketModel.CareerOrderBookTradePublicationAuthority careerHistoryAuthority() {
        if (model == null || !model.isCareerInformationRestricted()) return null;
        return careerOrderBookTradePublicationAuthority;
    }

    private void assertCareerMutationAdmitted(
            StockMainAction.model.StockMarketModel.CareerOrderMutation mutation,
            Stock requestedStock, Trader actor) {
        assertCareerMutationAdmitted(mutation, requestedStock, actor, null);
    }

    private void assertCareerMutationAdmitted(
            StockMainAction.model.StockMarketModel.CareerOrderMutation mutation,
            Stock requestedStock, Trader actor, String orderId) {
        if (model != null) {
            model.assertCareerOrderAdmissionAllowed(mutation, requestedStock, actor, orderId);
        }
    }

    private void ensureOpen() {
        if (closed.get()) {
            throw new IllegalStateException("OrderBook is closed");
        }
    }

    @Override
    public void close() {
        if (model != null && model.isCareerSession()) {
            model.assertCareerOrderBookShutdownAllowed();
        }
        engineLock.lock();
        try {
            if (!closed.compareAndSet(false, true)) {
                return;
            }
            if (careerOrderBookQueryHistoryOwner != null) {
                careerOrderBookQueryHistoryOwner.close();
            }
        } finally {
            engineLock.unlock();
        }
        publicationExecutor.shutdown();
        if (model != null && model.isCareerSession()) {
            return;
        }
        try {
            if (!publicationExecutor.awaitTermination(2, TimeUnit.SECONDS)) {
                publicationExecutor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            publicationExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private record CommittedTrade(Order buy, Order sell, double price, int volume,
            boolean buyerInitiated, OrderType type, double referencePrice, int logicalTick,
            StockMarketModel.CareerPlayerTradeHistoryReservation historyReservation,
            List<StockMarketModel.CareerPlayerLimitOrderReservation>
                    limitOrderReservations,
            AccountLedger.TradePositionReceipt positionReceipt,
            TradeExecuted tradeExecuted, Transaction transaction,
            CareerTransactionHistoryOwnerSnapshot.TransactionValue immutableValue) {
        private CommittedTrade withPositionReceipt(
                AccountLedger.TradePositionReceipt receipt) {
            return new CommittedTrade(buy, sell, price, volume, buyerInitiated, type,
                    referencePrice, logicalTick, historyReservation, limitOrderReservations,
                    Objects.requireNonNull(receipt, "receipt"), tradeExecuted, transaction,
                    immutableValue);
        }

        private CommittedTrade withCareerPublication(TradeExecuted event,
                Transaction preparedTransaction,
                CareerTransactionHistoryOwnerSnapshot.TransactionValue value) {
            return new CommittedTrade(buy, sell, price, volume, buyerInitiated, type,
                    referencePrice, logicalTick, historyReservation, limitOrderReservations,
                    positionReceipt, event, preparedTransaction, value);
        }
    }
    private record CareerSingleFillSettlementSource(Order buy, Order sell,
            double executionPrice, int quantity, boolean buyerUsesReservation,
            boolean sellerUsesReservation) { }

    /** Unforgeable one-use proof of the full OrderBook plan that precedes Career settlement. */
    public static final class CareerSettlementPlanProof {
        private final OrderBook owner;
        private final Object sourcePlan;
        private final int requestedQuantity;
        private final List<UserAccount.TradeSettlement> settlements;
        private final List<StockMarketModel.CareerOrderBookTradePublicationAuthority
                .SettlementPlanEntry> planEntries;
        private final Thread issuingThread;
        private boolean consumed;

        private CareerSettlementPlanProof(OrderBook owner, Object sourcePlan,
                int requestedQuantity, List<UserAccount.TradeSettlement> settlements,
                List<StockMarketModel.CareerOrderBookTradePublicationAuthority
                        .SettlementPlanEntry> planEntries) {
            this.owner = java.util.Objects.requireNonNull(owner, "owner");
            this.sourcePlan = java.util.Objects.requireNonNull(sourcePlan, "sourcePlan");
            this.requestedQuantity = requestedQuantity;
            this.settlements = List.copyOf(settlements);
            this.planEntries = List.copyOf(planEntries);
            this.issuingThread = Thread.currentThread();
        }

        /** Consumes the source proof while the same OrderBook engine frame remains locked. */
        public synchronized void consumeFor(OrderBook candidate,
                List<UserAccount.TradeSettlement> suppliedSettlements,
                List<StockMarketModel.CareerOrderBookTradePublicationAuthority
                        .SettlementPlanEntry> suppliedPlanEntries) {
            if (consumed || candidate == null || candidate != owner
                    || issuingThread != Thread.currentThread()
                    || !candidate.engineLock.isHeldByCurrentThread()) {
                throw new IllegalStateException(
                        "Career OrderBook settlement proof is inactive or outside its engine frame");
            }
            consumed = true;
            if (!isCompleteSourcePlan()
                    || !sameSettlements(settlements, suppliedSettlements)
                    || !samePlanEntries(planEntries, suppliedPlanEntries)) {
                throw new IllegalStateException(
                        "Career settlement does not match the complete OrderBook source plan");
            }
        }

        private boolean isCompleteSourcePlan() {
            if (requestedQuantity <= 0 || settlements.isEmpty()
                    || settlements.size() != planEntries.size()) {
                return false;
            }
            int totalQuantity = 0;
            for (StockMarketModel.CareerOrderBookTradePublicationAuthority.SettlementPlanEntry entry
                    : planEntries) {
                if (entry.quantity() <= 0) return false;
                totalQuantity = Math.addExact(totalQuantity, entry.quantity());
            }
            if (totalQuantity != requestedQuantity) return false;
            if (sourcePlan instanceof ExecutionPlan plan) {
                return plan.orderType() == OrderType.FOK && plan.isComplete()
                        && plan.requestedQuantity() == requestedQuantity
                        && plan.plannedQuantity() == requestedQuantity
                        && plan.fills().size() == planEntries.size();
            }
            if (sourcePlan instanceof CareerSingleFillSettlementSource source) {
                if (source.quantity() != requestedQuantity || planEntries.size() != 1) return false;
                StockMarketModel.CareerOrderBookTradePublicationAuthority.SettlementPlanEntry entry =
                        planEntries.get(0);
                return entry.pair().buy() == source.buy()
                        && entry.pair().sell() == source.sell()
                        && Double.compare(entry.executionPrice(), source.executionPrice()) == 0
                        && entry.quantity() == source.quantity()
                        && entry.buyerUsesReservation() == source.buyerUsesReservation()
                        && entry.sellerUsesReservation() == source.sellerUsesReservation()
                        && entry.buyerSequence() == source.buy().getSequence()
                        && entry.sellerSequence() == source.sell().getSequence();
            }
            return false;
        }

        private static boolean sameSettlements(
                List<UserAccount.TradeSettlement> expected,
                List<UserAccount.TradeSettlement> supplied) {
            if (supplied == null || expected.size() != supplied.size()) return false;
            for (int index = 0; index < expected.size(); index++) {
                UserAccount.TradeSettlement left = expected.get(index);
                UserAccount.TradeSettlement right = supplied.get(index);
                if (right == null || left.buyer() != right.buyer()
                        || left.seller() != right.seller()
                        || Double.compare(left.buyerReservedAmount(), right.buyerReservedAmount()) != 0
                        || Double.compare(left.executionAmount(), right.executionAmount()) != 0
                        || left.quantity() != right.quantity()
                        || left.buyerUsesReservation() != right.buyerUsesReservation()
                        || left.sellerUsesReservation() != right.sellerUsesReservation()) {
                    return false;
                }
            }
            return true;
        }

        private static boolean samePlanEntries(
                List<StockMarketModel.CareerOrderBookTradePublicationAuthority
                        .SettlementPlanEntry> expected,
                List<StockMarketModel.CareerOrderBookTradePublicationAuthority
                        .SettlementPlanEntry> supplied) {
            if (supplied == null || expected.size() != supplied.size()) return false;
            for (int index = 0; index < expected.size(); index++) {
                StockMarketModel.CareerOrderBookTradePublicationAuthority.SettlementPlanEntry left =
                        expected.get(index);
                StockMarketModel.CareerOrderBookTradePublicationAuthority.SettlementPlanEntry right =
                        supplied.get(index);
                if (right == null || left.pair().buy() != right.pair().buy()
                        || left.pair().sell() != right.pair().sell()
                        || Double.compare(left.executionPrice(), right.executionPrice()) != 0
                        || left.quantity() != right.quantity()
                        || left.buyerUsesReservation() != right.buyerUsesReservation()
                        || left.sellerUsesReservation() != right.sellerUsesReservation()
                        || left.buyerSequence() != right.buyerSequence()
                        || left.sellerSequence() != right.sellerSequence()) {
                    return false;
                }
            }
            return true;
        }
    }

    private static final class SettlementCommitMarker {
        private boolean committed;
    }
    private record PlannedCommit(Order buy, Order sell, double price, int volume,
            boolean buyerInitiated, OrderType type) { }
}
