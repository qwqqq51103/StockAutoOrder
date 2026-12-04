package StockMainAction.devtools.uiqa;

import java.util.Locale;

/** Shared safety policy for the autonomous preview process. */
public final class SwingUiPreviewMode {
    private SwingUiPreviewMode() {
    }

    public static void enable() {
        System.setProperty("ui.preview", "true");
        System.setProperty("market.log.console", "false");
        System.setProperty("java.awt.headless", "true");
    }

    public static boolean enabled() {
        return Boolean.parseBoolean(System.getProperty("ui.preview", "false"));
    }

    public static boolean isDangerousAction(String text) {
        if (text == null) {
            return false;
        }
        String normalized = text.toLowerCase(Locale.ROOT);
        return normalized.contains("delete")
                || normalized.contains("remove")
                || normalized.contains("save")
                || normalized.contains("trade")
                || normalized.contains("submit")
                || normalized.contains("confirm")
                || normalized.contains("sell")
                || normalized.contains("buy")
                || text.contains("刪除")
                || text.contains("移除")
                || text.contains("儲存")
                || text.contains("保存")
                || text.contains("交易")
                || text.contains("送出")
                || text.contains("確認")
                || text.contains("買")
                || text.contains("賣");
    }
}
