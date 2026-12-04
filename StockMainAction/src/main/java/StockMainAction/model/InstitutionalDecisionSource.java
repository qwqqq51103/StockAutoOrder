package StockMainAction.model;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.game.MarketEventDefinition;
import java.util.Objects;
import java.util.Random;
import java.util.function.DoubleUnaryOperator;

/**
 * Side-effect-free institutional decision extraction.
 *
 * <p>The only mutable dependency is the actor-owned Random. Draws are made in
 * the same order as the legacy method; no account, order book, status or price
 * is changed here.</p>
 */
public final class InstitutionalDecisionSource {
    private final InstitutionalProfile profile;
    private final Random random;
    private final boolean profileWasCallerSupplied;

    public InstitutionalDecisionSource(InstitutionalTraderAI.Type type, Random random) {
        this(InstitutionalProfile.forDecisionEngine(type), random, false);
    }

    public InstitutionalDecisionSource(InstitutionalProfile profile, Random random) {
        this(profile, random, true);
    }

    private InstitutionalDecisionSource(
            InstitutionalProfile profile, Random random, boolean profileWasCallerSupplied) {
        this.profile = Objects.requireNonNull(profile, "profile");
        this.random = Objects.requireNonNull(random, "random");
        this.profileWasCallerSupplied = profileWasCallerSupplied;
    }

    public InstitutionalProfile profile() {
        if (!profileWasCallerSupplied) {
            throw new IllegalStateException("Institutional strategy profile is not publicly available");
        }
        return profile;
    }

    public InstitutionalDecision assess(Input input) {
        Objects.requireNonNull(input, "input");
        if (input.account().availableStocks() < 0 || input.account().totalStocks() < 0
                || input.account().availableCashCents() < 0
                || input.market().price() <= 0.0 || !Double.isFinite(input.market().price())) {
            return noAction(InstitutionalDecision.Action.HOLD, 0.0, 0.0,
                    "市場價格或資產狀態無效", "市場狀態無效，暫不下單", 0, false, 0);
        }

        MarketEventDefinition.Effect event = input.eventEffect();
        MarketEventDefinition.Impact impact = event.impact();
        if (event.active() && (impact.activity() <= 0 || impact.volumeMultiplier() <= 0)) {
            return new InstitutionalDecision(
                    InstitutionalDecision.Action.HOLD, InstitutionalDecision.Action.HOLD,
                    false, 0.0, 0.0, 0.0, 0.0, impact.activity(),
                    impact.volumeMultiplier(), impact.aggression(), 0, 0.0,
                    OrderType.LIMIT, 0.0, 0,
                    event.label() + "：活動／量能不足", event.label() + "：暫停新單",
                    0, false, true, 0);
        }

        double price = input.market().price();
        double sma = input.market().sma();
        double trend = clamp(input.market().trend() * 8.0);
        double mean = sma > 0 ? clamp((sma - price) / sma * 10.0) : 0;
        double patternScore = input.market().candlePatternScore();
        double eventBias = event.active() ? impact.direction() : 0;
        int[] draws = {0};
        double score = clamp(profile.trendWeight() * trend + profile.meanWeight() * mean
                + profile.patternWeight() * patternScore + .55 * eventBias
                + (nextDouble(draws) - .5) * .18);
        double activity = event.active() ? impact.activity() : 1.0;
        double actionChance = Math.min(.92, (.22 + Math.abs(score) * .48) * activity);
        if (nextDouble(draws) > actionChance || Math.abs(score) < .08) {
            InstitutionalDecision.Action direction = direction(score);
            return noAction(direction, score, actionChance,
                    "legacy action gate rejected", "觀察市場（訊號 "
                            + String.format("%.2f", score) + "）",
                    Math.max(1, profile.baseCooldown() / 2), true, draws[0]);
        }

        boolean buy = score > 0;
        double equity = Math.max(1.0,
                input.account().totalCashCents() / 100.0
                        + input.account().totalStocks() * price);
        double position = input.account().totalStocks() * price / equity;
        if (buy && position >= profile.maxPosition()) buy = false;
        if (!buy && input.account().availableStocks() <= 0) {
            return noAction(InstitutionalDecision.Action.SELL, score, actionChance,
                    "偏空但無可賣持股", "偏空但無可賣持股", profile.baseCooldown(), true, draws[0]);
        }

        double ratio = profile.minCashRatio()
                + nextDouble(draws) * (profile.maxCashRatio() - profile.minCashRatio());
        ratio *= event.active() ? impact.volumeMultiplier() : 1.0;
        int quantity;
        if (buy) {
            double roomValue = Math.max(0,
                    profile.maxPosition() * equity - input.account().totalStocks() * price);
            quantity = (int) Math.floor(Math.min(
                    input.account().availableCashCents() / 100.0 * ratio, roomValue) / price);
        } else {
            quantity = (int) Math.floor(input.account().availableStocks()
                    * Math.min(.22, ratio * 7.0));
        }
        quantity = Math.max(0, Math.min(quantity, profile.maxQuantity()));
        if (quantity <= 0) {
            return noAction(buy ? InstitutionalDecision.Action.BUY : InstitutionalDecision.Action.SELL,
                    score, actionChance, "部位限制，暫不下單", "部位限制，暫不下單",
                    profile.baseCooldown(), true, draws[0]);
        }

        double bestBid = input.market().bestBid();
        double bestAsk = input.market().bestAsk();
        boolean market = nextDouble(draws) < (event.active()
                ? Math.max(.18, impact.aggression()) : .28 + Math.abs(score) * .30);
        InstitutionalDecision.Action action = buy
                ? InstitutionalDecision.Action.BUY : InstitutionalDecision.Action.SELL;
        String prefix = profile.code().toLowerCase();
        if (market && ((buy && bestAsk > 0) || (!buy && bestBid > 0))) {
            return new InstitutionalDecision(
                    direction(score), action, true, score, actionChance,
                    confidenceFor(score), ratio, activity,
                    event.active() ? impact.volumeMultiplier() : 1.0,
                    event.active() ? impact.aggression() : 0.0, quantity, ratio,
                    OrderType.MARKET, 0.0, 0,
                    prefix + " pattern/event market order",
                    (event.active() ? event.label() + "；" : "")
                            + (buy ? "偏多買進 " : "偏空賣出 ") + quantity
                            + "；型態=" + input.market().candlePatternLabel(),
                    adjustedCooldown(activity), true, false, draws[0]);
        }

        double tick = input.tickSizeProvider().applyAsDouble(price);
        double base = buy ? (bestBid > 0 ? bestBid : price - tick)
                : (bestAsk > 0 ? bestAsk : price + tick);
        int priceOffset = Math.abs(score) > .65 ? (buy ? 1 : -1) : 0;
        double limit = input.priceNormalizer().applyAsDouble(base + priceOffset * tick);
        return new InstitutionalDecision(
                direction(score), action, true, score, actionChance,
                confidenceFor(score), ratio, activity,
                event.active() ? impact.volumeMultiplier() : 1.0,
                event.active() ? impact.aggression() : 0.0, quantity, ratio,
                OrderType.LIMIT, limit, priceOffset,
                prefix + " pattern/event limit order",
                (event.active() ? event.label() + "；" : "")
                        + (buy ? "偏多買進 " : "偏空賣出 ") + quantity
                        + "；型態=" + input.market().candlePatternLabel(),
                adjustedCooldown(activity), true, false, draws[0]);
    }

