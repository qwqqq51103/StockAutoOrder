package StockMainAction.model.game.news;

/** 消息來源分類；先驗只供 NPC 解讀，不屬於公開投影。 */
public enum NewsSourceClass {
    OFFICIAL_COMPANY_ANNOUNCEMENT("公司正式公告"),
    CREDIBLE_MEDIA_OR_RESEARCH("可信媒體／研究機構"),
    MARKET_RUMOR("市場傳聞"),
    PERSONAL_SPECULATION("個人推測"),
    UNCLASSIFIED("未分類來源");

    private final String displayLabel;

    NewsSourceClass(String displayLabel) {
        this.displayLabel = displayLabel;
    }

    public String displayLabel() {
        return displayLabel;
    }

}
