package StockMainAction.model.game;

import java.util.*;
import static StockMainAction.model.game.MarketEventDefinition.*;

public final class ScenarioEventEngine {
    private final Random random;
    private final LinkedHashMap<String, MarketEventDefinition> definitions = new LinkedHashMap<>();
    private final Deque<String> history = new ArrayDeque<>();
    private boolean automatic = true;
    private int intervalTicks = 120;
    private int lastStart = -120;
    private long sequence;
    private Frame active;
    private String requested;
    private boolean cancelRequested;

    public ScenarioEventEngine(long seed) {
        this.random = new Random(seed ^ 0x5DEECE66DL);
        MarketEventCatalog.defaults().forEach(d -> definitions.put(d.id(), d));
    }

    public synchronized List<MarketEventDefinition> definitions() { return List.copyOf(definitions.values()); }
    public synchronized void update(MarketEventDefinition definition) {
        if (!definitions.containsKey(definition.id())) throw new IllegalArgumentException("不存在的事件");
        definitions.put(definition.id(), definition);
    }
    public synchronized void reset(String id) {
        update(MarketEventCatalog.defaults().stream().filter(d -> d.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("不存在的事件")));
    }
    public synchronized boolean automatic() { return automatic; }
    public synchronized int intervalTicks() { return intervalTicks; }
    public synchronized void configureAutomation(boolean enabled, int interval) {
        if (interval < 10 || interval > 7200) throw new IllegalArgumentException("事件間隔必須為 10～7200 ticks");
        automatic = enabled; intervalTicks = interval;
    }
    public synchronized void request(String id) {
        if (!definitions.containsKey(id)) throw new IllegalArgumentException("不存在的事件");
        requested = id; cancelRequested = false;
    }
    public synchronized void cancel() { cancelRequested = true; requested = null; }
    public synchronized Frame frame() { return active; }
    public synchronized List<String> history() { return List.copyOf(history); }
    public synchronized String status() {
        if (cancelRequested) return "等待下一 tick 結束事件";
        if (requested != null) return "等待下一 tick 觸發：" + definitions.get(requested).title();
        return active == null ? "尚無作用中的事件" : active.description();
    }

    /** Simulation-thread lifecycle. Active settings are immutable until the next activation. */
    public synchronized Frame advance(int tick) {
        if (cancelRequested) {
            if (active != null) log(tick, "手動結束：" + active.definition().title());
            active = null; cancelRequested = false; lastStart = tick;
        }
        if (active != null && tick - active.startTick() >= active.definition().durationTicks()) {
            log(tick, "事件結束：" + active.definition().title()); active = null;
        }
        if (requested != null) {
            if (active != null) log(tick, "事件取代：" + active.definition().title());
            start(definitions.get(requested), tick); requested = null;
        } else if (active == null && automatic && tick >= 45 && tick - lastStart >= intervalTicks) {
            List<MarketEventDefinition> candidates = definitions.values().stream()
                    .filter(d -> d.enabled() && d.weight() > 0).toList();
            int total = candidates.stream().mapToInt(MarketEventDefinition::weight).sum();
            if (total > 0) {
                int roll = random.nextInt(total);
                for (MarketEventDefinition d : candidates) {
                    roll -= d.weight();
                    if (roll < 0) { start(d, tick); break; }
                }
            }
        }
        if (active != null) {
            int previousPhase = active.phase();
            active = new Frame(active.definition(), active.startTick(), tick, active.sequence());
            if (previousPhase != active.phase()) log(tick, "進入後段：" + active.definition().title());
        }
        return active;
    }
    private void start(MarketEventDefinition d, int tick) {
        active = new Frame(d, tick, tick, ++sequence); lastStart = tick;
        log(tick, "觸發：" + d.title() + "；" + d.description());
    }
    private void log(int tick, String message) {
        history.addLast("tick " + tick + "｜" + message);
        while (history.size() > 100) history.removeFirst();
    }

    public record Frame(MarketEventDefinition definition, int startTick, int tick, long sequence) {
        public int phase() {
            return definition.phaseSwitchPercent() < 100
                    && (long)(tick - startTick) * 100 >= (long) definition.durationTicks() * definition.phaseSwitchPercent() ? 2 : 1;
        }
        public Effect effect(Role role, String identity) {
            Impact impact = (phase() == 1 ? definition.firstPhase() : definition.secondPhase()).get(role);
            long hash = Objects.hash(definition.id(), sequence, role.name(), identity);
            hash = (hash ^ (hash >>> 30)) * 0xbf58476d1ce4e5b9L;
            hash = (hash ^ (hash >>> 27)) * 0x94d049bb133111ebL;
            hash ^= hash >>> 31;
            double draw = (hash >>> 11) * 0x1.0p-53;
            return impact.coverage() > draw ? new Effect(definition.title() + "（" + (phase()==1?"前段":"後段") + "）", impact) : Effect.none();
        }
        public String description() {
            return definition.title() + "｜" + (phase()==1?"前段":"後段") + "｜剩餘 "
                    + Math.max(0, definition.durationTicks() - (tick - startTick)) + " ticks";
        }
    }

    public synchronized ScenarioEvent nextEvent(int tick) {
        long before = sequence;
        Frame frame = advance(tick);
        if (frame == null || before == sequence) return null;
        double direction = frame.definition().firstPhase().get(Role.RETAIL).direction();
        return new ScenarioEvent(frame.definition().title(), frame.definition().description(),
                direction > 0 ? Bias.BULLISH : direction < 0 ? Bias.BEARISH : Bias.NEUTRAL);
    }

    public enum Bias {
        BULLISH,
        BEARISH,
        NEUTRAL,
        VOLATILE
    }

    public record ScenarioEvent(String title, String description, Bias bias) {
        public String displayText() {
            return title + "：" + description;
        }
    }
}
