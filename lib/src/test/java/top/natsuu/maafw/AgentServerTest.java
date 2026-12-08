package top.natsuu.maafw;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AgentServerTest {

    private Field agentServerField;
    private Field serverModeField;
    private Object originalAgentServer;
    private boolean originalServerMode;

    @BeforeEach
    void saveAgentServer() throws Exception {
        agentServerField = MaaLibrary.class.getDeclaredField("agentServer");
        agentServerField.setAccessible(true);
        originalAgentServer = agentServerField.get(null);
        serverModeField = MaaLibrary.class.getDeclaredField("agentServerMode");
        serverModeField.setAccessible(true);
        originalServerMode = serverModeField.getBoolean(null);
        serverModeField.setBoolean(null, true);
    }

    @AfterEach
    void restoreAgentServer() throws Exception {
        agentServerField.set(null, originalAgentServer);
        serverModeField.setBoolean(null, originalServerMode);
    }

    @Test
    void startupPassesIdentifierAndReturnsNativeResult() throws Exception {
        var identifiers = new ArrayList<String>();
        installAgentServer((proxy, method, args) -> {
            assertEquals("MaaAgentServerStartUp", method.getName());
            String identifier = (String) args[0];
            identifiers.add(identifier);
            return identifier.isEmpty() ? (byte) 0 : (byte) 1;
        });

        assertThrows(NullPointerException.class, () -> AgentServer.startUp(null));
        assertFalse(AgentServer.startUp(""));
        assertTrue(AgentServer.startUp("agent-identifier"));
        assertEquals(List.of("", "agent-identifier"), identifiers);
    }

    @Test
    void lifecycleMethodsDelegateToNativeServer() throws Exception {
        var calls = new ArrayList<String>();
        installAgentServer((proxy, method, args) -> {
            calls.add(method.getName());
            return null;
        });

        AgentServer.detach();
        AgentServer.join();
        AgentServer.shutDown();

        assertEquals(List.of("MaaAgentServerDetach", "MaaAgentServerJoin", "MaaAgentServerShutDown"), calls);
    }

    private void installAgentServer(InvocationHandler handler) throws Exception {
        agentServerField.set(null, Proxy.newProxyInstance(MaaAgentServerLibrary.class.getClassLoader(),
                new Class<?>[] { MaaAgentServerLibrary.class }, handler));
    }
}
