package StockMainAction.model;

import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.Stock;
import StockMainAction.model.core.Trader;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.strategy.CandlePatternAnalyzer;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.user.UserAccount;
import java.util.List;
import java.util.Objects;
import java.util.Random;

/** Directional institutional NPC. It never mutates cash/inventory outside the normal matching pipeline. */
public final class InstitutionalTraderAI implements Trader {
    public enum Type {
        FOREIGN("FOREIGN", "外資", MarketEventDefinition.Role.FOREIGN, 11, .34, .006, .018, .36, .18, .08),
        INVESTMENT_TRUST("INVESTMENT_TRUST", "投信", MarketEventDefinition.Role.INVESTMENT_TRUST, 8, .30, .004, .012, .28, .30, .12),
        DEALER("DEALER", "自營商", MarketEventDefinition.Role.DEALER, 4, .22, .002, .008, .16, .18, .42);

        final String code, label;
        final MarketEventDefinition.Role eventRole;
        final int baseCooldown;
        final double maxPosition, minCashRatio, maxCashRatio, trendWeight, meanWeight, patternWeight;
        Type(String code, String label, MarketEventDefinition.Role eventRole, int baseCooldown,
                double maxPosition, double minCashRatio, double maxCashRatio,
                double trendWeight, double meanWeight, double patternWeight) {
            this.code = code; this.label = label; this.eventRole = eventRole; this.baseCooldown = baseCooldown;
            this.maxPosition = maxPosition; this.minCashRatio = minCashRatio; this.maxCashRatio = maxCashRatio;
            this.trendWeight = trendWeight; this.meanWeight = meanWeight; this.patternWeight = patternWeight;
        }
        public String label() { return label; }
    }

    private final Type type;
    private final String displayName;
    private final StockMarketModel model;
    private final OrderBook orderBook;
    private final Stock stock;
    private final UserAccount account;
    private final Random random;
    private final double initialAssets;
    private int cooldown;
    private String status = "觀察市場";

    public InstitutionalTraderAI(Type type, int number, double cash, int stocks,
            StockMarketModel model, OrderBook orderBook, Stock stock, Random random) {
        this.type = Objects.requireNonNull(type);
        this.displayName = type.label + " " + Math.max(1, number);
        this.model = Objects.requireNonNull(model);
        this.orderBook = Objects.requireNonNull(orderBook);
        this.stock = Objects.requireNonNull(stock);
        this.random = Objects.requireNonNull(random);
        this.account = new UserAccount(Math.max(0, cash), Math.max(0, stocks));
        this.initialAssets = Math.max(0, cash) + Math.max(0, stocks) * Math.max(0, stock.getPrice());
    }

