package StockMainAction.model;

import StockMainAction.model.core.Order;
import StockMainAction.model.core.Transaction;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.stream.Collectors;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * Short, read-only characterization of the legacy institutional loop.
 *
 * <p>This intentionally observes only public account/order/transaction state;
 * it does not add a decision, alter an account, or consume an actor RNG.</p>
 */
public class InstitutionalTraderCharacterizationTest {
    private static final long SEED = 20260912L;
    private static final int TICKS = 160;
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void legacyForeignOneIsDeterministicAcrossIdenticalSeeds() {
        assertEquals(runLegacyFingerprint(), runLegacyFingerprint());
    }

    private static String runLegacyFingerprint() {
        StringBuilder result = new StringBuilder();
        try (StockMarketModel model = new StockMarketModel(SEED, CLOCK)) {
            for (int tick = 0; tick < TICKS; tick++) {
                model.runSimulationTick();
                result.append(tick).append('|')
                        .append(String.format(Locale.ROOT, "%.6f", model.getStock().getPrice()))
                        .append('|')
                        .append(model.getInstitutionalInvestors().stream()
                                .filter(investor -> investor.getInstitutionType()
                                        == InstitutionalTraderAI.Type.FOREIGN)
                                .map(InstitutionalTraderCharacterizationTest::institutionFingerprint)
                                .collect(Collectors.joining(";")))
                        .append('|')
                        .append(model.getOrderBook().getBuyOrders().stream()
                                .filter(order -> order.getTrader().getTraderType().equals("FOREIGN"))
                                .map(InstitutionalTraderCharacterizationTest::orderFingerprint)
                                .collect(Collectors.joining(";")))
                        .append('|')
                        .append(model.getOrderBook().getSellOrders().stream()
                                .filter(order -> order.getTrader().getTraderType().equals("FOREIGN"))
                                .map(InstitutionalTraderCharacterizationTest::orderFingerprint)
                                .collect(Collectors.joining(";")))
                        .append('|')
                        .append(model.getTransactionHistory().stream()
                                .map(InstitutionalTraderCharacterizationTest::transactionFingerprint)
                                .collect(Collectors.joining(";")))
                        .append('\n');
            }
        }
        return result.toString();
    }

    private static String institutionFingerprint(InstitutionalTraderAI investor) {
        return investor.getDisplayName() + ':'
                + String.format(Locale.ROOT, "%.2f", investor.getAccount().getTotalFunds()) + ':'
                + investor.getAccount().getTotalStocks() + ':'
                + investor.getAccount().getFrozenFunds() + ':'
                + investor.getAccount().getFrozenStocks() + ':'
                + investor.getStatus();
    }

    private static String orderFingerprint(Order order) {
        return order.getTrader().getDisplayName() + ':' + order.getSide() + ':'
                + order.getOrderType() + ':'
                + String.format(Locale.ROOT, "%.2f", order.getPrice()) + ':'
                + order.getOriginalVolume() + ':' + order.getVolume() + ':' + order.getStatus();
    }

    private static String transactionFingerprint(Transaction transaction) {
        return transaction.getBuyerName() + ':' + transaction.getSellerName() + ':'
                + transaction.getOrderType() + ':'
                + String.format(Locale.ROOT, "%.2f", transaction.getPrice()) + ':'
                + transaction.getVolume();
    }
}
