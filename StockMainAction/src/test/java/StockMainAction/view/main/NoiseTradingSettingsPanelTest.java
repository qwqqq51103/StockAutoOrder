package StockMainAction.view.main;

import StockMainAction.model.NoiseTradingConfig;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import static org.junit.Assert.*;

public class NoiseTradingSettingsPanelTest {
    @Test public void mergedLayoutScrollsAndPaintsWithoutAWindow() throws Exception {
        javax.swing.SwingUtilities.invokeAndWait(() -> {
            try {
                var state = new AtomicReference<>(NoiseTradingConfig.defaults());
                var settings = new NoiseTradingSettingsPanel(state::get, state::set);
                var merged = new javax.swing.JPanel(new java.awt.BorderLayout());
                var type = Class.forName("StockMainAction.view.MainView$NoiseStatsPanel");
                var constructor = type.getDeclaredConstructor();
                constructor.setAccessible(true);
                merged.add((javax.swing.JPanel) constructor.newInstance(), java.awt.BorderLayout.NORTH);
                merged.add(settings, java.awt.BorderLayout.CENTER);
                merged.setSize(920, 680);
                layoutAll(merged);
                var scroll = (javax.swing.JScrollPane) ((java.awt.BorderLayout)settings.getLayout())
                        .getLayoutComponent(java.awt.BorderLayout.CENTER);
                assertTrue("Long settings page must scroll vertically", scroll.getVerticalScrollBar().isVisible());
                assertTrue(scroll.getViewport().getViewSize().height > scroll.getViewport().getExtentSize().height);
                paint(merged, "noise-top.png");
                scroll.getVerticalScrollBar().setValue(scroll.getVerticalScrollBar().getMaximum());
                layoutAll(merged);
                paint(merged, "noise-bottom.png");
                var retail = new RetailStrategySettingsPanel(c -> {}, () -> {}, () -> {});
                retail.setSize(920, 780);
                layoutAll(retail);
                paint(retail, "retail.png");
            } catch (Exception ex) { throw new AssertionError(ex); }
        });
    }
    private static void layoutAll(java.awt.Container container) {
        for (int pass = 0; pass < 3; pass++) {
            container.doLayout();
            for (var child : container.getComponents())
                if (child instanceof java.awt.Container nested) layoutOnce(nested);
        }
    }
    private static void layoutOnce(java.awt.Container container) {
        container.doLayout();
        for (var child : container.getComponents())
            if (child instanceof java.awt.Container nested) layoutOnce(nested);
    }
    private static void paint(javax.swing.JComponent component, String filename) throws Exception {
        var image = new java.awt.image.BufferedImage(component.getWidth(), component.getHeight(),
                java.awt.image.BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        try { component.printAll(graphics); } finally { graphics.dispose(); }
        var directory = java.nio.file.Path.of("target", "ui-preview");
        java.nio.file.Files.createDirectories(directory);
        javax.imageio.ImageIO.write(image, "png", directory.resolve(filename).toFile());
    }

    @Test public void controlsHaveInlineExplanationAndTooltips() throws Exception {
        javax.swing.SwingUtilities.invokeAndWait(() -> {
            var state = new AtomicReference<>(NoiseTradingConfig.defaults());
            var panel = new NoiseTradingSettingsPanel(state::get, state::set);
            assertEquals(8, explainedSpinners(panel));
        });
    }
    private static int explainedSpinners(java.awt.Container parent) {
        int count = 0;
        for (var child : parent.getComponents()) {
            if (child instanceof javax.swing.JSpinner spinner) {
                assertNotNull(spinner.getToolTipText());
                count++;
            } else if (child instanceof java.awt.Container container) count += explainedSpinners(container);
        }
        return count;
    }

    @Test public void detailedSettingsRoundTripAndValidateRanges() throws Exception {
        javax.swing.SwingUtilities.invokeAndWait(() -> {
            var value = new NoiseTradingConfig(false, 4, 8, 100, 800, 0.65, 0.3, 0.2, 0.03);
            var state = new AtomicReference<>(value);
            var panel = new NoiseTradingSettingsPanel(state::get, state::set);
            assertEquals(value, panel.toConfig());
        });
        var sanitized = new NoiseTradingConfig(true, 8, 2, 100, 2, Double.NaN, 2, -1, Double.NaN);
        assertEquals(8, sanitized.cooldownMax());
        assertEquals(100, sanitized.volumeMax());
        assertEquals(0.5, sanitized.buyProbability(), 0);
    }
}
