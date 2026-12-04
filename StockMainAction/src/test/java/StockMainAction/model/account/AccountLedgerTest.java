package StockMainAction.model.account;

import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public class AccountLedgerTest {
    @Test
    public void reserveReleaseAndLimitSettlementUseExactCents() {
        AccountLedger ledger = new AccountLedger(1_000.00, 20);

        assertTrue(ledger.reserveFunds(333.33));
        assertTrue(ledger.reserveStocks(5));
        assertEquals(new AccountSnapshot(66_667, 33_333, 15, 5), ledger.snapshot());

        ledger.settleLimitBuy(200.00, 199.99, 2);
        ledger.settleLimitSell(3, 300.03);
        assertTrue(ledger.releaseFunds(133.33));
        assertTrue(ledger.releaseStocks(2));

        assertEquals(new AccountSnapshot(110_004, 0, 19, 0), ledger.snapshot());
    }

    @Test
    public void marketSettlementNeverCreatesNegativeBalances() {
        AccountLedger ledger = new AccountLedger(100.00, 2);
        ledger.settleMarketBuy(50.00, 1);
        ledger.settleMarketSell(2, 80.00);

        assertEquals(new AccountSnapshot(13_000, 0, 1, 0), ledger.snapshot());
        assertIllegalState(() -> ledger.settleMarketBuy(130.01, 1));
        assertIllegalState(() -> ledger.settleMarketSell(2, 1.00));
    }

    @Test
    public void invalidAmountsAndQuantitiesAreRejected() {
        assertIllegalArgument(() -> new AccountLedger(-0.01, 0));
        assertIllegalArgument(() -> new AccountLedger(Double.NaN, 0));
        assertIllegalArgument(() -> new AccountLedger(0, -1));

        AccountLedger ledger = new AccountLedger(10, 10);
        assertIllegalArgument(() -> ledger.reserveFunds(0));
        assertIllegalArgument(() -> ledger.reserveFunds(-1));
        assertIllegalArgument(() -> ledger.reserveFunds(Double.POSITIVE_INFINITY));
        assertIllegalArgument(() -> ledger.reserveStocks(0));
        assertIllegalArgument(() -> ledger.addStocks(-1));
    }

    @Test
    public void auditTrailIncludesSuccessAndFailureReasons() {
        AccountLedger ledger = new AccountLedger(10, 1);
        assertTrue(ledger.reserveFundsResult(5).success());
        AccountMutationResult failure = ledger.reserveFundsResult(6);

        assertFalse(failure.success());
        assertEquals("insufficient available funds", failure.failureReason());
        assertEquals(failure.before(), failure.after());
        assertEquals(2, ledger.auditTrail().size());
        assertEquals(AccountOperation.RESERVE_FUNDS, failure.operation());
    }

    @Test
    public void tradeSettlementChangesBothLedgersAtomically() {
        AccountLedger buyer = new AccountLedger(1_000, 0);
        AccountLedger seller = new AccountLedger(0, 10);
        assertTrue(buyer.reserveFunds(250));
        assertTrue(seller.reserveStocks(2));

        AccountLedger.settleTrade(buyer, seller, 250, 200, 2, true, true);

        assertEquals(new AccountSnapshot(80_000, 0, 2, 0), buyer.snapshot());
        assertEquals(new AccountSnapshot(20_000, 0, 8, 0), seller.snapshot());
    }

    @Test
    public void failedTradeSettlementLeavesBothLedgersUnchanged() {
        AccountLedger buyer = new AccountLedger(100, 0);
        AccountLedger seller = new AccountLedger(0, 1);
        AccountSnapshot buyerBefore = buyer.snapshot();
        AccountSnapshot sellerBefore = seller.snapshot();

        assertIllegalState(() -> AccountLedger.settleTrade(
                buyer, seller, 0, 200, 1, false, false));

        assertEquals(buyerBefore, buyer.snapshot());
        assertEquals(sellerBefore, seller.snapshot());
    }

    @Test
    public void failedBatchSettlementRollsBackEveryLedger() {
        AccountLedger buyer = new AccountLedger(1_000, 0);
        AccountLedger firstSeller = new AccountLedger(0, 2);
        AccountLedger secondSeller = new AccountLedger(0, 1);
        assertTrue(buyer.reserveFunds(400));
        assertTrue(firstSeller.reserveStocks(2));
        assertTrue(secondSeller.reserveStocks(1));

        AccountSnapshot buyerBefore = buyer.snapshot();
        AccountSnapshot firstSellerBefore = firstSeller.snapshot();
        AccountSnapshot secondSellerBefore = secondSeller.snapshot();

        assertIllegalState(() -> AccountLedger.settleTrades(List.of(
                new AccountLedger.TradeRequest(
                        buyer, firstSeller, 200, 180, 2, true, true),
                new AccountLedger.TradeRequest(
                        buyer, secondSeller, 200, 180, 2, true, true))));

        assertEquals(buyerBefore, buyer.snapshot());
        assertEquals(firstSellerBefore, firstSeller.snapshot());
        assertEquals(secondSellerBefore, secondSeller.snapshot());
    }

    @Test
    public void careerTradeAuditLinksPreserveSidesAndJournalSequenceAcrossArchive() {
        Object buyerKey = new Object();
        Object sellerKey = new Object();
        AccountLedger buyer = new AccountLedger(1_000, 0, buyerKey);
        AccountLedger seller = new AccountLedger(0, 10, sellerKey);
        buyer.enableCareerAuditArchive(buyerKey);
        seller.enableCareerAuditArchive(sellerKey);
        assertTrue(buyer.reserveFunds(250));
        assertTrue(seller.reserveStocks(2));

        AccountLedger.TradeSettlementOutcome outcome = AccountLedger.settleTradesWithOutcome(
                List.of(new AccountLedger.TradeRequest(
                        buyer, seller, 250, 200, 2, true, true, 17)));

        assertEquals(AccountLedger.TradeSettlementStatus.SUCCESS, outcome.status());
        AccountLedger.CareerOwnerState buyerAfterTrade = buyer.captureCareerOwnerState(buyerKey);
        AccountLedger.CareerOwnerState sellerAfterTrade = seller.captureCareerOwnerState(sellerKey);
        assertEquals(List.of(new AccountLedger.CareerTradeAuditLink(2, 17,
                AccountLedger.CareerTradeSide.BUY)), buyerAfterTrade.careerTradeAuditLinks());
        assertEquals(List.of(new AccountLedger.CareerTradeAuditLink(2, 17,
                AccountLedger.CareerTradeSide.SELL)), sellerAfterTrade.careerTradeAuditLinks());

        for (int index = 0; index < 1_000; index++) {
            buyer.addFunds(1);
            seller.addFunds(1);
        }
        AccountLedger.CareerOwnerState buyerArchived = buyer.captureCareerOwnerState(buyerKey);
        AccountLedger.CareerOwnerState sellerArchived = seller.captureCareerOwnerState(sellerKey);
        assertEquals(buyerAfterTrade.careerTradeAuditLinks(),
                buyerArchived.careerTradeAuditLinks());
        assertEquals(sellerAfterTrade.careerTradeAuditLinks(),
                sellerArchived.careerTradeAuditLinks());
        assertEquals(2, buyerArchived.archivedAuditEntries().size());
        assertEquals(AccountOperation.SETTLE_LIMIT_BUY,
                buyerArchived.archivedAuditEntries().get(1).operation());

        Object restoredKey = new Object();
        AccountLedger restoredBuyer = new AccountLedger(0, 0, restoredKey);
        restoredBuyer.enableCareerAuditArchive(restoredKey);
        restoredBuyer.restoreState(buyerArchived.accountState(),
                buyerArchived.auditSequenceHighWater(), buyerArchived.archivedAuditEntries(),
                buyerArchived.auditEntries(), buyerArchived.careerTradeAuditLinks());
        assertEquals(buyerArchived, restoredBuyer.captureCareerOwnerState(restoredKey));
    }

    @Test
    public void careerSelfTradeKeepsBothSideLinksOnDistinctAuditRows() {
        Object key = new Object();
        AccountLedger account = new AccountLedger(1_000, 5, key);
        account.enableCareerAuditArchive(key);
        assertTrue(account.reserveFunds(100));
        assertTrue(account.reserveStocks(1));

        AccountLedger.TradeSettlementOutcome outcome = AccountLedger.settleTradesWithOutcome(
                List.of(new AccountLedger.TradeRequest(
                        account, account, 100, 90, 1, true, true, 31)));

        assertEquals(AccountLedger.TradeSettlementStatus.SUCCESS, outcome.status());
        AccountLedger.CareerOwnerState state = account.captureCareerOwnerState(key);
        assertEquals(List.of(
                new AccountLedger.CareerTradeAuditLink(3, 31, AccountLedger.CareerTradeSide.BUY),
                new AccountLedger.CareerTradeAuditLink(4, 31, AccountLedger.CareerTradeSide.SELL)),
                state.careerTradeAuditLinks());
        assertEquals(AccountOperation.SETTLE_LIMIT_BUY, state.auditEntries().get(2).operation());
        assertEquals(AccountOperation.SETTLE_LIMIT_SELL, state.auditEntries().get(3).operation());
    }

    @Test
    public void careerAuditLinkValidationRejectsMismatchedSelfTradeJournalSequence() {
        Object key = new Object();
        AccountLedger account = new AccountLedger(1_000, 5, key);
        account.enableCareerAuditArchive(key);
        assertTrue(account.reserveFunds(100));
        assertTrue(account.reserveStocks(1));
        assertEquals(AccountLedger.TradeSettlementStatus.SUCCESS,
                AccountLedger.settleTradesWithOutcome(List.of(new AccountLedger.TradeRequest(
                        account, account, 100, 90, 1, true, true, 31))).status());
        AccountLedger.CareerOwnerState state = account.captureCareerOwnerState(key);
        List<AccountLedger.CareerTradeAuditLink> tampered = List.of(
                new AccountLedger.CareerTradeAuditLink(3, 31, AccountLedger.CareerTradeSide.BUY),
                new AccountLedger.CareerTradeAuditLink(4, 32, AccountLedger.CareerTradeSide.SELL));

        assertIllegalArgument(() -> AccountLedger.validateCareerTradeAuditLinks(
                state.auditSequenceHighWater(), state.archivedAuditEntries(),
                state.auditEntries(), tampered));
    }

    @Test
    public void careerAuditLinkValidationRejectsDecreasingJournalSequences() {
        Object buyerKey = new Object();
        Object firstSellerKey = new Object();
        Object secondSellerKey = new Object();
        AccountLedger buyer = new AccountLedger(1_000, 0, buyerKey);
        AccountLedger firstSeller = new AccountLedger(0, 5, firstSellerKey);
        AccountLedger secondSeller = new AccountLedger(0, 5, secondSellerKey);
        buyer.enableCareerAuditArchive(buyerKey);
        firstSeller.enableCareerAuditArchive(firstSellerKey);
        secondSeller.enableCareerAuditArchive(secondSellerKey);
        assertTrue(buyer.reserveFunds(100));
        assertTrue(firstSeller.reserveStocks(1));
        assertEquals(AccountLedger.TradeSettlementStatus.SUCCESS,
                AccountLedger.settleTradesWithOutcome(List.of(new AccountLedger.TradeRequest(
                        buyer, firstSeller, 100, 90, 1, true, true, 31))).status());
        assertTrue(buyer.reserveFunds(100));
        assertTrue(secondSeller.reserveStocks(1));
        assertEquals(AccountLedger.TradeSettlementStatus.SUCCESS,
                AccountLedger.settleTradesWithOutcome(List.of(new AccountLedger.TradeRequest(
                        buyer, secondSeller, 100, 90, 1, true, true, 32))).status());

        AccountLedger.CareerOwnerState state = buyer.captureCareerOwnerState(buyerKey);
        List<AccountLedger.CareerTradeAuditLink> decreasing = List.of(
                new AccountLedger.CareerTradeAuditLink(2, 32, AccountLedger.CareerTradeSide.BUY),
                new AccountLedger.CareerTradeAuditLink(4, 31, AccountLedger.CareerTradeSide.BUY));

        assertIllegalArgument(() -> AccountLedger.validateCareerTradeAuditLinks(
                state.auditSequenceHighWater(), state.archivedAuditEntries(),
                state.auditEntries(), decreasing));
    }

    @Test
    public void careerAuditLinkValidationRejectsFailedSettlementRows() {
        AccountSnapshot unchanged = new AccountSnapshot(10_000, 0, 10, 0);
        AccountMutationResult failedSettlement = new AccountMutationResult(
                1, AccountOperation.SETTLE_MARKET_BUY, false, "not committed",
                unchanged, unchanged);

        assertIllegalArgument(() -> AccountLedger.validateCareerTradeAuditLinks(
                1, List.of(), List.of(failedSettlement), List.of(
                        new AccountLedger.CareerTradeAuditLink(
                                1, 1, AccountLedger.CareerTradeSide.BUY))));
    }

    private static void assertIllegalArgument(Runnable action) {
        try {
            action.run();
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    private static void assertIllegalState(Runnable action) {
        try {
            action.run();
            fail("Expected IllegalStateException");
        } catch (IllegalStateException expected) {
            // Expected.
        }
    }
}
