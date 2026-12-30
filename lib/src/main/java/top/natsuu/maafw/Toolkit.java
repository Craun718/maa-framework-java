package top.natsuu.maafw;

import com.sun.jna.Pointer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Static helpers for device discovery and platform-specific MaaToolkit features. */
public final class Toolkit {

    private Toolkit() {
    }

    public static boolean initOption(String userPath) {
        return initOption(userPath, Map.of());
    }

    public static boolean initOption(String userPath, Map<String, Object> defaultConfig) {
        if (MaaLibrary.isAgentServer()) {
            Object logging = defaultConfig == null ? null : defaultConfig.get("logging");
            String logDir = logging == null || !Boolean.FALSE.equals(logging) ? Path.of(userPath, "debug").toString() : "";
            return Tasker.setLogDir(logDir);
        }
        return MaaStringBuffer.toBoolean(
                MaaLibrary.toolkit().MaaToolkitConfigInitOption(userPath, MaaJson.write(defaultConfig == null ? Map.of() : defaultConfig)));
    }

    public static boolean initOption(Path userPath) {
        return initOption(userPath, Map.of());
    }

    public static boolean initOption(Path userPath, Map<String, Object> defaultConfig) {
        return initOption(userPath.toString(), defaultConfig);
    }

    public static List<AdbDevice> findAdbDevices() {
        return findAdbDevices((String) null);
    }

    public static List<AdbDevice> findAdbDevices(String specifiedAdb) {
        Pointer list = MaaLibrary.toolkit().MaaToolkitAdbDeviceListCreate();
        if (list == null || list == Pointer.NULL) {
            throw new IllegalStateException("Failed to create ADB device list");
        }
        try {
            boolean found;
            if (specifiedAdb == null || specifiedAdb.isBlank()) {
                found = MaaStringBuffer.toBoolean(MaaLibrary.toolkit().MaaToolkitAdbDeviceFind(list));
            } else {
                found = MaaStringBuffer.toBoolean(MaaLibrary.toolkit().MaaToolkitAdbDeviceFindSpecified(specifiedAdb, list));
            }
            if (!found) {
                throw new IllegalStateException(specifiedAdb == null || specifiedAdb.isBlank() ? "Failed to find ADB devices"
                        : "Failed to find ADB devices with adb: " + specifiedAdb);
            }

            long size = MaaLibrary.toolkit().MaaToolkitAdbDeviceListSize(list);
            List<AdbDevice> devices = new ArrayList<>((int) Math.min(size, Integer.MAX_VALUE));
            for (long i = 0; i < size; i++) {
                Pointer device = MaaLibrary.toolkit().MaaToolkitAdbDeviceListAt(list, i);
                devices.add(new AdbDevice(stringOrEmpty(MaaLibrary.toolkit().MaaToolkitAdbDeviceGetName(device)),
                    Path.of(stringOrEmpty(MaaLibrary.toolkit().MaaToolkitAdbDeviceGetAdbPath(device))),
                    stringOrEmpty(MaaLibrary.toolkit().MaaToolkitAdbDeviceGetAddress(device)),
                    MaaLibrary.toolkit().MaaToolkitAdbDeviceGetScreencapMethods(device),
                    MaaLibrary.toolkit().MaaToolkitAdbDeviceGetInputMethods(device),
                    MaaJson.parseObject(stringOrEmpty(MaaLibrary.toolkit().MaaToolkitAdbDeviceGetConfig(device)))));
            }
            return List.copyOf(devices);
        } finally {
            MaaLibrary.toolkit().MaaToolkitAdbDeviceListDestroy(list);
        }
    }

    public static List<AdbDevice> findAdbDevices(Path specifiedAdb) {
        return findAdbDevices(specifiedAdb.toString());
    }

    /** Discovers iOS devices without pairing them or starting media. */
    public static List<IOSDevice> findIOSDevices() {
        return findIOSDevices(MaaDef.IOS_CONNECTION_AUTO, Map.of());
    }

    /** Options may include timeout_ms and server_port; discovery failures include native warnings. */
    public static List<IOSDevice> findIOSDevices(int connectionMethod, Map<String, Object> options) {
        MaaToolkitLibrary api = MaaLibrary.toolkit();
        Pointer list = api.MaaToolkitIOSDeviceListCreate();
        if (list == null || list == Pointer.NULL) {
            throw new IllegalStateException("Failed to create iOS device list");
        }
        try {
            if (!MaaStringBuffer.toBoolean(api.MaaToolkitIOSDeviceFindWithOptions(connectionMethod,
                    MaaJson.write(options == null ? Map.of() : options), null, null, list))) {
                throw new IllegalStateException(
                    "Failed to find iOS devices: " + stringOrEmpty(api.MaaToolkitIOSDeviceListGetWarnings(list)));
            }
            long size = api.MaaToolkitIOSDeviceListSize(list);
            List<IOSDevice> devices = new ArrayList<>((int) Math.min(size, Integer.MAX_VALUE));
            for (long i = 0; i < size; i++) {
                Pointer device = api.MaaToolkitIOSDeviceListAt(list, i);
                devices.add(new IOSDevice(stringOrEmpty(api.MaaToolkitIOSDeviceGetName(device)),
                    stringOrEmpty(api.MaaToolkitIOSDeviceGetUdid(device)), api.MaaToolkitIOSDeviceGetScreencapMethods(device),
                    MaaJson.parseObjectList(api.MaaToolkitIOSDeviceGetConnections(device)),
                    stringOrEmpty(api.MaaToolkitIOSDeviceGetState(device))));
            }
            return List.copyOf(devices);
        } finally {
            api.MaaToolkitIOSDeviceListDestroy(list);
        }
    }

