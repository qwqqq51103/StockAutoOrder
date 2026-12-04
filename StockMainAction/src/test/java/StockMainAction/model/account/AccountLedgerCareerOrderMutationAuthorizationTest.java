package StockMainAction.model.account;

import org.junit.Test;
import static org.junit.Assert.*;

public class AccountLedgerCareerOrderMutationAuthorizationTest {
    @Test
    public void allCareerOrderMutationsRejectNullAndWrongOwnerKeysBeforeAuditOrStateChange() {
        Object validOwnerKey = new Object();
        AccountLedger ledger = new AccountLedger(1_000.0, 20, validOwnerKey);
        AccountSnapshot before = ledger.snapshot();

        assertRejectedWithoutMutation(ledger, () ->
                ledger.reserveFundsForCareerOrder(100.0, null));
        assertRejectedWithoutMutation(ledger, () ->
                ledger.reserveStocksForCareerOrder(2, null));
        assertRejectedWithoutMutation(ledger, () ->
                ledger.releaseFundsForCareerOrder(100.0, null));
        assertRejectedWithoutMutation(ledger, () ->
                ledger.releaseStocksForCareerOrder(2, null));

        Object wrongOwnerKey = new Object();
        assertRejectedWithoutMutation(ledger, () ->
                ledger.reserveFundsForCareerOrder(100.0, wrongOwnerKey));
        assertRejectedWithoutMutation(ledger, () ->
                ledger.reserveStocksForCareerOrder(2, wrongOwnerKey));
        assertRejectedWithoutMutation(ledger, () ->
                ledger.releaseFundsForCareerOrder(100.0, wrongOwnerKey));
        assertRejectedWithoutMutation(ledger, () ->
                ledger.releaseStocksForCareerOrder(2, wrongOwnerKey));

        assertEquals(before, ledger.snapshot());
        assertTrue(ledger.auditTrail().isEmpty());
    }

    private static void assertRejectedWithoutMutation(AccountLedger ledger, Runnable mutation) {
        AccountSnapshot before = ledger.snapshot();
        int auditSize = ledger.auditTrail().size();
        try {
            mutation.run();
            fail("unauthorized Career ledger mutation must be rejected");
        } catch (IllegalStateException expected) {
            assertEquals(before, ledger.snapshot());
            assertEquals(auditSize, ledger.auditTrail().size());
        }
    }
}
