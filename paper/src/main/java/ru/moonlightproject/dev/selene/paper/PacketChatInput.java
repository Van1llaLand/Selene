package ru.moonlightproject.dev.selene.paper;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.UserDisconnectEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientChatMessage;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import org.bukkit.entity.Player;

final class PacketChatInput implements AutoCloseable {
    private final ConnectionGate<User> gate = new ConnectionGate<>();
    private final PacketListenerCommon registration;

    PacketChatInput(BiConsumer<Player, Supplier<String>> receive) {
        var api = PacketEvents.getAPI();
        if (api == null || !api.isInitialized() || api.isTerminated()) {
            throw new IllegalStateException("PacketEvents is not ready");
        }
        registration = api.getEventManager().registerListener(new PacketListenerAbstract(PacketListenerPriority.LOWEST) {
            @Override
            public void onPacketReceive(PacketReceiveEvent event) {
                if (event.getPacketType() != PacketType.Play.Client.CHAT_MESSAGE || gate.authenticated(event.getUser())) return;
                if (event.isCancelled()) return;
                event.setCancelled(true);
                if (event.getPlayer() instanceof Player player) {
                    receive.accept(player, () -> new WrapperPlayClientChatMessage(event).getMessage());
                }
            }

            @Override
            public void onUserDisconnect(UserDisconnectEvent event) {
                gate.close(event.getUser());
            }
        });
    }

    static boolean supportsDialogs(Player player) {
        ClientVersion version = PacketEvents.getAPI().getPlayerManager().getClientVersion(player);
        return version != null && version != ClientVersion.UNKNOWN && !version.isOlderThan(ClientVersion.V_1_21_6);
    }

    void open(Player player) {
        User user = PacketEvents.getAPI().getPlayerManager().getUser(player);
        if (user != null) gate.open(user);
    }

    void allowPublicChat(Player player) {
        gate.authenticate(PacketEvents.getAPI().getPlayerManager().getUser(player));
    }

    @Override
    public void close() {
        var api = PacketEvents.getAPI();
        if (api != null && !api.isTerminated()) api.getEventManager().unregisterListener(registration);
    }
}
