package StockMainAction.model.game.news;

import java.util.List;

final class NewsDeliveryFixture {
    private NewsDeliveryFixture() { }

    static NewsItem news(String id, String claim, NewsItem.StatementType statementType, long authoredTick) {
        return new NewsItem(id, "fixture source", claim, statementType, authoredTick);
    }

    static NewsDeliveryPlan plan(NewsRecipientId recipient, NewsItem news,
            long deliverAtTick, long sequence) {
        return new NewsDeliveryPlan(recipient, news, deliverAtTick, sequence);
    }

    static NewsDeliveryContract contract(NewsDeliveryPlan... plans) {
        return new NewsDeliveryContract(List.of(plans));
    }
}
