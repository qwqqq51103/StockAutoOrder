package StockMainAction.persistence.repository;

/**
 * Side-effect-free declaration of whether a repository target has passed the
 * Career strict-durability gate. This is not a claim that durability was
 * verified by the current runtime or by a same-process test.
 */
public enum CareerStorageCapability {
    UNSUPPORTED,
    STRICT_DURABLE
}