    private int adjustedCooldown(double activity) {
        return Math.max(1, (int) Math.round(
                profile.baseCooldown() / Math.max(.25, activity)));
    }

    private double nextDouble(int[] draws) {
        draws[0]++;
        return random.nextDouble();
    }

    private static InstitutionalDecision noAction(
            InstitutionalDecision.Action scoredDirection,
            double score,
            double actionChance,
            String reason,
            String status,
            int cooldownTicks,
            boolean cooldownCommit,
            int randomDrawCount) {
        return new InstitutionalDecision(
                scoredDirection, InstitutionalDecision.Action.HOLD, false,
                score, actionChance, Math.min(1.0, Math.abs(score)), 0.0,
                1.0, 1.0, 0.0, 0, 0.0, OrderType.LIMIT, 0.0, 0,
                reason, status, cooldownTicks, cooldownCommit, false, randomDrawCount);
    }

    private static InstitutionalDecision.Action direction(double score) {
        return score > 0 ? InstitutionalDecision.Action.BUY
                : score < 0 ? InstitutionalDecision.Action.SELL
                : InstitutionalDecision.Action.HOLD;
    }

    private static double confidenceFor(double score) {
        // TacticalAssessment has a generic 0.20 actionability floor. The
        // source's legacy action gate is 0.08, so actionable source decisions
        // are normalized upward without changing the source gate itself.
        return Math.max(.20, Math.min(1.0, Math.abs(score)));
    }

    private static double clamp(double value) {
        return Math.max(-1.0, Math.min(1.0, value));
    }

    public record Input(
            InstitutionalTraderAI.Type type,
            AccountSnapshot account,
            MarketSnapshot market,
            MarketEventDefinition.Effect eventEffect,
            DoubleUnaryOperator tickSizeProvider,
            DoubleUnaryOperator priceNormalizer) {
        public Input {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(account, "account");
            Objects.requireNonNull(market, "market");
            eventEffect = eventEffect == null
                    ? MarketEventDefinition.Effect.none() : eventEffect;
            tickSizeProvider = Objects.requireNonNull(tickSizeProvider, "tickSizeProvider");
            priceNormalizer = Objects.requireNonNull(priceNormalizer, "priceNormalizer");
        }
    }
}
