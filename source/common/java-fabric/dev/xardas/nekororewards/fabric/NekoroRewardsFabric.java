package dev.xardas.nekororewards.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import dev.xardas.nekororewards.ActionPayload;
import dev.xardas.nekororewards.NekoroRewards;
import dev.xardas.nekororewards.RewardsCommands;
import dev.xardas.nekororewards.RewardsPayload;

/** Fabric entry point: connects Fabric API events to the shared code. */
public final class NekoroRewardsFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playS2C().register(RewardsPayload.TYPE, RewardsPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ActionPayload.TYPE, ActionPayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ActionPayload.TYPE,
                (payload, context) -> context.server().execute(() -> payload.handle(context.player())));
        ServerLifecycleEvents.SERVER_STARTING.register(server -> NekoroRewards.reload(server.registryAccess()));
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> NekoroRewards.reload(server.registryAccess()));
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> RewardsCommands.register(dispatcher));
    }
}
