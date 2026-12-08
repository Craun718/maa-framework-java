package top.natsuu.maafw.examples;

import top.natsuu.maafw.AgentServer;
import top.natsuu.maafw.Context;
import top.natsuu.maafw.CustomAction;
import top.natsuu.maafw.MaaLibrary;
import java.nio.file.Path;

/** Agent server example. The identifier must match the AgentClient identifier. */
public final class AgentServerExample {

    private AgentServerExample() {
    }

    public static void main(String[] args) {
        if (args.length < 2 || args[1].isBlank()) {
            throw new IllegalArgumentException("Provide the MaaFramework bin directory and the identifier printed by the Agent client");
        }
        Path libraryDir = Path.of(args[0]);
        String identifier = args[1];

        MaaLibrary.open(libraryDir, true);
        try {
            if (!AgentServer.registerCustomAction("TestAgentServer", new AgentServerAction())) {
                throw new IllegalStateException("Failed to register TestAgentServer");
            }
            if (!AgentServer.startUp(identifier)) {
                throw new IllegalStateException("Failed to start the Agent server with identifier " + identifier);
            }
            AgentServer.join();
        } finally {
            AgentServer.shutDown();
        }
    }

    private static final class AgentServerAction extends CustomAction {

        @Override
        public RunResult run(Context context, RunArg argv) {
            System.out.println("Agent server custom action is running");
            return RunResult.ok();
        }
    }
}
