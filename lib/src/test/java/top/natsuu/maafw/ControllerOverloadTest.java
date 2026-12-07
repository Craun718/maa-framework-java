package top.natsuu.maafw;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sun.jna.Pointer;
import java.lang.reflect.Constructor;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ControllerOverloadTest {

    @Test
    @SuppressWarnings("deprecation")
    void controllerConstructorsMatchPythonDefaultArguments() throws Exception {
        assertConstructor(Win32Controller.class);
        assertConstructor(Win32Controller.class, long.class, long.class, long.class);
        assertConstructor(Win32Controller.class, long.class, long.class, long.class, long.class);
        assertConstructor(Win32Controller.class, Pointer.class);
        assertConstructor(WlRootsController.class, String.class);
        assertConstructor(KWinController.class, String.class, int.class, int.class);

        assertConstructor(AdbController.class, String.class, String.class, Map.class);
        assertConstructor(AdbController.class, String.class, String.class, long.class, long.class, Map.class);
        assertConstructor(AdbController.class, Path.class, String.class);
        assertConstructor(AdbController.class, Path.class, String.class, Map.class);
        assertConstructor(AdbController.class, Path.class, String.class, long.class, long.class);
        assertConstructor(AdbController.class, Path.class, String.class, long.class, long.class, Map.class);
    }

    @Test
    void v513ControllerOptionIsExposed() throws Exception {
        assertNotNull(Controller.class.getMethod("setScreenshotTargetExpand", int.class, int.class));
    }

    @Test
    void customControllerV2AbiAndLibraryFactoryOverloadsAreExposed() throws Exception {
        assertEquals(1, MaaCallbacks.CustomControllerCallbacks.ABI_VERSION);
        assertNotNull(CustomController.class.getMethod("fromLibrary", Path.class));
        assertNotNull(CustomController.class.getMethod("fromLibrary", Path.class, Map.class));
        assertNotNull(CustomController.class.getMethod("fromLibrary", String.class));
        assertNotNull(CustomController.class.getMethod("fromLibrary", String.class, Map.class));
        assertNotNull(CustomController.class.getMethod("fromLibrary", String.class, String.class));

        assertThrows(NullPointerException.class, () -> CustomController.fromLibrary((String) null));
        assertThrows(NullPointerException.class, () -> CustomController.fromLibrary((Path) null));
        assertThrows(IllegalArgumentException.class, () -> CustomController.fromLibrary("bad\0path"));
        assertThrows(IllegalStateException.class, () -> CustomController.wrapLibraryHandle(null, "missing.so"));
        assertThrows(IllegalStateException.class, () -> CustomController.wrapLibraryHandle(new Pointer(0L), "missing.so"));

        Pointer handle = new Pointer(1L);
        Controller wrapped = CustomController.wrapLibraryHandle(handle, "valid.so");
        assertEquals(handle, wrapped.handle());
    }

    private static void assertConstructor(Class<?> type, Class<?>... parameterTypes) throws NoSuchMethodException {
        Constructor<?> constructor = type.getConstructor(parameterTypes);
        assertNotNull(constructor);
    }
}
