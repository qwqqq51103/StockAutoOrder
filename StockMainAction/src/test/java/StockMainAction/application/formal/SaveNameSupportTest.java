package StockMainAction.application.formal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.persistence.repository.SaveId;
import org.junit.Test;

public class SaveNameSupportTest {
    @Test
    public void friendlyNamesMapToStableBoundedIds() {
        SaveId first = SaveNameSupport.toSaveId("我的第一局");
        SaveId second = SaveNameSupport.toSaveId("我的第一局");

        assertEquals(first, second);
        assertTrue(first.value().startsWith("slot-"));
        assertTrue(first.value().length() <= SaveId.MAX_LENGTH);
    }

    @Test
    public void safeAsciiNamesRemainReadableAndDifferentNamesRemainDistinct() {
        assertEquals(SaveId.of("checkpoint-1"),
                SaveNameSupport.toSaveId("checkpoint-1"));
        assertNotEquals(SaveNameSupport.toSaveId("第一局"), SaveNameSupport.toSaveId("第二局"));
    }
}
