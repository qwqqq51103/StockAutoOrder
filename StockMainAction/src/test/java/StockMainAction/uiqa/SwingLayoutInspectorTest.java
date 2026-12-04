package StockMainAction.uiqa;

import StockMainAction.devtools.uiqa.SwingLayoutInspector;
import java.awt.Rectangle;
import javax.swing.JButton;
import javax.swing.JPanel;
import org.junit.Test;

import static org.junit.Assert.assertTrue;

public class SwingLayoutInspectorTest {
    @Test
    public void reportsVisibleOverlapAndOutsideParentBounds() {
        JPanel root = new JPanel(null);
        root.setName("layout-root");
        root.setBounds(0, 0, 100, 100);
        JButton first = new JButton("first");
        first.setBounds(new Rectangle(10, 10, 60, 30));
        JButton overlapping = new JButton("second");
        overlapping.setBounds(new Rectangle(40, 20, 60, 30));
        JButton outside = new JButton("outside");
        outside.setBounds(new Rectangle(90, 80, 30, 30));
        root.add(first);
        root.add(overlapping);
        root.add(outside);

        SwingLayoutInspector.LayoutReport report = SwingLayoutInspector.inspect(root);

        assertTrue(report.issues().stream().anyMatch(issue -> issue.code().equals("SIBLING_OVERLAP")));
        assertTrue(report.issues().stream().anyMatch(issue -> issue.code().equals("OUTSIDE_PARENT")));
    }
}
