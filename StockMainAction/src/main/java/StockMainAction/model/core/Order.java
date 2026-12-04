package StockMainAction.model.core;

import StockMainAction.model.user.UserAccount;
import java.time.Clock;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/** Mutable remaining quantity with immutable order identity and intent. */
public class Order {
    private final String id;
    private final OrderSide side;
    private final OrderType orderType;
    private double price;
    private final int originalVolume;
    private int volume;
    private final Trader trader;
    private final UserAccount traderAccount;
    private final long timestamp;
    /**
     * Zero means a pending order that has not entered a world yet.  Once an
     * OrderBook accepts it, the value is bound exactly once and never changes;
     * the allocator, not Order, owns the next value.
     */
    private long sequence;
    /** Logical placement tick used only for bounded continuation capture. */
    private long logicalPlacementTick = -1;
    private final boolean simulation;
    private OrderStatus status;

    public Order(String type, double price, int volume, Trader trader,
            boolean isSimulation, boolean isMarketOrder, boolean isFillOrKill) {
        this(OrderSide.fromLegacy(type), price, volume, trader, isSimulation,
                isMarketOrder ? OrderType.MARKET : isFillOrKill ? OrderType.FOK : OrderType.LIMIT);
    }

    public Order(OrderSide side, double price, int volume, Trader trader,
            boolean simulation, OrderType orderType) {
        this(side, price, volume, trader, simulation, orderType, Clock.systemUTC());
    }

    public Order(OrderSide side, double price, int volume, Trader trader,
            boolean simulation, OrderType orderType, Clock clock) {
        this(side, price, volume, trader, simulation, orderType, clock, 0L);
    }

    private Order(OrderSide side, double price, int volume, Trader trader,
            boolean simulation, OrderType orderType, Clock clock, long sequence) {
        if (side == null || orderType == null) {
            throw new IllegalArgumentException("Order side and type are required");
        }
        if (trader == null || trader.getAccount() == null) {
            throw new IllegalArgumentException("Trader and account are required");
        }
        if (volume <= 0) {
            throw new IllegalArgumentException("Order volume must be positive");
        }
        validatePrice(price, orderType);
        validateSequence(sequence);

        this.id = UUID.randomUUID().toString();
        this.side = side;
        this.orderType = orderType;
        this.price = price;
        this.originalVolume = volume;
        this.volume = volume;
        this.trader = trader;
        this.traderAccount = trader.getAccount();
        this.timestamp = Objects.requireNonNull(clock, "clock").millis();
        this.sequence = sequence;
        this.simulation = simulation;
        this.status = OrderStatus.NEW;
    }

