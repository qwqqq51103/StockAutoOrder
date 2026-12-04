package StockMainAction.application.formal;

import StockMainAction.persistence.repository.SaveId;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Bounded, deterministic mapping from a player-facing name to a save slot. */
public final class SaveNameSupport {
    public static final int MAX_DISPLAY_NAME_LENGTH = 80;

    private SaveNameSupport() { }

    public static String normalize(String value) {
        if (value == null) throw new IllegalArgumentException("請輸入存檔名稱");
        String normalized = value.strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException("請輸入存檔名稱");
        if (normalized.codePointCount(0, normalized.length()) > MAX_DISPLAY_NAME_LENGTH
                || normalized.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("存檔名稱過長或包含無效字元");
        }
        return normalized;
    }

    /**
     * Keeps simple legacy names readable on disk and hashes only names which
     * cannot be represented by the bounded ASCII SaveId vocabulary.
     */
    public static SaveId toSaveId(String displayName) {
        String normalized = normalize(displayName);
        try {
            return SaveId.of(normalized);
        } catch (IllegalArgumentException ignored) {
            try {
                byte[] digest = MessageDigest.getInstance("SHA-256")
                        .digest(normalized.getBytes(StandardCharsets.UTF_8));
                String token = "slot-" + HexFormat.of().formatHex(digest, 0, 12);
                return SaveId.of(token);
            } catch (NoSuchAlgorithmException exception) {
                throw new IllegalStateException("SHA-256 is unavailable", exception);
            }
        }
    }
}
