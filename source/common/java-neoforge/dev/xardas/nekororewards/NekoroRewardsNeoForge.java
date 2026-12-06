package dev.xardas.nekororewards;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import dev.xardas.nekororewards.neoforge.NeoForgeClient;

/** NeoForge entry point: connects NeoForge's events to the shared code. */
@Mod(NekoroRewards.MOD_ID)
public final class NekoroRewardsNeoForge {
    public NekoroRewardsNeoForge(IEventBus modBus) {
        // optional: players with the mod can join servers without it
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1").optional()
                .playToClient(RewardsPayload.TYPE, RewardsPayload.STREAM_CODEC,
                        (RewardsPayload payload, IPayloadContext context) -> context.enqueueWork(
                                () -> NeoForgeClient.receive(payload)))
                .playToServer(ActionPayload.TYPE, ActionPayload.STREAM_CODEC,
                        (ActionPayload payload, IPayloadContext context) -> context.enqueueWork(() -> {
                            if (context.player() instanceof net.minecraft.server.level.ServerPlayer player) payload.handle(player);
                        })));
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((AddReloadListenerEvent event) -> NekoroRewards.reload(event.getRegistryAccess()));
        bus.addListener((RegisterCommandsEvent event) -> RewardsCommands.register(event.getDispatcher()));
        if (FMLEnvironment.dist.isClient()) NeoForgeClient.init(modBus);
    }
}
