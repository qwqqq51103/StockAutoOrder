package StockMainAction.model;

import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class StockMarketModelCareerModelListenerRegistrationTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void careerDoesNotRetainLegacyListenerButGeneralStillDoes() {
        StockMarketModel.ModelListener careerListener = listener();
        try (StockMarketModel career = StockMarketModel.createCareerSession(1401L, CLOCK)) {
            career.addModelListener(careerListener);
            assertFalse(career.listeners.contains(careerListener));
        }

        StockMarketModel.ModelListener generalListener = listener();
        try (StockMarketModel general = new StockMarketModel(1402L, CLOCK)) {
            general.addModelListener(generalListener);
            assertTrue(general.listeners.contains(generalListener));
        }
    }

    private static StockMarketModel.ModelListener listener() {
        return (StockMarketModel.ModelListener) Proxy.newProxyInstance(
                StockMarketModel.ModelListener.class.getClassLoader(),
                new Class<?>[] {StockMarketModel.ModelListener.class},
                (proxy, method, arguments) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (method.getName()) {
                            case "equals" -> proxy == arguments[0];
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "toString" -> "listener-proxy";
                            default -> null;
                        };
                    }
                    return null;
                });
    }
}
