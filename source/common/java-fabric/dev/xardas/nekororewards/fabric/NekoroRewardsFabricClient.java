package dev.xardas.nekororewards.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

import dev.xardas.nekororewards.RewardsPayload;
import dev.xardas.nekororewards.client.ClientRewards;

public final class NekoroRewardsFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        dev.xardas.nekororewards.api.RewardsClientApi.register();
        KeyBindingHelper.registerKeyBinding(ClientRewards.OPEN_KEY);
        ClientPlayNetworking.registerGlobalReceiver(RewardsPayload.TYPE,
                (payload, context) -> context.client().execute(() -> ClientRewards.receive(payload.data())));
        ClientTickEvents.END_CLIENT_TICK.register(client -> ClientRewards.tick());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientRewards.reset());
        ClientRewards.sender = payload -> {
            if (ClientPlayNetworking.canSend(payload.type())) ClientPlayNetworking.send(payload);
        };
    }
}
