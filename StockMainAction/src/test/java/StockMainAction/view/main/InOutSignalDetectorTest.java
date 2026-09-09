package StockMainAction.view.main;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class InOutSignalDetectorTest {
    @Test
    public void configuredConsecutiveCountControlsTrigger() {
        InOutSignalDetector detector = new InOutSignalDetector(3, 2, 65);

        assertEquals(InOutSignalDetector.Signal.NONE, detector.evaluate(10.0, 20, true));
        assertEquals(InOutSignalDetector.Signal.LONG, detector.evaluate(11.0, 20, true));

        detector.configure(3, 3, 65);
        assertEquals(InOutSignalDetector.Signal.NONE, detector.evaluate(12.0, 20, true));
        assertEquals(InOutSignalDetector.Signal.NONE, detector.evaluate(13.0, 20, true));
        assertEquals(InOutSignalDetector.Signal.LONG, detector.evaluate(14.0, 20, true));
    }

    @Test
    public void configuredWindowIsBoundedAndThresholdIsApplied() {
        InOutSignalDetector detector = new InOutSignalDetector(2, 1, 80);

        assertEquals(InOutSignalDetector.Signal.NONE, detector.evaluate(10.0, 25, true));
        assertEquals(InOutSignalDetector.Signal.LONG, detector.evaluate(11.0, 20, true));
        detector.evaluate(12.0, 50, true);
        assertEquals(2, detector.priceCount());
    }

    @Test
    public void disabledMarkersDoNotLeakConsecutiveState() {
        InOutSignalDetector detector = new InOutSignalDetector(3, 2, 65);

        detector.evaluate(10.0, 20, false);
        detector.evaluate(11.0, 20, false);
        assertEquals(InOutSignalDetector.Signal.LONG, detector.evaluate(12.0, 20, true));
    }
}
