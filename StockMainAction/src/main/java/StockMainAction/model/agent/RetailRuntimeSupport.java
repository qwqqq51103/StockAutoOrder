package StockMainAction.model.agent;

/**
 * Optional typed hook for actor support that needs Retail-only runtime input.
 * It is deliberately separate from {@link NamedAgentRuntime.Support} so the
 * common support contract does not gain nullable family fields.
 */
public interface RetailRuntimeSupport {
    void onRetailRuntimeExtension(RetailRuntimeExtension extension);
}
