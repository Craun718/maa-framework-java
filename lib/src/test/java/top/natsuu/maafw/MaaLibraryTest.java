package top.natsuu.maafw;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MaaLibraryTest {

    private static final List<String> CLIENT_LIBRARIES = List.of("MaaFramework", "MaaToolkit", "MaaAgentClient");
    private static final String SERVER_LIBRARY = "MaaAgentServer";

    @AfterEach
    void closeLibrary() {
        MaaLibrary.close();
    }

    @Test
    void rejectsMissingOrNonDirectoryLibraryPaths(@TempDir
    Path tempDir) throws Exception {
        Path missing = tempDir.resolve("missing");
        Path regularFile = Files.createFile(tempDir.resolve("file"));
        for (Path path : List.of(missing, regularFile)) {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> MaaLibrary.open(path));
            assertEquals("MaaFramework library directory does not exist: " + path, error.getMessage());
            assertFalse(MaaLibrary.isOpen());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { "MaaFramework", "MaaToolkit", "MaaAgentClient", SERVER_LIBRARY })
    void reportsMissingRequiredLibrary(String missing, @TempDir
    Path bin) throws Exception {
        boolean agentServerMode = SERVER_LIBRARY.equals(missing);
        for (String library : CLIENT_LIBRARIES) {
            if (!library.equals(missing)) {
                Files.createFile(bin.resolve(System.mapLibraryName(library)));
            }
        }

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> MaaLibrary.open(bin, agentServerMode));
        if (agentServerMode) {
            assertEquals("MaaAgentServer library not found: " + bin.resolve(System.mapLibraryName(missing)), error.getMessage());
        } else {
            assertEquals("MaaFramework, MaaToolkit and MaaAgentClient libraries are required under " + bin, error.getMessage());
        }
        assertFalse(MaaLibrary.isOpen());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void propagatesNativeLoadErrorForInvalidLibraryFiles(boolean agentServerMode, @TempDir
    Path bin) throws Exception {
        List<String> libraries = agentServerMode ? List.of(SERVER_LIBRARY) : CLIENT_LIBRARIES;
        for (String library : libraries) {
            Files.writeString(bin.resolve(System.mapLibraryName(library)), "invalid native library");
        }

        assertThrows(UnsatisfiedLinkError.class, () -> MaaLibrary.open(bin, agentServerMode));
        assertFalse(MaaLibrary.isOpen());

        MaaLibrary.close();
        MaaLibrary.close();

        assertFalse(MaaLibrary.isOpen());
        assertFalse(MaaLibrary.isAgentServer());
        assertNull(MaaLibrary.libraryDirectory());
        assertNull(MaaLibrary.frameworkPath());
        assertNull(MaaLibrary.toolkitPath());
        assertNull(MaaLibrary.agentClientPath());
        assertNull(MaaLibrary.agentServerPath());
        assertThrows(IllegalStateException.class, MaaLibrary::framework);
        assertThrows(IllegalStateException.class, MaaLibrary::toolkit);
        assertThrows(IllegalStateException.class, MaaLibrary::agentClient);
        assertThrows(IllegalStateException.class, MaaLibrary::agentServer);
    }

    @Test
    void defaultAgentBinaryPathResolvesOfficialReleaseLayout() throws Exception {
        Path release = Files.createTempDirectory("maa-java-release-layout-");
        try {
            Path bin = Files.createDirectories(release.resolve("bin"));
            Path agent = Files.createDirectories(release.resolve("share/MaaAgentBinary"));

            assertEquals(agent.toString(), MaaLibrary.defaultAgentBinaryPath(bin));
        } finally {
            deleteRecursively(release);
        }
    }

    @Test
    void defaultAgentBinaryPathFallsBackWhenReleaseLayoutIsNotPresent() throws Exception {
        Path release = Files.createTempDirectory("maa-java-release-layout-");
        try {
            Path bin = Files.createDirectories(release.resolve("bin"));
            assertEquals("MaaAgentBinary", MaaLibrary.defaultAgentBinaryPath(bin));
        } finally {
            deleteRecursively(release);
        }
    }

    private static void deleteRecursively(Path path) throws Exception {
        if (!Files.exists(path)) {
            return;
        }
        if (Files.isDirectory(path)) {
            try (var paths = Files.walk(path)) {
                for (Path child : paths.sorted(java.util.Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(child);
                }
            }
        } else {
            Files.deleteIfExists(path);
        }
    }
}
