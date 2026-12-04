package StockMainAction.model.core;

import StockMainAction.model.game.CareerId;
import java.util.Objects;

/** Immutable per-generation authority over a shared slot-9 allocation pool. */
final class CareerOrderBookSlot9LifecycleHandle {
    enum Role { SOURCE, RESTORE_TARGET, STANDALONE }

    private final CareerId careerId;
    private final long generation;
    private final Object rootIdentity;
    private final Object sourceRootIdentity;
    private final Role role;
    private final Object restoreAuthorityIdentity;
    private final CareerOrderBookSlot9LifecycleBudget pool;

    private CareerOrderBookSlot9LifecycleHandle(CareerId careerId, long generation,
            Object rootIdentity, Object sourceRootIdentity, Role role,
            Object restoreAuthorityIdentity,
            CareerOrderBookSlot9LifecycleBudget pool) {
        this.careerId = Objects.requireNonNull(careerId, "careerId");
        this.role = Objects.requireNonNull(role, "role");
        this.pool = Objects.requireNonNull(pool, "pool");
        if (generation <= 0 || !careerId.equals(pool.careerId())) {
            throw new IllegalArgumentException("Career slot-9 generation handle is invalid");
        }
        if (role == Role.STANDALONE) {
            if (rootIdentity != null || sourceRootIdentity != null
                    || restoreAuthorityIdentity != null) {
                throw new IllegalArgumentException("Standalone slot-9 handle has a root authority");
            }
        } else if (rootIdentity == null
                || sourceRootIdentity == null
                || (role == Role.SOURCE && restoreAuthorityIdentity != null)
                || (role == Role.RESTORE_TARGET && restoreAuthorityIdentity == null)) {
            throw new IllegalArgumentException("Bound slot-9 handle authority is invalid");
        }
        this.generation = generation;
        this.rootIdentity = rootIdentity;
        this.sourceRootIdentity = sourceRootIdentity;
        this.restoreAuthorityIdentity = restoreAuthorityIdentity;
    }

    static CareerOrderBookSlot9LifecycleHandle source(CareerId careerId, long generation,
            Object rootIdentity, CareerOrderBookSlot9LifecycleBudget pool) {
        return new CareerOrderBookSlot9LifecycleHandle(careerId, generation,
                Objects.requireNonNull(rootIdentity, "rootIdentity"), rootIdentity,
                Role.SOURCE, null, pool);
    }

    static CareerOrderBookSlot9LifecycleHandle standalone(CareerId careerId,
            long generation, CareerOrderBookSlot9LifecycleBudget pool) {
        return new CareerOrderBookSlot9LifecycleHandle(careerId, generation,
                null, null, Role.STANDALONE, null, pool);
    }

    static CareerOrderBookSlot9LifecycleHandle restoreTarget(Object sourceHandle,
            CareerId careerId, long targetGeneration, Object targetRootIdentity,
            Object restoreAuthorityIdentity) {
        if (!(sourceHandle instanceof CareerOrderBookSlot9LifecycleHandle source)
                || source.role != Role.SOURCE
                || !source.careerId.equals(careerId)
                || source.generation == Long.MAX_VALUE
                || targetGeneration != source.generation + 1L) {
            throw new IllegalStateException(
                    "Career slot-9 source handle cannot authorize this restore target");
        }
        return new CareerOrderBookSlot9LifecycleHandle(careerId, targetGeneration,
                Objects.requireNonNull(targetRootIdentity, "targetRootIdentity"),
                source.sourceRootIdentity,
                Role.RESTORE_TARGET,
                Objects.requireNonNull(restoreAuthorityIdentity, "restoreAuthorityIdentity"),
                source.pool);
    }

    CareerId careerId() { return careerId; }

    long generation() { return generation; }

    Role role() { return role; }

    CareerOrderBookSlot9LifecycleBudget pool() { return pool; }

    boolean isBoundTo(Object rootIdentity) { return this.rootIdentity == rootIdentity; }

    boolean isBoundToSourceRoot(Object rootIdentity) {
        return sourceRootIdentity == rootIdentity;
    }

    boolean isAuthorizedBy(Object authorityIdentity) {
        return role == Role.RESTORE_TARGET
                && restoreAuthorityIdentity == authorityIdentity;
    }

    void requireOwner(CareerId expectedCareerId, long expectedGeneration,
            boolean restoreOnlyQuarantined) {
        if (!careerId.equals(expectedCareerId) || generation != expectedGeneration
                || (restoreOnlyQuarantined && role == Role.SOURCE)
                || (!restoreOnlyQuarantined && role == Role.RESTORE_TARGET)) {
            throw new IllegalArgumentException("Career slot-9 owner handle identity differs");
        }
    }
}
