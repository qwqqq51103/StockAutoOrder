package StockMainAction.model;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.util.Objects;

/** Immutable, in-memory E3B owner snapshot for the Career Event/News disabled policy. */
public final class CareerEventNewsPolicyOwnerSnapshot {
    static final String PRODUCER_KIND = "CAREER_EVENT_NEWS_POLICY";
    static final String PRODUCER_INSTANCE = "PRIMARY";
    static final int REVISION = 1;
    static final String POLICY_KEY_V1 = "CAREER_EVENT_ISOLATION";
    static final int POLICY_REVISION_V1 = 1;

    public enum CapabilityState {
        DISABLED
    }

    private final CareerId careerId;
    private final String producerKind;
    private final String producerInstance;
    private final int revision;
    private final long generation;
    private final int day;
    private final CareerTradingPhase phase;
    private final int logicalTick;
    private final String policyKey;
    private final int policyRevision;
    private final CapabilityState eventCapability;
    private final CapabilityState newsCapability;

    CareerEventNewsPolicyOwnerSnapshot(
            GameSessionRuntime.CareerEventNewsPolicyCapturePermit.CaptureIdentity identity) {
        Objects.requireNonNull(identity, "identity");
        this.careerId = identity.careerId();
        this.producerKind = PRODUCER_KIND;
        this.producerInstance = PRODUCER_INSTANCE;
        this.revision = REVISION;
        this.generation = identity.generation();
        this.day = identity.day();
        this.phase = identity.phase();
        this.logicalTick = identity.logicalTick();
        this.policyKey = POLICY_KEY_V1;
        this.policyRevision = POLICY_REVISION_V1;
        this.eventCapability = CapabilityState.DISABLED;
        this.newsCapability = CapabilityState.DISABLED;
    }

    public CareerId careerId() { return careerId; }
    public String producerKind() { return producerKind; }
    public String producerInstance() { return producerInstance; }
    public int revision() { return revision; }
    public long generation() { return generation; }
    public int day() { return day; }
    public CareerTradingPhase phase() { return phase; }
    public int logicalTick() { return logicalTick; }
    public String policyKey() { return policyKey; }
    public int policyRevision() { return policyRevision; }
    public CapabilityState eventCapability() { return eventCapability; }
    public CapabilityState newsCapability() { return newsCapability; }
}