    /** Finds online HarmonyOS devices by searching for locally installed HDC executables. */
    public static List<HarmonyOSDevice> findHarmonyOSDevices() {
        return findHarmonyOSDevices((String) null);
    }

    /** Finds online HarmonyOS devices using the specified HDC executable. */
    public static List<HarmonyOSDevice> findHarmonyOSDevices(Path hdcPath) {
        return findHarmonyOSDevices(hdcPath.toString());
    }

    /** Finds online HarmonyOS devices. A null or blank path enables HDC auto-discovery. */
    public static List<HarmonyOSDevice> findHarmonyOSDevices(String hdcPath) {
        MaaToolkitLibrary api = MaaLibrary.toolkit();
        Pointer list = api.MaaToolkitHarmonyOSDeviceListCreate();
        if (list == null) {
            throw new IllegalStateException("Failed to create HarmonyOS device list");
        }
        try {
            boolean autoDiscover = hdcPath == null || hdcPath.isBlank();
            byte found = autoDiscover ? api.MaaToolkitHarmonyOSDeviceFind(list) : api.MaaToolkitHarmonyOSDeviceFindSpecified(hdcPath, list);
            if (!MaaStringBuffer.toBoolean(found)) {
                throw new IllegalStateException(
                    autoDiscover ? "Failed to find HarmonyOS devices" : "Failed to find HarmonyOS devices with hdc: " + hdcPath);
            }
            long size = api.MaaToolkitHarmonyOSDeviceListSize(list);
            List<HarmonyOSDevice> devices = new ArrayList<>((int) Math.min(size, Integer.MAX_VALUE));
            for (long i = 0; i < size; i++) {
                Pointer device = api.MaaToolkitHarmonyOSDeviceListAt(list, i);
                devices.add(new HarmonyOSDevice(stringOrEmpty(api.MaaToolkitHarmonyOSDeviceGetName(device)),
                    Path.of(api.MaaToolkitHarmonyOSDeviceGetHdcPath(device)),
                    stringOrEmpty(api.MaaToolkitHarmonyOSDeviceGetHdcSerial(device)),
                    api.MaaToolkitHarmonyOSDeviceGetScreencapMethods(device), api.MaaToolkitHarmonyOSDeviceGetInputMethods(device),
                    MaaJson.parseObject(api.MaaToolkitHarmonyOSDeviceGetConfig(device))));
            }
            return List.copyOf(devices);
        } finally {
            api.MaaToolkitHarmonyOSDeviceListDestroy(list);
        }
    }

    /** Finds HTTP(S) tabs in the default Chrome profile. Chrome may prompt for approval. */
    public static List<BrowserPage> findBrowserPages() {
        return findBrowserPages(null);
    }

    /** Finds HTTP(S) tabs using an Attach or Endpoint connection. */
    public static List<BrowserPage> findBrowserPages(BrowserConnection connection) {
        MaaToolkitLibrary api = MaaLibrary.toolkit();
        Pointer list = api.MaaToolkitBrowserPageListCreate();
        if (list == null) {
            throw new IllegalStateException("Failed to create browser page list");
        }
        try {
            if (!MaaStringBuffer.toBoolean(api.MaaToolkitBrowserPageFindAll(connection == null ? null : connection.toNative(), list))) {
                throw new IllegalStateException("Failed to find browser pages");
            }
            long size = api.MaaToolkitBrowserPageListSize(list);
            List<BrowserPage> pages = new ArrayList<>((int) Math.min(size, Integer.MAX_VALUE));
            for (long i = 0; i < size; i++) {
                Pointer page = api.MaaToolkitBrowserPageListAt(list, i);
                pages.add(new BrowserPage(stringOrEmpty(api.MaaToolkitBrowserPageGetTargetId(page)),
                    stringOrEmpty(api.MaaToolkitBrowserPageGetTitle(page)), stringOrEmpty(api.MaaToolkitBrowserPageGetUrl(page))));
            }
            return List.copyOf(pages);
        } finally {
            api.MaaToolkitBrowserPageListDestroy(list);
        }
    }

