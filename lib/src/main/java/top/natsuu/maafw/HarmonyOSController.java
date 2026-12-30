package top.natsuu.maafw;

import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;

/** HarmonyOS controller using a locally installed HDC executable. */
public class HarmonyOSController extends Controller {

    public HarmonyOSController(HarmonyOSDevice device) {
        this(device.hdcPath().toString(), device.hdcSerial(), device.screencapMethods(), device.inputMethods(), device.config(), "");
    }

    public HarmonyOSController(Path hdcPath, String hdcSerial) {
        this(hdcPath.toString(), hdcSerial);
    }

    public HarmonyOSController(String hdcPath, String hdcSerial) {
        this(hdcPath, hdcSerial, MaaDef.HARMONYOS_SCREENCAP_DEFAULT, MaaDef.HARMONYOS_INPUT_DEFAULT, Map.of(), "");
    }

    /**
     * Creates a controller for the specified device. A null or empty serial selects the
     * only connected device. Configuration and agent path are reserved by MaaFramework
     * and may be null.
     */
    public HarmonyOSController(String hdcPath, String hdcSerial, long screencapMethods, long inputMethods, Map<String, Object> config,
            String agentPath) {
        setHandle(MaaLibrary.framework().MaaHarmonyOSControllerCreate(Objects.requireNonNull(hdcPath, "hdcPath"),
                hdcSerial == null ? "" : hdcSerial, screencapMethods, inputMethods, MaaJson.write(config == null ? Map.of() : config),
                agentPath == null ? "" : agentPath));
    }
}
