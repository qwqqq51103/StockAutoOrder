package StockMainAction.model;

import StockMainAction.persistence.snapshot.GameSessionSnapshot;

/** Test-source bridge to the model's call-scoped schema-2 validation capture. */
public final class Schema2SnapshotValidationBridge {
    private Schema2SnapshotValidationBridge() { }

    public static GameSessionSnapshot capture(StockMarketModel model) {
        return model.captureSnapshotForValidationOnly();
    }
}