    public static List<DesktopWindow> findDesktopWindows() {
        Pointer list = MaaLibrary.toolkit().MaaToolkitDesktopWindowListCreate();
        if (list == null || list == Pointer.NULL) {
            throw new IllegalStateException("Failed to create desktop window list");
        }
        try {
            if (!MaaStringBuffer.toBoolean(MaaLibrary.toolkit().MaaToolkitDesktopWindowFindAll(list))) {
                throw new IllegalStateException("Failed to find desktop windows");
            }
            long size = MaaLibrary.toolkit().MaaToolkitDesktopWindowListSize(list);
            List<DesktopWindow> windows = new ArrayList<>((int) Math.min(size, Integer.MAX_VALUE));
            for (long i = 0; i < size; i++) {
                Pointer window = MaaLibrary.toolkit().MaaToolkitDesktopWindowListAt(list, i);
                Pointer windowHandle = MaaLibrary.toolkit().MaaToolkitDesktopWindowGetHandle(window);
                if (windowHandle == null) {
                    windowHandle = Pointer.NULL;
                }
                windows.add(new DesktopWindow(windowHandle, stringOrEmpty(MaaLibrary.toolkit().MaaToolkitDesktopWindowGetClassName(window)),
                    stringOrEmpty(MaaLibrary.toolkit().MaaToolkitDesktopWindowGetWindowName(window))));
            }
            return List.copyOf(windows);
        } finally {
            MaaLibrary.toolkit().MaaToolkitDesktopWindowListDestroy(list);
        }
    }

    public static List<GamescopeInstance> findGamescopeInstances() {
        Pointer list = MaaLibrary.toolkit().MaaToolkitGamescopeInstanceListCreate();
        if (list == null || list == Pointer.NULL) {
            throw new IllegalStateException("Failed to create gamescope instance list");
        }
        try {
            if (!MaaStringBuffer.toBoolean(MaaLibrary.toolkit().MaaToolkitGamescopeInstanceFindAll(list))) {
                throw new IllegalStateException("Failed to find gamescope instances");
            }
            long size = MaaLibrary.toolkit().MaaToolkitGamescopeInstanceListSize(list);
            List<GamescopeInstance> instances = new ArrayList<>((int) Math.min(size, Integer.MAX_VALUE));
            for (long i = 0; i < size; i++) {
                Pointer instance = MaaLibrary.toolkit().MaaToolkitGamescopeInstanceListAt(list, i);
                instances.add(new GamescopeInstance(MaaLibrary.toolkit().MaaToolkitGamescopeInstanceGetDisplayNo(instance),
                    MaaLibrary.toolkit().MaaToolkitGamescopeInstanceGetPipeWireNodeId(instance),
                    stringOrEmpty(MaaLibrary.toolkit().MaaToolkitGamescopeInstanceGetEisSocketPath(instance))));
            }
            return List.copyOf(instances);
        } finally {
            MaaLibrary.toolkit().MaaToolkitGamescopeInstanceListDestroy(list);
        }
    }

    public static boolean macosCheckPermission(MaaDef.MacOSPermission permission) {
        return MaaStringBuffer.toBoolean(MaaLibrary.toolkit().MaaToolkitMacOSCheckPermission(permission.code()));
    }

    public static boolean macosRequestPermission(MaaDef.MacOSPermission permission) {
        return MaaStringBuffer.toBoolean(MaaLibrary.toolkit().MaaToolkitMacOSRequestPermission(permission.code()));
    }

    public static boolean macosRevealPermissionSettings(MaaDef.MacOSPermission permission) {
        return MaaStringBuffer.toBoolean(MaaLibrary.toolkit().MaaToolkitMacOSRevealPermissionSettings(permission.code()));
    }

    public static PortalHelper portalHelperCreate() {
        Pointer handle = MaaLibrary.toolkit().MaaToolkitPortalHelperCreate();
        if (handle == null || handle == Pointer.NULL) {
            throw new IllegalStateException("Failed to create portal helper");
        }
        return new PortalHelper(handle, true);
    }

    /**
     * Opens the current user's Windows RDP child desktop and starts the bundled provider.
     * Call from a worker thread. Close the returned session after closing its IPC controller.
     *
     * @throws IllegalStateException if the provider cannot start or the platform is unsupported
     */
    public static Win32ChildSession startWin32ChildSessionProvider() {
        MaaToolkitLibrary api = MaaLibrary.toolkit();
        try (MaaStringBuffer connection = new MaaStringBuffer()) {
            Pointer handle = api.MaaToolkitWin32ChildSessionStartProvider(connection.handle());
            if (handle == null) {
                throw new IllegalStateException("Failed to start Windows child session provider");
            }
            try {
                return new Win32ChildSession(api, handle, connection.getUtf8());
            } catch (RuntimeException | Error e) {
                api.MaaToolkitWin32ChildSessionDestroy(handle);
                throw e;
            }
        }
    }

    private static String stringOrEmpty(String value) {
        return value == null ? "" : value;
    }
}
