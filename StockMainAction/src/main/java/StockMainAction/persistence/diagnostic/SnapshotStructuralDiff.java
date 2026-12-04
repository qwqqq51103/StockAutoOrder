package StockMainAction.persistence.diagnostic;

import java.lang.reflect.Array;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;

/**
 * Bounded, side-effect-free structural comparison for persistence diagnostics.
 *
 * <p>This class is deliberately not part of the gameplay or UI contract.  It
 * compares immutable snapshot graphs only and is used behind an explicit
 * diagnostic switch when a fail-closed restore mismatch needs an actionable
 * first-difference report.</p>
 */
public final class SnapshotStructuralDiff {
    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_RENDERED_VALUE_LENGTH = 240;

    private SnapshotStructuralDiff() {
    }

    public static List<Difference> compare(Object source, Object recaptured) {
        return compare(source, recaptured, DEFAULT_LIMIT);
    }

    public static List<Difference> compare(Object source, Object recaptured, int limit) {
        if (limit <= 0) return List.of();
        List<Difference> differences = new ArrayList<>();
        compareValue("$", source, recaptured, differences, limit);
        return List.copyOf(differences);
    }

    public static String format(List<Difference> differences) {
        if (differences == null || differences.isEmpty()) return "none";
        StringJoiner result = new StringJoiner("; ");
        for (Difference difference : differences) {
            result.add(difference.category().name()
                    + " path=" + difference.path()
                    + " source=" + difference.sourceValue()
                    + " recaptured=" + difference.recapturedValue());
        }
        return result.toString();
    }

    public record Difference(
            String path,
            String sourceValue,
            String recapturedValue,
            Category category) {
        public Difference {
            Objects.requireNonNull(path, "path");
            Objects.requireNonNull(sourceValue, "sourceValue");
            Objects.requireNonNull(recapturedValue, "recapturedValue");
            Objects.requireNonNull(category, "category");
        }
    }

    public enum Category {
        MISSING,
        EXTRA,
        DIFFERENT_VALUE,
        DIFFERENT_ORDER,
        TYPE_MISMATCH,
        ACCESS_FAILURE
    }

    private static void compareValue(String path, Object source, Object recaptured,
            List<Difference> differences, int limit) {
        if (differences.size() >= limit) return;
        if (source == recaptured) return;
        if (source == null) {
            add(differences, path, source, recaptured, Category.EXTRA, limit);
            return;
        }
        if (recaptured == null) {
            add(differences, path, source, recaptured, Category.MISSING, limit);
            return;
        }
        if (!source.getClass().equals(recaptured.getClass())) {
            add(differences, path, source, recaptured, Category.TYPE_MISMATCH, limit);
            return;
        }

        if (source.getClass().isRecord()) {
            compareRecord(path, source, recaptured, differences, limit);
        } else if (source instanceof List<?> sourceList
                && recaptured instanceof List<?> recapturedList) {
            compareList(path, sourceList, recapturedList, differences, limit);
        } else if (source instanceof Map<?, ?> sourceMap
                && recaptured instanceof Map<?, ?> recapturedMap) {
            compareMap(path, sourceMap, recapturedMap, differences, limit);
        } else if (source.getClass().isArray()) {
            compareArray(path, source, recaptured, differences, limit);
        } else if (!Objects.equals(source, recaptured)) {
            add(differences, path, source, recaptured, Category.DIFFERENT_VALUE, limit);
        }
    }

    private static void compareRecord(String path, Object source, Object recaptured,
            List<Difference> differences, int limit) {
        RecordComponent[] components = source.getClass().getRecordComponents();
        for (RecordComponent component : components) {
            if (differences.size() >= limit) return;
            try {
                Object left = component.getAccessor().invoke(source);
                Object right = component.getAccessor().invoke(recaptured);
                compareValue(path + "." + component.getName(), left, right,
                        differences, limit);
            } catch (IllegalAccessException | InvocationTargetException exception) {
                add(differences, path + "." + component.getName(), source, recaptured,
                        Category.ACCESS_FAILURE, limit);
            }
        }
    }

