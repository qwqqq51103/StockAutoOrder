package StockMainAction.model;

import StockMainAction.model.agent.ActorIdentityResolver;
import StockMainAction.model.agent.ImportantActorRegistry;
import StockMainAction.model.agent.NamedAgentAdapter;
import StockMainAction.model.core.OrderBook;
import java.util.List;
import java.util.Objects;

/**
 * Single-use authority for Career OrderBook fill-owner validation during model bootstrap.
 * The constructor is package-private and the model never publishes an instance.
 */
public final class CareerOwnerBootstrapPermit {
    private final StockMarketModel model;
    private final OrderBook orderBook;
    private final Thread issuingThread;
    private final ValidationInputs inputs;
    private boolean active = true;
    private boolean consumed;

    CareerOwnerBootstrapPermit(
            StockMarketModel model,
            OrderBook orderBook,
            StockMarketModel.CareerOrderBookOwnerInventory ownerInventory,
            ImportantActorRegistry registry,
            List<NamedAgentAdapter> namedActors,
            ActorIdentityResolver resolver) {
        this.model = Objects.requireNonNull(model, "model");
        this.orderBook = Objects.requireNonNull(orderBook, "orderBook");
        if (!model.isCareerSession()) {
            throw new IllegalArgumentException("Career owner bootstrap requires a Career model");
        }
        this.issuingThread = Thread.currentThread();
        this.inputs = new ValidationInputs(
                ownerInventory, registry, namedActors, resolver);
    }

    /** Consumes this authority before checking any candidate, so failed attempts cannot retry. */
    public ValidationInputs consumeFor(
            StockMarketModel candidateModel, OrderBook candidateOrderBook) {
        synchronized (this) {
            if (!active || consumed) {
                throw new IllegalStateException("Career owner bootstrap permit is inactive or used");
            }
            consumed = true;
        }
        if (Thread.currentThread() != issuingThread) {
            throw new IllegalStateException("Career owner bootstrap permit belongs to another thread");
        }
        if (candidateModel != model || candidateOrderBook != orderBook) {
            throw new IllegalStateException("Career owner bootstrap permit is bound to another model");
        }
        model.assertCareerOwnerBootstrapPermitActive(this);
        return inputs;
    }

    void revoke() {
        synchronized (this) {
            active = false;
        }
    }

    /** Temporary trusted inputs; the OrderBook does not retain this value after validation. */
    public record ValidationInputs(
            StockMarketModel.CareerOrderBookOwnerInventory ownerInventory,
            ImportantActorRegistry registry,
            List<NamedAgentAdapter> namedActors,
            ActorIdentityResolver resolver) {
        public ValidationInputs {
            Objects.requireNonNull(ownerInventory, "ownerInventory");
            Objects.requireNonNull(registry, "registry");
            namedActors = List.copyOf(namedActors);
            Objects.requireNonNull(resolver, "resolver");
        }
    }
}
