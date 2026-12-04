package StockMainAction.model;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.agent.ActorIdentityResolver;
import StockMainAction.model.agent.ImportantActorRegistry;
import StockMainAction.model.agent.NamedAgentAdapter;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.game.GameMode;
import StockMainAction.model.testing.CareerModelTestAccess;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.Test;

/** Focused acceptance evidence for the one-use Career owner-bootstrap boundary. */
public class CareerOwnerBootstrapValidationAcceptanceTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-13T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void bootstrapPublishesAnImmutableOwnerMapAndRevokesItsPermit() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(8_401L, CLOCK)) {
            OrderBook book = CareerModelTestAccess.orderBook(model);
            @SuppressWarnings("unchecked")
            Map<Object, Object> owners = (Map<Object, Object>) readField(
                    book, "careerFillOwners", Map.class);

            assertNotNull(owners);
            assertFalse(owners.isEmpty());
            assertNull(readField(model, "careerOwnerBootstrapPermit",
                    CareerOwnerBootstrapPermit.class));
            try {
                owners.clear();
                fail("Career owner map must be immutable after bootstrap");
            } catch (UnsupportedOperationException expected) {
                // The complete validated map is published as an immutable value.
            }
        }
    }

    @Test
    public void wrongModelBookAndThreadAttemptsConsumeThePermit() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(8_402L, CLOCK);
                StockMarketModel other = StockMarketModel.createCareerSession(8_403L, CLOCK)) {
            OrderBook book = CareerModelTestAccess.orderBook(model);
            OrderBook otherBook = CareerModelTestAccess.orderBook(other);

            CareerOwnerBootstrapPermit wrongModelPermit = permit(model, null);
            expectIllegalStateContaining("bound to another model",
                    () -> wrongModelPermit.consumeFor(other, book));
            expectIllegalStateContaining("inactive or used",
                    () -> wrongModelPermit.consumeFor(model, book));

            CareerOwnerBootstrapPermit wrongBookPermit = permit(model, null);
            expectIllegalStateContaining("bound to another model",
                    () -> wrongBookPermit.consumeFor(model, otherBook));
            expectIllegalStateContaining("inactive or used",
                    () -> wrongBookPermit.consumeFor(model, book));

            CareerOwnerBootstrapPermit wrongThreadPermit = permit(model, null);
            ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
                Thread thread = new Thread(task, "career-owner-bootstrap-wrong-thread");
                thread.setDaemon(true);
                return thread;
            });
            try {
                try {
                    worker.submit(() -> wrongThreadPermit.consumeFor(model, book))
                            .get(5, TimeUnit.SECONDS);
                    fail("permit must reject consumption from another thread");
                } catch (ExecutionException expected) {
                    assertTrue(expected.getCause() instanceof IllegalStateException);
                    assertTrue(expected.getCause().getMessage().contains("another thread"));
                }
                expectIllegalStateContaining("inactive or used",
                        () -> wrongThreadPermit.consumeFor(model, book));
            } finally {
                worker.shutdownNow();
            }
        }
    }

    @Test
    public void inactiveBootstrapStateRejectsAndConsumesThePermit() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(8_404L, CLOCK)) {
            CareerOwnerBootstrapPermit permit = permit(model, null);
            OrderBook book = CareerModelTestAccess.orderBook(model);
            Field modelPermitField = field(StockMarketModel.class,
                    "careerOwnerBootstrapPermit");
            Object originalPermit = modelPermitField.get(model);

            modelPermitField.set(model, permit);
            try {
                expectIllegalStateContaining("outside its model bootstrap boundary",
                        () -> permit.consumeFor(model, book));
                expectIllegalStateContaining("inactive or used",
                        () -> permit.consumeFor(model, book));
            } finally {
                permit.revoke();
                modelPermitField.set(model, originalPermit);
            }
        }
    }

    @Test
    public void failedOwnerValidationDoesNotPublishAPartialMap() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(8_405L, CLOCK)) {
            OrderBook book = CareerModelTestAccess.orderBook(model);
            Field ownersField = field(OrderBook.class, "careerFillOwners");
            Field bootstrapStateField = field(StockMarketModel.class, "bootstrapState");
            Field modelPermitField = field(StockMarketModel.class,
                    "careerOwnerBootstrapPermit");

            Object originalOwners = ownersField.get(book);
            Object originalBootstrapState = bootstrapStateField.get(model);
            Object originalPermit = modelPermitField.get(model);
            List<NamedAgentAdapter> actors = namedActors(model);
            CareerOwnerBootstrapPermit permit = permit(
                    model, actors.subList(0, actors.size() - 1));
            Object inProgress = enumConstant(bootstrapStateField.getType(), "IN_PROGRESS");

            ownersField.set(book, null);
            bootstrapStateField.set(model, inProgress);
            modelPermitField.set(model, permit);
            try {
                expectIllegalStateContaining("inventory is incomplete",
                        () -> book.bindCareerFillOwnersFromBootstrap(permit));
                assertNull("failed validation must not publish a partial owner map",
                        ownersField.get(book));

                expectIllegalStateContaining("inactive or used",
                        () -> book.bindCareerFillOwnersFromBootstrap(permit));
                assertNull(ownersField.get(book));
            } finally {
                permit.revoke();
                modelPermitField.set(model, originalPermit);
                bootstrapStateField.set(model, originalBootstrapState);
                ownersField.set(book, originalOwners);
            }
        }
    }

    @Test
    public void legacyAndSandboxValidationEntrypointsKeepTheirCompatibility() throws Exception {
        try (StockMarketModel career = StockMarketModel.createCareerSession(8_406L, CLOCK);
                StockMarketModel legacy = new StockMarketModel(8_407L, CLOCK);
                StockMarketModel sandbox = StockMarketModel.createNewsSandboxSession(
                        8_408L, CLOCK, GameMode.SANDBOX)) {
            OrderBook careerBook = CareerModelTestAccess.orderBook(career);
            OrderBook legacyBook = CareerModelTestAccess.orderBook(legacy);
            OrderBook sandboxBook = CareerModelTestAccess.orderBook(sandbox);
            StockMarketModel.CareerOrderBookOwnerInventory inventory = ownerInventory(career);

            careerBook.validateCareerFillOwners();
            IllegalStateException careerLegacyRoute = expectIllegalState(
                    () -> careerBook.validateCareerFillOwners(inventory));
            assertTrue(careerLegacyRoute.getMessage().contains("bootstrap permit"));

            legacyBook.validateCareerFillOwners();
            legacyBook.validateCareerFillOwners(null);
            sandboxBook.validateCareerFillOwners();
            sandboxBook.validateCareerFillOwners(null);
        }
    }

    private static CareerOwnerBootstrapPermit permit(
            StockMarketModel model, List<NamedAgentAdapter> actorOverride) throws Exception {
        List<NamedAgentAdapter> actors = actorOverride == null
                ? namedActors(model) : actorOverride;
        return new CareerOwnerBootstrapPermit(
                model,
                CareerModelTestAccess.orderBook(model),
                ownerInventory(model),
                readField(model, "importantActorRegistry", ImportantActorRegistry.class),
                actors,
                readField(model, "actorIdentityResolver", ActorIdentityResolver.class));
    }

    private static StockMarketModel.CareerOrderBookOwnerInventory ownerInventory(
            StockMarketModel model) throws Exception {
        return new StockMarketModel.CareerOrderBookOwnerInventory(
                readField(model, "userInvestor", PersonalAI.class),
                readField(model, "mainForce", MainForceStrategyWithOrderBook.class),
                readList(model, "marketMakers"),
                readList(model, "noiseTraders"),
                readList(model, "institutionalInvestors"),
                readList(model, "retailInvestors"));
    }

    private static List<NamedAgentAdapter> namedActors(StockMarketModel model) throws Exception {
        return readList(model, "namedActorAdapters");
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> readList(StockMarketModel model, String name) throws Exception {
        return (List<T>) readField(model, name, List.class);
    }

    private static <T> T readField(Object target, String name, Class<T> type) throws Exception {
        return type.cast(field(target.getClass(), name).get(target));
    }

    private static Field field(Class<?> owner, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static Object enumConstant(Class<?> type, String name) {
        for (Object constant : type.getEnumConstants()) {
            if (name.equals(constant.toString())) return constant;
        }
        throw new AssertionError("Missing enum constant " + name);
    }

    private static IllegalStateException expectIllegalState(Runnable action) {
        try {
            action.run();
            fail("expected IllegalStateException");
            return null;
        } catch (IllegalStateException expected) {
            return expected;
        }
    }

    private static void expectIllegalStateContaining(String message, Runnable action) {
        IllegalStateException failure = expectIllegalState(action);
        assertTrue("expected message to contain '" + message + "' but got '"
                        + failure.getMessage() + "'",
                failure.getMessage().contains(message));
    }
}
