package StockMainAction.devtools.workflow.adapter;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.*;

public final class ProcessBuilderGitCommandRunner implements GitCommandRunner {
    private static final List<List<String>> READ_ONLY_COMMANDS = List.of(
            List.of("rev-parse", "--abbrev-ref", "HEAD"),
            List.of("rev-parse", "--short", "HEAD"),
            List.of("status", "--porcelain=v1", "-z", "--untracked-files=normal"));

    @Override
    public GitCommandResult run(Path projectRoot, List<String> arguments, Duration timeout, int maxOutputBytes) throws Exception {
        Path root = Objects.requireNonNull(projectRoot, "projectRoot").toAbsolutePath().normalize();
        List<String> safeArguments = List.copyOf(Objects.requireNonNull(arguments, "arguments"));
        if (!READ_ONLY_COMMANDS.contains(safeArguments)) throw new IllegalArgumentException("unsupported git command");
        if (timeout == null || timeout.isNegative()) throw new IllegalArgumentException("timeout must be non-negative");
        if (maxOutputBytes < 1) throw new IllegalArgumentException("maxOutputBytes must be positive");
        List<String> command = new ArrayList<>();
        command.add("git"); command.add("-C"); command.add(root.toString()); command.addAll(safeArguments);
        ProcessBuilder processBuilder = new ProcessBuilder(command);
        processBuilder.environment().put("GIT_OPTIONAL_LOCKS", "0");
        processBuilder.environment().put("GIT_CONFIG_COUNT", "1");
        processBuilder.environment().put("GIT_CONFIG_KEY_0", "core.fsmonitor");
        processBuilder.environment().put("GIT_CONFIG_VALUE_0", "false");
        Process process = processBuilder.start();
        ExecutorService drains = Executors.newFixedThreadPool(2, runnable -> {
            Thread thread = new Thread(runnable, "pdcc-git-output"); thread.setDaemon(true); return thread;
        });
        try {
            Future<BoundedBytes> stdout = drains.submit(() -> drain(process.getInputStream(), maxOutputBytes));
            Future<BoundedBytes> stderr = drains.submit(() -> drain(process.getErrorStream(), maxOutputBytes));
            boolean completed = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (!completed) {
                process.destroyForcibly(); process.waitFor(1, TimeUnit.SECONDS);
                return new GitCommandResult(-1, bytes(stdout), bytes(stderr), true, true);
            }
            BoundedBytes out = stdout.get(1, TimeUnit.SECONDS);
            BoundedBytes err = stderr.get(1, TimeUnit.SECONDS);
            return new GitCommandResult(process.exitValue(), out.bytes(), err.bytes(), false, out.truncated() || err.truncated());
        } finally {
            if (process.isAlive()) process.destroyForcibly();
            drains.shutdownNow();
        }
    }

    private static BoundedBytes drain(InputStream stream, int limit) throws Exception {
        ByteArrayOutputStream kept = new ByteArrayOutputStream(Math.min(limit, 8192));
        byte[] buffer = new byte[4096];
        int total = 0;
        for (int read; (read = stream.read(buffer)) >= 0; ) {
            int remaining = Math.max(0, limit - kept.size());
            if (remaining > 0) kept.write(buffer, 0, Math.min(read, remaining));
            total += read;
        }
        return new BoundedBytes(kept.toByteArray(), total > limit);
    }

    private static byte[] bytes(Future<BoundedBytes> future) {
        try { return future.get(1, TimeUnit.SECONDS).bytes(); }
        catch (Exception ignored) { return new byte[0]; }
    }

    private record BoundedBytes(byte[] bytes, boolean truncated) { }
}
