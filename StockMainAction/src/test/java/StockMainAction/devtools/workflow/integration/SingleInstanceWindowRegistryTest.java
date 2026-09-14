package StockMainAction.devtools.workflow.integration;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class SingleInstanceWindowRegistryTest {
    @Test
    public void secondRegistrationDoesNotCreateAnotherInstance() {
        SingleInstanceWindowRegistry<Object> registry = new SingleInstanceWindowRegistry<>();
        Object first = new Object();
        Object second = new Object();
        assertTrue(registry.tryRegister(first));
        assertFalse(registry.tryRegister(second));
        assertSame(first, registry.current());
        registry.clear(second);
        assertSame(first, registry.current());
        registry.clear(first);
        assertNull(registry.current());
    }
}
