package StockMainAction.persistence.career;

import StockMainAction.application.formal.CareerCollapseOutcome;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Fixed revision Career envelope framing; it carries no restore authority. */
public final class CareerTypedEnvelope {
    static final int REVISION = 3;
    static final int TERMINAL_SECTION_REVISION = 1;
    static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    // Bounds decoded owner-payload bytes plus manifest overhead, not JVM object-graph heap.
    static final int MAX_DECODED_BYTES = 256 * 1024 * 1024;

    static final List<String> REQUIRED_OWNER_KEYS = List.of(
            "CAREER_PUBLIC_INTELLIGENCE_TICK_INPUT_HISTORY/PRIMARY",
            "CAREER_PLAYER_NAMED_ACTOR_INFERENCE/PRIMARY",
            "CAREER_PLAYER_RESEARCH/PRIMARY",
            "CAREER_ROOT_PUBLIC_INTELLIGENCE/PRIMARY",
            "PLAYER_COMMITTED_TRADE/PLAYER_PRIMARY",
            "CAREER_PARTICIPANT_ACCOUNT_LEDGER/CAREER_ROSTER",
            "CAREER_ORDER_BOOK/CAREER_ORDER_BOOK",
            "PLAYER_LIMIT_ORDER/PLAYER_PRIMARY",
            "CAREER_PUBLIC_MARKET_ACTIVITY/ORDER_BOOK:PRIMARY#POST_INSTALL_HISTORY",
            "CAREER_PUBLIC_MARKET_QUOTE_DEPTH/ORDER_BOOK:PRIMARY#POST_INSTALL_HISTORY",
            "G06_ANONYMOUS_PLAYER_ACTIVITY/actor.lao_wang#OWNER",
            "CAREER_RNG_REGISTRY/PRIMARY#OWNER",
            "CAREER_EVENT_NEWS_POLICY/PRIMARY#OWNER",
            "CAREER_PUBLIC_MARKET_ACTIVITY/ORDER_BOOK:PRIMARY#BOUNDED_STATE",
            "CAREER_MODEL_MARKET_ANALYTICS/PRIMARY#OWNER",
            "CAREER_STOCK_QUOTE/PRIMARY#OWNER",
            "CAREER_IDENTITY_DAY/PRIMARY#OWNER",
            "CAREER_DAILY_CLOSE_SUMMARY/PRIMARY#HISTORY",
            "CAREER_ACTOR_ORDER_AGE/PRIMARY#OWNER",
            "CAREER_MAIN_FORCE_DECISION/MAIN_FORCE:1#OWNER",
            "CAREER_MARKET_MAKER_DECISION/PRIMARY#OWNER",
            "CAREER_NOISE_TRADER_DECISION/PRIMARY#OWNER",
            "CAREER_INSTITUTIONAL_CORE/PRIMARY#OWNER",
            "CAREER_NAMED_AGENT_RUNTIME/PRIMARY#OWNER",
            "CAREER_BLACK_SHARK_BELIEF/PRIMARY#OWNER",
            "CAREER_LAO_WANG_BELIEF/PRIMARY#OWNER",
            "CAREER_LAO_WANG_SUPPORT/PRIMARY#OWNER",
            "CAREER_NAMED_INSTITUTIONAL_TACTICAL/PRIMARY#OWNER",
            "CAREER_KEVIN_CADENCE_SUPPORT/PRIMARY#OWNER",
            "CAREER_KEVIN_STRATEGY_MODE/PRIMARY#OWNER",
            "CAREER_KEVIN_RISK_RECOVERY/PRIMARY#OWNER",
            "CAREER_KEVIN_NAMED_ACTOR_MISREAD/PRIMARY#OWNER",
            "CAREER_RETAIL_CORE/PRIMARY#OWNER",
            "CAREER_PERSONAL_AI/PRIMARY#OWNER",
            "CAREER_RETAIL_CONFIG/PRIMARY#OWNER",
            "CAREER_RETAIL_BOT_STRATEGY/PRIMARY#OWNER",
            "CAREER_TRANSACTION_HISTORY/PRIMARY#OWNER");

    /** Rejects any same-cut capture whose fixed owner manifest differs. */
    public static void validateCapturedOwnerManifest(List<String> ownerKeys) {
        if (!REQUIRED_OWNER_KEYS.equals(List.copyOf(
                Objects.requireNonNull(ownerKeys, "ownerKeys")))) {
            throw new IllegalArgumentException(
                    "Career captured owner manifest is missing, reordered, or unsupported");
        }
    }

