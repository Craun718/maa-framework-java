package top.natsuu.maafw.examples;

import top.natsuu.maafw.AdbController;
import top.natsuu.maafw.AdbDevice;
import top.natsuu.maafw.Context;
import top.natsuu.maafw.CustomAction;
import top.natsuu.maafw.MaaLibrary;
import top.natsuu.maafw.Resource;
import top.natsuu.maafw.TaskJob;
import top.natsuu.maafw.Tasker;
import top.natsuu.maafw.Toolkit;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/** Registers and runs a custom action in a Pipeline. */
public final class CustomActionExample {

    private CustomActionExample() {
    }

    public static void main(String[] args) throws URISyntaxException {
        Path libraryDir = args.length > 0 ? Path.of(args[0]) : Path.of("bin");
        MaaLibrary.open(libraryDir, false);
        if (!Toolkit.initOption(Path.of("."))) {
            throw new IllegalStateException("Failed to initialize MaaFramework options");
        }

        List<AdbDevice> devices = Toolkit.findAdbDevices();
        if (devices.isEmpty()) {
            throw new IllegalStateException("No ADB devices found. Connect a device or start an emulator.");
        }
        AdbDevice device = devices.getFirst();
        Path bundle = Path.of(Objects
                .requireNonNull(CustomActionExample.class.getResource("/custom-action"), "Missing custom-action resource bundle").toURI());

        try (AdbController controller = new AdbController(device.adbPath(), device.address(), device.screencapMethods(),
            device.inputMethods(), device.config()); Resource resource = new Resource()) {
            if (!controller.postConnection().waitFor().succeeded()) {
                throw new IllegalStateException("ADB controller connection failed");
            }
            if (!resource.postBundle(bundle).waitFor().succeeded()) {
                throw new IllegalStateException("Failed to load resource bundle: " + bundle);
            }
            if (!resource.registerCustomAction("MyAct", new MyAction())) {
                throw new IllegalStateException("Failed to register MyAct");
            }

            try (Tasker tasker = new Tasker()) {
                if (!tasker.bind(resource, controller) || !tasker.inited()) {
                    throw new IllegalStateException("Failed to initialize the tasker");
                }
                TaskJob job = tasker.postTask("Startup").waitFor();
                if (!job.succeeded()) {
                    throw new IllegalStateException("Startup task failed: " + job.status());
                }
                System.out.println(job.getDetail());
            }
        }
    }

    private static final class MyAction extends CustomAction {

        @Override
        public RunResult run(Context context, RunArg argv) {
            System.out.println("custom action: " + argv.nodeName());
            System.out.println("recognition detail: " + argv.recoDetail());
            return RunResult.ok();
        }
    }
}
