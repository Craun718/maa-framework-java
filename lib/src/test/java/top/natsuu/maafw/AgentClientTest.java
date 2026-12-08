package top.natsuu.maafw;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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

    private static final Pointer HANDLE = Pointer.createConstant(1234);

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

    @Test
    void defaultAndEmptyIdentifiersRequestNativeGeneratedIdentifier() throws Exception {
        var creationCalls = new ArrayList<String>();
        installAgentClient((proxy, method, args) -> switch (method.getName()) {
            case "MaaAgentClientCreateV2" -> {
                assertNull(args[0]);
                creationCalls.add(method.getName());
                yield HANDLE;
            }
            case "MaaAgentClientDestroy" -> null;
            default -> throw new AssertionError("Unexpected native call: " + method.getName());
        });

        try (AgentClient automatic = new AgentClient(); AgentClient empty = new AgentClient("")) {
            assertEquals(List.of("MaaAgentClientCreateV2", "MaaAgentClientCreateV2"), creationCalls);
        }
    }

    @Test
    void identifierConstructorReportsNativeCreationFailure() throws Exception {
        installAgentClient((proxy, method, args) -> {
            assertEquals("MaaAgentClientCreateV2", method.getName());
            return Pointer.NULL;
        });

        IllegalStateException error = assertThrows(IllegalStateException.class, AgentClient::new);
        assertEquals("Failed to create agent client", error.getMessage());
    }

    @Test
    void timeoutForwardsMillisecondsAndReturnsTheNativeBoolean() throws Exception {
        var timeouts = new ArrayList<Long>();
        installAgentClient((proxy, method, args) -> switch (method.getName()) {
            case "MaaAgentClientCreateTcp" -> HANDLE;
            case "MaaAgentClientDestroy" -> null;
            case "MaaAgentClientSetTimeout" -> {
                assertSame(HANDLE, args[0]);
                long milliseconds = (long) args[1];
                timeouts.add(milliseconds);
                yield milliseconds < 0 ? (byte) 0 : (byte) 1;
            }
            default -> throw new AssertionError("Unexpected native call: " + method.getName());
        });

        try (AgentClient client = AgentClient.createTcp()) {
            assertTrue(client.setTimeout(0));
            assertTrue(client.setTimeout(1500));
            assertFalse(client.setTimeout(-1));
        }
        assertEquals(List.of(0L, 1500L, -1L), timeouts);
    }

    @Test
    void nullResourcesAndSinksFailBeforeCallingNativeCode() throws Exception {
        installAgentClient((proxy, method, args) -> switch (method.getName()) {
            case "MaaAgentClientCreateTcp" -> HANDLE;
            case "MaaAgentClientDestroy" -> null;
            default -> throw new AssertionError("Unexpected native call: " + method.getName());
        });

        try (AgentClient client = AgentClient.createTcp()) {
            Resource resource = new Resource(HANDLE);
            Controller controller = new Controller(HANDLE);
            Tasker tasker = new Tasker(HANDLE);
            assertThrows(NullPointerException.class, () -> client.bind(null));
            assertThrows(NullPointerException.class, () -> client.registerSink(null, controller, tasker));
            assertThrows(NullPointerException.class, () -> client.registerSink(resource, null, tasker));
            assertThrows(NullPointerException.class, () -> client.registerSink(resource, controller, null));
        }
    }

    private void installAgentClient(InvocationHandler handler) throws Exception {
        agentClientField.set(null, Proxy.newProxyInstance(MaaAgentClientLibrary.class.getClassLoader(),
                new Class<?>[] { MaaAgentClientLibrary.class }, handler));
    }
}
