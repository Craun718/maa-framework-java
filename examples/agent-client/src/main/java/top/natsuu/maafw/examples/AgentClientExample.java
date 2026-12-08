package top.natsuu.maafw.examples;

import top.natsuu.maafw.AgentClient;
import top.natsuu.maafw.BlankController;
import top.natsuu.maafw.MaaLibrary;
import top.natsuu.maafw.Resource;
import top.natsuu.maafw.TaskJob;
import top.natsuu.maafw.Tasker;
import java.nio.file.Path;
import java.util.Map;

/** Connects to AgentServerExample and runs an action in the server process. */
public final class AgentClientExample {

    private AgentClientExample() {
    }

    public static void main(String[] args) {
        Path libraryDir = args.length > 0 ? Path.of(args[0]) : Path.of("bin");
        MaaLibrary.open(libraryDir, false);

        try (BlankController controller = new BlankController();
                Resource resource = new Resource();
                AgentClient client = AgentClient.createTcp(7788)) {
            if (!controller.postConnection().waitFor().succeeded()) {
                throw new IllegalStateException("Blank controller connection failed");
            }
            if (!client.bind(resource)) {
                throw new IllegalStateException("Failed to bind the Agent client resource");
            }
            if (!client.setTimeout(30_000)) {
                throw new IllegalStateException("Failed to set the Agent client timeout");
            }
            String identifier = client.identifier();
            if (identifier == null || identifier.isBlank()) {
                throw new IllegalStateException("Agent client did not provide a connection identifier");
            }
            System.out.println("Start the Agent server in another terminal with identifier " + identifier);

            if (!client.connect()) {
                throw new IllegalStateException("Failed to connect to the Agent server with identifier " + identifier);
            }
            try {
                try (Tasker tasker = new Tasker()) {
                    if (!tasker.bind(resource, controller) || !tasker.inited()) {
                        throw new IllegalStateException("Failed to initialize the tasker");
                    }

                    // The task supplies its entire Pipeline as an override.
                    Map<String, Object> pipeline = Map.of("Test",
                            Map.of("action", Map.of("type", "Custom", "param", Map.of("custom_action", "TestAgentServer"))));
                    TaskJob job = tasker.postTask("Test", pipeline).waitFor();
                    if (!job.succeeded()) {
                        throw new IllegalStateException("Test task failed: " + job.status());
                    }
                    System.out.println(job.getDetail());
                }
            } finally {
                if (!client.disconnect()) {
                    System.err.println("Failed to disconnect from the Agent server");
                }
            }
        }
    }
}
