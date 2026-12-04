package StockMainAction.persistence.candidate.windows;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

/**
 * Explicitly invoked scratch-only Windows byte backend candidate.
 * This class is intentionally not connected to any Career or repository path.
 */
public final class CareerWindowsByteBackendCandidate {
    static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;

    public enum Outcome {
        NOT_REPLACED,
        COMMIT_UNKNOWN
    }

    public record Result(Outcome outcome, String code) {
        public Result {
            if (outcome == null || code == null || code.isBlank()) {
                throw new IllegalArgumentException("Candidate result fields are required.");
            }
        }
    }

    private CareerWindowsByteBackendCandidate() {
    }

    /**
     * Run only with the explicit --run-scratch-probe switch. The payload is a
     * fixed diagnostic byte sequence, not a Career save or user-provided file.
     */
    public static void main(String[] args) {
        if (args.length != 1 || !"--run-scratch-probe".equals(args[0])) {
            System.out.println("Scratch harness is opt-in: pass --run-scratch-probe.");
            return;
        }
        byte[] payload = "E3C3 isolated scratch replacement probe\n"
                .getBytes(StandardCharsets.UTF_8);
        Result result = runScratchReplacementProbe(
                Path.of(System.getProperty("user.dir")), payload);
        System.out.println(result.outcome() + ":" + result.code());
    }

    static Result runScratchReplacementProbe(Path workspaceRoot, byte[] encodedBytes) {
        if (workspaceRoot == null || encodedBytes == null) {
            return notReplaced("INVALID_INPUT");
        }
        if (!System.getProperty("os.name", "").startsWith("Windows")) {
            return notReplaced("WINDOWS_ONLY");
        }
        if (encodedBytes.length > MAX_ENCODED_BYTES) {
            return notReplaced("ENCODED_LIMIT_EXCEEDED");
        }

        try {
            Path currentDirectory = workspaceRoot.toAbsolutePath().normalize();
            Path projectRoot = findWorkspaceRoot(currentDirectory);
            if (projectRoot == null) {
                return notReplaced("WORKSPACE_ROOT_NOT_FOUND");
            }
            return CareerWindowsNativeByteBridge.replaceScratchTarget(projectRoot, encodedBytes);
        } catch (RuntimeException | LinkageError failure) {
            return notReplaced("WORKSPACE_PREFLIGHT_FAILED");
        }
    }

    private static Path findWorkspaceRoot(Path start) {
        // Project markers locate a diagnostic root only. They are not a trusted
        // workspace authorization or a safe basis for any write operation.
        for (Path current = start; current != null; current = current.getParent()) {
            if (Files.isRegularFile(current.resolve("StockMainAction/pom.xml"), LinkOption.NOFOLLOW_LINKS)
                    && Files.isRegularFile(current.resolve("docs/architecture/adr-career-persistence-e3a.md"),
                            LinkOption.NOFOLLOW_LINKS)) {
                return current;
            }
            if ("StockMainAction".equals(String.valueOf(current.getFileName()))
                    && current.getParent() != null
                    && Files.isRegularFile(current.resolve("pom.xml"), LinkOption.NOFOLLOW_LINKS)
                    && Files.isRegularFile(current.getParent().resolve(
                            "docs/architecture/adr-career-persistence-e3a.md"), LinkOption.NOFOLLOW_LINKS)) {
                return current.getParent();
            }
        }
        return null;
    }

    private static Result notReplaced(String code) {
        return new Result(Outcome.NOT_REPLACED, code);
    }

}
