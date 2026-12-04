package StockMainAction.model;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.random.RngSnapshot;
import StockMainAction.model.random.RngSnapshotValidationException;
import StockMainAction.model.random.RngStreamState;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/** Immutable, in-memory E3B owner snapshot; this is not a full Career continuation. */
public final class CareerRngOwnerSnapshot {
    static final String PRODUCER_KIND = "CAREER_RNG_REGISTRY";
    static final String PRODUCER_INSTANCE = "PRIMARY";
    static final int REVISION = 1;
    static final int CAREER_STREAM_COUNT_V1 = 69;
    private static final int RNG_SNAPSHOT_FORMAT_VERSION_V1 = 1;
    private static final String RNG_ALGORITHM_ID_V1 = "JAVA_RANDOM_LCG_48";
    private static final int RNG_ALGORITHM_VERSION_V1 = 1;

    private static final List<String> CAREER_STREAM_MANIFEST_V1 = createCareerStreamManifestV1();

    private final CareerId careerId;
    private final String producerKind;
    private final String producerInstance;
    private final int revision;
    private final long generation;
    private final int day;
    private final CareerTradingPhase phase;
    private final int logicalTick;
    private final RngSnapshot rngSnapshot;

    CareerRngOwnerSnapshot(
            GameSessionRuntime.CareerRngCapturePermit.CaptureIdentity identity,
            RngSnapshot rngSnapshot) {
        Objects.requireNonNull(identity, "identity");
        validateCareerV1(rngSnapshot);
        this.careerId = identity.careerId();
        this.producerKind = PRODUCER_KIND;
        this.producerInstance = PRODUCER_INSTANCE;
        this.revision = REVISION;
        this.generation = identity.generation();
        this.day = identity.day();
        this.phase = identity.phase();
        this.logicalTick = identity.logicalTick();
        this.rngSnapshot = rngSnapshot;
    }

    public CareerId careerId() { return careerId; }
    public String producerKind() { return producerKind; }
    public String producerInstance() { return producerInstance; }
    public int revision() { return revision; }
    public long generation() { return generation; }
    public int day() { return day; }
    public CareerTradingPhase phase() { return phase; }
    public int logicalTick() { return logicalTick; }
    public RngSnapshot rngSnapshot() { return rngSnapshot; }

    static void validateCareerV1(RngSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        if (snapshot.formatVersion() != RNG_SNAPSHOT_FORMAT_VERSION_V1) {
            throw new RngSnapshotValidationException(
                    "unsupported Career RNG snapshot format version");
        }
        List<String> actualIds = snapshot.streamIds();
        if (actualIds.size() != CAREER_STREAM_COUNT_V1
                || new HashSet<>(actualIds).size() != CAREER_STREAM_COUNT_V1
                || !CAREER_STREAM_MANIFEST_V1.equals(actualIds)) {
            throw new RngSnapshotValidationException(
                    "Career RNG stream manifest does not match owner revision 1");
        }
        for (RngStreamState state : snapshot.streams()) {
            if (!RNG_ALGORITHM_ID_V1.equals(state.algorithmId())
                    || RNG_ALGORITHM_VERSION_V1 != state.algorithmVersion()) {
                throw new RngSnapshotValidationException(
                        "Career RNG algorithm does not match owner revision 1");
            }
        }
    }

    private static List<String> createCareerStreamManifestV1() {
        List<String> ids = new ArrayList<>(CAREER_STREAM_COUNT_V1);
        ids.add("rng.market.master");
        ids.add("rng.actor.main_force");
        ids.add("rng.actor.personal");
        ids.add("rng.actor.personal.profile");
        addIndexed(ids, "rng.actor.market_maker.", 5);
        addIndexed(ids, "rng.actor.noise.", 8);
        for (int index = 1; index <= 15; index++) {
            String actor = "rng.actor.retail_investor." + index;
            ids.add(actor);
            ids.add(actor + ".profile");
            ids.add(actor + ".adaptive_bot");
        }
        addIndexed(ids, "rng.actor.institutional.foreign.", 2);
        addIndexed(ids, "rng.actor.institutional.investment_trust.", 2);
        addIndexed(ids, "rng.actor.institutional.dealer.", 3);
        Collections.sort(ids);
        if (ids.size() != CAREER_STREAM_COUNT_V1
                || new HashSet<>(ids).size() != CAREER_STREAM_COUNT_V1) {
            throw new ExceptionInInitializerError("Career RNG revision 1 manifest is invalid");
        }
        return List.copyOf(ids);
    }

    private static void addIndexed(List<String> ids, String prefix, int count) {
        for (int index = 1; index <= count; index++) {
            ids.add(prefix + index);
        }
    }
}
