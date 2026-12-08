package top.natsuu.maafw.examples;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.net.BindException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class AgentExamplesTest {

    private static final int PREVIOUS_FIXED_PORT = 7788;
    private static final Pattern PRINTED_IDENTIFIER = Pattern.compile("with identifier (\\d+)\\R");

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void serverRequiresIdentifierBeforeLoadingLibraries(String identifier) {
        String[] args = identifier == null ? new String[] { "missing-bin" } : new String[] { "missing-bin", identifier };

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> AgentServerExample.main(args));

        assertTrue(error.getMessage().contains("identifier printed by the Agent client"), error::getMessage);
    }

    @Test
    void clientAndServerRunWithAnAutomaticPortAndRelativeBinPath(@TempDir
    Path tempDir) throws Exception {
        String configuredBin = System.getProperty("maafw.libDir");
        assumeTrue(configuredBin != null && !configuredBin.isBlank(), "Set maafw.libDir or MAA_FRAMEWORK_LIB_DIR to run Agent examples");

        Path workingDir = Path.of("").toAbsolutePath();
        Path bin = Path.of(configuredBin).toAbsolutePath().normalize();
        assumeTrue(workingDir.getRoot().equals(bin.getRoot()), "Agent example working directory and bin must share a filesystem root");
        String relativeBin = workingDir.relativize(bin).toString();
        if (relativeBin.isEmpty()) {
            relativeBin = ".";
        }

        Path clientLog = tempDir.resolve("client.log");
        Path serverLog = tempDir.resolve("server.log");
        try (ServerSocket reservedPort = new ServerSocket()) {
            try {
                reservedPort.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), PREVIOUS_FIXED_PORT));
            } catch (BindException alreadyOccupied) {
                // Another listener already occupies the port the example used to hard-code.
            }

            Process client = start(AgentClientExample.class, workingDir, clientLog, relativeBin);
            try {
                String identifier = awaitIdentifier(client, clientLog);
                int port = Integer.parseInt(identifier);
                assertTrue(port > 0 && port <= 65535, "Expected an assigned TCP port, got " + identifier);
                assertNotEquals(PREVIOUS_FIXED_PORT, port);

                Process server = start(AgentServerExample.class, workingDir, serverLog, relativeBin, identifier);
                try {
                    assertExitedSuccessfully(client, clientLog, serverLog);
                    assertExitedSuccessfully(server, serverLog, clientLog);
                    assertTrue(Files.readString(clientLog).contains("status=SUCCEEDED"), () -> readLogs(clientLog, serverLog));
                    assertTrue(Files.readString(serverLog).contains("Agent server custom action is running"),
                            () -> readLogs(serverLog, clientLog));
                } finally {
                    stop(server);
                }
            } finally {
                stop(client);
            }
        }
    }

    private static Process start(Class<?> entryPoint, Path workingDir, Path log, String... args) throws Exception {
        Path javaBin = Path.of(System.getProperty("java.home"), "bin");
        Path java = javaBin.resolve("java");
        if (!Files.isRegularFile(java)) {
            java = javaBin.resolve("java.exe");
        }
        List<String> command = new ArrayList<>(
            List.of(java.toString(), "-cp", System.getProperty("java.class.path"), entryPoint.getName()));
        command.addAll(List.of(args));
        return new ProcessBuilder(command).directory(workingDir.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
    }

    private static String awaitIdentifier(Process client, Path log) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        do {
            var match = PRINTED_IDENTIFIER.matcher(Files.readString(log));
            if (match.find()) {
                return match.group(1);
            }
            Thread.sleep(50);
        } while (client.isAlive() && System.nanoTime() < deadline);
        return fail("Agent client did not print a TCP identifier:\n" + Files.readString(log));
    }

    private static void assertExitedSuccessfully(Process process, Path log, Path peerLog) throws Exception {
        assertTrue(process.waitFor(40, TimeUnit.SECONDS), () -> "Agent process timed out\n" + readLogs(log, peerLog));
        assertEquals(0, process.exitValue(), () -> readLogs(log, peerLog));
    }

    private static String readLogs(Path log, Path peerLog) {
        try {
            return log.getFileName() + ":\n" + Files.readString(log) + "\n" + peerLog.getFileName() + ":\n" + Files.readString(peerLog);
        } catch (java.io.IOException e) {
            return "Could not read Agent process logs: " + e;
        }
    }

    private static void stop(Process process) throws InterruptedException {
        if (process.isAlive()) {
            process.destroyForcibly();
            process.waitFor(5, TimeUnit.SECONDS);
        }
    }
}