    public static OwnerPayload ownerPayloadAt(int slot, byte[] payload) {
        return ownerPayloadAt(slot, expectedCodecRevision(slot), payload);
    }

    public static OwnerPayload ownerPayloadAt(int slot, int codecRevision, byte[] payload) {
        if (slot < 0 || slot >= REQUIRED_OWNER_KEYS.size()) {
            throw new IllegalArgumentException("Career envelope owner slot is invalid");
        }
        return new OwnerPayload(REQUIRED_OWNER_KEYS.get(slot), codecRevision, payload);
    }

    static int expectedCodecRevision(int slot) {
        if (slot < 0 || slot >= REQUIRED_OWNER_KEYS.size()) {
            throw new IllegalArgumentException("Career envelope owner slot is invalid");
        }
        if (slot == 4) return 2;
        if (slot == 5) return 3;
        if (slot == 7) return 2;
        if (slot == 9) return 5;
        if (slot == 0) return 2;
        return slot == 36 ? CareerTransactionHistoryEnvelopePayloadCodec.CODEC_REVISION : 1;
    }

    public static int requiredOwnerCount() {
        return REQUIRED_OWNER_KEYS.size();
    }

    public record CaptureStamp(UUID careerId, long generation, int day, CareerTradingPhase phase,
            int tradingTicksCompleted, long phaseEpoch, long simulationTick, String symbol) {
        public CaptureStamp {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(phase, "phase");
            symbol = Objects.requireNonNull(symbol, "symbol").strip();
            if (generation <= 0 || day <= 0 || phase != CareerTradingPhase.AFTER_MARKET
                    || tradingTicksCompleted < 0 || phaseEpoch < 0 || simulationTick < 0
                    || symbol.isEmpty()) {
                throw new IllegalArgumentException("Career envelope capture stamp is invalid");
            }
        }
    }

    /** Tick-zero values retained from trusted capture; decoded bytes do not prove their origin. */
    public record BootstrapStamp(UUID careerId, long generation, int day,
            CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch,
            long simulationTick, String symbol) {
        public BootstrapStamp {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(phase, "phase");
            symbol = Objects.requireNonNull(symbol, "symbol").strip();
            if (generation <= 0 || day <= 0 || tradingTicksCompleted < 0 || phaseEpoch < 0
                    || simulationTick != 0 || symbol.isEmpty()) {
                throw new IllegalArgumentException("Career envelope bootstrap stamp is invalid");
            }
        }
    }

    public record BootstrapMetadata(long randomSeedReference, BootstrapStamp bootstrapStamp,
            boolean eventFactsSourceClosed) {
        public BootstrapMetadata {
            Objects.requireNonNull(bootstrapStamp, "bootstrapStamp");
        }
    }

    /** Root-owned terminal value; decoded bytes do not prove source authority. */
    public record TerminalSection(State state, CareerCollapseOutcome collapseOutcome) {
        public enum State { OPEN, COLLAPSED }

        public TerminalSection {
            Objects.requireNonNull(state, "state");
            if (state == State.OPEN && collapseOutcome != null
                    || state == State.COLLAPSED && (collapseOutcome == null
                            || collapseOutcome.status() != CareerCollapseOutcome.Status.COLLAPSED)) {
                throw new IllegalArgumentException(
                        "Career envelope terminal section is inconsistent");
            }
        }

        public static TerminalSection open() {
            return new TerminalSection(State.OPEN, null);
        }

        public static TerminalSection collapsed(CareerCollapseOutcome outcome) {
            return new TerminalSection(State.COLLAPSED,
                    Objects.requireNonNull(outcome, "outcome"));
        }
    }

    public static final class OwnerPayload {
        private final String ownerKey;
        private final int codecRevision;
        private final byte[] payload;
        private final Object decodedValue;

        public OwnerPayload(String ownerKey, int codecRevision, byte[] payload) {
            this(ownerKey, codecRevision, payload, false, null);
        }

        private OwnerPayload(String ownerKey, int codecRevision, byte[] payload,
                boolean takeOwnership, Object decodedValue) {
            this.ownerKey = Objects.requireNonNull(ownerKey, "ownerKey").strip();
            Objects.requireNonNull(payload, "payload");
            this.payload = takeOwnership ? payload : payload.clone();
            this.codecRevision = codecRevision;
            this.decodedValue = decodedValue;
            int slot = REQUIRED_OWNER_KEYS.indexOf(this.ownerKey);
            if (this.ownerKey.isEmpty() || slot < 0
                    || codecRevision != expectedCodecRevision(slot) || payload.length == 0
                    || payload.length > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException("Career envelope owner payload is invalid");
            }
        }

