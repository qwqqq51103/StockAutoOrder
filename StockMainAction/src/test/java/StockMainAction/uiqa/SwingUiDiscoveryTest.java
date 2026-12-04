package StockMainAction.uiqa;

import StockMainAction.devtools.uiqa.SwingUiDiscovery;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SwingUiDiscoveryTest {
    @Test
    public void discoversSwingStructureAndEntrypointSignals() throws Exception {
        Path sourceRoot = Files.createTempDirectory("swing-ui-discovery");
        Path source = sourceRoot.resolve("TestPanel.java");
        Files.writeString(source, """
                package demo;
                import java.awt.BorderLayout;
                import java.awt.CardLayout;
                import javax.swing.JPanel;
                import javax.swing.JSplitPane;
                import javax.swing.JTabbedPane;
                public final class TestPanel extends JPanel {
                    public TestPanel() {
                        setName("screen.test");
                        setLayout(new BorderLayout());
                        new JTabbedPane();
                        new JSplitPane();
                        new CardLayout();
                    }
                    public static void main(String[] args) { }
                }
                """, StandardCharsets.UTF_8);

        List<SwingUiDiscovery.Candidate> candidates = SwingUiDiscovery.discover(sourceRoot);

        assertEquals(1, candidates.size());
        SwingUiDiscovery.Candidate candidate = candidates.get(0);
        assertEquals("demo.TestPanel", candidate.className());
        assertEquals(SwingUiDiscovery.Kind.PANEL, candidate.kind());
        assertTrue(candidate.noArgConstructor());
        assertTrue(candidate.mainEntry());
        assertTrue(candidate.usesTabs());
        assertTrue(candidate.usesSplitPane());
        assertTrue(candidate.usesCardLayout());
        assertTrue(candidate.componentNames().contains("screen.test"));
    }
}
