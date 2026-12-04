package StockMainAction.model.random;

import java.util.Random;

/**
 * Java Random-compatible 48-bit LCG with explicit continuation state.
 *
 * <p>The implementation deliberately mirrors the Java 17 {@link Random}
 * algorithm. All inherited bounded and mixed APIs continue to use the
 * overridable {@code next(int)} method, so fresh seeded runs retain the
 * existing sequence while the LCG and Gaussian cache become serializable as
 * project-owned pure data.</p>
 */
public final class DeterministicRandom extends Random implements StatefulRandom {
    public static final String ALGORITHM_ID = "JAVA_RANDOM_LCG_48";
    public static final int ALGORITHM_VERSION = 1;

    private static final long MULTIPLIER = 0x5DEECE66DL;
    private static final long ADDEND = 0xBL;
    private static final long MASK = RngStreamState.MAX_LCG_STATE;

    private long lcgState;
    private boolean gaussianCached;
    private double gaussianNext;
    private long drawCount;

    public DeterministicRandom() {
        super();
    }

    public DeterministicRandom(long seed) {
        super(seed);
    }

    @Override
    public synchronized void setSeed(long seed) {
        lcgState = (seed ^ MULTIPLIER) & MASK;
        gaussianCached = false;
        gaussianNext = 0.0d;
        drawCount = 0L;
    }

    @Override
    protected synchronized int next(int bits) {
        if (bits < 0 || bits > 32) {
            throw new IllegalArgumentException("bits must be between 0 and 32");
        }
        lcgState = (lcgState * MULTIPLIER + ADDEND) & MASK;
        drawCount++;
        return bits == 0 ? 0 : (int) (lcgState >>> (48 - bits));
    }

    @Override
    public synchronized double nextGaussian() {
        if (gaussianCached) {
            gaussianCached = false;
            return gaussianNext;
        }

        double v1;
        double v2;
        double s;
        do {
            v1 = 2.0 * nextDouble() - 1.0;
            v2 = 2.0 * nextDouble() - 1.0;
            s = v1 * v1 + v2 * v2;
        } while (s >= 1.0 || s == 0.0);

        double multiplier = StrictMath.sqrt(-2.0 * StrictMath.log(s) / s);
        gaussianNext = v2 * multiplier;
        gaussianCached = true;
        return v1 * multiplier;
    }

    public synchronized long drawCount() {
        return drawCount;
    }

    @Override
    public String algorithmId() {
        return ALGORITHM_ID;
    }

    @Override
    public int algorithmVersion() {
        return ALGORITHM_VERSION;
    }

    @Override
    public synchronized RngStreamState captureState(String streamId) {
        return new RngStreamState(streamId, ALGORITHM_ID, ALGORITHM_VERSION,
                lcgState, gaussianCached, gaussianCached ? gaussianNext : 0.0d, drawCount);
    }

    @Override
    public void validateState(RngStreamState state) {
        if (state == null) {
            throw new RngSnapshotValidationException("RNG state must not be null");
        }
        if (!ALGORITHM_ID.equals(state.algorithmId())) {
            throw new RngSnapshotValidationException(
                    "RNG algorithm mismatch: expected " + ALGORITHM_ID + " but was " + state.algorithmId());
        }
        if (ALGORITHM_VERSION != state.algorithmVersion()) {
            throw new RngSnapshotValidationException(
                    "RNG algorithm version mismatch: expected " + ALGORITHM_VERSION
                            + " but was " + state.algorithmVersion());
        }
        if (state.state() < 0 || state.state() > MASK) {
            throw new RngSnapshotValidationException("RNG state is outside the 48-bit LCG range");
        }
        if (state.drawCount() < 0) {
            throw new RngSnapshotValidationException("RNG draw count must not be negative");
        }
        if (!Double.isFinite(state.gaussianNext())) {
            throw new RngSnapshotValidationException("RNG Gaussian cache must be finite");
        }
    }

    @Override
    public synchronized void restoreState(RngStreamState state) {
        validateState(state);
        lcgState = state.state();
        gaussianCached = state.gaussianCached();
        gaussianNext = gaussianCached ? state.gaussianNext() : 0.0d;
        drawCount = state.drawCount();
    }
}
