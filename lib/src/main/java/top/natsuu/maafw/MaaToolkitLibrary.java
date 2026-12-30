package top.natsuu.maafw;

import com.sun.jna.Callback;
import com.sun.jna.Library;
import com.sun.jna.Pointer;

/** FFI surface of MaaToolkit dynamic library. */
public interface MaaToolkitLibrary extends Library {

    byte MaaToolkitConfigInitOption(String userPath, String defaultJson);

    Pointer MaaToolkitAdbDeviceListCreate();

    void MaaToolkitAdbDeviceListDestroy(Pointer handle);

    byte MaaToolkitAdbDeviceFind(Pointer buffer);

    byte MaaToolkitAdbDeviceFindSpecified(String adbPath, Pointer buffer);

    long MaaToolkitAdbDeviceListSize(Pointer list);

    Pointer MaaToolkitAdbDeviceListAt(Pointer list, long index);

    String MaaToolkitAdbDeviceGetName(Pointer device);

    String MaaToolkitAdbDeviceGetAdbPath(Pointer device);

    String MaaToolkitAdbDeviceGetAddress(Pointer device);

    long MaaToolkitAdbDeviceGetScreencapMethods(Pointer device);

    long MaaToolkitAdbDeviceGetInputMethods(Pointer device);

    String MaaToolkitAdbDeviceGetConfig(Pointer device);

    Pointer MaaToolkitIOSDeviceListCreate();

    void MaaToolkitIOSDeviceListDestroy(Pointer list);

    byte MaaToolkitIOSDeviceFind(Pointer list);

    byte MaaToolkitIOSDeviceFindWithOptions(int connectionMethod, String optionsJson, IOSDeviceCancelCallback callback, Pointer userdata,
            Pointer list);

    long MaaToolkitIOSDeviceListSize(Pointer list);

    Pointer MaaToolkitIOSDeviceListAt(Pointer list, long index);

    String MaaToolkitIOSDeviceGetName(Pointer device);

    String MaaToolkitIOSDeviceGetUdid(Pointer device);

    String MaaToolkitIOSDeviceGetState(Pointer device);

    String MaaToolkitIOSDeviceGetConnections(Pointer device);

    long MaaToolkitIOSDeviceGetScreencapMethods(Pointer device);

    String MaaToolkitIOSDeviceListGetWarnings(Pointer list);

    Pointer MaaToolkitHarmonyOSDeviceListCreate();

    void MaaToolkitHarmonyOSDeviceListDestroy(Pointer list);

    byte MaaToolkitHarmonyOSDeviceFind(Pointer list);

    byte MaaToolkitHarmonyOSDeviceFindSpecified(String hdcPath, Pointer list);

    long MaaToolkitHarmonyOSDeviceListSize(Pointer list);

    Pointer MaaToolkitHarmonyOSDeviceListAt(Pointer list, long index);

    String MaaToolkitHarmonyOSDeviceGetName(Pointer device);

    String MaaToolkitHarmonyOSDeviceGetHdcPath(Pointer device);

    String MaaToolkitHarmonyOSDeviceGetHdcSerial(Pointer device);

    long MaaToolkitHarmonyOSDeviceGetScreencapMethods(Pointer device);

    long MaaToolkitHarmonyOSDeviceGetInputMethods(Pointer device);

    String MaaToolkitHarmonyOSDeviceGetConfig(Pointer device);

    Pointer MaaToolkitDesktopWindowListCreate();

    void MaaToolkitDesktopWindowListDestroy(Pointer handle);

    byte MaaToolkitDesktopWindowFindAll(Pointer buffer);

    long MaaToolkitDesktopWindowListSize(Pointer list);

    Pointer MaaToolkitDesktopWindowListAt(Pointer list, long index);

    Pointer MaaToolkitDesktopWindowGetHandle(Pointer window);

    String MaaToolkitDesktopWindowGetClassName(Pointer window);

    String MaaToolkitDesktopWindowGetWindowName(Pointer window);

    Pointer MaaToolkitBrowserPageListCreate();

    void MaaToolkitBrowserPageListDestroy(Pointer list);

    byte MaaToolkitBrowserPageFindAll(BrowserConnection.ByReference connection, Pointer list);

    long MaaToolkitBrowserPageListSize(Pointer list);

    Pointer MaaToolkitBrowserPageListAt(Pointer list, long index);

    String MaaToolkitBrowserPageGetTargetId(Pointer page);

    String MaaToolkitBrowserPageGetTitle(Pointer page);

    String MaaToolkitBrowserPageGetUrl(Pointer page);

    Pointer MaaToolkitGamescopeInstanceListCreate();

    void MaaToolkitGamescopeInstanceListDestroy(Pointer handle);

    byte MaaToolkitGamescopeInstanceFindAll(Pointer buffer);

    long MaaToolkitGamescopeInstanceListSize(Pointer list);

    Pointer MaaToolkitGamescopeInstanceListAt(Pointer list, long index);

    int MaaToolkitGamescopeInstanceGetDisplayNo(Pointer instance);

    int MaaToolkitGamescopeInstanceGetPipeWireNodeId(Pointer instance);

    String MaaToolkitGamescopeInstanceGetEisSocketPath(Pointer instance);

    byte MaaToolkitMacOSCheckPermission(int permission);

    byte MaaToolkitMacOSRequestPermission(int permission);

    byte MaaToolkitMacOSRevealPermissionSettings(int permission);

    Pointer MaaToolkitPortalHelperCreate();

    void MaaToolkitPortalHelperDestroy(Pointer helper);

    byte MaaToolkitPortalHelperOpenStream(Pointer helper);

    byte MaaToolkitPortalHelperGetPersist(Pointer helper);

    void MaaToolkitPortalHelperSetPersist(Pointer helper, byte enable);

    int MaaToolkitPortalHelperGetPipeWireFD(Pointer helper);

    int MaaToolkitPortalHelperGetPipeWireNodeID(Pointer helper);

    String MaaToolkitPortalHelperGetRestoreToken(Pointer helper);

    void MaaToolkitPortalHelperSetRestoreToken(Pointer helper, String token);

    Pointer MaaToolkitWin32ChildSessionStartProvider(Pointer connection);

    void MaaToolkitWin32ChildSessionDestroy(Pointer session);

    interface IOSDeviceCancelCallback extends Callback {

        byte invoke(Pointer userdata);
    }

}
