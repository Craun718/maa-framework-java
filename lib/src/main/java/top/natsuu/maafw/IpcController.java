package top.natsuu.maafw;

import java.util.Objects;

/** Controller for a listening IPC Controller Provider on the local machine. */
public class IpcController extends Controller {

    /**
     * Creates a controller using the provider's connection JSON. The JSON contains a
     * credential and should be kept private. {@link #postConnection()} starts the handshake.
     */
    public IpcController(String connection) {
        setHandle(MaaLibrary.framework().MaaIpcControllerCreate(Objects.requireNonNull(connection, "connection")));
    }
}
