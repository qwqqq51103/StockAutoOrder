package StockMainAction.model;

import java.util.Objects;

/** One-time owner binding for restore-only seams on exposed child objects. */
public final class RestoreMutationGuard {
    private Runnable guard = () -> { };
    private boolean bound;

    public synchronized void bind(Runnable ownerGuard) {
        if (bound) throw new IllegalStateException("restore mutation guard is already bound");
        guard = Objects.requireNonNull(ownerGuard, "ownerGuard");
        bound = true;
    }

    public void assertAllowed() {
        guard.run();
    }
}