    public void makeDecision() {
        if (cooldown-- > 0 || stock.getPrice() <= 0) return;
        cancelStaleOrders();
        MarketEventDefinition.Effect event = model.getEventEffect(type.eventRole, displayName);
        MarketEventDefinition.Impact impact = event.impact();
        if (event.active() && (impact.activity() <= 0 || impact.volumeMultiplier() <= 0)) {
            status = event.label() + "：暫停新單"; return;
        }

        double price = stock.getPrice();
        double sma = model.getMarketAnalyzer().calculateSMA();
        double trend = clamp(model.getMarketAnalyzer().getRecentPriceTrend() * 8.0);
        double mean = sma > 0 ? clamp((sma - price) / sma * 10.0) : 0;
        CandlePatternAnalyzer.Signal pattern = model.getCandlePatternSignal();
        double eventBias = event.active() ? impact.direction() : 0;
        double score = clamp(type.trendWeight * trend + type.meanWeight * mean
                + type.patternWeight * pattern.score() + .55 * eventBias + (random.nextDouble() - .5) * .18);
        double activity = event.active() ? impact.activity() : 1.0;
        double actionChance = Math.min(.92, (.22 + Math.abs(score) * .48) * activity);
        if (random.nextDouble() > actionChance || Math.abs(score) < .08) {
            status = "觀察市場（訊號 " + String.format("%.2f", score) + "）";
            cooldown = Math.max(1, type.baseCooldown / 2); return;
        }

        boolean buy = score > 0;
        double equity = Math.max(1, account.getTotalFunds() + account.getTotalStocks() * price);
        double position = account.getTotalStocks() * price / equity;
        if (buy && position >= type.maxPosition) buy = false;
        if (!buy && account.getStockInventory() <= 0) {
            status = "偏空但無可賣持股"; cooldown = type.baseCooldown; return;
        }

        double ratio = type.minCashRatio + random.nextDouble() * (type.maxCashRatio - type.minCashRatio);
        ratio *= event.active() ? impact.volumeMultiplier() : 1.0;
        int quantity;
        if (buy) {
            double roomValue = Math.max(0, type.maxPosition * equity - account.getTotalStocks() * price);
            quantity = (int)Math.floor(Math.min(account.getAvailableFunds() * ratio, roomValue) / price);
        } else {
            quantity = (int)Math.floor(account.getStockInventory() * Math.min(.22, ratio * 7.0));
        }
        quantity = Math.max(0, Math.min(quantity, type == Type.FOREIGN ? 8_000 : type == Type.INVESTMENT_TRUST ? 4_000 : 2_000));
        if (quantity <= 0) { status = "部位限制，暫不下單"; cooldown = type.baseCooldown; return; }

        List<Order> bids = orderBook.getTopBuyOrders(1), asks = orderBook.getTopSellOrders(1);
        double bestBid = bids.isEmpty() ? 0 : bids.get(0).getPrice();
        double bestAsk = asks.isEmpty() ? 0 : asks.get(0).getPrice();
        boolean market = random.nextDouble() < (event.active() ? Math.max(.18, impact.aggression()) : .28 + Math.abs(score) * .30);
        if (market && ((buy && bestAsk > 0) || (!buy && bestBid > 0))) {
            executeIntent(orderBook, OrderIntent.market(buy ? OrderSide.BUY : OrderSide.SELL, quantity,
                    type.code.toLowerCase() + " pattern/event market order"));
        } else {
            double tick = orderBook.getTickSize(price);
            double base = buy ? (bestBid > 0 ? bestBid : price - tick) : (bestAsk > 0 ? bestAsk : price + tick);
            double limit = orderBook.adjustPriceToUnit(base + (buy ? 1 : -1) * tick * (Math.abs(score) > .65 ? 1 : 0));
            executeIntent(orderBook, OrderIntent.limit(buy ? OrderSide.BUY : OrderSide.SELL, quantity, limit,
                    type.code.toLowerCase() + " pattern/event limit order"));
        }
        status = (event.active() ? event.label() + "；" : "") + (buy ? "偏多買進 " : "偏空賣出 ") + quantity
                + "；型態=" + pattern.label();
        cooldown = Math.max(1, (int)Math.round(type.baseCooldown / Math.max(.25, activity)));
    }

    private void cancelStaleOrders() {
        if (random.nextDouble() > .30) return;
        double price = stock.getPrice();
        for (Order order : List.copyOf(orderBook.getBuyOrders()))
            if (order.getTrader() == this && Math.abs(order.getPrice() - price) / price > .012) orderBook.cancelOrder(order.getId());
        for (Order order : List.copyOf(orderBook.getSellOrders()))
            if (order.getTrader() == this && Math.abs(order.getPrice() - price) / price > .012) orderBook.cancelOrder(order.getId());
    }

    private static double clamp(double value) { return Math.max(-1, Math.min(1, value)); }
    public Type getInstitutionType() { return type; }
    public double getInitialAssets() { return initialAssets; }
    public String getStatus() { return status; }
    @Override public UserAccount getAccount() { return account; }
    @Override public String getTraderType() { return type.code; }
    @Override public String getDisplayName() { return displayName; }
    @Override public void updateAfterTransaction(String type, int volume, double price) { }
    @Override public void updateAverageCostPrice(String type, int volume, double price) { }
}
