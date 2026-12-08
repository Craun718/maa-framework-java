package top.natsuu.maafw;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.jna.Pointer;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AgentClientTest {

    private Field agentClientField;
    private Object originalAgentClient;

    @BeforeEach
    void saveAgentClient() throws Exception {
        agentClientField = MaaLibrary.class.getDeclaredField("agentClient");
        agentClientField.setAccessible(true);
        originalAgentClient = agentClientField.get(null);
    }

    @AfterEach
    void restoreAgentClient() throws Exception {
        agentClientField.set(null, originalAgentClient);
    }

    @Test
    void tcpPortValidationAcceptsFullUnsignedShortRange() {
        assertEquals(0, AgentClient.requireValidTcpPort(0));
        assertEquals(65535, AgentClient.requireValidTcpPort(65535));
    }

    @Test
    void createTcpRejectsPortsOutsideUnsignedShortRange() {
        assertThrows(IllegalArgumentException.class, () -> AgentClient.createTcp(-1));
        assertThrows(IllegalArgumentException.class, () -> AgentClient.createTcp(65536));
    }

    @Test
    void createTcpForwardsAutomaticAndExplicitPorts() throws Exception {
        var ports = new ArrayList<Integer>();
        var destroyed = new ArrayList<Pointer>();
        Pointer handle = Pointer.createConstant(1234);
        installAgentClient((proxy, method, args) -> {
            switch (method.getName()) {
                case "MaaAgentClientCreateTcp":
                    ports.add(Short.toUnsignedInt((short) args[0]));
                    return handle;
                case "MaaAgentClientDestroy":
                    destroyed.add((Pointer) args[0]);
                    return null;
                default:
                    throw new AssertionError("Unexpected native call: " + method.getName());
            }
        });

        try (AgentClient automatic = AgentClient.createTcp(); AgentClient explicit = AgentClient.createTcp(65535)) {
            assertEquals(List.of(0, 65535), ports);
        }
        assertEquals(List.of(handle, handle), destroyed);
    }

    @Test
    void createTcpReportsNativeCreationFailure() throws Exception {
        installAgentClient((proxy, method, args) -> {
            assertEquals("MaaAgentClientCreateTcp", method.getName());
            return Pointer.NULL;
        });

        IllegalStateException error = assertThrows(IllegalStateException.class, AgentClient::createTcp);

        assertTrue(error.getMessage().contains("Failed to create TCP agent client"), error::getMessage);
    }

    private void installAgentClient(InvocationHandler handler) throws Exception {
        agentClientField.set(null, Proxy.newProxyInstance(MaaAgentClientLibrary.class.getClassLoader(),
                new Class<?>[] { MaaAgentClientLibrary.class }, handler));
    }
}
