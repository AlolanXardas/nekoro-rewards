package dev.xardas.nekororewards.neoforge;

import java.nio.file.Path;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;

import dev.xardas.nekororewards.Platform;
import dev.xardas.nekororewards.RewardsPayload;

public final class NeoForgePlatform implements Platform {
    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public boolean isModLoaded(String modId) {
        return ModList.get().isLoaded(modId);
    }

    @Override
    public boolean hasMod(ServerPlayer player) {
        return player.connection != null && player.connection.hasChannel(RewardsPayload.TYPE);
    }

    @Override
    public void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
        if (hasMod(player)) PacketDistributor.sendToPlayer(player, payload);
    }
}
