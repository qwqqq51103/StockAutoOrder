package StockMainAction.model.game;

import java.util.*;
import static StockMainAction.model.game.MarketEventDefinition.*;

/** 24 fictional game scenarios with independent per-role defaults and optional reversal phases. */
public final class MarketEventCatalog {
    private MarketEventCatalog() { }
    public static List<MarketEventDefinition> defaults() {
        return List.of(
            event("earnings_miss", "財報不如預期", "獲利落空，各類持股者減碼；沒有股票的帳戶不會憑空放空。", 100, -0.85, -0.9, -0.5, -0.9),
            event("earnings_beat", "財報超乎預期", "買盤重新評價，主力與散戶增加建倉意願。", 100, 0.8, 0.75, 0.4, 0.8),
            event("guidance_cut", "下修營運展望", "主力提早收縮部位，散戶跟隨消息減碼。", 150, -0.9, -0.55, -0.4, -0.65),
            event("guidance_raise", "上修成長展望", "中期成長預期改善，主力偏向累積籌碼。", 150, 0.9, 0.45, 0.35, 0.65),
            event("dividend_raise", "提高股利配發", "收益型買盤進場，噪音反應較小。", 100, 0.55, 0.2, 0.2, 0.65),
            event("dividend_cut", "股利縮水", "收益預期落空，散戶失望賣出。", 100, -0.45, -0.45, -0.25, -0.8),
            event("big_contract", "取得大型訂單", "新訂單帶來追價與補庫存需求。", 110, 0.75, 0.7, 0.35, 0.75),
            event("order_cancel", "大客戶取消訂單", "營收能見度下降，各類買盤轉趨保守。", 110, -0.8, -0.65, -0.45, -0.75),
            event("supply_recovery", "供應鏈恢復", "供貨障礙解除，交易熱度回升。", 100, 0.6, 0.45, 0.3, 0.55),
            event("factory_outage", "工廠突發停工", "供給中斷消息造成短線集體賣壓。", 90, -0.75, -0.95, -0.65, -0.85),
            event("rate_hike", "升息超乎預期", "風險偏好下降，主力和散戶降低曝險。", 140, -0.7, -0.55, -0.35, -0.7),
            event("rate_cut", "降息利多", "資金成本下降，增加風險部位的意願。", 140, 0.65, 0.6, 0.35, 0.7),
            event("foreign_buy", "外資連續買超", "遊戲中的外資訊號吸引追隨，主力同步累積。", 120, 0.8, 0.55, 0.4, 0.75),
            event("foreign_sell", "外資連續賣超", "持續流出消息令主力與散戶減碼。", 120, -0.8, -0.6, -0.4, -0.75),
            event("index_inclusion", "納入重要指數", "被動買盤預期提高，做市商偏向補充庫存。", 110, 0.7, 0.5, 0.55, 0.65),
            event("index_removal", "遭重要指數剔除", "被動賣壓預期升高，委託方向偏空。", 110, -0.7, -0.5, -0.55, -0.65),
            reversal("pump_distribution", "拉高出貨", "前段主力拉抬、散戶追價；後段主力反手賣出，散戶仍可能接盤。", 160, 45,
                    new double[]{0.95,0.6,0.25,0.7}, new double[]{-1,0.25,-0.4,0.4}),
            reversal("shakeout_accumulate", "洗盤吸籌", "前段主力壓低、散戶恐慌；後段主力回補，其他角色反應較慢。", 160, 45,
                    new double[]{-0.7,-0.6,-0.3,-0.8}, new double[]{0.95,-0.2,0.25,-0.35}),
            reversal("rumor_denied", "利多傳聞遭澄清", "消息先吸引追價，澄清後轉為失望賣壓。", 130, 40,
                    new double[]{0.35,0.95,0.25,0.85}, new double[]{-0.75,-0.95,-0.45,-0.85}),
            reversal("panic_rebound", "恐慌後逢低承接", "先出現拋售，後由主力與做市商承接；散戶仍較謹慎。", 140, 50,
                    new double[]{-0.3,-1,-0.5,-0.95}, new double[]{0.85,0.3,0.6,-0.15}),
            special("liquidity_drought", "流動性急縮", "各方降低交易量，做市商縮量並拉寬雙邊價差。", 100, 0, 0.35, 0.35, 0.05, 2.8),
            special("liquidity_return", "流動性回流", "買賣雙方都更活躍，做市商增加深度並縮小價差。", 100, 0, 1.5, 1.8, 0.5, 0.65),
            reversal("bull_trap", "突破失敗誘多", "前段追突破，後段買盤退潮轉賣；不是保證價格突破。", 120, 35,
                    new double[]{0.6,0.9,0.25,0.85}, new double[]{-0.85,-0.8,-0.35,-0.6}),
            reversal("bear_trap", "跌破後軋空反彈", "模擬賣壓退潮與回補需求；所有帳戶仍不得裸空。", 120, 35,
                    new double[]{-0.6,-0.85,-0.25,-0.75}, new double[]{0.9,0.85,0.4,0.65})
        );
    }
    private static MarketEventDefinition event(String id, String title, String text, int duration,
            double main, double noise, double maker, double retail) {
        Map<Role, Impact> phase = phase(new double[]{main,noise,maker,retail});
        return new MarketEventDefinition(id,title,text,true,10,duration,100,phase,phase);
    }
    private static MarketEventDefinition reversal(String id,String title,String text,int duration,int turn,double[] a,double[] b) {
        return new MarketEventDefinition(id,title,text,true,8,duration,turn,phase(a),phase(b));
    }
    private static MarketEventDefinition special(String id,String title,String text,int duration,double bias,
            double activity,double volume,double aggression,double spread) {
        EnumMap<Role, Impact> map = new EnumMap<>(Role.class);
        for (Role role : Role.values()) map.put(role,new Impact(1,bias,activity,volume,aggression,role==Role.MARKET_MAKER?spread:1));
        return new MarketEventDefinition(id,title,text,true,8,duration,100,map,map);
    }
    private static Map<Role, Impact> phase(double[] directions) {
        EnumMap<Role, Impact> map = new EnumMap<>(Role.class);
        double main = directions[0], noise = directions[1], retail = directions[3];
        double[] expanded = {main, noise, directions[2], retail,
                clamp(.85 * main + .15 * retail),
                clamp(.55 * main + .45 * retail),
                clamp(.55 * noise + .45 * main)};
        for (Role role : Role.values()) {
            double d = expanded[role.ordinal()];
            map.put(role,new Impact(1,d,1 + Math.abs(d)*0.6,1 + Math.abs(d)*0.8,
                    0.25 + Math.abs(d)*0.6,role==Role.MARKET_MAKER?1+Math.abs(d)*0.4:1));
        }
        return map;
    }
    private static double clamp(double value) { return Math.max(-1, Math.min(1, value)); }
}
