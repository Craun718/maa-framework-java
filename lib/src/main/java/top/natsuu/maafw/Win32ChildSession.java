package top.natsuu.maafw;

import com.sun.jna.Pointer;

/** Owns a Windows RDP child session and its IPC Controller Provider. */
public final class Win32ChildSession implements AutoCloseable {

    private final MaaToolkitLibrary api;
    private final String connection;
    private Pointer handle;

    Win32ChildSession(MaaToolkitLibrary api, Pointer handle, String connection) {
        this.api = api;
        this.handle = handle;
        this.connection = connection;
    }

    /** Returns the provider's connection JSON for {@link IpcController}. Keep it private. */
    public synchronized String connection() {
        if (handle == null) {
            throw new IllegalStateException("Windows child session is closed");
        }
        return connection;
    }

    /** Stops the provider and disconnects the child desktop, preserving its applications. */
    @Override
    public synchronized void close() {
        if (handle != null) {
            api.MaaToolkitWin32ChildSessionDestroy(handle);
            handle = null;
        }
    }
}
