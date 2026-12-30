package top.natsuu.maafw;

import com.sun.jna.Pointer;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import top.natsuu.maafw.pipeline.JAction;
import top.natsuu.maafw.pipeline.JActionType;
import top.natsuu.maafw.pipeline.JBindTarget;
import top.natsuu.maafw.pipeline.JClick;
import top.natsuu.maafw.pipeline.JDirectHit;
import top.natsuu.maafw.pipeline.JOCR;
import top.natsuu.maafw.pipeline.JRecognition;
import top.natsuu.maafw.pipeline.JRecognitionType;
import top.natsuu.maafw.pipeline.JSwipe;
import top.natsuu.maafw.pipeline.JWaitFreezes;

/**
 * Optional smoke tests against an official MaaFramework release.
 *
 * <p>
 * Set {@code MAA_FRAMEWORK_LIB_DIR} or {@code maafw.libDir} to the directory
 * containing the
 * platform release libraries. The tests are skipped when neither is configured.
 */
class RuntimeSmokeTest {

    @AfterAll
    static void closeLibrary() {
        MaaLibrary.close();
    }

    @Test
    void loadsReleaseFromRelativeDirectoryInBothModes() {
        Path libraryDir = libraryDir();
        Assumptions.assumeTrue(libraryDir != null, "Set MAA_FRAMEWORK_LIB_DIR or maafw.libDir to run release library smoke tests");

        Path workingDir = Path.of("").toAbsolutePath();
        Path absoluteDir = libraryDir.toAbsolutePath().normalize();
        Assumptions.assumeTrue(workingDir.getRoot().equals(absoluteDir.getRoot()),
                "Native release and working directory must share a filesystem root");
        Path relativeDir = workingDir.relativize(absoluteDir);

        for (boolean agentServerMode : List.of(false, true)) {
            try {
                MaaLibrary.open(relativeDir, agentServerMode);
                assertTrue(MaaLibrary.isOpen());
                assertEquals(relativeDir, MaaLibrary.libraryDirectory());
                assertFalse(MaaLibrary.version().isBlank());
                if (agentServerMode) {
                    assertAbsoluteLibraryPath(MaaLibrary.agentServerPath(), absoluteDir);
                    assertSame(MaaLibrary.agentServer(), MaaLibrary.framework());
                    assertThrows(IllegalStateException.class, MaaLibrary::toolkit);
                    assertThrows(IllegalStateException.class, AgentClient::new);
                    assertThrows(IllegalStateException.class, AgentClient::createTcp);
                } else {
                    assertAbsoluteLibraryPath(MaaLibrary.frameworkPath(), absoluteDir);
                    assertAbsoluteLibraryPath(MaaLibrary.toolkitPath(), absoluteDir);
                    assertAbsoluteLibraryPath(MaaLibrary.agentClientPath(), absoluteDir);
                    assertThrows(IllegalStateException.class, MaaLibrary::agentServer);
                }
            } finally {
                MaaLibrary.close();
            }
            assertFalse(MaaLibrary.isOpen());
        }
    }

    private static void assertAbsoluteLibraryPath(Path library, Path directory) {
        assertTrue(library.isAbsolute());
        assertEquals(directory, library.getParent().normalize());
    }

    @Test
    void createsBrowserControllersFromNativeConnectionOptions() {
        Path libraryDir = libraryDir();
        Assumptions.assumeTrue(libraryDir != null, "Set MAA_FRAMEWORK_LIB_DIR or maafw.libDir to run release library smoke tests");
        MaaLibrary.open(libraryDir);
        BrowserConnection launch = BrowserConnection.launch("http://127.0.0.1/", null, null, true, 640, 480);
        try (BrowserController attach = new BrowserController("tab-id");
                BrowserController endpoint = new BrowserController("tab-id", BrowserConnection.endpoint("http://127.0.0.1:9222"),
                    MaaDef.BROWSER_INPUT_TOUCH);
                BrowserController launched = new BrowserController(null, launch)) {
            assertNotNull(attach.handle());
            assertNotNull(endpoint.handle());
            assertNotNull(launched.handle());
            assertThrows(IllegalStateException.class, () -> Toolkit.findBrowserPages(launch));
        } finally {
            MaaLibrary.close();
        }
    }

    @Test
    @EnabledOnOs({ OS.LINUX, OS.MAC })
    void discoversHarmonyOSDevicesAndCreatesController(@TempDir
    Path tempDir) throws IOException {
        Path libraryDir = libraryDir();
        Assumptions.assumeTrue(libraryDir != null, "Set MAA_FRAMEWORK_LIB_DIR or maafw.libDir to run release library smoke tests");
        Path hdc = tempDir.resolve("hdc");
        Files.writeString(hdc, """
                #!/bin/sh
                case "$*" in
                    'list targets') echo 'test-serial' ;;
                    '-t test-serial shell param get const.product.model') echo 'Test Device' ;;
                    *) exit 1 ;;
                esac
                """);
        assertTrue(hdc.toFile().setExecutable(true));

        MaaLibrary.open(libraryDir);
        try {
            List<HarmonyOSDevice> devices = Toolkit.findHarmonyOSDevices(hdc);
            assertEquals(1, devices.size());
            HarmonyOSDevice device = devices.getFirst();
            assertEquals("Test Device (test-serial)", device.name());
            assertTrue(Files.isSameFile(hdc, device.hdcPath()));
            assertEquals("test-serial", device.hdcSerial());
            assertEquals(MaaDef.HARMONYOS_SCREENCAP_DEFAULT, device.screencapMethods());
            assertEquals(MaaDef.HARMONYOS_INPUT_DEFAULT, device.inputMethods());
            assertEquals(Map.of(), device.config());
            try (HarmonyOSController controller = new HarmonyOSController(device)) {
                assertNotNull(controller.handle());
            }
        } finally {
            MaaLibrary.close();
        }
    }

