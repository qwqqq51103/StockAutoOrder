package StockMainAction.devtools.workflow.adapter;

import StockMainAction.devtools.workflow.domain.AdapterResult;
import StockMainAction.devtools.workflow.domain.EvidenceRecord;
import StockMainAction.devtools.workflow.domain.RepositoryState;
import StockMainAction.devtools.workflow.domain.SnapshotWarning;

import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

public final class GitInfoAdapter {
    private static final List<String> BRANCH = List.of("rev-parse", "--abbrev-ref", "HEAD");
    private static final List<String> HEAD = List.of("rev-parse", "--short", "HEAD");
    private static final List<String> STATUS = List.of("status", "--porcelain=v1", "-z", "--untracked-files=normal");

    private final GitCommandRunner runner;
    private final Duration timeout;
    private final int maxOutputBytes;
    private final Clock clock;

    public GitInfoAdapter(GitCommandRunner runner, Duration timeout, int maxOutputBytes, Clock clock) {
        this.runner = Objects.requireNonNull(runner, "runner"); this.timeout = Objects.requireNonNull(timeout, "timeout");
        if (maxOutputBytes < 128) throw new IllegalArgumentException("maxOutputBytes too small");
        this.maxOutputBytes = maxOutputBytes; this.clock = Objects.requireNonNull(clock, "clock");
    }

    public AdapterResult<RepositoryState> readRepositoryState(Path projectRoot) {
        Instant observedAt = clock.instant();
        Path root = Objects.requireNonNull(projectRoot, "projectRoot").toAbsolutePath().normalize();
        if (!Files.isDirectory(root)) return unavailable(observedAt, "GIT_ROOT_UNAVAILABLE");
        try {
            GitCommandRunner.GitCommandResult branchResult = runner.run(root, BRANCH, timeout, maxOutputBytes);
            GitCommandRunner.GitCommandResult headResult = runner.run(root, HEAD, timeout, maxOutputBytes);
            GitCommandRunner.GitCommandResult statusResult = runner.run(root, STATUS, timeout, maxOutputBytes);
            if (!successful(branchResult) || !successful(headResult) || !successful(statusResult))
                return unavailable(observedAt, timedOut(branchResult, headResult, statusResult) ? "GIT_TIMEOUT" : "GIT_UNAVAILABLE");
            String branch = decode(branchResult.stdout()).trim();
            String head = decode(headResult.stdout()).trim();
            Counts counts = parsePorcelainV1Z(decode(statusResult.stdout()));
            RepositoryState state = new RepositoryState(branch, head, counts.tracked + counts.untracked > 0,
                    counts.tracked, counts.untracked, counts.tracked + counts.untracked > 0
                    ? AttributionStatus.UNCERTAIN : AttributionStatus.KNOWN, observedAt, "git-cli",
                    RepositoryAvailability.AVAILABLE);
            EvidenceRecord evidence = evidence(observedAt, ParseStatus.PARSED, "Read-only Git repository state observed");
            return new AdapterResult<>(state, List.of(evidence), List.of(), ParseStatus.PARSED);
        } catch (Exception ex) {
            return unavailable(observedAt, "GIT_UNAVAILABLE");
        }
    }

    public static Counts parsePorcelainV1Z(String output) {
        int tracked = 0; int untracked = 0;
        String[] tokens = output.split("\\u0000", -1);
        for (int i = 0; i < tokens.length; i++) {
            String entry = tokens[i];
            if (entry.isEmpty() || entry.length() < 3) continue;
            String code = entry.substring(0, 2);
            if ("??".equals(code)) untracked++;
            else if (!"!!".equals(code)) {
                tracked++;
                if ((code.indexOf('R') >= 0 || code.indexOf('C') >= 0) && i + 1 < tokens.length) i++;
            }
        }
        return new Counts(tracked, untracked);
    }

    public record Counts(int tracked, int untracked) { }

    private static boolean successful(GitCommandRunner.GitCommandResult result) {
        return !result.timedOut() && !result.truncated() && result.exitCode() == 0;
    }
    private static boolean timedOut(GitCommandRunner.GitCommandResult... results) {
        for (GitCommandRunner.GitCommandResult result : results) if (result.timedOut()) return true;
        return false;
    }
    private static String decode(byte[] bytes) throws Exception {
        return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
    }
    private AdapterResult<RepositoryState> unavailable(Instant at, String code) {
        EvidenceRecord evidence = evidence(at, ParseStatus.UNAVAILABLE, code);
        SnapshotWarning warning = new SnapshotWarning(WarningSeverity.WARNING, code, code.replace('_', ' '), List.of(evidence.id()));
        return new AdapterResult<>(RepositoryState.unavailable(at), List.of(evidence), List.of(warning), ParseStatus.UNAVAILABLE);
    }
    private static EvidenceRecord evidence(Instant at, ParseStatus status, String summary) {
        return new EvidenceRecord("evidence:git-state", "GIT_STATE", "GIT", "repository", "git-state",
                EvidenceProvenance.CURRENT, status, EvidenceVerificationStatus.NOT_VERIFIED, at, null, "", summary, List.of());
    }
}
