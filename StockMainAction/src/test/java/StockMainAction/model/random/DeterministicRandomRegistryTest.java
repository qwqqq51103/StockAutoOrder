package StockMainAction.model.random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class DeterministicRandomRegistryTest {
    @Test
    public void registryUsesStableOrderAndRestoresAllStreams() {
        DeterministicRandom first = new DeterministicRandom(42L);
        DeterministicRandom second = new DeterministicRandom(1001L);
        DeterministicRandomRegistry registry = new DeterministicRandomRegistry();
        registry.register("rng.z", second);
        registry.register("rng.a", first);

        first.nextGaussian();
        second.nextInt(13);
        RngSnapshot snapshot = registry.captureAllRngStates();
        assertEquals(List.of("rng.a", "rng.z"), registry.streamIds());
        assertEquals(List.of("rng.a", "rng.z"), snapshot.streamIds());

        double expectedFirst = first.nextDouble();
        long expectedSecond = second.nextLong();
        registry.restoreAllRngStates(snapshot);
        assertEquals(expectedFirst, first.nextDouble(), 0.0d);
        assertEquals(expectedSecond, second.nextLong());
    }

    @Test
    public void restoreRejectsMissingExtraAndDuplicateStreams() {
        DeterministicRandomRegistry registry = registryWithTwoStreams();
        RngSnapshot snapshot = registry.captureAllRngStates();

        assertRejected(registry, new RngSnapshot(1, List.of(snapshot.streams().get(0))));

        RngStreamState extra = new DeterministicRandom(7L).captureState("rng.extra");
        List<RngStreamState> withExtra = new ArrayList<>(snapshot.streams());
        withExtra.add(extra);
        assertRejected(registry, new RngSnapshot(1, withExtra));

        List<RngStreamState> duplicate = new ArrayList<>(snapshot.streams());
        duplicate.add(snapshot.streams().get(0));
        assertRejected(registry, new RngSnapshot(1, duplicate));
    }

    @Test
    public void restoreRejectsAlgorithmAndVersionMismatchBeforeMutation() {
        DeterministicRandomRegistry registry = registryWithTwoStreams();
        RngSnapshot before = registry.captureAllRngStates();
        RngStreamState original = before.streams().get(0);

        RngStreamState wrongAlgorithm = new RngStreamState(
                original.streamId(), "OTHER_ALGORITHM", 1, original.state(),
                original.gaussianCached(), original.gaussianNext(), original.drawCount());
        List<RngStreamState> algorithmStates = new ArrayList<>(before.streams());
        algorithmStates.set(0, wrongAlgorithm);
        assertRejected(registry, new RngSnapshot(1, algorithmStates));
        assertEquals(before, registry.captureAllRngStates());

        RngStreamState wrongVersion = new RngStreamState(
                original.streamId(), original.algorithmId(), original.algorithmVersion() + 1,
                original.state(), original.gaussianCached(), original.gaussianNext(), original.drawCount());
        List<RngStreamState> versionStates = new ArrayList<>(before.streams());
        versionStates.set(0, wrongVersion);
        assertRejected(registry, new RngSnapshot(1, versionStates));
        assertEquals(before, registry.captureAllRngStates());

        assertRejected(registry, new RngSnapshot(2, before.streams()));
        assertEquals(before, registry.captureAllRngStates());
    }

    @Test
    public void restoreValidationAndRestoreDoNotDraw() {
        DeterministicRandom stream = new DeterministicRandom(987654L);
        DeterministicRandomRegistry registry = new DeterministicRandomRegistry();
        registry.register("rng.only", stream);
        stream.nextGaussian();
        RngSnapshot snapshot = registry.captureAllRngStates();

        double expected = stream.nextDouble();
        registry.restoreAllRngStates(snapshot);
        assertEquals(expected, stream.nextDouble(), 0.0d);
    }

    private static DeterministicRandomRegistry registryWithTwoStreams() {
        DeterministicRandomRegistry registry = new DeterministicRandomRegistry();
        registry.register("rng.a", new DeterministicRandom(42L));
        registry.register("rng.b", new DeterministicRandom(1001L));
        return registry;
    }

    private static void assertRejected(DeterministicRandomRegistry registry, RngSnapshot snapshot) {
        try {
            registry.restoreAllRngStates(snapshot);
            fail("snapshot should have been rejected");
        } catch (RngSnapshotValidationException expected) {
            // expected
        }
    }
}