        static OwnerPayload takeOwnership(String ownerKey, int codecRevision, byte[] payload) {
            return new OwnerPayload(ownerKey, codecRevision, payload, true, null);
        }

        static OwnerPayload takeOwnership(String ownerKey, int codecRevision, byte[] payload,
                Object decodedValue) {
            return new OwnerPayload(ownerKey, codecRevision, payload, true,
                    Objects.requireNonNull(decodedValue, "decodedValue"));
        }

        public String ownerKey() { return ownerKey; }

        public int codecRevision() { return codecRevision; }

        public byte[] payload() { return payload.clone(); }

        int payloadLength() { return payload.length; }

        byte[] payloadForCodec() { return payload; }
    }

    private final CaptureStamp captureStamp;
    private final BootstrapMetadata bootstrapMetadata;
    private final TerminalSection terminalSection;
    private final List<OwnerPayload> owners;

    public CareerTypedEnvelope(CaptureStamp captureStamp, BootstrapMetadata bootstrapMetadata,
            TerminalSection terminalSection, List<OwnerPayload> owners) {
        this.captureStamp = Objects.requireNonNull(captureStamp, "captureStamp");
        this.bootstrapMetadata = Objects.requireNonNull(
                bootstrapMetadata, "bootstrapMetadata");
        this.terminalSection = Objects.requireNonNull(terminalSection, "terminalSection");
        BootstrapStamp bootstrapStamp = bootstrapMetadata.bootstrapStamp();
        if (!captureStamp.careerId().equals(bootstrapStamp.careerId())
                || captureStamp.generation() != bootstrapStamp.generation()
                || !captureStamp.symbol().equals(bootstrapStamp.symbol())) {
            throw new IllegalArgumentException(
                    "Career envelope bootstrap metadata differs from capture identity");
        }
        CareerCollapseOutcome collapseOutcome = terminalSection.collapseOutcome();
        if (collapseOutcome != null
                && (!collapseOutcome.careerId().value().equals(captureStamp.careerId())
                        || collapseOutcome.generation() != captureStamp.generation()
                        || collapseOutcome.day() != captureStamp.day()
                        || collapseOutcome.simulationTick() != captureStamp.simulationTick())) {
            throw new IllegalArgumentException(
                    "Career envelope terminal outcome differs from capture stamp");
        }
        Objects.requireNonNull(owners, "owners");
        if (owners.size() != REQUIRED_OWNER_KEYS.size()) {
            throw new IllegalArgumentException("Career envelope owner manifest is incomplete");
        }
        List<OwnerPayload> copy = new ArrayList<>(owners.size());
        long decodedPayloadBudget = 0L;
        for (int i = 0; i < owners.size(); i++) {
            OwnerPayload owner = Objects.requireNonNull(owners.get(i), "owner");
            if (!REQUIRED_OWNER_KEYS.get(i).equals(owner.ownerKey())) {
                throw new IllegalArgumentException(
                        "Career envelope owner manifest is missing, reordered, or unsupported");
            }
            if (owner.codecRevision() != expectedCodecRevision(i)) {
                throw new IllegalArgumentException(
                        "Career envelope owner codec revision is unsupported");
            }
            decodedPayloadBudget = Math.addExact(decodedPayloadBudget,
                    Math.addExact(owner.payloadLength(), owner.ownerKey().length() * 2L + 32L));
            if (decodedPayloadBudget > MAX_DECODED_BYTES) {
                throw new IllegalArgumentException(
                        "Career envelope decoded payload budget is exceeded");
            }
            copy.add(owner);
        }
        this.owners = List.copyOf(copy);
    }

    public CaptureStamp captureStamp() {
        return captureStamp;
    }

    public BootstrapMetadata bootstrapMetadata() {
        return bootstrapMetadata;
    }

    public TerminalSection terminalSection() {
        return terminalSection;
    }

    public List<OwnerPayload> owners() {
        return owners;
    }

    /** Decodes one typed owner slot from this already-validated envelope frame. */
    public Object decodeOwnerPayload(int slot) {
        if (slot < 0 || slot >= owners.size()) {
            throw new IllegalArgumentException("Career envelope owner slot is invalid");
        }
        OwnerPayload owner = owners.get(slot);
        if (owner.decodedValue != null) return owner.decodedValue;
        return CareerTypedOwnerCodecRegistry.decodeAndValidate(
                slot, owner.codecRevision(), owner.payloadForCodec());
    }
}
