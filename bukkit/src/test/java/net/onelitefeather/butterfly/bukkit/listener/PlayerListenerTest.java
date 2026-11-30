package net.onelitefeather.butterfly.bukkit.listener;

import net.kyori.adventure.text.Component;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.model.group.Group;
import net.luckperms.api.model.user.User;
import net.luckperms.api.model.user.UserManager;
import net.luckperms.api.LuckPermsRegistration;
import net.onelitefeather.butterfly.api.LuckPermsAPI;
import net.onelitefeather.butterfly.api.LuckPermsService;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerLoginEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

class PlayerListenerTest {

    private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-000000000042");

    private final RecordingService service = new RecordingService();
    private final List<ScheduledTask> scheduled = new ArrayList<>();
    private final Player player = stub(Player.class, (proxy, method, args) -> switch (method.getName()) {
        case "getUniqueId" -> PLAYER_ID;
        default -> null;
    });
    private final User user = stub(User.class, (proxy, method, args) -> null);
    private final PlayerListener listener = new PlayerListener(null, (p, task) -> scheduled.add(new ScheduledTask(p, task)));

    @BeforeEach
    void installLuckPermsService() {
        LuckPermsAPI.setLuckPermsService(service);
    }

    @AfterEach
    void restoreServices() {
        LuckPermsAPI.setLuckPermsService(new NoOpService());
        LuckPermsRegistration.unregister();
    }

    @Test
    @DisplayName("the join event itself does not touch the tab list")
    void joinEventDoesNotTouchTabList() {
        listener.handlePlayerJoin(new PlayerJoinEvent(player, Component.empty()));

        assertEquals(0, service.updates.size(), "no display name may be sent while the join event runs");
        assertEquals(1, scheduled.size(), "exactly one task must be scheduled for the joining player");
        assertSame(player, scheduled.getFirst().player(), "the task must be scheduled for the joining player");
    }

    @Test
    @DisplayName("the display name is applied once the scheduled task runs")
    void displayNameIsAppliedWhenScheduledTaskRuns() {
        LuckPermsRegistration.register(luckPermsWithUser(PLAYER_ID, user));
        listener.handlePlayerJoin(new PlayerJoinEvent(player, Component.empty()));

        scheduled.getFirst().task().run();

        assertEquals(1, service.updates.size(), "the display name must be applied exactly once");
        assertSame(user, service.updates.getFirst(), "the display name must be applied for the joining player's user");
    }

    @Test
    @DisplayName("the listener does not react to the login event")
    void listenerHasNoLoginHandler() {
        boolean takesLoginEvent = Arrays.stream(PlayerListener.class.getDeclaredMethods())
                .flatMap(method -> Arrays.stream(method.getParameterTypes()))
                .anyMatch(PlayerLoginEvent.class::isAssignableFrom);

        assertFalse(takesLoginEvent, "no listener method may take a PlayerLoginEvent");
    }

    private static LuckPerms luckPermsWithUser(UUID uuid, User user) {
        UserManager userManager = stub(UserManager.class, (proxy, method, args) ->
                "getUser".equals(method.getName()) && uuid.equals(args[0]) ? user : null);
        return stub(LuckPerms.class, (proxy, method, args) ->
                "getUserManager".equals(method.getName()) ? userManager : null);
    }

    private static <T> T stub(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> switch (method.getName()) {
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            case "toString" -> type.getSimpleName() + " test double";
            default -> handler.invoke(proxy, method, args);
        }));
    }

    private record ScheduledTask(Player player, Runnable task) {
    }

    private static final class RecordingService implements LuckPermsService {

        private final List<User> updates = new ArrayList<>();

        @Override
        public Group getDefaultGroup() {
            return null;
        }

        @Override
        public void setDisplayName(User user) {
            updates.add(user);
        }
    }

    private static final class NoOpService implements LuckPermsService {

        @Override
        public Group getDefaultGroup() {
            return null;
        }

        @Override
        public void setDisplayName(User user) {
            // no-op
        }
    }
}
