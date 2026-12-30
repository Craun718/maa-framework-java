package top.natsuu.maafw;

import java.nio.file.Path;
import java.util.Map;

/** HarmonyOS device information returned by {@link Toolkit#findHarmonyOSDevices()}. */
public record HarmonyOSDevice(String name, Path hdcPath, String hdcSerial, long screencapMethods, long inputMethods,
        Map<String, Object> config) {

    public HarmonyOSDevice {
        config = MaaResultParsers.unmodifiableMap(config);
    }
}
