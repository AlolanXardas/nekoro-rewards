package dev.xardas.nekororewards.neoforge;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

import dev.xardas.nekororewards.RewardsPayload;
import dev.xardas.nekororewards.client.ClientRewards;

/** Client-only NeoForge hooks. */
public final class NeoForgeClient {
    private NeoForgeClient() { }

    public static void init(IEventBus modBus) {
        dev.xardas.nekororewards.api.RewardsClientApi.register();
        modBus.addListener((RegisterKeyMappingsEvent event) -> event.register(ClientRewards.OPEN_KEY));
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((ClientTickEvent.Post event) -> ClientRewards.tick());
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> ClientRewards.reset());
        ClientRewards.sender = payload -> {
            var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
            if (connection != null && connection.hasChannel(payload.type())) {
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(payload);
            }
        };
    }

    public static void receive(RewardsPayload payload) {
        ClientRewards.receive(payload.data());
    }
}
