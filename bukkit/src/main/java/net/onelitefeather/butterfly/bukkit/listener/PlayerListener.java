package net.onelitefeather.butterfly.bukkit.listener;

import com.destroystokyo.paper.profile.ProfileProperty;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.onelitefeather.butterfly.api.LuckPermsAPI;
import net.onelitefeather.butterfly.api.chat.ChatLine;
import net.onelitefeather.butterfly.api.chat.ChatMessageParser;
import net.onelitefeather.butterfly.api.chat.PlayerHeads;
import net.onelitefeather.butterfly.api.config.ButterflySettings;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.UUID;

public final class PlayerListener implements Listener {

    /**
     * Runs a task for a player once the server has finished placing that player.
     */
    @FunctionalInterface
    public interface AfterJoin {
        void schedule(Player player, Runnable task);
    }

    private final ButterflySettings settings;
    private final AfterJoin afterJoin;

    public PlayerListener(ButterflySettings settings, AfterJoin afterJoin) {
        this.settings = settings;
        this.afterJoin = afterJoin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void handlePlayerJoin(PlayerJoinEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        // Paper sends the joining player's tab list entry only after PlayerJoinEvent, so a display name update
        // sent during the event reaches clients that do not know the player yet. Apply it on the next tick instead.
        afterJoin.schedule(event.getPlayer(), () -> LuckPermsAPI.luckPermsAPI().setDisplayName(LuckPermsAPI.luckPermsAPI().getUser(uuid)));
    }

    @EventHandler
    public void handleChat(AsyncChatEvent event) {
        // Parsed once per message, not once per viewer: only the sender's permissions decide which tags work
        UUID senderId = event.getPlayer().getUniqueId();
        Component parsed = ChatMessageParser.parse(
                PlainTextComponentSerializer.plainText().serialize(event.message()),
                node -> LuckPermsAPI.luckPermsAPI().hasPermission(senderId, node));
        // Built once per message as well; null leaves the head out
        Component head = settings.chatHeadEnabled() ? headOf(event.getPlayer()) : null;
        event.renderer((source, sourceDisplayName, message, viewer) -> ChatLine.compose(head, sourceDisplayName, parsed));
    }

    private static Component headOf(Player player) {
        ProfileProperty textures = player.getPlayerProfile().getProperties().stream()
                .filter(property -> property.getName().equals("textures"))
                .findFirst()
                .orElse(null);
        return PlayerHeads.of(player.getUniqueId(), player.getName(),
                textures == null ? null : textures.getValue(), textures == null ? null : textures.getSignature());
    }
}
