package StockMainAction.view.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import org.junit.Test;

public class UiTableSupportTest {
    @Test
    public void appliesReadableRowsAndNumericAlignment() throws Exception {
        JTable[] table = new JTable[1];
        SwingUtilities.invokeAndWait(() -> {
            table[0] = new JTable(new DefaultTableModel(new Object[][] {{"10", 2}},
                    new Object[] {"價格", "數量"}));
            UiTableSupport.configure(table[0], 1);
        });
        assertEquals(UiTokens.TABLE_ROW_HEIGHT, table[0].getRowHeight());
        assertEquals(UiTokens.TABLE_HEADER_HEIGHT,
                table[0].getTableHeader().getPreferredSize().height);
        assertTrue(!table[0].getShowVerticalLines());
        assertTrue(!table[0].getShowHorizontalLines());
        assertTrue(table[0].getAutoCreateRowSorter());
        assertEquals(javax.swing.SwingConstants.RIGHT,
                ((javax.swing.table.DefaultTableCellRenderer)
                        table[0].getColumnModel().getColumn(1).getCellRenderer())
                        .getHorizontalAlignment());
    }
}
