package StockMainAction.model;

import StockMainAction.model.core.Transaction;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;

/** Real market loop with a virtual one-second clock; no timer acceleration or API calls. */
public class RetailMarketSoakTest {
    static class TickClock extends Clock {
        long millis = Instant.parse("2026-01-01T00:00:00Z").toEpochMilli();
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId zone) { return this; }
        public Instant instant() { return Instant.ofEpochMilli(millis); }
        public long millis() { return millis; }
    }

    @Test public void realMarketRemainsActiveFor1500Ticks() throws Exception {
        String label = System.getProperty("soak.label", "current").replaceAll("[^a-zA-Z0-9_-]", "_");
        Path output = Path.of("target", "retail-soak", label);
        Files.createDirectories(output);
        List<String> summary = new ArrayList<>();
        summary.add("seed,from_tick,to_tick,retail_buy_fills,retail_sell_fills,bought_shares,sold_shares,end_price");
        for (long seed : new long[]{42, 73, 2026}) {
            TickClock clock = new TickClock();
            try (StockMarketModel model = new StockMarketModel(seed, clock)) {
                model.configureEliteBots(false, 3);
                int initialInventory = model.calculateMarketInventory();
                double initialCash = model.getTraderSnapshots().stream()
                        .mapToDouble(s -> s.availableFunds + s.frozenFunds).sum();
                List<Transaction> fills = new ArrayList<>();
                model.addTransactionListener(fills::add);
                List<String> ticks = new ArrayList<>();
                List<String> reasons = new ArrayList<>();
                ticks.add("tick,price,retail_buy_fills,retail_sell_fills,bought_shares,sold_shares,available_cash,frozen_cash,stocks");
                reasons.add("tick,trader,stocks,available_cash,frozen_cash,status");
                long[] block = new long[4];
                long allBuys = 0, allSells = 0;
                for (int tick = 1; tick <= 1500; tick++) {
                    clock.millis += 1000;
                    model.runSimulationTick();
                    SwingUtilities.invokeAndWait(() -> {}); // Drain all synchronous trade notifications.
                    assertEquals("Market inventory must be conserved", initialInventory, model.calculateMarketInventory());
                    assertEquals("Market cash must be conserved", initialCash, model.getTraderSnapshots().stream()
                            .mapToDouble(s -> s.availableFunds + s.frozenFunds).sum(), 0.01);
                    long[] counts = new long[4];
                    for (Transaction t : fills) {
                        if (t.isMarketOrder()) {
                            count(counts, t.getInitiatingTraderType(), t.isBuyerInitiated(), t.getVolume());
                            for (Transaction.FillRecord f : t.getFillRecords())
                                count(counts, f.getCounterpartyType(), !t.isBuyerInitiated(), f.getVolume());
                        } else {
                            count(counts, t.getBuyer().getTraderType(), true, t.getVolume());
                            count(counts, t.getSeller().getTraderType(), false, t.getVolume());
                        }
                    }
                    fills.clear();
                    double cash = 0, frozen = 0; long stocks = 0;
                    for (RetailInvestorAI r : model.getRetailInvestors()) {
                        assertTrue(r.getAccount().getAvailableFunds() >= -0.001);
                        assertTrue(r.getAccount().getTotalStocks() >= 0);
                        cash += r.getAccount().getAvailableFunds();
                        frozen += r.getAccount().getFrozenFunds();
                        stocks += r.getAccount().getTotalStocks();
                    }
                    int retailIndex = 0;
                    for (StockMarketModel.TraderSnapshot s : model.getTraderSnapshots())
                        if (s.role.equals("散戶")) reasons.add(tick + ",RetailInvestor" + (++retailIndex)
                                + "," + (s.availableStocks + s.frozenStocks) + "," + s.availableFunds
                                + "," + s.frozenFunds + ",\"" + s.extra.replace("\"", "\"\"") + "\"");
                    double price = model.getStock().getPrice();
                    assertTrue(Double.isFinite(price) && price > 0);
                    ticks.add(String.format(Locale.ROOT, "%d,%.4f,%d,%d,%d,%d,%.2f,%.2f,%d", tick, price,
                            counts[0], counts[1], counts[2], counts[3], cash, frozen, stocks));
                    for (int i = 0; i < 4; i++) block[i] += counts[i];
                    allBuys += counts[0]; allSells += counts[1];
                    if (tick % 500 == 0) {
                        assertTrue("No retail buys in block ending " + tick + " seed " + seed, block[0] > 0);
                        assertTrue("No retail sells in block ending " + tick + " seed " + seed, block[1] > 0);
                        String row = String.format(Locale.ROOT, "%d,%d,%d,%d,%d,%d,%d,%.4f", seed,
                                tick - 499, tick, block[0], block[1], block[2], block[3], price);
                        summary.add(row); System.out.println("SOAK " + row);
                        Arrays.fill(block, 0);
                    }
                }
                Files.write(output.resolve("ticks-" + seed + ".csv"), ticks, StandardCharsets.UTF_8);
                Files.write(output.resolve("reasons-" + seed + ".csv"), reasons, StandardCharsets.UTF_8);
                assertTrue("No retail buys for seed " + seed, allBuys > 0);
                assertTrue("No retail sells for seed " + seed, allSells > 0);
            }
        }
        Files.write(output.resolve("summary.csv"), summary, StandardCharsets.UTF_8);
    }

    private static void count(long[] counts, String trader, boolean buy, int volume) {
        if ("RETAIL_INVESTOR".equals(trader) && volume > 0) {
            counts[buy ? 0 : 1]++;
            counts[buy ? 2 : 3] += volume;
        }
    }
}