    private Order(String id, OrderSide side, double price, int originalVolume,
            int remainingVolume, Trader trader, boolean simulation, OrderType orderType,
            Clock clock, long sequence, long logicalPlacementTick, OrderStatus status) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Order id is required");
        if (side == null || orderType == null || status == null) {
            throw new IllegalArgumentException("Order side, type and status are required");
        }
        if (trader == null || trader.getAccount() == null) {
            throw new IllegalArgumentException("Trader and account are required");
        }
        if (originalVolume <= 0 || remainingVolume <= 0 || remainingVolume > originalVolume) {
            throw new IllegalArgumentException("Invalid restored order volume");
        }
        if (status != OrderStatus.NEW && status != OrderStatus.OPEN
                && status != OrderStatus.PARTIALLY_FILLED) {
            throw new IllegalArgumentException("Restored order must be active");
        }
        validatePrice(price, orderType);
        if (sequence <= 0) throw new IllegalArgumentException("Restored order sequence must be positive");
        if (logicalPlacementTick < -1) {
            throw new IllegalArgumentException("logical placement tick must not be negative");
        }
        this.id = id.strip();
        this.side = side;
        this.orderType = orderType;
        this.price = price;
        this.originalVolume = originalVolume;
        this.volume = remainingVolume;
        this.trader = trader;
        this.traderAccount = trader.getAccount();
        this.timestamp = Objects.requireNonNull(clock, "clock").millis();
        this.sequence = sequence;
        this.logicalPlacementTick = logicalPlacementTick;
        this.simulation = simulation;
        this.status = status;
    }

    private Order(String id, OrderSide side, OrderType orderType, double price,
            int originalVolume, int remainingVolume, Trader trader, boolean simulation,
            long timestamp, long sequence, long logicalPlacementTick, OrderStatus status) {
        if (id == null || id.isBlank() || side == null || orderType == null || status == null) {
            throw new IllegalArgumentException("Historical order identity/state is required");
        }
        if (trader == null || trader.getAccount() == null) {
            throw new IllegalArgumentException("Historical order trader and account are required");
        }
        if (originalVolume <= 0 || remainingVolume < 0 || remainingVolume > originalVolume) {
            throw new IllegalArgumentException("Historical order volume is invalid");
        }
        if (status == OrderStatus.FILLED && remainingVolume != 0) {
            throw new IllegalArgumentException("Filled historical order must have zero remainder");
        }
        validatePrice(price, orderType);
        validateSequence(sequence);
        if (logicalPlacementTick < -1) {
            throw new IllegalArgumentException("logical placement tick must not be below -1");
        }
        this.id = id.strip();
        this.side = side;
        this.orderType = orderType;
        this.price = price;
        this.originalVolume = originalVolume;
        this.volume = remainingVolume;
        this.trader = trader;
        this.traderAccount = trader.getAccount();
        this.timestamp = timestamp;
        this.sequence = sequence;
        this.logicalPlacementTick = logicalPlacementTick;
        this.simulation = simulation;
        this.status = status;
    }

    private Order(Order source) {
        this.id = source.id;
        this.side = source.side;
        this.orderType = source.orderType;
        this.price = source.price;
        this.originalVolume = source.originalVolume;
        this.volume = source.volume;
        this.trader = source.trader;
        this.traderAccount = source.traderAccount;
        this.timestamp = source.timestamp;
        this.sequence = source.sequence;
        this.logicalPlacementTick = source.logicalPlacementTick;
        this.simulation = source.simulation;
        this.status = source.status;
    }

    public static Order createMarketBuyOrder(int volume, Trader trader) {
        return new Order(OrderSide.BUY, 0, volume, trader, false, OrderType.MARKET);
    }

    public static Order createMarketBuyOrder(int volume, Trader trader, Clock clock) {
        return new Order(OrderSide.BUY, 0, volume, trader, false, OrderType.MARKET, clock);
    }

    public static Order createMarketSellOrder(int volume, Trader trader) {
        return new Order(OrderSide.SELL, 0, volume, trader, false, OrderType.MARKET);
    }

    public static Order createMarketSellOrder(int volume, Trader trader, Clock clock) {
        return new Order(OrderSide.SELL, 0, volume, trader, false, OrderType.MARKET, clock);
    }

    public static Order createLimitBuyOrder(double price, int volume, Trader trader) {
        return new Order(OrderSide.BUY, price, volume, trader, false, OrderType.LIMIT);
    }

    public static Order createLimitSellOrder(double price, int volume, Trader trader) {
        return new Order(OrderSide.SELL, price, volume, trader, false, OrderType.LIMIT);
    }

    public static Order createFokBuyOrder(double price, int volume, Trader trader) {
        return new Order(OrderSide.BUY, price, volume, trader, false, OrderType.FOK);
    }

    public static Order createFokBuyOrder(double price, int volume, Trader trader, Clock clock) {
        return new Order(OrderSide.BUY, price, volume, trader, false, OrderType.FOK, clock);
    }

    public static Order createFokSellOrder(double price, int volume, Trader trader) {
        return new Order(OrderSide.SELL, price, volume, trader, false, OrderType.FOK);
    }

    public static Order createFokSellOrder(double price, int volume, Trader trader, Clock clock) {
        return new Order(OrderSide.SELL, price, volume, trader, false, OrderType.FOK, clock);
    }

    public String getId() { return id; }
    public String getType() { return side.legacyValue(); }
    public OrderSide getSide() { return side; }
    public OrderType getOrderType() { return orderType; }
    public double getPrice() { return price; }
    public int getOriginalVolume() { return originalVolume; }
    public int getVolume() { return volume; }
    public Trader getTrader() { return trader; }
    public UserAccount getTraderAccount() { return traderAccount; }
    public long getTimestamp() { return timestamp; }
    public long getSequence() { return sequence; }
    public long getLogicalPlacementTick() { return logicalPlacementTick; }
    public boolean hasAssignedSequence() { return sequence > 0; }
    public boolean isSimulation() { return simulation; }
    public boolean isMarketOrder() { return orderType == OrderType.MARKET; }
    public boolean isFillOrKill() { return orderType == OrderType.FOK; }
    public OrderStatus getStatus() { return status; }

    void setVolume(int volume) {
        if (volume < 0) {
            throw new IllegalArgumentException("Order volume must not be negative");
        }
        this.volume = volume;
        if (volume == 0) {
            status = OrderStatus.FILLED;
        } else if (volume < originalVolume) {
            status = OrderStatus.PARTIALLY_FILLED;
        } else {
            status = OrderStatus.OPEN;
        }
    }

    void setPrice(double price) {
        validatePrice(price, orderType);
        this.price = price;
    }

    void markOpen() { status = OrderStatus.OPEN; }
    void markCancelled() { status = OrderStatus.CANCELLED; }
    void markRejected() { status = OrderStatus.REJECTED; }

    /** Binds a pending order to its world sequence exactly once. */
    void assignSequence(long sequence) {
        validateSequence(sequence);
        if (sequence == 0) {
            throw new IllegalArgumentException("assigned order sequence must be positive");
        }
        if (this.sequence != 0) {
            throw new IllegalStateException("order sequence is already assigned");
        }
        this.sequence = sequence;
    }

    /** Binds a logical placement tick once; it has no matching semantics. */
    void bindLogicalPlacementTick(long tick) {
        if (tick < 0) return;
        if (logicalPlacementTick >= 0 && logicalPlacementTick != tick) {
            throw new IllegalStateException("order logical placement tick is already bound");
        }
        logicalPlacementTick = tick;
    }

    /**
     * Reconstruction seam for a future working-order restore.  It is
     * package-private so normal submission code cannot invent time priority;
     * the sequence-only Phase 2F.0.2 harness uses it without implementing a
     * full OrderBook restore.
     */
    static Order reconstructed(OrderSide side, double price, int volume, Trader trader,
            boolean simulation, OrderType orderType, Clock clock, long sequence) {
        return new Order(side, price, volume, trader, simulation, orderType, clock, sequence);
    }

    /**
     * Explicit-ID restore factory for a working order.  It does not allocate
     * a UUID, reserve an account, assign a sequence, or notify an OrderBook.
     */
    public static Order restoreWorkingOrder(
            String id, OrderSide side, double price, int originalVolume, int remainingVolume,
            Trader trader, boolean simulation, OrderType orderType, Clock clock, long sequence,
            long logicalPlacementTick, OrderStatus status) {
        return new Order(id, side, price, originalVolume, remainingVolume, trader,
                simulation, orderType, clock, sequence, logicalPlacementTick, status);
    }

    /** Package-private restore seam for detached Career transaction history only. */
    static Order restoreCareerHistoryOrder(
            String id, OrderSide side, OrderType orderType, double price,
            int originalVolume, int remainingVolume, Trader trader, boolean simulation,
            long timestamp, long sequence, long logicalPlacementTick, OrderStatus status) {
        return new Order(id, side, orderType, price, originalVolume, remainingVolume,
                trader, simulation, timestamp, sequence, logicalPlacementTick, status);
    }

    Order detachedCopy() { return new Order(this); }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "%s %s @ %.2f x %d (%s)",
                side, orderType, price, volume, trader.getTraderType());
    }

    private static void validatePrice(double price, OrderType orderType) {
        if (!Double.isFinite(price)) {
            throw new IllegalArgumentException("Order price must be finite");
        }
        if (orderType == OrderType.MARKET && price != 0.0) {
            throw new IllegalArgumentException("Market order price must be zero");
        }
        if (orderType != OrderType.MARKET && price <= 0.0) {
            throw new IllegalArgumentException("Limit order price must be positive");
        }
    }

    private static void validateSequence(long sequence) {
        if (sequence < 0) {
            throw new IllegalArgumentException("Order sequence must not be negative");
        }
    }
}
