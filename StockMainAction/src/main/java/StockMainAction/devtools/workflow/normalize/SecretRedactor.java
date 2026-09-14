package StockMainAction.devtools.workflow.normalize;

import java.util.regex.Pattern;

public final class SecretRedactor {
    private static final String CREDENTIAL_KEY =
            "[A-Za-z0-9_.-]*(?:token|password|secret|credential|api(?:[_\\s-]?key)|private(?:[_\\s-]?key))"
                    + "[A-Za-z0-9_.-]*";
    private static final String CLI_CREDENTIAL_KEY =
            "[A-Za-z0-9_.-]*(?:token|password|secret|credential|api(?:[_-]?key)|private(?:[_-]?key))"
                    + "[A-Za-z0-9_.-]*";
    private static final Pattern PEM = Pattern.compile(
            "(?is)-----BEGIN [^-\\r\\n]*PRIVATE KEY-----.*?-----END [^-\\r\\n]*PRIVATE KEY-----");
    private static final Pattern QUOTED_ASSIGNMENT = Pattern.compile(
            "(?i)([\"'])(" + CREDENTIAL_KEY + ")"
                    + "\\1(\\s*:\\s*)(\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|[^\\s,;}]+)");
    private static final Pattern ASSIGNMENT = Pattern.compile(
            "(?i)(?<![A-Za-z0-9_.-])(" + CREDENTIAL_KEY + ")"
                    + "(?![A-Za-z0-9_.-])"
                    + "(\\s*[:=]\\s*)(?:\"[^\"]*\"|'[^']*'|[^\\s,;]+)");
    private static final Pattern CLI_ASSIGNMENT = Pattern.compile(
            "(?i)(--(?:" + CLI_CREDENTIAL_KEY + "))"
                    + "(\\s+)(\"[^\"]*\"|'[^']*'|[^\\s]+)");
    private static final Pattern BEARER = Pattern.compile("(?i)bearer\\s+[A-Za-z0-9._~+/=-]+");

    private SecretRedactor() { }

    public static String redact(String text) {
        if (text == null || text.isEmpty()) return "";
        String pem = PEM.matcher(text).replaceAll("[REDACTED_PRIVATE_KEY]");
        String quoted = QUOTED_ASSIGNMENT.matcher(pem).replaceAll("$1$2$1$3[REDACTED]");
        String cli = CLI_ASSIGNMENT.matcher(quoted).replaceAll("$1$2[REDACTED]");
        String assignments = ASSIGNMENT.matcher(cli).replaceAll("$1$2[REDACTED]");
        return BEARER.matcher(assignments).replaceAll("Bearer [REDACTED]");
    }
}
