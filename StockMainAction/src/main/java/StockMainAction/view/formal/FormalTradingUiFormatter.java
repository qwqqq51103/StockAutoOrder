package StockMainAction.view.formal;

import StockMainAction.application.formal.FormalCommandResult;
import StockMainAction.application.formal.FormalCommandStatus;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/** Centralized player-facing formatting for the formal trading screen. */
public final class FormalTradingUiFormatter {
    private FormalTradingUiFormatter() { }

    public static String price(double value) {
        return finite(value) ? String.format(Locale.ROOT, "%,.2f", value) : "--";
    }

    public static String money(double value) {
        if (!finite(value)) return "--";
        String prefix = value < 0 ? "-NT$" : "NT$";
        return prefix + roundedMoney(Math.abs(value));
    }

    public static String signedMoney(double value) {
        if (!finite(value)) return "--";
        String prefix = value > 0 ? "+NT$" : value < 0 ? "-NT$" : "NT$";
        return prefix + roundedMoney(Math.abs(value));
    }

    public static String signedPrice(double value) {
        return finite(value) ? String.format(Locale.ROOT, "%s%,.2f",
                value > 0 ? "+" : "", value) : "--";
    }

    public static String percent(double value) {
        return finite(value) ? String.format(Locale.ROOT, "%s%,.2f%%",
                value > 0 ? "+" : "", value) : "--";
    }

    public static String shares(int value) {
        return String.format(Locale.ROOT, "%,d 股", value);
    }

    public static String volume(int value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    public static String volume(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    public static String orderEstimate(double price, int quantity, boolean guaranteed) {
        if (!finite(price) || price <= 0 || quantity <= 0) return "--";
        return money(price * quantity) + (guaranteed ? "" : "（非保證成交價）");
    }

    public static String optional(double value) {
        return finite(value) ? price(value) : "--";
    }

    public static String side(OrderSide side) {
        return side == OrderSide.SELL ? "賣出" : "買進";
    }

    public static String orderType(OrderType type) {
        return type == OrderType.MARKET ? "市價" : "限價";
    }

    public static String orderStatus(OrderStatus status) {
        if (status == null) return "未知";
        return switch (status) {
            case NEW -> "新委託";
            case OPEN -> "掛單中";
            case PARTIALLY_FILLED -> "部分成交";
            case FILLED -> "已成交";
            case CANCELLED -> "已取消";
            case REJECTED -> "遭拒絕";
        };
    }

    public static String commandFeedback(FormalCommandResult<?> result) {
        if (result == null) return "[錯誤] 無法取得操作結果";
        String headline = switch (result.status()) {
            case ACCEPTED -> "[成功] 委託已接受";
            case FILLED -> "[成功] 委託已成交";
            case PARTIALLY_FILLED -> "[注意] 委託部分成交";
            case CANCELLED -> "[成功] 委託已取消";
            case SAVED -> "[成功] 遊戲已儲存";
            case LOADED -> "[成功] 遊戲已載入，畫面已更新";
            case STALE_SESSION -> "[注意] 畫面已過期，請重新整理後再操作";
            case REJECTED -> "[注意] 操作未接受";
            case FAILED -> "[錯誤] 操作失敗";
        };
        String detail = readableReason(result.message());
        if (detail.isEmpty() || detail.equals(result.status().name())) return headline;
        return headline + "｜" + detail;
    }

    public static String readableReason(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String value = raw.strip();
        String code = value.toUpperCase(Locale.ROOT);
        String translated = switch (code) {
            case "INSUFFICIENT_CASH" -> "可用現金不足";
            case "INSUFFICIENT_SHARES" -> "可用持股不足";
            case "INVALID_PRICE" -> "價格格式不正確";
            case "INVALID_QUANTITY" -> "股數格式不正確";
            case "ORDER_NOT_FOUND" -> "找不到可取消的委託";
            case "SAVE_FAILED" -> "儲存失敗，目前遊戲進度未變更";
            case "LOAD_FAILED" -> "載入失敗，目前遊戲進度保持不變";
            case "STALE_SESSION" -> "畫面已過期，請重新整理";
            case "ACCEPTED", "FILLED", "PARTIALLY_FILLED", "CANCELLED", "SAVED", "LOADED",
                    "REJECTED", "FAILED" -> value;
            default -> value;
        };
        if (translated.matches(".*(?:Exception|Error|java\\.|StockMainAction\\.).*")) {
            return "請稍後重試";
        }
        return translated.length() > 120 ? translated.substring(0, 120) + "…" : translated;
    }

    private static boolean finite(double value) {
        return Double.isFinite(value);
    }

    private static String roundedMoney(double value) {
        BigDecimal rounded = BigDecimal.valueOf(value).setScale(0, RoundingMode.HALF_UP);
        return String.format(Locale.ROOT, "%,d", rounded.toBigIntegerExact());
    }
}
