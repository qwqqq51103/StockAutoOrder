package StockMainAction.model.game.news;

import StockMainAction.model.game.MarketEventDefinition;
import java.lang.reflect.Field;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public class NewsDeliveryContractTest {
    @Test
    public void rumorCanExistWithoutWorldEventAndConfirmationRemainsASourceStatement() {
        NewsRecipientId recipient = new NewsRecipientId("actor-a");
        NewsItem rumor = NewsDeliveryFixture.news("n-1", "A supplier may delay shipments",
                NewsItem.StatementType.REPORT, 2);
        NewsItem statement = NewsDeliveryFixture.news("n-2", "The company confirms an update",
                NewsItem.StatementType.CONFIRMATION, 3);
        NewsDeliveryContract contract = NewsDeliveryFixture.contract(
                NewsDeliveryFixture.plan(recipient, rumor, 4, 1),
                NewsDeliveryFixture.plan(recipient, statement, 4, 2));

        List<DeliveredNews> delivered = contract.deliveredTo(recipient, 4);

        assertEquals(2, delivered.size());
        assertEquals(NewsItem.StatementType.REPORT, delivered.get(0).statementType());
        assertEquals(NewsItem.StatementType.CONFIRMATION, delivered.get(1).statementType());
        assertFalse(hasFieldOfType(NewsItem.class, WorldEvent.class));
        assertFalse(hasFieldOfType(DeliveredNews.class, WorldEvent.class));
    }

    @Test
    public void recipientSeesOnlyMessagesWhoseDeliveryTickHasArrived() {
        NewsRecipientId first = new NewsRecipientId("actor-a");
        NewsRecipientId second = new NewsRecipientId("actor-b");
        NewsItem early = NewsDeliveryFixture.news("n-early", "First claim",
                NewsItem.StatementType.REPORT, 1);
        NewsItem later = NewsDeliveryFixture.news("n-later", "Later claim",
                NewsItem.StatementType.CLARIFICATION, 2);
        NewsItem other = NewsDeliveryFixture.news("n-other", "Private recipient claim",
                NewsItem.StatementType.REPORT, 1);
        NewsDeliveryContract contract = NewsDeliveryFixture.contract(
                NewsDeliveryFixture.plan(first, later, 5, 2),
                NewsDeliveryFixture.plan(second, other, 4, 1),
                NewsDeliveryFixture.plan(first, early, 4, 1));

        assertTrue(contract.deliveredTo(first, 3).isEmpty());
        assertEquals(List.of("n-early"), contract.deliveredTo(first, 4).stream()
                .map(DeliveredNews::newsId).toList());
        assertEquals(List.of("n-early", "n-later"), contract.deliveredTo(first, 5).stream()
                .map(DeliveredNews::newsId).toList());
        assertEquals(List.of("n-other"), contract.deliveredTo(second, 5).stream()
                .map(DeliveredNews::newsId).toList());
    }

    @Test
    public void sameTickDeliveryUsesStableSequenceInsteadOfInputIterationOrder() {
        NewsRecipientId recipient = new NewsRecipientId("player");
        NewsItem first = NewsDeliveryFixture.news("n-1", "First in stable order",
                NewsItem.StatementType.REPORT, 4);
        NewsItem second = NewsDeliveryFixture.news("n-2", "Second in stable order",
                NewsItem.StatementType.REPORT, 4);
        NewsDeliveryContract contract = NewsDeliveryFixture.contract(
                NewsDeliveryFixture.plan(recipient, second, 6, 2),
                NewsDeliveryFixture.plan(recipient, first, 6, 1));

        List<DeliveredNews> firstRead = contract.deliveredTo(recipient, 6);
        List<DeliveredNews> secondRead = contract.deliveredTo(recipient, 6);

        assertEquals(List.of("n-1", "n-2"), firstRead.stream()
                .map(DeliveredNews::newsId).toList());
        assertEquals(firstRead, secondRead);
        assertEquals(DeliveredNews.class, firstRead.get(0).getClass());
    }

    @Test
    public void newsContractsDoNotDependOnLegacyEffects() {
        for (Class<?> type : List.of(WorldEvent.class, NewsItem.class,
                NewsRecipientId.class, NewsDeliveryPlan.class,
                DeliveredNews.class, NewsDeliveryContract.class)) {
            for (Field field : type.getDeclaredFields()) {
                assertNotEquals("legacy Effect leaked into " + type.getSimpleName(),
                        MarketEventDefinition.Effect.class, field.getType());
            }
        }
    }

    private static boolean hasFieldOfType(Class<?> owner, Class<?> fieldType) {
        for (Field field : owner.getDeclaredFields()) {
            if (fieldType.isAssignableFrom(field.getType())) return true;
        }
        return false;
    }
}
