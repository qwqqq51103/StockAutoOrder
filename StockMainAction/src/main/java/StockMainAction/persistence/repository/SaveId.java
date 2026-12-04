package StockMainAction.persistence.repository;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Bounded, path-safe identifier for one durable save slot.
 *
 * <p>A save identifier is a token, not a caller-controlled {@code Path}.  The
 * repository is therefore able to derive the file name without opening a
 * path-traversal or absolute-path escape.</p>
 */
public record SaveId(String value) {
    public static final int MAX_LENGTH = 64;
    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]*");

    public SaveId {
        value = Objects.requireNonNull(value, "value").strip();
        if (value.isEmpty() || value.length() > MAX_LENGTH
                || !SAFE.matcher(value).matches()
                || value.equals(".") || value.equals("..")
                || value.contains("..")) {
            throw new IllegalArgumentException("invalid save id");
        }
    }

    public static SaveId of(String value) {
        return new SaveId(value);
    }

    public String fileName() {
        return value + ".save.json";
    }
}