    @Test
    void createsIpcControllerFromProviderConnectionJson() {
        Path libraryDir = libraryDir();
        Assumptions.assumeTrue(libraryDir != null, "Set MAA_FRAMEWORK_LIB_DIR or maafw.libDir to run release library smoke tests");
        MaaLibrary.open(libraryDir);
        String connection = MaaJson.write(Map.of("endpoint", "tcp://127.0.0.1:12345", "token", "test-token"));
        try (IpcController controller = new IpcController(connection)) {
            assertNotNull(controller.handle());
            assertThrows(IllegalStateException.class, () -> new IpcController("{}"));
        } finally {
            MaaLibrary.close();
        }
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void reportsUnsupportedWin32ChildSession() {
        Path libraryDir = libraryDir();
        Assumptions.assumeTrue(libraryDir != null, "Set MAA_FRAMEWORK_LIB_DIR or maafw.libDir to run release library smoke tests");
        MaaLibrary.open(libraryDir);
        try {
            assertThrows(IllegalStateException.class, Toolkit::startWin32ChildSessionProvider);
        } finally {
            MaaLibrary.close();
        }
    }

    @Test
    void agentClientGetsGeneratedAndExplicitIdentifiers() {
        Path libraryDir = libraryDir();
        Assumptions.assumeTrue(libraryDir != null, "Set MAA_FRAMEWORK_LIB_DIR or maafw.libDir to run release library smoke tests");
        MaaLibrary.open(libraryDir);
        // Leave room for the native IPC directory within Unix socket path limits.
        String explicit = "j" + UUID.randomUUID().toString().substring(0, 8);
        try (AgentClient automatic = new AgentClient(); AgentClient named = new AgentClient(explicit)) {
            assertNotNull(automatic.identifier());
            assertFalse(automatic.identifier().isBlank());
            assertEquals(explicit, named.identifier());
        } finally {
            MaaLibrary.close();
        }
    }

    @Test
    void clientModeLifecycleMatchesReleaseLibrary() throws Exception {
        Path libraryDir = libraryDir();
        Assumptions.assumeTrue(libraryDir != null, "Set MAA_FRAMEWORK_LIB_DIR or maafw.libDir to run release library smoke tests");

        MaaLibrary.open(libraryDir, false);
        assertTrue(MaaLibrary.isOpen());
        assertFalse(MaaLibrary.version().isBlank(), "MaaVersion should return a release version");

        exerciseGlobalOptions();
        exerciseOcrConditions();
        exerciseV6ActionFeatures();
        exerciseRuntimeObservation();
        exerciseBuffers();
        exerciseResourceAndTasker();
        exerciseResourcePostApis();
        exerciseSinkHolderSeparation();
        exerciseCustomController();
        exerciseBlankController();
        exerciseRuntimeOverrides();
        exerciseTypedDirectApi();
        exerciseRecordAndReplay();
        exerciseToolkit();
        exerciseAgentClient();
        assertTrue(Tasker.flushPlugins());
        assertTrue(Tasker.shutdownPlugins());
        assertTrue(Tasker.shutdownPlugins(), "Plugin shutdown should be idempotent");
    }

    private static void exerciseOcrConditions() {
        try (Resource resource = new Resource()) {
            assertEquals("", resource.getDefaultRecognitionParam("OCR").get("condition"));
            JOCR ocr = new JOCR();
            ocr.expected = List.of("(\\d+)/(\\d+)");
            for (String condition : List.of("$1 < 50", "$1 <= 50", "$1 > 0", "$1 >= 0", "$1 == $2", "$1 != $2", "$0 >= -1.5e2", "")) {
                ocr.condition = condition;
                assertTrue(resource.overridePipeline(Map.of("NumericOCR", Map.of("recognition", JRecognition.ocr(ocr)))),
                        "Native parser should accept condition: " + condition);
                JOCR restored = (JOCR) resource.getNodeObject("NumericOCR").recognition.param;
                assertEquals(condition, restored.condition);
                assertEquals(ocr.expected, restored.expected);
            }
            assertTrue(resource.overridePipeline(Map.of("NumericOCR", Map.of("recognition", "OCR", "condition", "$2 > 50"))),
                    "Flat pipeline syntax should accept condition overrides");
            assertEquals("$2 > 50", ((JOCR) resource.getNodeObject("NumericOCR").recognition.param).condition);
            ocr.condition = "$1 < 50 && $2 > 0";
            assertFalse(resource.overridePipeline(Map.of("NumericOCR", Map.of("recognition", JRecognition.ocr(ocr)))),
                    "Native parser should reject unsupported logical expressions");
            assertEquals("$2 > 50", ((JOCR) resource.getNodeObject("NumericOCR").recognition.param).condition,
                    "Invalid condition overrides should preserve the previous node");
            ocr.condition = "";
            assertTrue(resource.overridePipeline(Map.of("NumericOCR", Map.of("recognition", JRecognition.ocr(ocr)))));
            assertEquals("", ((JOCR) resource.getNodeObject("NumericOCR").recognition.param).condition);
        }
    }

    private static void exerciseV6ActionFeatures() {
        try (Resource resource = new Resource()) {
            assertEquals("Gaussian", resource.getDefaultActionParam("Click").get("target_method"));
            assertEquals("Gaussian", resource.getDefaultActionParam("Swipe").get("begin_method"));
            assertEquals("Gaussian", resource.getDefaultActionParam("Swipe").get("end_method"));
            assertEquals(20000, ((Number) resource.getDefaultActionParam("BindTarget").get("bind_timeout")).intValue());

            JClick click = new JClick();
            click.targetMethod = "Center";
            JSwipe swipe = new JSwipe();
            swipe.beginMethod = "Uniform";
            swipe.endMethod = "UniformInset";
            JBindTarget bindTarget = new JBindTarget();
            bindTarget.win32 = Map.of("method", "Window", "window_regex", "MyGame.*");
            bindTarget.bindTimeout = 5000;

            assertTrue(resource.overridePipeline(Map.of("ClickCenter", Map.of("action", JAction.click(click)), "SwipeMethods",
                    Map.of("action", JAction.swipe(swipe)), "BindGame", Map.of("action", JAction.bindTarget(bindTarget)))));

            JClick restoredClick = (JClick) resource.getNodeObject("ClickCenter").action.param;
            assertEquals("Center", restoredClick.targetMethod);

            JSwipe restoredSwipe = (JSwipe) resource.getNodeObject("SwipeMethods").action.param;
            assertEquals("Uniform", restoredSwipe.beginMethod);
            assertEquals("UniformInset", restoredSwipe.endMethod);

            JBindTarget restoredBind = (JBindTarget) resource.getNodeObject("BindGame").action.param;
            assertEquals("Window", restoredBind.win32.get("method"));
            assertEquals("MyGame.*", restoredBind.win32.get("window_regex"));
            assertEquals(5000L, restoredBind.bindTimeout);
        }
    }

    private static void exerciseGlobalOptions() {
        assertTrue(Tasker.setRecoImageCacheLimit(512), "RecoImageCacheLimit should accept a size_t value");
        assertTrue(Tasker.setSaveDraw(false));
        assertTrue(Tasker.setSaveOnError(false));
    }

    private static void exerciseRuntimeObservation() throws Exception {
        assertNotNull(Tasker.getPluginList());
        assertTrue(Tasker.flushPlugins());
        assertTrue(Tasker.setRecoImageRaw(true));
        assertTrue(Tasker.setRecoImageDraws(false));
        assertTrue(Tasker.setCaptureConfig(true));
        assertTrue(Tasker.setRecoImageCacheBytes(1024 * 1024));
        Path pipeline = Files.createTempFile("maa-observation-", ".json");
        try (Resource resource = new Resource(); BlankController controller = new BlankController(); Tasker tasker = new Tasker()) {
            Files.writeString(pipeline, """
                    {"Probe":{"recognition":"DirectHit","action":"Custom","custom_action":"ObservedNestedTask"},
                     "Nested":{"recognition":"DirectHit","action":"DoNothing"}}
                    """);
            assertTrue(resource.registerCustomAction("ObservedNestedTask", new CustomAction() {

                @Override
                public RunResult run(Context context, RunArg argv) {
                    TaskDetail nested = context.runTask("Nested");
                    return new RunResult(nested != null && nested.status().succeeded());
                }
            }));
            Job load = resource.postPipeline(pipeline).waitFor();
            assertTrue(load.succeeded());
            assertNotNull(resource.getLoadDetail(load.jobId()));
            assertNull(resource.getLoadDetail(0));
            assertTrue(controller.postConnection().waitFor().succeeded());
            assertTrue(tasker.bind(resource, controller));
            AtomicReference<ContextEventSink.ContextTaskDetail> contextEvent = new AtomicReference<>();
            AtomicReference<ContextEventSink.NodeRecognitionDetail> recognitionEvent = new AtomicReference<>();
            CountDownLatch observed = new CountDownLatch(2);
            CountDownLatch transitionObserved = new CountDownLatch(1);
            tasker.addContextSink(new ContextEventSink() {

                @Override
                public void onContextTask(Context context, MaaDef.NotificationType type, ContextTaskDetail detail) {
                    if (type == MaaDef.NotificationType.SUCCEEDED) {
                        contextEvent.set(detail);
                        observed.countDown();
                    }
                }

                @Override
                public void onNodeRecognition(Context context, MaaDef.NotificationType type, NodeRecognitionDetail detail) {
                    if (type == MaaDef.NotificationType.SUCCEEDED && "Nested".equals(detail.name())) {
                        recognitionEvent.set(detail);
                        observed.countDown();
                    }
                }

                @Override
                public void onNodeTransition(Context context, Map<String, Object> details) {
                    transitionObserved.countDown();
                }
            });
            assertTrue(tasker.postTask("Probe").waitFor().succeeded());
            assertTrue(observed.await(5, TimeUnit.SECONDS), "v6 context and recognition events should arrive");
            assertTrue(transitionObserved.await(5, TimeUnit.SECONDS), "v6 transition events should arrive");
            assertNotNull(contextEvent.get().contextId());
            assertNotNull(recognitionEvent.get().pipeline());
            assertEquals(contextEvent.get().contextId(), recognitionEvent.get().contextId());
            tasker.clearContextSinks();
            TaskDetail task = tasker.postRecognition(JRecognitionType.DIRECT_HIT, new JDirectHit(), gradientBgrImage(4)).waitFor().get();
            long recoId = task.nodes().getFirst().recognition().recoId();
            assertEquals("available", tasker.getRecognitionImageStatus(recoId));
            assertTrue(tasker.getRecognitionDetail(recoId).rawImage().data().length > 0);
            assertTrue(Tasker.setRecoImageCacheBytes(0));
            task = tasker.postRecognition(JRecognitionType.DIRECT_HIT, new JDirectHit(), gradientBgrImage(4)).waitFor().get();
            assertEquals("disabled", tasker.getRecognitionImageStatus(task.nodes().getFirst().recognition().recoId()));
            assertNull(tasker.getRecognitionImageStatus(0));
            assertTrue(tasker.clearCache());
            assertNull(tasker.getRecognitionImageStatus(recoId));
            assertTrue(resource.clear());
            assertNull(resource.getLoadDetail(load.jobId()));
        } finally {
            Files.deleteIfExists(pipeline);
            Tasker.setRecoImageRaw(false);
            Tasker.setRecoImageDraws(false);
            Tasker.setCaptureConfig(false);
            Tasker.setRecoImageCacheBytes(Long.MAX_VALUE);
        }
    }

    @Test
    void serverModeLoadsAgentServerLibrary() throws Exception {
        Path libraryDir = libraryDir();
        Assumptions.assumeTrue(libraryDir != null, "Set MAA_FRAMEWORK_LIB_DIR or maafw.libDir to run release library smoke tests");

        MaaLibrary.open(libraryDir, true);
        assertTrue(MaaLibrary.isAgentServer());
        assertFalse(MaaLibrary.version().isBlank(), "MaaAgentServer should export MaaVersion");

        assertTrue(AgentServer.registerCustomRecognition("JavaSmokeReco", new CustomRecognition() {

            @Override
            public AnalyzeResult analyze(Context context, AnalyzeArg argv) {
                return AnalyzeResult.miss();
            }
        }));
    }

    private static void exerciseBuffers() {
        try (MaaStringBuffer buffer = new MaaStringBuffer()) {
            assertTrue(buffer.empty());
            buffer.set("smoke-\u4e2d\u6587");
            assertEquals("smoke-\u4e2d\u6587", buffer.getUtf8());
            assertFalse(buffer.empty());
        }

        try (MaaStringListBuffer list = new MaaStringListBuffer()) {
            list.set(List.of("alpha", "beta"));
            assertEquals(List.of("alpha", "beta"), list.get());
        }

        try (MaaRectBuffer rect = new MaaRectBuffer()) {
            rect.set(MaaRect.of(1, 2, 3, 4));
            assertEquals(MaaRect.of(1, 2, 3, 4), rect.get());
        }

        try (MaaImageBuffer image = new MaaImageBuffer()) {
            assertTrue(image.empty());
            byte[] bgr = new byte[] { (byte) 0x10, (byte) 0x20, (byte) 0x30 };
            image.set(new MaaImage(bgr, 1, 1, 3, MaaImage.TYPE_8UC3));
            assertFalse(image.empty());
            MaaImage loaded = image.get();
            assertEquals(1, loaded.width());
            assertEquals(1, loaded.height());
            assertEquals(3, loaded.channels());
            assertArrayEquals(bgr, loaded.data());

            byte[] png = image.getEncoded();
            assertFalse(png.length == 0, "getEncoded should return encoded image bytes");
            try (MaaImageBuffer decoded = new MaaImageBuffer()) {
                decoded.setEncoded(png);
                assertFalse(decoded.empty());
                MaaImage decodedImage = decoded.get();
                assertEquals(1, decodedImage.width());
                assertEquals(1, decodedImage.height());
                assertEquals(3, decodedImage.channels());
                assertArrayEquals(bgr, decodedImage.data());
            }

            image.resize(2, 2);
            MaaImage resized = image.get();
            assertEquals(2, resized.width(), "resize(width, height) should update the raw image");
            assertEquals(2, resized.height());
            image.resize(1);
            assertEquals(1, image.get().width(), "resize(width) should preserve the aspect ratio");
            image.clear();
            assertTrue(image.empty());
        }

        try (MaaImageListBuffer list = new MaaImageListBuffer()) {
            assertTrue(list.get().isEmpty());
            list.append(gradientBgrImage(2));
            list.append(gradientBgrImage(3));
            List<MaaImage> loaded = list.get();
            assertEquals(2, loaded.size());
            assertEquals(2, loaded.getFirst().width());
            assertEquals(3, loaded.get(1).width());

            list.remove(0);
            loaded = list.get();
            assertEquals(1, loaded.size());
            assertEquals(3, loaded.getFirst().width());

            list.set(List.of(gradientBgrImage(4)));
            loaded = list.get();
            assertEquals(1, loaded.size());
            assertEquals(4, loaded.getFirst().width());

            list.clear();
            assertTrue(list.get().isEmpty());
        }
    }

    private static void exerciseResourcePostApis() throws Exception {
        Path tempDir = Files.createTempDirectory("maa-java-resource-post-");
        try {
            Path ocrDir = Files.createDirectories(tempDir.resolve("ocr"));
            Files.write(ocrDir.resolve("det.onnx"), new byte[] { 1 });

            Path imageFile = tempDir.resolve("smoke.png");
            try (MaaImageBuffer image = new MaaImageBuffer()) {
                image.set(gradientBgrImage(4));
                byte[] png = image.getEncoded();
                assertFalse(png.length == 0, "postImage needs a readable PNG fixture");
                Files.write(imageFile, png);
            }

            Path bundleDir = Files.createDirectories(tempDir.resolve("bundle"));
            Path bundlePipeline = Files.createDirectories(bundleDir.resolve("pipeline"));
            Files.writeString(bundlePipeline.resolve("smoke.json"), """
                    {
                      "BundleProbe": {
                        "recognition": {"type": "DirectHit", "param": {}},
                        "action": {"type": "DoNothing", "param": {}},
                        "next": []
                      }
                    }
                    """);

            try (Resource resource = new Resource()) {
                assertTrue(resource.postOcrModel(ocrDir).waitFor().succeeded(), "postOcrModel should accept a lazy OCR model directory");
                assertTrue(resource.loaded());

                assertTrue(resource.postImage(imageFile).waitFor().succeeded(), "postImage should decode a PNG fixture");
                assertTrue(resource.loaded());

                assertTrue(resource.postBundle(bundleDir).waitFor().succeeded(), "postBundle should load a pipeline directory");
                assertTrue(resource.loaded());
                assertTrue(resource.nodeList().contains("BundleProbe"));
            }
        } finally {
            deleteRecursively(tempDir);
        }
    }

    private static void exerciseSinkHolderSeparation() throws Exception {
        Path pipeline = Files.createTempFile("maa-java-sink-separation-", ".json");
        try {
            Files.writeString(pipeline, """
                    {
                      "SinkProbe": {
                        "recognition": {"type": "DirectHit", "param": {}},
                        "action": {"type": "DoNothing", "param": {}},
                        "next": []
                      }
                    }
                    """);

            try (Resource resource = new Resource(); CustomController controller = newSmokeController(); Tasker tasker = new Tasker()) {
                assertTrue(controller.postConnection().waitFor().succeeded());
                assertTrue(resource.postPipeline(pipeline).waitFor().succeeded());
                assertTrue(tasker.bind(resource, controller));

                AtomicInteger taskerEvents = new AtomicInteger();
                AtomicInteger contextEvents = new AtomicInteger();
                Long taskerSinkId = tasker.addSink(new TaskerEventSink() {

                    @Override
                    public void onTaskerTask(Tasker tasker, MaaDef.NotificationType notificationType,
                            TaskerEventSink.TaskerTaskDetail detail) {
                        taskerEvents.incrementAndGet();
                    }
                });
                Long contextSinkId = tasker.addContextSink(new ContextEventSink() {

                    @Override
                    public void onNodeRecognition(Context context, MaaDef.NotificationType notificationType,
                            ContextEventSink.NodeRecognitionDetail detail) {
                        contextEvents.incrementAndGet();
                    }
                });
                assertNotNull(taskerSinkId);
                assertNotNull(contextSinkId);

                postSinkProbe(tasker);
                awaitSinkCounts(taskerEvents, contextEvents, 1, 1);
                waitForStableSinkCounts(taskerEvents, contextEvents);

                int taskerBeforeContextClear = taskerEvents.get();
                int contextBeforeContextClear = contextEvents.get();
                tasker.clearContextSinks();

                postSinkProbe(tasker);
                awaitSinkCounts(taskerEvents, contextEvents, taskerBeforeContextClear + 1, contextBeforeContextClear);
                waitForStableSinkCounts(taskerEvents, contextEvents);
                assertEquals(contextBeforeContextClear, contextEvents.get(),
                        "clearContextSinks must not remove tasker sinks; context sink removal "
                            + "should be limited to context notifications");

                Long replacementContextSinkId = tasker.addContextSink(new ContextEventSink() {

                    @Override
                    public void onNodeRecognition(Context context, MaaDef.NotificationType notificationType,
                            ContextEventSink.NodeRecognitionDetail detail) {
                        contextEvents.incrementAndGet();
                    }
                });
                assertNotNull(replacementContextSinkId);

                postSinkProbe(tasker);
                awaitSinkCounts(taskerEvents, contextEvents, taskerBeforeContextClear + 2, contextBeforeContextClear + 1);
                waitForStableSinkCounts(taskerEvents, contextEvents);

                int taskerBeforeClear = taskerEvents.get();
                int contextBeforeClear = contextEvents.get();
                tasker.clearSinks();

                postSinkProbe(tasker);
                awaitSinkCounts(taskerEvents, contextEvents, taskerBeforeClear, contextBeforeClear + 1);
                waitForStableSinkCounts(taskerEvents, contextEvents);
                assertEquals(taskerBeforeClear, taskerEvents.get(), "clearSinks must not remove context sinks");
            }
        } finally {
            Files.deleteIfExists(pipeline);
        }
    }

    private static void postSinkProbe(Tasker tasker) {
        TaskJob task = tasker.postTask("SinkProbe");
        TaskDetail detail = task.waitFor().get();
        assertTrue(detail.status().succeeded(), "SinkProbe task should succeed");
    }

    private static void awaitSinkCounts(AtomicInteger taskerEvents, AtomicInteger contextEvents, int taskerMinimum, int contextMinimum)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < deadline) {
            if (taskerEvents.get() >= taskerMinimum && contextEvents.get() >= contextMinimum) {
                return;
            }
            Thread.sleep(25);
        }
        assertTrue(false, "sink events not delivered: tasker=" + taskerEvents.get() + "/" + taskerMinimum + " context="
            + contextEvents.get() + "/" + contextMinimum);
    }

    private static void waitForStableSinkCounts(AtomicInteger taskerEvents, AtomicInteger contextEvents) throws InterruptedException {
        int lastTasker = taskerEvents.get();
        int lastContext = contextEvents.get();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            Thread.sleep(100);
            int tasker = taskerEvents.get();
            int context = contextEvents.get();
            if (tasker == lastTasker && context == lastContext) {
                return;
            }
            lastTasker = tasker;
            lastContext = context;
        }
    }

    private static void exerciseResourceAndTasker() throws Exception {
        try (Resource resource = new Resource()) {
            assertNotNull(resource.handle());
            assertTrue(resource.nodeList().isEmpty());

            AtomicBoolean contextChecksOk = new AtomicBoolean();
            AtomicBoolean waitFreezesOk = new AtomicBoolean();
            AtomicBoolean taskerSame = new AtomicBoolean();
            AtomicBoolean setAnchorOk = new AtomicBoolean();
            AtomicReference<String> anchorGot = new AtomicReference<>("");
            AtomicReference<String> nodeName = new AtomicReference<>("");
            Path pipeline = Files.createTempFile("maa-java-pipeline-", ".json");
            try {
                assertTrue(resource.registerCustomRecognition("JavaContextReco", new CustomRecognition() {

                    @Override
                    public AnalyzeResult analyze(Context context, AnalyzeArg argv) {
                        Context cloned = context.clone();
                        nodeName.set(argv.nodeName());
                        taskerSame.set(Pointer.nativeValue(cloned.tasker().handle()) == Pointer.nativeValue(context.tasker().handle()));
                        setAnchorOk.set(context.setAnchor("java-anchor", argv.nodeName()));
                        anchorGot.set(context.getAnchor("java-anchor"));
                        boolean checks = taskerSame.get() && setAnchorOk.get() && argv.nodeName().equals(anchorGot.get());
                        contextChecksOk.set(checks);

                        JWaitFreezes wait = new JWaitFreezes();
                        wait.time = 1;
                        wait.rateLimit = 1;
                        wait.timeout = 5000;
                        waitFreezesOk.set(context.waitFreezes(0, MaaRect.of(0, 0, 1, 1), wait));
                        return AnalyzeResult.hit(MaaRect.of(10, 20, 30, 40));
                    }
                }));
                assertTrue(resource.registerCustomAction("JavaContextAction", new CustomAction() {

                    @Override
                    public RunResult run(Context context, RunArg argv) {
                        return RunResult.ok();
                    }
                }));
                assertTrue(resource.registerCustomRecognition("JavaMultiReco", new CustomRecognition() {

                    @Override
                    public AnalyzeResult analyze(Context context, AnalyzeArg argv) {
                        return new AnalyzeResult(MaaRect.of(1, 2, 3, 4),
                            Map.of("$all",
                                    List.of(Map.of("box", List.of(1, 2, 3, 4), "detail", "first"),
                                            Map.of("box", List.of(10, 20, 30, 40), "detail", "second")),
                                    "$filtered", List.of(Map.of("box", List.of(10, 20, 30, 40), "detail", "filtered"))));
                    }
                }));

                Files.writeString(pipeline, """
                        {
                          "StartUpAndClickButton": {
                            "recognition": {"type": "DirectHit", "param": {}},
                            "action": {"type": "DoNothing", "param": {}},
                            "next": ["Click_Button"]
                          },
                          "Click_Button": {
                            "recognition": {"type": "OCR", "param": {"expected": ["Button"]}},
                            "action": {"type": "Click", "param": {}}
                          },
                          "SmokeTask": {
                            "pre_delay": 500,
                            "recognition": {"type": "DirectHit", "param": {}},
                            "action": {"type": "Click", "param": {"target": [0, 0, 1, 1]}},
                            "next": []
                          },
                          "ContextSmoke": {
                            "recognition": {
                              "type": "Custom",
                              "param": {"custom_recognition": "JavaContextReco"}
                            },
                            "action": {
                              "type": "Custom",
                              "param": {"custom_action": "JavaContextAction"}
                            },
                            "next": []
                          },
                          "MultiSmoke": {
                            "recognition": {"type": "Custom", "param": {"custom_recognition": "JavaMultiReco", "index": -1}},
                            "action": {"type": "DoNothing", "param": {}}
                          }
                        }
                        """);
                assertTrue(resource.postPipeline(pipeline).waitFor().succeeded());
                assertTrue(resource.loaded());
                assertTrue(resource.nodeList().contains("StartUpAndClickButton"));
                assertTrue(resource.customRecognitionList().contains("JavaContextReco"));
                assertTrue(resource.customActionList().contains("JavaContextAction"));
                assertFalse(resource.hash().isBlank(), "Resource hash should be available after loading");

                Map<String, Object> node = resource.getNodeData("StartUpAndClickButton");
                assertNotNull(node);
                List<?> next = (List<?>) node.get("next");
                assertEquals("Click_Button", ((Map<?, ?>) next.getFirst()).get("name"));
                assertNotNull(resource.getNodeObject("Click_Button"));
                String nodeJson = resource.getNodeJson("StartUpAndClickButton");
                assertNotNull(nodeJson);
                assertEquals(node, MaaJson.parseObject(nodeJson));
                assertNull(resource.getNodeJson("MissingNode"));

                Map<String, Object> templateDefaults = resource.getDefaultRecognitionParam("TemplateMatch");
                assertTrue(templateDefaults.containsKey("threshold"));
                Map<String, Object> clickDefaults = resource.getDefaultActionParam("Click");
                assertTrue(clickDefaults.containsKey("target"));
            } finally {
                Files.deleteIfExists(pipeline);
            }

            AtomicInteger clickCount = new AtomicInteger();
            try (CustomController controller = newSmokeController(clickCount); Tasker tasker = new Tasker()) {
                assertTrue(controller.postConnection().waitFor().succeeded());
                // v5.14.0 skips screencap for DirectHit tasks with no next nodes. Warm the cache
                // so this smoke task still exercises a pipeline Click deterministically.
                assertTrue(controller.postScreencap().waitFor().succeeded());
                assertTrue(tasker.bind(resource, controller));
                assertTrue(tasker.inited());
                assertNotNull(tasker.resource());
                assertNotNull(tasker.controller());

                TaskJob task = tasker.postTask("SmokeTask");
                assertTrue(tasker.running(), "postTask should start a running task");
                TaskDetail taskDetail = task.waitFor().get();
                assertTrue(taskDetail.status().succeeded());
                assertEquals("SmokeTask", taskDetail.entry());
                NodeDetail latest = tasker.getLatestNode("SmokeTask");
                assertNotNull(latest);
                assertEquals(1, clickCount.get(), "Click action should call the controller; action=" + latest.action() + " box="
                    + latest.action().box() + " result=" + latest.action().result());
                assertFalse(tasker.running());
                assertTrue(latest.completed());
                assertEquals("Click", latest.action().action());
                assertTrue(latest.action().success());

                assertNotNull(tasker.getNodeDetail(taskDetail.nodeIdList().getFirst()));
                assertNotNull(tasker.getActionDetail(latest.action().actionId()));
                assertTrue(tasker.clearCache());

                TaskJob contextTask = tasker.postTask("ContextSmoke");
                TaskDetail contextDetail = contextTask.waitFor().get();
                assertTrue(contextDetail.status().succeeded(), "Context smoke task should succeed");
                assertTrue(contextChecksOk.get(), "Context.clone/anchor: taskerSame=" + taskerSame.get() + " setAnchor=" + setAnchorOk.get()
                    + " node=" + nodeName.get() + " anchorGot=" + anchorGot.get());
                assertTrue(waitFreezesOk.get(), "Typed JWaitFreezes should be accepted by MaaContextWaitFreezes");

                assertTrue(tasker.postTask("MultiSmoke").waitFor().get().status().succeeded());
                RecognitionDetail multi = tasker.getLatestNode("MultiSmoke").recognition();
                assertEquals(MaaRect.of(10, 20, 30, 40), multi.box());
                assertEquals(2, multi.allResults().size());
                assertEquals(1, multi.filteredResults().size());
                assertEquals(MaaRect.of(1, 2, 3, 4), multi.allResults().getFirst().box());
                assertEquals(MaaRect.of(10, 20, 30, 40), multi.filteredResults().getFirst().box());
                assertEquals("filtered", multi.filteredResults().getFirst().detail());

                assertTrue(resource.unregisterCustomRecognition("JavaContextReco"));
                assertFalse(resource.customRecognitionList().contains("JavaContextReco"));
                assertTrue(resource.unregisterCustomAction("JavaContextAction"));
                assertFalse(resource.customActionList().contains("JavaContextAction"));

                assertTrue(resource.registerCustomRecognition("JavaClearReco", new CustomRecognition() {

                    @Override
                    public AnalyzeResult analyze(Context context, AnalyzeArg argv) {
                        return AnalyzeResult.miss();
                    }
                }));
                assertTrue(resource.registerCustomAction("JavaClearAction", new CustomAction() {

                    @Override
                    public RunResult run(Context context, RunArg argv) {
                        return RunResult.ok();
                    }
                }));
                assertTrue(resource.customRecognitionList().contains("JavaClearReco"));
                assertTrue(resource.customActionList().contains("JavaClearAction"));
                assertTrue(resource.clearCustomRecognition());
                assertFalse(resource.customRecognitionList().contains("JavaClearReco"));
                assertTrue(resource.clearCustomAction());
                assertFalse(resource.customActionList().contains("JavaClearAction"));

                assertTrue(resource.clear());
                assertTrue(resource.nodeList().isEmpty());
            }
        }

        try (Tasker tasker = new Tasker()) {
            assertNotNull(tasker.handle());
            assertFalse(tasker.inited());
        }
    }

    private static void exerciseCustomController() {
        try (CustomController controller = newSmokeController()) {
            assertTrue(controller.postConnection().waitFor().succeeded());
            assertTrue(controller.connected());
            assertEquals("java-smoke", controller.uuid());

            assertTrue(controller.setScreenshotUseRawSize(true));
            MaaImage screen = controller.postScreencap().waitFor().get();
            assertFalse(screen.isEmpty());
            assertEquals(1, screen.width());
            assertEquals(1, screen.height());
            assertArrayEquals(new byte[] { (byte) 0x10, (byte) 0x20, (byte) 0x30 }, screen.data());
            assertEquals(Map.of("type", "custom"), controller.info());

            assertTrue(controller.setScreenshotTargetLongSide(1280));
            assertTrue(controller.setScreenshotTargetShortSide(720));
            assertTrue(controller.setScreenshotResizeMethod(1));
        }

        assertThrows(IllegalStateException.class,
                () -> CustomController.fromLibrary("/nonexistent/path/libMissingCustomController.so", Map.of()));
    }

    private static void exerciseBlankController() {
        try (BlankController controller = new BlankController()) {
            assertTrue(controller.postConnection().waitFor().succeeded());
            assertTrue(controller.connected());
            assertEquals("blank-controller", controller.uuid());
            // MaaFramework's custom controller manager always stamps type=custom on the
            // high-level info payload; BlankController only supplies extra fields.
            assertEquals(Map.of("type", "custom"), controller.info());

            JobWithResult<MaaImage> screencap = controller.postScreencap();
            assertTrue(screencap.waitFor().succeeded());
            MaaImage screen = screencap.get();
            assertFalse(screen.isEmpty());
            assertEquals(1280, screen.width());
            assertEquals(720, screen.height());
            assertEquals(3, screen.channels());
            assertEquals(1280 * 720 * 3, screen.data().length);

            JobWithResult<String> shell = controller.postShell("echo blank");
            assertTrue(shell.waitFor().succeeded());
            assertEquals("", shell.get());

            assertTrue(controller.postClick(100, 200).waitFor().succeeded());
            assertTrue(controller.postSwipe(100, 200, 400, 300, 100).waitFor().succeeded());
            assertTrue(controller.postClickKey(4).waitFor().succeeded());
            assertTrue(controller.postKeyDown(4).waitFor().succeeded());
            assertTrue(controller.postKeyUp(4).waitFor().succeeded());
            assertTrue(controller.postInputText("hello").waitFor().succeeded());
            assertTrue(controller.postStartApp("com.android.settings").waitFor().succeeded());
            assertTrue(controller.postStopApp("com.android.settings").waitFor().succeeded());
            assertTrue(controller.postTouchDown(0, 100, 200, 1000).waitFor().succeeded());
            assertTrue(controller.postTouchMove(0, 200, 300, 1000).waitFor().succeeded());
            assertTrue(controller.postTouchUp(0).waitFor().succeeded());
            assertTrue(controller.postRelativeMove(12, 34).waitFor().succeeded());
            assertTrue(controller.postScroll(0, 10).waitFor().succeeded());
            assertTrue(controller.postInactive().waitFor().succeeded());
        }
    }

    private static void exerciseRuntimeOverrides() throws Exception {
        Path pipeline = Files.createTempFile("maa-java-runtime-overrides-", ".json");
        try {
            Files.writeString(pipeline, """
                    {
                      "ResourceTemplateHit": {
                        "recognition": {
                          "type": "TemplateMatch",
                          "param": {
                            "template": ["JavaResourceTemplate.png"],
                            "threshold": 0.9
                          }
                        },
                        "action": {"type": "DoNothing", "param": {}},
                        "next": []
                      },
                      "ResourceOriginalHit": {
                        "recognition": {"type": "DirectHit", "param": {}},
                        "action": {"type": "DoNothing", "param": {}},
                        "next": []
                      },
                      "ContextEntry": {
                        "recognition": {
                          "type": "Custom",
                          "param": {"custom_recognition": "JavaContextOverrideReco"}
                        },
                        "action": {
                          "type": "Custom",
                          "param": {"custom_action": "JavaContextOverrideAction"}
                        },
                        "next": ["ContextOriginalHit"]
                      },
                      "ContextOriginalHit": {
                        "recognition": {"type": "DirectHit", "param": {}},
                        "action": {"type": "DoNothing", "param": {}},
                        "next": []
                      },
                      "ContextTemplateHit": {
                        "recognition": {
                          "type": "TemplateMatch",
                          "param": {
                            "template": ["JavaRuntimeTemplate.png"],
                            "threshold": 0.9
                          }
                        },
                        "action": {"type": "DoNothing", "param": {}},
                        "next": []
                      },
                      "TaskJobEntry": {
                        "pre_delay": 1000,
                        "recognition": {"type": "DirectHit", "param": {}},
                        "action": {"type": "DoNothing", "param": {}},
                        "next": ["TaskJobOriginalHit"]
                      },
                      "TaskJobOriginalHit": {
                        "recognition": {"type": "DirectHit", "param": {}},
                        "action": {"type": "DoNothing", "param": {}},
                        "next": []
                      },
                      "TaskJobOverrideHit": {
                        "recognition": {"type": "DirectHit", "param": {}},
                        "action": {"type": "DoNothing", "param": {}},
                        "next": []
                      },
                      "StopEntry": {
                        "recognition": {"type": "DirectHit", "param": {}},
                        "action": {
                          "type": "Custom",
                          "param": {"custom_action": "JavaStopAction"}
                        },
                        "next": []
                      }
                    }
                    """);

            exerciseResourceOverrides(pipeline);
            exerciseContextOverrides(pipeline);
            exerciseTaskJobOverride(pipeline);
            exerciseStopOverride(pipeline);

            try (CustomController controller = newRuntimeSmokeController()) {
                assertTrue(controller.postConnection().waitFor().succeeded());
                assertFalse(controller.setBackgroundManagedKeys(List.of(0x12, 0x34)),
                        "Custom controllers do not support Win32 background managed keys");
                assertFalse(controller.setBackgroundManagedKeys(List.of()),
                        "Custom controllers do not support Win32 background managed keys");
            }
        } finally {
            Files.deleteIfExists(pipeline);
        }
    }

    private static void exerciseTypedDirectApi() throws Exception {
        AtomicInteger clickCount = new AtomicInteger();
        AtomicReference<RecognitionDetail> contextRecognition = new AtomicReference<>();
        AtomicReference<ActionDetail> contextAction = new AtomicReference<>();
        AtomicReference<TaskDetail> nestedTask = new AtomicReference<>();
        AtomicReference<RecognitionDetail> nestedRecognition = new AtomicReference<>();
        AtomicReference<ActionDetail> nestedAction = new AtomicReference<>();
        Path pipeline = Files.createTempFile("maa-java-typed-direct-", ".json");
        try (Resource resource = new Resource();
                CustomController controller = newSmokeController(clickCount);
                Tasker tasker = new Tasker()) {
            assertTrue(controller.postConnection().waitFor().succeeded());
            assertTrue(resource.registerCustomRecognition("JavaDirectContextReco", new CustomRecognition() {

                @Override
                public AnalyzeResult analyze(Context context, AnalyzeArg argv) {
                    nestedTask.set(context.runTask("NestedTask", Map.of()));
                    nestedRecognition.set(context.runRecognition("NestedRecognition", gradientBgrImage(8), Map.of()));
                    RecognitionDetail reco = context.runRecognitionDirect(JRecognitionType.DIRECT_HIT, new JDirectHit(),
                            gradientBgrImage(8));
                    contextRecognition.set(reco);
                    if (reco != null && reco.hit()) {
                        contextAction.set(context.runActionDirect(JActionType.CLICK, new JClick(), reco.box(), ""));
                    }
                    return AnalyzeResult.hit(MaaRect.of(0, 0, 8, 8));
                }
            }));
            assertTrue(resource.registerCustomAction("JavaDirectContextAction", new CustomAction() {

                @Override
                public RunResult run(Context context, RunArg argv) {
                    String recoDetailJson = argv.recoDetail() == null || argv.recoDetail().rawDetailValue() == null ? ""
                            : MaaJson.write(argv.recoDetail().rawDetailValue());
                    nestedAction.set(context.runAction("NestedAction", argv.box(), recoDetailJson, Map.of()));
                    return RunResult.ok();
                }
            }));

            Files.writeString(pipeline, """
                    {
                      "DirectContext": {
                        "recognition": {
                          "type": "Custom",
                          "param": {"custom_recognition": "JavaDirectContextReco"}
                        },
                        "action": {
                          "type": "Custom",
                          "param": {"custom_action": "JavaDirectContextAction"}
                        },
                        "next": []
                      },
                      "NestedTask": {
                        "recognition": {"type": "DirectHit", "param": {}},
                        "action": {"type": "Click", "param": {"target": [0, 0, 1, 1]}},
                        "next": []
                      },
                      "NestedRecognition": {
                        "recognition": {"type": "DirectHit", "param": {}},
                        "action": {"type": "DoNothing", "param": {}},
                        "next": []
                      },
                      "NestedAction": {
                        "action": {"type": "DoNothing", "param": {}},
                        "next": []
                      }
                    }
                    """);
            assertTrue(resource.postPipeline(pipeline).waitFor().succeeded());
            assertTrue(tasker.bind(resource, controller));

            TaskJob contextTask = tasker.postTask("DirectContext");
            TaskDetail contextDetail = contextTask.waitFor().get();
            assertTrue(contextDetail.status().succeeded(), "Custom context task should succeed");
            assertNotNull(contextRecognition.get(), "Context.runRecognitionDirect should return a detail");
            assertTrue(contextRecognition.get().hit(), "DirectHit should hit");
            assertEquals("DirectHit", contextRecognition.get().algorithm());
            assertNotNull(contextAction.get(), "Context.runActionDirect should return a detail");
            assertTrue(contextAction.get().success(), "Click direct action should succeed");
            assertEquals("Click", contextAction.get().action());
            assertNotNull(nestedTask.get(), "Context.runTask should return a detail");
            assertTrue(nestedTask.get().status().succeeded(), "Nested task should succeed");
            assertNotNull(nestedRecognition.get(), "Context.runRecognition should return a detail");
            assertTrue(nestedRecognition.get().hit(), "Nested DirectHit should hit");
            assertEquals("DirectHit", nestedRecognition.get().algorithm());
            assertNotNull(nestedAction.get(), "Context.runAction should return a detail");
            assertTrue(nestedAction.get().success(), "Nested DoNothing action should succeed");

            TaskJob recoJob = tasker.postRecognition(JRecognitionType.DIRECT_HIT, new JDirectHit(), gradientBgrImage(8));
            assertTrue(recoJob.waitFor().succeeded(), "Tasker.postRecognition should succeed");
            TaskDetail recoTask = recoJob.get();
            assertNotNull(recoTask);
            assertTrue(recoTask.entry().startsWith("recognition/DirectHit/"), recoTask.entry());
            assertFalse(recoTask.nodeIdList().isEmpty());
            NodeDetail recoNode = tasker.getNodeDetail(recoTask.nodeIdList().getFirst());
            assertNotNull(recoNode);
            assertNotNull(recoNode.recognition());
            assertTrue(recoNode.recognition().hit(), "Tasker.postRecognition DirectHit should hit");
            assertEquals("DirectHit", recoNode.recognition().algorithm());

            int clicksBeforeAction = clickCount.get();
            TaskJob actionJob = tasker.postAction(JActionType.CLICK, new JClick(), MaaRect.of(0, 0, 8, 8), "");
            assertTrue(actionJob.waitFor().succeeded(), "Tasker.postAction should succeed");
            TaskDetail actionTask = actionJob.get();
            assertNotNull(actionTask);
            assertTrue(actionTask.entry().startsWith("action/Click/"), actionTask.entry());
            assertFalse(actionTask.nodeIdList().isEmpty());
            NodeDetail actionNode = tasker.getNodeDetail(actionTask.nodeIdList().getFirst());
            assertNotNull(actionNode);
            assertNotNull(actionNode.action());
            assertTrue(actionNode.action().success(), "Click action should succeed");
            assertEquals("Click", actionNode.action().action());
            assertEquals(clicksBeforeAction + 1, clickCount.get());
        } finally {
            Files.deleteIfExists(pipeline);
        }
    }

    private static void exerciseResourceOverrides(Path pipeline) throws Exception {
        try (Resource resource = new Resource(); CustomController controller = newRuntimeSmokeController(); Tasker tasker = new Tasker()) {
            assertTrue(controller.postConnection().waitFor().succeeded());
            assertTrue(controller.setScreenshotUseRawSize(true));
            assertTrue(resource.postPipeline(pipeline).waitFor().succeeded());
            assertTrue(tasker.bind(resource, controller));

            MaaImage template = gradientBgrImage(10);
            assertTrue(resource.overrideImage("JavaResourceTemplate.png", template));
            assertTrue(resource.overridePipeline(Map.of("ResourceCreatedByOverride", Map.of())));
            assertTrue(resource.overrideNext("ResourceCreatedByOverride", List.of("ResourceTemplateHit")));
            assertTrue(resource.getNodeData("ResourceCreatedByOverride").containsKey("next"));

            TaskJob task = tasker.postTask("ResourceCreatedByOverride");
            TaskDetail detail = task.waitFor().get();
            assertTrue(detail.status().succeeded(), "Resource overrides should make the task succeed; status=" + detail.status() + " nodes="
                + detail.nodes().stream().map(node -> node.name() + "/" + node.completed()).toList());
            assertEquals(List.of("ResourceCreatedByOverride", "ResourceTemplateHit"),
                    detail.nodes().stream().map(NodeDetail::name).toList());
            assertNull(tasker.getLatestNode("ResourceOriginalHit"));
        }
    }

    private static void exerciseContextOverrides(Path pipeline) throws Exception {
        AtomicBoolean contextNextOverridden = new AtomicBoolean();
        AtomicBoolean contextImageOverridden = new AtomicBoolean();
        try (Resource resource = new Resource(); CustomController controller = newRuntimeSmokeController(); Tasker tasker = new Tasker()) {
            assertTrue(controller.postConnection().waitFor().succeeded());
            assertTrue(controller.setScreenshotUseRawSize(true));
            assertTrue(resource.registerCustomRecognition("JavaContextOverrideReco", new CustomRecognition() {

                @Override
                public AnalyzeResult analyze(Context context, AnalyzeArg argv) {
                    contextNextOverridden.set(context.overrideNext("ContextEntry", List.of("ContextTemplateHit")));
                    contextImageOverridden.set(context.overrideImage("JavaRuntimeTemplate.png", gradientBgrImage(10)));
                    return AnalyzeResult.hit(MaaRect.of(0, 0, 20, 20));
                }
            }));
            assertTrue(resource.registerCustomAction("JavaContextOverrideAction", new CustomAction() {

                @Override
                public RunResult run(Context context, RunArg argv) {
                    return RunResult.ok();
                }
            }));
            assertTrue(resource.postPipeline(pipeline).waitFor().succeeded());
            assertTrue(tasker.bind(resource, controller));

            TaskJob task = tasker.postTask("ContextEntry");
            TaskDetail detail = task.waitFor().get();
            assertTrue(detail.status().succeeded(), "Context overrides should make the task succeed");
            assertTrue(contextNextOverridden.get(), "Context.overrideNext should succeed");
            assertTrue(contextImageOverridden.get(), "Context.overrideImage should succeed");
            assertEquals(List.of("ContextEntry", "ContextTemplateHit"), detail.nodes().stream().map(NodeDetail::name).toList());
        }
    }

    private static void exerciseTaskJobOverride(Path pipeline) throws Exception {
        try (Resource resource = new Resource(); CustomController controller = newRuntimeSmokeController(); Tasker tasker = new Tasker()) {
            assertTrue(controller.postConnection().waitFor().succeeded());
            assertTrue(controller.setScreenshotUseRawSize(true));
            assertTrue(resource.postPipeline(pipeline).waitFor().succeeded());
            assertTrue(tasker.bind(resource, controller));

            TaskJob task = tasker.postTask("TaskJobEntry");
            assertTrue(task.overridePipeline(Map.of("TaskJobEntry", Map.of("next", List.of("TaskJobOverrideHit")))));
            assertTrue(tasker.running(), "Task should still be running during the pre-delay override");
            TaskDetail detail = task.waitFor().get();
            assertTrue(detail.status().succeeded(), "TaskJob.overridePipeline should not break the task");
            assertEquals(List.of("TaskJobEntry", "TaskJobOverrideHit"), detail.nodes().stream().map(NodeDetail::name).toList());
        }
    }

    private static void exerciseStopOverride(Path pipeline) throws Exception {
        try (Resource resource = new Resource(); CustomController controller = newRuntimeSmokeController(); Tasker tasker = new Tasker()) {
            CountDownLatch stopActionStarted = new CountDownLatch(1);
            CountDownLatch stopActionReleased = new CountDownLatch(1);
            assertTrue(controller.postConnection().waitFor().succeeded());
            assertTrue(controller.setScreenshotUseRawSize(true));
            assertTrue(resource.registerCustomAction("JavaStopAction", new CustomAction() {

                @Override
                public RunResult run(Context context, RunArg argv) {
                    stopActionStarted.countDown();
                    try {
                        return new RunResult(stopActionReleased.await(5, TimeUnit.SECONDS));
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return new RunResult(false);
                    }
                }
            }));
            assertTrue(resource.postPipeline(pipeline).waitFor().succeeded());
            assertTrue(tasker.bind(resource, controller));

            AtomicReference<MaaDef.NotificationType> terminalType = new AtomicReference<>();
            AtomicReference<TaskerEventSink.TaskerTaskDetail> terminalDetail = new AtomicReference<>();
            tasker.addSink(new TaskerEventSink() {

                @Override
                public void onTaskerTask(Tasker t, MaaDef.NotificationType notificationType, TaskerTaskDetail detail) {
                    if ("StopEntry".equals(detail.entry()) && notificationType != MaaDef.NotificationType.STARTING) {
                        terminalType.set(notificationType);
                        terminalDetail.set(detail);
                    }
                }
            });

            TaskJob task = tasker.postTask("StopEntry");
            assertTrue(stopActionStarted.await(5, TimeUnit.SECONDS), "Stop action should start");
            assertTrue(tasker.running(), "Task should start before the stop request");
            Job stop = tasker.postStop();
            assertTrue(tasker.stopping(), "postStop should put the tasker in stopping state");
            stopActionReleased.countDown();
            assertTrue(stop.waitFor().succeeded(), "Stop job should succeed");
            assertTrue(task.waitFor().cancelled(), "Stopped task should complete with Cancelled status");
            assertEquals(MaaDef.Status.CANCELLED, task.status());
            assertEquals(MaaDef.NotificationType.CANCELLED, terminalType.get());
            assertNotNull(terminalDetail.get());
            assertEquals(Integer.valueOf(MaaDef.Status.CANCELLED.code()), terminalDetail.get().status());
            assertEquals("cancelled", terminalDetail.get().reason());
            assertFalse(tasker.running(), "Tasker should not be running after stop");
            assertFalse(tasker.stopping(), "Tasker should not be stopping after stop");
        }
    }

    private static MaaImage gradientBgrImage(int size) {
        byte[] data = new byte[size * size * 3];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int index = (y * size + x) * 3;
                data[index] = (byte) (x * 4);
                data[index + 1] = (byte) (y * 4);
                data[index + 2] = (byte) ((x + y) * 3);
            }
        }
        return new MaaImage(data, size, size, 3, MaaImage.TYPE_8UC3);
    }

    private static void exerciseRecordAndReplay() throws Exception {
        Path tempDir = Files.createTempDirectory("maa-java-recording-");
        try {
            Path recording = tempDir.resolve("smoke.jsonl");
            try (CustomController inner = newSmokeController(); RecordController record = new RecordController(inner, recording)) {
                assertSame(inner, record.inner());
                assertTrue(record.postConnection().waitFor().succeeded());
                assertTrue(record.connected());
                assertEquals("java-smoke", record.uuid());

                Map<String, Object> recordInfo = record.info();
                assertEquals(Boolean.TRUE, recordInfo.get("recording"));
                assertEquals(recording.toAbsolutePath().normalize(),
                        Path.of((String) recordInfo.get("recording_path")).toAbsolutePath().normalize());

                assertTrue(record.setScreenshotUseRawSize(true));
                MaaImage recorded = record.postScreencap().waitFor().get();
                assertArrayEquals(new byte[] { (byte) 0x10, (byte) 0x20, (byte) 0x30 }, recorded.data());
                assertTrue(record.postClick(11, 22).waitFor().succeeded());
            }

            assertTrue(Files.isRegularFile(recording), "RecordController should write JSONL");

            try (ReplayController replay = new ReplayController(recording)) {
                Map<String, Object> replayInfo = replay.info();
                assertEquals("replay", replayInfo.get("type"));
                assertEquals(3, ((Number) replayInfo.get("record_count")).intValue());
                assertEquals(0, ((Number) replayInfo.get("record_index")).intValue());

                assertTrue(replay.postConnection().waitFor().succeeded());
                assertTrue(replay.connected());
                assertEquals("java-smoke", replay.uuid());

                assertTrue(replay.setScreenshotUseRawSize(true));
                MaaImage replayed = replay.postScreencap().waitFor().get();
                assertArrayEquals(new byte[] { (byte) 0x10, (byte) 0x20, (byte) 0x30 }, replayed.data());
                assertTrue(replay.postClick(11, 22).waitFor().succeeded());

                Map<String, Object> consumed = replay.info();
                assertEquals(3, ((Number) consumed.get("record_index")).intValue());
            }
        } finally {
            deleteRecursively(tempDir);
        }
    }

    private static void exerciseToolkit() throws Exception {
        Path configDir = Files.createTempDirectory("maa-java-toolkit-");
        try {
            assertTrue(Toolkit.initOption(configDir, Map.of("logging", false)));
            if (!isMacOs() || Toolkit.macosCheckPermission(MaaDef.MacOSPermission.SCREEN_CAPTURE)) {
                assertNotNull(Toolkit.findDesktopWindows());
            }
        } finally {
            deleteRecursively(configDir);
        }
    }

    private static boolean isMacOs() {
        return System.getProperty("os.name", "").toLowerCase().contains("mac");
    }

    private static void deleteRecursively(Path path) throws IOException {
        if (!Files.exists(path)) {
            return;
        }
        if (Files.isDirectory(path)) {
            try (var paths = Files.walk(path)) {
                for (Path child : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(child);
                }
            }
        } else {
            Files.deleteIfExists(path);
        }
    }

    private static CustomController newSmokeController() {
        return newSmokeController(null);
    }

    private static CustomController newSmokeController(AtomicInteger clickCount) {
        byte[] bgr = new byte[] { (byte) 0x10, (byte) 0x20, (byte) 0x30 };
        return new CustomController() {

            @Override
            public long getFeatures() {
                return 0;
            }

            @Override
            public boolean connect() {
                return true;
            }

            @Override
            public boolean connected() {
                return true;
            }

            @Override
            public String requestUuid() {
                return "java-smoke";
            }

            @Override
            public boolean startApp(String intent) {
                return true;
            }

            @Override
            public boolean stopApp(String intent) {
                return true;
            }

            @Override
            public MaaImage screencap() {
                return new MaaImage(bgr, 1, 1, 3, MaaImage.TYPE_8UC3);
            }

            @Override
            public boolean click(int x, int y) {
                if (clickCount != null) {
                    clickCount.incrementAndGet();
                }
                return true;
            }

            @Override
            public boolean swipe(int x1, int y1, int x2, int y2, int duration) {
                return true;
            }

            @Override
            public boolean touchDown(int contact, int x, int y, int pressure) {
                return true;
            }

            @Override
            public boolean touchMove(int contact, int x, int y, int pressure) {
                return true;
            }

            @Override
            public boolean touchUp(int contact) {
                return true;
            }

            @Override
            public boolean clickKey(int keycode) {
                return true;
            }

            @Override
            public boolean inputText(String text) {
                return true;
            }

            @Override
            public boolean keyDown(int keycode) {
                return true;
            }

            @Override
            public boolean keyUp(int keycode) {
                return true;
            }
        };
    }

    private static CustomController newRuntimeSmokeController() {
        MaaImage screen = gradientBgrImage(20);
        return new CustomController() {

            @Override
            public long getFeatures() {
                return 0;
            }

            @Override
            public boolean connect() {
                return true;
            }

            @Override
            public boolean connected() {
                return true;
            }

            @Override
            public String requestUuid() {
                return "java-runtime-smoke";
            }

            @Override
            public boolean startApp(String intent) {
                return true;
            }

            @Override
            public boolean stopApp(String intent) {
                return true;
            }

            @Override
            public MaaImage screencap() {
                return screen;
            }

            @Override
            public boolean click(int x, int y) {
                return true;
            }

            @Override
            public boolean swipe(int x1, int y1, int x2, int y2, int duration) {
                return true;
            }

            @Override
            public boolean touchDown(int contact, int x, int y, int pressure) {
                return true;
            }

            @Override
            public boolean touchMove(int contact, int x, int y, int pressure) {
                return true;
            }

            @Override
            public boolean touchUp(int contact) {
                return true;
            }

            @Override
            public boolean clickKey(int keycode) {
                return true;
            }

            @Override
            public boolean inputText(String text) {
                return true;
            }

            @Override
            public boolean keyDown(int keycode) {
                return true;
            }

            @Override
            public boolean keyUp(int keycode) {
                return true;
            }
        };
    }

    private static void exerciseAgentClient() throws Exception {
        assertTrue(Tasker.setCaptureConfig(true));
        try (AgentClient client = AgentClient.createTcp(0)) {
            String identifier = client.identifier();
            assertNotNull(identifier);
            assertTrue(identifier.matches("\\d+"), "TCP identifier should be a port number");
            assertTrue(client.setTimeout(30_000));

            try (Resource resource = new Resource(); CustomController controller = newSmokeController(); Tasker tasker = new Tasker()) {
                assertTrue(tasker.bind(resource, controller));
                assertTrue(client.bind(resource));
                assertTrue(client.registerSink(resource, controller, tasker));

                Path pipeline = Files.createTempFile("maa-java-agent-pipeline-", ".json");
                Path sinkLog = Files.createTempFile("maa-java-agent-sinks-", ".log");
                Files.writeString(pipeline, """
                        {
                          "AgentEntry": {
                            "recognition": {"type": "DirectHit", "param": {}},
                            "action": {"type": "DoNothing", "param": {}},
                            "next": ["AgentCustom"]
                          },
                          "AgentCustom": {
                            "recognition": {
                              "type": "Custom",
                              "param": {"custom_recognition": "JavaAgentReco"}
                            },
                            "action": {
                              "type": "Custom",
                              "param": {"custom_action": "JavaAgentAction"}
                            },
                            "next": []
                          }
                        }
                        """);

                String javaExecutable = System.getProperty("os.name", "").toLowerCase().contains("win") ? "java.exe" : "java";
                String java = Path.of(System.getProperty("java.home"), "bin", javaExecutable).toString();
                ProcessBuilder processBuilder = new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"),
                    "-Dmaafw.libDir=" + libraryDir(), "-Dmaafw.sinkLog=" + sinkLog, "top.natsuu.maafw.AgentServerProcess", identifier);
                processBuilder.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                processBuilder.redirectError(ProcessBuilder.Redirect.INHERIT);
                Process process = processBuilder.start();

                try {
                    boolean connected = false;
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
                    while (!connected && process.isAlive() && System.nanoTime() < deadline) {
                        connected = client.connect();
                        if (!connected) {
                            Thread.sleep(250);
                        }
                    }
                    assertTrue(connected, "AgentServer did not accept the TCP connection");
                    assertTrue(client.connected());
                    assertTrue(client.alive());

                    assertTrue(resource.postPipeline(pipeline).waitFor().succeeded());
                    assertTrue(resource.loaded());
                    assertTrue(controller.postConnection().waitFor().succeeded());

                    assertTrue(resource.customRecognitionList().contains("JavaAgentReco"));
                    assertTrue(resource.customActionList().contains("JavaAgentAction"));
                    assertTrue(client.customRecognitionList().contains("JavaAgentReco"));
                    assertTrue(client.customActionList().contains("JavaAgentAction"));

                    TaskJob task = tasker.postTask("AgentEntry");
                    TaskDetail taskDetail = task.waitFor().get();
                    assertTrue(taskDetail.status().succeeded(), "Agent custom pipeline should succeed");
                    assertFalse(taskDetail.nodeIdList().isEmpty());

                    NodeDetail customNode = tasker.getLatestNode("AgentCustom");
                    assertNotNull(customNode);
                    assertTrue(customNode.completed());
                    assertNotNull(customNode.recognition());
                    assertEquals("Custom", customNode.recognition().algorithm());
                    assertTrue(customNode.recognition().hit());
                    assertEquals(MaaRect.of(10, 20, 30, 40), customNode.recognition().box());
                    assertNotNull(customNode.action());
                    assertEquals("Custom", customNode.action().action());
                    assertTrue(customNode.action().success());

                    awaitSinkEvents(sinkLog);
                    assertTrue(client.disconnect());
                    assertTrue(process.waitFor(30, TimeUnit.SECONDS), "AgentServer process should exit after disconnect");
                    assertEquals(0, process.exitValue());
                } finally {
                    client.disconnect();
                    if (process.isAlive()) {
                        process.destroy();
                    }
                    Files.deleteIfExists(sinkLog);
                    Files.deleteIfExists(pipeline);
                }
            }
        } finally {
            Tasker.setCaptureConfig(false);
        }
    }

    private static void awaitSinkEvents(Path sinkLog) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        String content = "";
        while (System.nanoTime() < deadline) {
            if (Files.exists(sinkLog)) {
                content = Files.readString(sinkLog);
                if (content.contains("resource\t") && content.contains("controller\t") && content.contains("tasker\t")
                    && content.contains("context\t") && content.contains("RecognitionImageStatus") && content.contains("ResourceLoadDetail")
                    && content.contains("CapturedPipeline")) {
                    return;
                }
            }
            Thread.sleep(100);
        }
        assertTrue(false,
                "AgentServer did not forward all sink families; log:\n" + (content == null || content.isBlank() ? "<empty>" : content));
    }

    private static Path libraryDir() {
        String property = System.getProperty("maafw.libDir");
        if (property != null && !property.isBlank()) {
            return Path.of(property);
        }
        String env = System.getenv("MAA_FRAMEWORK_LIB_DIR");
        return env == null || env.isBlank() ? null : Path.of(env);
    }
}
