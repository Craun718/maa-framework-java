package top.natsuu.maafw.examples;

import top.natsuu.maafw.AdbController;
import top.natsuu.maafw.AdbDevice;
import top.natsuu.maafw.Context;
import top.natsuu.maafw.CustomRecognition;
import top.natsuu.maafw.MaaLibrary;
import top.natsuu.maafw.MaaRect;
import top.natsuu.maafw.RecognitionDetail;
import top.natsuu.maafw.Resource;
import top.natsuu.maafw.TaskDetail;
import top.natsuu.maafw.TaskJob;
import top.natsuu.maafw.Tasker;
import top.natsuu.maafw.Toolkit;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Registers a custom recognition and demonstrates Context operations. */
public final class CustomRecognitionExample {

    private CustomRecognitionExample() {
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
        Path bundle = Path.of(Objects.requireNonNull(CustomRecognitionExample.class.getResource("/custom-recognition"),
                "Missing custom-recognition resource bundle").toURI());

        try (AdbController controller = new AdbController(device.adbPath(), device.address(), device.screencapMethods(),
            device.inputMethods(), device.config()); Resource resource = new Resource()) {
            if (!controller.postConnection().waitFor().succeeded()) {
                throw new IllegalStateException("ADB controller connection failed");
            }
            if (!resource.postBundle(bundle).waitFor().succeeded()) {
                throw new IllegalStateException("Failed to load resource bundle: " + bundle);
            }
            if (!resource.registerCustomRecognition("MyRec", new MyRecognition())) {
                throw new IllegalStateException("Failed to register MyRec");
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

    private static final class MyRecognition extends CustomRecognition {

        @Override
        public AnalyzeResult analyze(Context context, AnalyzeArg argv) {
            try {
                RecognitionDetail detail = context.runRecognition("MyDirectHit", argv.image(), directHitOverride(List.of(0, 0, 100, 100)));
                if (detail == null || !detail.hit()) {
                    throw new IllegalStateException("Nested DirectHit did not match");
                }

                if (!context.overridePipeline(directHitOverride(List.of(0, 0, 80, 80)))) {
                    throw new IllegalStateException("Failed to override the current Pipeline");
                }
                Context cloned = context.clone();
                if (!cloned.overridePipeline(directHitOverride(List.of(0, 0, 60, 60)))) {
                    throw new IllegalStateException("Failed to override the cloned Pipeline");
                }
                TaskDetail nestedTask = cloned.runTask("MyDirectHit");
                if (nestedTask == null || !nestedTask.status().succeeded()) {
                    throw new IllegalStateException("Cloned DirectHit task failed");
                }
                if (!context.overrideNext(argv.nodeName(), List.of("TaskA", "TaskB"))) {
                    throw new IllegalStateException("Failed to set the next nodes");
                }

                return new AnalyzeResult(MaaRect.of(0, 0, 100, 100), Map.of("message", "DirectHit matched"));
            } catch (RuntimeException e) {
                System.err.println("MyRec: " + e.getMessage());
                return AnalyzeResult.miss();
            }
        }

        private static Map<String, Object> directHitOverride(List<Integer> roi) {
            return Map.of("MyDirectHit", Map.of("recognition", Map.of("type", "DirectHit", "param", Map.of("roi", roi))));
        }
    }
}
