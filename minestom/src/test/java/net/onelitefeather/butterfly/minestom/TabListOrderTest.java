package net.onelitefeather.butterfly.minestom;

import net.minestom.server.coordinate.Pos;
import net.minestom.server.network.packet.server.play.PlayerInfoUpdatePacket;
import net.minestom.server.network.packet.server.play.PlayerInfoUpdatePacket.Action;
import net.minestom.testing.Collector;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import net.minestom.testing.TestConnection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Clients must know a player's tab-list entry (ADD_PLAYER) before they receive its display name;
 * otherwise they ignore the update for an unknown player. Minestom sends the entry first, these tests keep it that way.
 */
@EnvTest
class TabListOrderTest {

    private static final UUID OBSERVER_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");

    private ExtensionFixture fixture;
    private ButterflyLifecycle lifecycle;

    @BeforeEach
    void startExtension(Env env, @TempDir Path dataDirectory) {
        fixture = new ExtensionFixture(env, dataDirectory);
        fixture.luckPerms.addGroup("member", 10, "<gray>[Member] ", "gray");
        fixture.luckPerms.addUser(OBSERVER_ID, "member");
        fixture.registerLuckPerms();
        lifecycle = fixture.newLifecycle();
        lifecycle.start();
    }

    @AfterEach
    void cleanUp() {
        lifecycle.stop();
        fixture.unregisterLuckPerms();
    }

    @Test
    @DisplayName("an online player learns about a joining player before receiving its display name")
    void onlinePlayerLearnsAboutJoiningPlayerBeforeDisplayName() {
        var observer = fixture.spawnConnection(OBSERVER_ID, "Bob");
        Collector<PlayerInfoUpdatePacket> received = observer.connection().trackIncoming(PlayerInfoUpdatePacket.class);

        fixture.spawnPlayer();

        List<PlayerInfoUpdatePacket> all = received.collect();
        assertOrderedForPlayer(all, ExtensionFixture.PLAYER_ID);
    }

    @Test
    @DisplayName("a joining player learns about itself before receiving its own display name")
    void joiningPlayerLearnsAboutItselfBeforeDisplayName() {
        TestConnection connection = fixture.createConnection(ExtensionFixture.PLAYER_ID, ExtensionFixture.PLAYER_NAME);
        Collector<PlayerInfoUpdatePacket> received = connection.trackIncoming(PlayerInfoUpdatePacket.class);

        connection.connect(fixture.env.createFlatInstance(), Pos.ZERO);
        fixture.env.tick();

        List<PlayerInfoUpdatePacket> all = received.collect();
        assertOrderedForPlayer(all, ExtensionFixture.PLAYER_ID);
    }

    /**
     * The first packet about the player adds it to the tab list, and a later packet carries its display name.
     */
    private static void assertOrderedForPlayer(List<PlayerInfoUpdatePacket> all, UUID uuid) {
        List<PlayerInfoUpdatePacket> packets = all.stream()
                .filter(packet -> packet.entries().stream().anyMatch(entry -> entry.uuid().equals(uuid)))
                .toList();

        assertFalse(packets.isEmpty(),
                "clients must receive a player info packet for " + uuid + ", got " + all);
        assertTrue(packets.getFirst().actions().contains(Action.ADD_PLAYER),
                "the first player info packet for " + uuid + " must add the player to the tab list, got " + all);
        assertTrue(packets.stream().anyMatch(packet -> hasDisplayName(packet, uuid)),
                "a player info packet for " + uuid + " must carry a display name, got " + all);
    }

    private static boolean hasDisplayName(PlayerInfoUpdatePacket packet, UUID uuid) {
        return packet.actions().contains(Action.UPDATE_DISPLAY_NAME) && packet.entries().stream()
                .anyMatch(entry -> entry.uuid().equals(uuid) && entry.displayName() != null);
    }
}
