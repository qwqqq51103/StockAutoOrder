package StockMainAction.persistence.session;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.game.CareerId;
import java.util.Objects;

/** One-use root-issued authority consumed by a trusted Career model before bootstrap. */
public final class CareerCommittedTradeHistoryBootstrapPermit {
    private final CareerId careerId;
    private final Object originCapability;
    private final Thread issuingThread;
    private boolean active = true;
    private boolean consumed;

    CareerCommittedTradeHistoryBootstrapPermit(
            CareerId careerId, Object originCapability, Thread issuingThread) {
        CareerId checkedCareerId = Objects.requireNonNull(careerId, "careerId");
        Object checkedOriginCapability = Objects.requireNonNull(
                originCapability, "originCapability");
        Thread checkedIssuingThread = Objects.requireNonNull(issuingThread, "issuingThread");
        if (!GameSessionRuntime.claimCareerHistoryBootstrapPermitOrigin(
                checkedOriginCapability, checkedCareerId, checkedIssuingThread)) {
            throw new IllegalStateException(
                    "Career history bootstrap permit requires the private fresh-Career origin");
        }
        this.careerId = checkedCareerId;
        this.originCapability = checkedOriginCapability;
        this.issuingThread = checkedIssuingThread;
    }

    /** Consumes this authority before returning its identity to the exact model constructor. */
    public BootstrapIdentity consumeFor(StockMarketModel candidate) {
        synchronized (this) {
            if (!active || consumed
                    || !GameSessionRuntime.isCareerHistoryBootstrapPermitOrigin(
                            originCapability, careerId, issuingThread)) {
                throw new IllegalStateException("Career history bootstrap permit is inactive or used");
            }
            consumed = true;
        }
        if (Thread.currentThread() != issuingThread || candidate == null
                || !candidate.isCareerInformationRestricted()) {
            throw new IllegalStateException("Career history bootstrap permit is outside its factory");
        }
        return new BootstrapIdentity(careerId, originCapability, issuingThread);
    }

    void revoke() {
        synchronized (this) {
            active = false;
        }
    }

    public record BootstrapIdentity(CareerId careerId, Object originCapability,
            Thread issuingThread) {
        public BootstrapIdentity {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(originCapability, "originCapability");
            Objects.requireNonNull(issuingThread, "issuingThread");
        }
    }
}
