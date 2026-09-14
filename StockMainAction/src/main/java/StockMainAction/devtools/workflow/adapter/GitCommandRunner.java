package StockMainAction.devtools.workflow.adapter;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

@FunctionalInterface
public interface GitCommandRunner {
    GitCommandResult run(Path projectRoot, List<String> arguments, Duration timeout, int maxOutputBytes) throws Exception;

    record GitCommandResult(int exitCode, byte[] stdout, byte[] stderr, boolean timedOut, boolean truncated) {
        public GitCommandResult {
            stdout = stdout == null ? new byte[0] : stdout.clone();
            stderr = stderr == null ? new byte[0] : stderr.clone();
        }
        @Override public byte[] stdout() { return stdout.clone(); }
        @Override public byte[] stderr() { return stderr.clone(); }
    }
}
