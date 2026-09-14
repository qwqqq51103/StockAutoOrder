package StockMainAction.model;

import StockMainAction.model.core.Order;
import java.time.Clock;
import org.junit.Test;
import static org.junit.Assert.*;

public class InstitutionalOpenOrderSnapshotTest {
    @Test
    public void snapshotProjectsOnlyTheExistingOwnerOrders() {
        try (StockMarketModel model = new StockMarketModel(8L, Clock.systemUTC())) {
            InstitutionalTraderAI owner = model.getInstitutionalInvestors().get(0);
            InstitutionalTraderAI other = model.getInstitutionalInvestors().get(1);
            model.getOrderBook().submitBuyOrder(
                    Order.createLimitBuyOrder(8.0, 10, owner), model.getStock().getPrice());
            model.getOrderBook().submitSellOrder(
                    Order.createLimitSellOrder(12.0, 5, other), model.getStock().getPrice());

            InstitutionalOpenOrderSnapshot owned = InstitutionalOpenOrderSnapshot.ownedBy(
                    model.getOrderBook(), owner);

            assertEquals(1, owned.buyOrders().size());
            assertEquals(0, owned.sellOrders().size());
            assertEquals(10, owned.pendingBuyShares());
            assertEquals(0, owned.pendingSellShares());
            assertEquals(owner, model.getOrderBook().getBuyOrders().get(0).getTrader());
        }
    }
}
