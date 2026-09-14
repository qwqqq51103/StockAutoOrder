package StockMainAction.devtools.workflow;

import StockMainAction.devtools.workflow.adapter.GitCommandRunner;
import StockMainAction.devtools.workflow.adapter.GitInfoAdapter;
import StockMainAction.devtools.workflow.adapter.ProcessBuilderGitCommandRunner;
import StockMainAction.devtools.workflow.domain.AdapterResult;
import StockMainAction.devtools.workflow.domain.RepositoryState;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;
import static org.junit.Assert.*;

public class GitInfoAdapterTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void parsesNulDelimitedUnicodeStatusAndUsesOnlyReadOnlyCommands() throws Exception {
        List<List<String>> calls = new ArrayList<>();
        GitCommandRunner runner = (root, arguments, timeout, max) -> {
            calls.add(List.copyOf(arguments));
            String output = arguments.get(0).equals("status") ? " M 中文 file.txt\0?? new file.txt\0R  renamed.txt\0old.txt\0"
                    : arguments.contains("--abbrev-ref") ? "feature/pdcc\n" : "abc1234\n";
            return new GitCommandRunner.GitCommandResult(0, output.getBytes(StandardCharsets.UTF_8), new byte[0], false, false);
        };
        GitInfoAdapter adapter = new GitInfoAdapter(runner, Duration.ofSeconds(1), 4096,
                Clock.fixed(P7C1Fixture.NOW, ZoneOffset.UTC));
        AdapterResult<RepositoryState> result = adapter.readRepositoryState(temporary.newFolder("git-root").toPath());
        assertEquals(RepositoryAvailability.AVAILABLE, result.value().status());
        assertEquals(2, result.value().trackedChangeCount());
        assertEquals(1, result.value().untrackedChangeCount());
        assertTrue(result.value().dirty());
        assertEquals(List.of("rev-parse", "--abbrev-ref", "HEAD"), calls.get(0));
        assertEquals(List.of("rev-parse", "--short", "HEAD"), calls.get(1));
        assertEquals(List.of("status", "--porcelain=v1", "-z", "--untracked-files=normal"), calls.get(2));
    }

    @Test
    public void timeoutProducesUnavailableWarningWithoutThrowing() throws Exception {
        GitCommandRunner runner = (root, arguments, timeout, max) ->
                new GitCommandRunner.GitCommandResult(-1, new byte[0], new byte[0], true, false);
        GitInfoAdapter adapter = new GitInfoAdapter(runner, Duration.ofMillis(1), 4096, Clock.systemUTC());
        AdapterResult<RepositoryState> result = adapter.readRepositoryState(temporary.newFolder("timeout-root").toPath());
        assertEquals(RepositoryAvailability.UNAVAILABLE, result.value().status());
        assertEquals("GIT_TIMEOUT", result.warnings().get(0).code());
    }

    @Test(expected = IllegalArgumentException.class)
    public void processRunnerRejectsMutatingCommand() throws Exception {
        new ProcessBuilderGitCommandRunner().run(Path.of("."), List.of("reset"), Duration.ofSeconds(1), 4096);
    }

    @Test
    public void nonZeroExitProducesUnavailableWarning() throws Exception {
        GitCommandRunner runner = (root, arguments, timeout, max) ->
                new GitCommandRunner.GitCommandResult(1, new byte[0], "failure".getBytes(StandardCharsets.UTF_8), false, false);
        GitInfoAdapter adapter = new GitInfoAdapter(runner, Duration.ofSeconds(1), 4096, Clock.systemUTC());
        AdapterResult<RepositoryState> result = adapter.readRepositoryState(temporary.newFolder("nonzero-root").toPath());
        assertEquals(RepositoryAvailability.UNAVAILABLE, result.value().status());
        assertEquals("GIT_UNAVAILABLE", result.warnings().get(0).code());
    }
}
