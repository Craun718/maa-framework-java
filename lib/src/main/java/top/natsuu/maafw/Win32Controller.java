package top.natsuu.maafw;

import com.sun.jna.Pointer;

/**
 * Win32 controller.
 *
 * <p>Pass a {@code null} (or {@code 0}) window handle — or use the no-handle constructors — to
 * connect to the host and use the desktop or select a window later with the {@code BindTarget}
 * pipeline action.
 */
public class Win32Controller extends Controller {

    /** Creates a deferred-binding Win32 controller without an initial window handle. */
    public Win32Controller() {
        this((Pointer) null);
    }

    /** Creates a deferred-binding Win32 controller with explicit screencap and input methods. */
    public Win32Controller(long screencapMethod, long mouseMethod, long keyboardMethod) {
        this((Pointer) null, screencapMethod, mouseMethod, keyboardMethod);
    }

    public Win32Controller(long windowHandle) {
        this(windowHandle == 0 ? null : new Pointer(windowHandle), MaaDef.WIN32_SCREENCAP_BACKGROUND, MaaDef.WIN32_INPUT_SEIZE,
                MaaDef.WIN32_INPUT_SEIZE);
    }

    public Win32Controller(long windowHandle, long screencapMethod, long mouseMethod, long keyboardMethod) {
        this(windowHandle == 0 ? null : new Pointer(windowHandle), screencapMethod, mouseMethod, keyboardMethod);
    }

    public Win32Controller(Pointer windowHandle) {
        this(windowHandle, MaaDef.WIN32_SCREENCAP_BACKGROUND, MaaDef.WIN32_INPUT_SEIZE, MaaDef.WIN32_INPUT_SEIZE);
    }

    public Win32Controller(Pointer windowHandle, long screencapMethod, long mouseMethod, long keyboardMethod) {
        super();
        setHandle(MaaLibrary.framework().MaaWin32ControllerCreate(windowHandle, screencapMethod, mouseMethod, keyboardMethod));
    }
}
