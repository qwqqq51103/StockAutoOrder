package StockMainAction.model.testing;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.BlackSharkRuntimeMode;
import StockMainAction.model.MainForceStrategyWithOrderBook;
import StockMainAction.model.NoiseTraderAI;
import StockMainAction.model.PersonalAI;
import StockMainAction.model.RetailInvestorAI;
import StockMainAction.model.InstitutionalTraderAI;
import StockMainAction.model.MarketBehavior;
import StockMainAction.model.MarketAnalyzer;
import StockMainAction.model.NoiseTradingConfig;
import StockMainAction.model.StockMarketModel.NoiseAdaptiveConfig;
import StockMainAction.model.StockMarketModel.RetailStrategyConfig;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.Stock;
import StockMainAction.model.core.Trader;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.core.TransactionJournal;
import StockMainAction.model.random.DeterministicRandomRegistry;
import StockMainAction.model.random.RngSnapshot;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/** Test-only fixture access; does not add a production owner or diagnostic API. */
public final class CareerModelTestAccess {
    private CareerModelTestAccess() { }

    public static List<Trader> allTraders(StockMarketModel model) {
        List<Trader> actors = new ArrayList<>();
        actors.add(read(model, "mainForce", MainForceStrategyWithOrderBook.class));
        actors.add(read(model, "userInvestor", PersonalAI.class));
        actors.addAll(CareerModelTestAccess.<Trader>readList(model, "marketMakers"));
        actors.addAll(CareerModelTestAccess.<Trader>readList(model, "noiseTraders"));
        actors.addAll(CareerModelTestAccess.<Trader>readList(model, "retailInvestors"));
        actors.addAll(CareerModelTestAccess.<Trader>readList(model, "institutionalInvestors"));
        return List.copyOf(actors);
    }

    public static OrderBook orderBook(StockMarketModel model) {
        return read(model, "orderBook", OrderBook.class);
    }

    public static Stock stock(StockMarketModel model) {
        return read(model, "stock", Stock.class);
    }

    public static List<Transaction> transactionHistory(StockMarketModel model) {
        return read(model, "transactionJournal", TransactionJournal.class).all();
    }

    public static MarketAnalyzer marketAnalyzer(StockMarketModel model) {
        return read(model, "marketAnalyzer", MarketAnalyzer.class);
    }

    public static PersonalAI userInvestor(StockMarketModel model) {
        return read(model, "userInvestor", PersonalAI.class);
    }

    public static NoiseAdaptiveConfig noiseAdaptiveConfig(StockMarketModel model) {
        return read(model, "noiseAdaptiveConfig", NoiseAdaptiveConfig.class);
    }

    public static NoiseTradingConfig noiseTradingConfig(StockMarketModel model) {
        return read(model, "noiseTradingConfig", NoiseTradingConfig.class);
    }

    public static RetailStrategyConfig retailStrategyConfig(StockMarketModel model) {
        return read(model, "retailStrategyConfig", RetailStrategyConfig.class);
    }

    public static BlackSharkRuntimeMode blackSharkRuntimeMode(StockMarketModel model) {
        return read(model, "blackSharkRuntimeMode", BlackSharkRuntimeMode.class);
    }

    public static RngSnapshot rngSnapshot(StockMarketModel model) {
        Object lifecycleLock = read(model, "simulationLifecycleLock", Object.class);
        synchronized (lifecycleLock) {
            return read(model, "rngRegistry", DeterministicRandomRegistry.class)
                    .captureAllRngStates();
        }
    }

    public static NoiseTraderAI noiseTrader(StockMarketModel model, int index) {
        return CareerModelTestAccess.<NoiseTraderAI>readList(model, "noiseTraders").get(index);
    }

    public static MarketBehavior marketMaker(StockMarketModel model, int index) {
        return CareerModelTestAccess.<MarketBehavior>readList(model, "marketMakers").get(index);
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> readList(StockMarketModel model, String fieldName) {
        return (List<T>) read(model, fieldName, List.class);
    }

    private static <T> T read(StockMarketModel model, String fieldName, Class<T> fieldType) {
        try {
            Field field = StockMarketModel.class.getDeclaredField(fieldName);
            if (!fieldType.isAssignableFrom(field.getType())) {
                throw new AssertionError("Unexpected field type for " + fieldName);
            }
            field.setAccessible(true);
            return fieldType.cast(field.get(model));
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Unable to read Career test fixture field " + fieldName, failure);
        }
    }
}
