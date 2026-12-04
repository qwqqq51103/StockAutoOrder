package StockMainAction.model.random;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Random;
import org.junit.Test;

public class DeterministicRandomStateTest {
    @Test
    public void seededStreamMatchesJavaRandomAcrossMixedApis() {
        long seed = 0x20260914L;
        Random expected = new Random(seed);
        DeterministicRandom actual = new DeterministicRandom(seed);

        for (int i = 0; i < 32; i++) {
            assertEquals(expected.nextInt(), actual.nextInt());
            assertEquals(expected.nextInt(1_000_003), actual.nextInt(1_000_003));
            assertEquals(expected.nextLong(), actual.nextLong());
            assertEquals(expected.nextBoolean(), actual.nextBoolean());
            assertEquals(expected.nextFloat(), actual.nextFloat(), 0.0f);
            assertEquals(expected.nextDouble(), actual.nextDouble(), 0.0d);
            assertEquals(expected.nextGaussian(), actual.nextGaussian(), 0.0d);

            byte[] expectedBytes = new byte[7];
            byte[] actualBytes = new byte[7];
            expected.nextBytes(expectedBytes);
            actual.nextBytes(actualBytes);
            assertArrayEquals(expectedBytes, actualBytes);
        }
    }

    @Test
    public void snapshotPreservesLcgAndGaussianCacheContinuation() {
        DeterministicRandom actual = new DeterministicRandom(42L);
        actual.nextGaussian();
        RngStreamState snapshot = actual.captureState("rng.test");
        assertTrue(snapshot.gaussianCached());

        double expectedGaussian = actual.nextGaussian();
        long expectedLong = actual.nextLong();
        boolean expectedBoolean = actual.nextBoolean();

        actual.restoreState(snapshot);
        assertEquals(expectedGaussian, actual.nextGaussian(), 0.0d);
        assertEquals(expectedLong, actual.nextLong());
        assertEquals(expectedBoolean, actual.nextBoolean());
        assertFalse(actual.captureState("rng.test").gaussianCached());
    }

    @Test
    public void captureDoesNotConsumeADraw() {
        long seed = 1001L;
        Random expected = new Random(seed);
        DeterministicRandom actual = new DeterministicRandom(seed);
        expected.nextDouble();
        actual.nextDouble();

        RngStreamState first = actual.captureState("rng.test");
        RngStreamState second = actual.captureState("rng.test");
        assertEquals(first, second);
        assertEquals(expected.nextLong(), actual.nextLong());
        assertEquals(expected.nextInt(97), actual.nextInt(97));
    }
}