    private static void compareList(String path, List<?> source, List<?> recaptured,
            List<Difference> differences, int limit) {
        if (source.size() == recaptured.size() && !source.equals(recaptured)
                && sameMultiset(source, recaptured)) {
            add(differences, path, source, recaptured, Category.DIFFERENT_ORDER, limit);
            return;
        }
        int common = Math.min(source.size(), recaptured.size());
        for (int index = 0; index < common && differences.size() < limit; index++) {
            compareValue(path + "[" + index + "]", source.get(index), recaptured.get(index),
                    differences, limit);
        }
        for (int index = common; index < source.size() && differences.size() < limit; index++) {
            add(differences, path + "[" + index + "]", source.get(index), "<missing>",
                    Category.MISSING, limit);
        }
        for (int index = common; index < recaptured.size() && differences.size() < limit; index++) {
            add(differences, path + "[" + index + "]", "<missing>", recaptured.get(index),
                    Category.EXTRA, limit);
        }
    }

    private static void compareMap(String path, Map<?, ?> source, Map<?, ?> recaptured,
            List<Difference> differences, int limit) {
        List<?> sourceKeys = new ArrayList<>(source.keySet());
        List<?> recapturedKeys = new ArrayList<>(recaptured.keySet());
        if (sourceKeys.size() == recapturedKeys.size()
                && new HashSet<>(sourceKeys).equals(new HashSet<>(recapturedKeys))
                && !sourceKeys.equals(recapturedKeys)) {
            add(differences, path + ".<keys>", sourceKeys, recapturedKeys,
                    Category.DIFFERENT_ORDER, limit);
        }

        Set<Object> keys = new HashSet<>();
        keys.addAll(source.keySet());
        keys.addAll(recaptured.keySet());
        List<Object> orderedKeys = new ArrayList<>(keys);
        orderedKeys.sort(Comparator.comparing(String::valueOf));
        for (Object key : orderedKeys) {
            if (differences.size() >= limit) return;
            boolean sourceHas = source.containsKey(key);
            boolean recapturedHas = recaptured.containsKey(key);
            String keyPath = path + "[" + render(key) + "]";
            if (!sourceHas) {
                add(differences, keyPath, "<missing>", recaptured.get(key),
                        Category.EXTRA, limit);
            } else if (!recapturedHas) {
                add(differences, keyPath, source.get(key), "<missing>",
                        Category.MISSING, limit);
            } else {
                compareValue(keyPath, source.get(key), recaptured.get(key), differences, limit);
            }
        }
    }

    private static void compareArray(String path, Object source, Object recaptured,
            List<Difference> differences, int limit) {
        int sourceLength = Array.getLength(source);
        int recapturedLength = Array.getLength(recaptured);
        int common = Math.min(sourceLength, recapturedLength);
        for (int index = 0; index < common && differences.size() < limit; index++) {
            compareValue(path + "[" + index + "]", Array.get(source, index),
                    Array.get(recaptured, index), differences, limit);
        }
        for (int index = common; index < sourceLength && differences.size() < limit; index++) {
            add(differences, path + "[" + index + "]", Array.get(source, index), "<missing>",
                    Category.MISSING, limit);
        }
        for (int index = common; index < recapturedLength && differences.size() < limit; index++) {
            add(differences, path + "[" + index + "]", "<missing>", Array.get(recaptured, index),
                    Category.EXTRA, limit);
        }
    }

    private static boolean sameMultiset(List<?> source, List<?> recaptured) {
        Map<Object, Integer> counts = new HashMap<>();
        source.forEach(value -> counts.merge(value, 1, Integer::sum));
        recaptured.forEach(value -> counts.merge(value, -1, Integer::sum));
        return counts.values().stream().allMatch(value -> value == 0);
    }

    private static void add(List<Difference> differences, String path,
            Object source, Object recaptured, Category category, int limit) {
        if (differences.size() < limit) {
            differences.add(new Difference(path, render(source), render(recaptured), category));
        }
    }

    private static String render(Object value) {
        if (value == null) return "<null>";
        String rendered;
        try {
            rendered = String.valueOf(value);
        } catch (RuntimeException exception) {
            rendered = "<unrenderable:" + value.getClass().getSimpleName() + ">";
        }
        if (rendered.length() <= MAX_RENDERED_VALUE_LENGTH) return rendered;
        return rendered.substring(0, MAX_RENDERED_VALUE_LENGTH) + "…";
    }
}
