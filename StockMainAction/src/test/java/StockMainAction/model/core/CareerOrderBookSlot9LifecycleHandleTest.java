package StockMainAction.model.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.game.CareerId;
import java.util.UUID;
import org.junit.Test;

public class CareerOrderBookSlot9LifecycleHandleTest {
    @Test
    public void restoreTargetReusesSourcePoolAndStandaloneCannotBePromoted() {
        CareerId careerId = new CareerId(UUID.randomUUID());
        Object sourceRoot = new Object();
        Object targetRoot = new Object();
        Object restorePermit = new Object();
        CareerOrderBookSlot9LifecycleBudget pool =
                new CareerOrderBookSlot9LifecycleBudget(careerId, 100L);
        CareerOrderBookSlot9LifecycleHandle source =
                CareerOrderBookSlot9LifecycleHandle.source(careerId, 1L, sourceRoot, pool);
        CareerOrderBookSlot9LifecycleHandle target =
                CareerOrderBookSlot9LifecycleHandle.restoreTarget(
                        source, careerId, 2L, targetRoot, restorePermit);

        assertSame(source.pool(), target.pool());
        assertTrue(source.isBoundTo(sourceRoot));
        assertTrue(target.isBoundTo(targetRoot));
        assertTrue(target.isBoundToSourceRoot(sourceRoot));
        assertTrue(target.isAuthorizedBy(restorePermit));
        assertFalse(target.isAuthorizedBy(new Object()));
        source.requireOwner(careerId, 1L, false);
        target.requireOwner(careerId, 2L, true);

        StockMainAction.util.qch1.Qch1AllocationBudget.Lease sourceLease =
                source.pool().reserve(80L);
        try {
            assertEquals(20L, target.pool().remainingBytes());
            try {
                target.pool().reserve(21L);
                fail("The same pool must reject aggregate over-allocation");
            } catch (IllegalStateException expected) {
                assertEquals(80L, pool.usedBytes());
            }
        } finally {
            sourceLease.close();
            sourceLease.close();
        }
        assertEquals(0L, pool.usedBytes());

        CareerOrderBookSlot9LifecycleHandle standalone =
                CareerOrderBookSlot9LifecycleHandle.standalone(careerId, 2L,
                        new CareerOrderBookSlot9LifecycleBudget(careerId, 100L));
        assertCannotRestoreFrom(standalone, careerId, 3L);
        assertCannotRestoreFrom(source, new CareerId(UUID.randomUUID()), 2L);
        assertCannotRestoreFrom(source, careerId, 3L);
    }

    private static void assertCannotRestoreFrom(Object source, CareerId careerId,
            long targetGeneration) {
        try {
            CareerOrderBookSlot9LifecycleHandle.restoreTarget(source, careerId,
                    targetGeneration, new Object(), new Object());
            fail("Mismatched source authority must be rejected");
        } catch (IllegalStateException expected) {
            // Expected: standalone, cross-Career, or non-N+1 sources cannot be promoted.
        }
    }
}
