package top.natsuu.maafw;

import com.sun.jna.Structure;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** Connection options for attaching to, launching, or connecting to a Chromium browser. */
public final class BrowserConnection {

    private final int mode;
    private final String userDataDir;
    private final String endpoint;
    private final String url;
    private final String executable;
    private final boolean headless;
    private final int width;
    private final int height;

    private BrowserConnection(int mode, String userDataDir, String endpoint, String url, String executable, boolean headless, int width,
            int height) {
        this.mode = mode;
        this.userDataDir = userDataDir;
        this.endpoint = endpoint;
        this.url = url;
        this.executable = executable;
        this.headless = headless;
        this.width = width;
        this.height = height;
    }

    /** Attaches to the default Chrome profile with remote debugging enabled. */
    public static BrowserConnection attach() {
        return attach(null);
    }

    /** Attaches using the given Chrome user data directory, or the default when null. */
    public static BrowserConnection attach(String userDataDir) {
        return new BrowserConnection(MaaDef.BROWSER_CONNECTION_ATTACH, userDataDir, null, null, null, false, 0, 0);
    }

    /** Connects to an HTTP or browser-level WebSocket debugging endpoint. */
    public static BrowserConnection endpoint(String address) {
        return new BrowserConnection(MaaDef.BROWSER_CONNECTION_ENDPOINT, null, Objects.requireNonNull(address, "address"), null, null,
            false, 0, 0);
    }

    /** Launches a Chromium browser with its default profile and viewport and opens the HTTP(S) URL. */
    public static BrowserConnection launch(String url) {
        return launch(url, null, null, false, 0, 0);
    }

    /**
     * Launches a Chromium browser and opens the HTTP(S) URL. Null paths select the native
     * defaults. Set both viewport dimensions to zero for automatic sizing, or set both to
     * values from 1 through 16384.
     */
    public static BrowserConnection launch(String url, String userDataDir, String executable, boolean headless, int width, int height) {
        return new BrowserConnection(MaaDef.BROWSER_CONNECTION_LAUNCH, userDataDir, null, Objects.requireNonNull(url, "url"), executable,
            headless, width, height);
    }

    ByReference toNative() {
        ByReference connection = new ByReference();
        connection.mode = mode;
        connection.userDataDir = userDataDir;
        connection.endpoint = endpoint;
        connection.url = url;
        connection.executable = executable;
        connection.headless = (byte) (headless ? 1 : 0);
        connection.width = width;
        connection.height = height;
        return connection;
    }

    /** Native layout of a MaaBrowserConnection passed by pointer to the JNA interfaces. */
    @Structure.FieldOrder({ "mode", "userDataDir", "endpoint", "url", "executable", "headless", "width", "height" })
    public static final class ByReference extends Structure implements Structure.ByReference {

        public int mode;
        public String userDataDir;
        public String endpoint;
        public String url;
        public String executable;
        public byte headless;
        public int width;
        public int height;

        public ByReference() {
            setStringEncoding(StandardCharsets.UTF_8.name());
            setAutoRead(false);
        }
    }
}
