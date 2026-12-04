package StockMainAction.persistence.restore;

import StockMainAction.model.StockMarketModel;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * A detached reconstructed world.  It owns the newly created model and is
 * deliberately not a live-session replacement or a UI publish operation.
 */
public final class DetachedRestoredGameSession implements AutoCloseable {
    public enum Lifecycle {
        DETACHED,
        PUBLISHED,
        DISPOSED
    }

    private final StockMarketModel model;
    private final GameSessionSnapshot sourceSnapshot;
    private final String restoredFingerprint;
    private final boolean schema2ValidationToken;
    private final GameSessionSnapshotRestoreService.RestoreValidationClock validationClock;
    private final AtomicReference<Lifecycle> lifecycle =
            new AtomicReference<>(Lifecycle.DETACHED);

    /** Restore-package-only: callers cannot wrap a live model as a publish token. */
    DetachedRestoredGameSession(
            StockMarketModel model,
            GameSessionSnapshot sourceSnapshot,
            String restoredFingerprint) {
        this(model, sourceSnapshot, restoredFingerprint, false, null);
    }

    private DetachedRestoredGameSession(StockMarketModel model,
            GameSessionSnapshot sourceSnapshot, String restoredFingerprint,
            boolean schema2ValidationToken,
            GameSessionSnapshotRestoreService.RestoreValidationClock validationClock) {
        this.model = Objects.requireNonNull(model, "model");
        this.sourceSnapshot = Objects.requireNonNull(sourceSnapshot, "sourceSnapshot");
        this.restoredFingerprint = Objects.requireNonNull(restoredFingerprint, "restoredFingerprint");
        if ((sourceSnapshot.schemaVersion() == GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2)
                != schema2ValidationToken || schema2ValidationToken != (validationClock != null)) {
            throw new IllegalArgumentException("schema-2 tokens require verified restore ownership");
        }
        this.schema2ValidationToken = schema2ValidationToken;
        this.validationClock = validationClock;
        model.markDetachedSession();
        model.completeDetachedRestore();
    }

    /** Only the restore package can issue this token after its initial graph proof. */
    static DetachedRestoredGameSession verifiedSchema2(StockMarketModel model,
            GameSessionSnapshot sourceSnapshot, String restoredFingerprint,
            GameSessionSnapshotRestoreService.RestoreValidationClock validationClock) {
        return new DetachedRestoredGameSession(model, sourceSnapshot, restoredFingerprint,
                true, Objects.requireNonNull(validationClock, "validationClock"));
    }

    public StockMarketModel model() {
        requirePublicAccess();
        return model;
    }

    public GameSessionSnapshot sourceSnapshot() {
        requirePublicAccess();
        return sourceSnapshot;
    }

    public String restoredFingerprint() {
        requirePublicAccess();
        return restoredFingerprint;
    }

    /** Public publish accepts only schema-1 tokens issued by the restore package. */
    public boolean isPublicSchemaOneToken() {
        return !schema2ValidationToken
                && sourceSnapshot.schemaVersion() == GameSessionSnapshot.SCHEMA_VERSION;
    }

    public boolean isSchema2ValidationToken() {
        return schema2ValidationToken;
    }

    /** Root-only access: the permit is privately issued and revoked for one publish call. */
    public StockMarketModel modelForPublish(GameSessionRuntime.SessionPublishPermit permit) {
        requirePermit(permit);
        return model;
    }

    /** Rechecks the owned graph and exact state without returning the source or recapture. */
    public void verifySchema2ForPublish(GameSessionRuntime.SessionPublishPermit permit) {
        requirePermit(permit);
        if (!schema2ValidationToken
                || !restoredFingerprint.equals(sourceSnapshot.semanticFingerprint())) {
            throw new IllegalStateException("invalid schema-2 validation token");
        }
        RestoredWorldValidator.validateSchema2(model, sourceSnapshot);
    }

    public Lifecycle lifecycle() {
        return lifecycle.get();
    }

    public boolean isPublishable() {
        return lifecycle.get() == Lifecycle.DETACHED;
    }

    public boolean isPublished() {
        return lifecycle.get() == Lifecycle.PUBLISHED;
    }

    public boolean isDisposed() {
        return lifecycle.get() == Lifecycle.DISPOSED;
    }

    /** Consumes this detached token exactly once at the publish commit point. */
    public synchronized boolean markPublished() {
        requirePublicAccess();
        return lifecycle.compareAndSet(Lifecycle.DETACHED, Lifecycle.PUBLISHED);
    }

    public synchronized boolean markPublishedForPublish(
            GameSessionRuntime.SessionPublishPermit permit) {
        requirePermit(permit);
        return lifecycle.compareAndSet(Lifecycle.DETACHED, Lifecycle.PUBLISHED);
    }

    /** Called after the root reference swap and before the new model becomes observable. */
    public void releaseValidationClockForPublish(GameSessionRuntime.SessionPublishPermit permit) {
        requirePermit(permit);
        releaseValidationClock();
    }

    /** Root-only recovery for a candidate consumed before an unsuccessful swap. */
    public synchronized void abortUncommittedPublish(GameSessionRuntime.SessionPublishPermit permit) {
        requirePermit(permit);
        Lifecycle current = lifecycle.get();
        if (current == Lifecycle.DISPOSED) {
            releaseValidationClock();
            return;
        }
        lifecycle.set(Lifecycle.DISPOSED);
        try {
            model.close();
        } finally {
            releaseValidationClock();
        }
    }

    /** Package-facing publish failure cleanup; it cannot dispose a live session. */
    public synchronized void disposeDetached() {
        if (!lifecycle.compareAndSet(Lifecycle.DETACHED, Lifecycle.DISPOSED)) {
            return;
        }
        try {
            model.close();
        } finally {
            releaseValidationClock();
        }
    }

    @Override
    public synchronized void close() {
        disposeDetached();
    }

    private void requirePublicAccess() {
        if (schema2ValidationToken) {
            throw new IllegalStateException("schema-2 validation token does not expose detached state");
        }
    }

    private void requirePermit(GameSessionRuntime.SessionPublishPermit permit) {
        Objects.requireNonNull(permit, "permit").assertUsableFor(this);
    }

    private void releaseValidationClock() {
        if (validationClock != null) validationClock.release();
    }
}
