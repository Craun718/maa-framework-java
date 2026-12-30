package top.natsuu.maafw;

/** Chromium browser controller using a local profile, a launched browser, or a CDP endpoint. */
public class BrowserController extends Controller {

    /** Attaches to the given page in the default Chrome profile using mouse input. */
    public BrowserController(String targetId) {
        this(targetId, null, MaaDef.BROWSER_INPUT_DEFAULT);
    }

    public BrowserController(String targetId, BrowserConnection connection) {
        this(targetId, connection, MaaDef.BROWSER_INPUT_DEFAULT);
    }

    /**
     * Creates a controller using an existing page ID for Attach or Endpoint, or a null
     * page ID for Launch. Call {@link #postConnection()} to connect or launch the browser.
     * A launched browser is closed when the controller is closed.
     */
    public BrowserController(String targetId, BrowserConnection connection, long inputMethod) {
        setHandle(MaaLibrary.framework().MaaBrowserControllerCreate(targetId, connection == null ? null : connection.toNative(),
                inputMethod));
    }
}
