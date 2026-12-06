package dev.xardas.nekororewards;

import java.nio.file.Path;
import java.util.ServiceLoader;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** The few things that differ between NeoForge and Fabric. Each loader project provides one implementation. */
public interface Platform {
    Platform INSTANCE = ServiceLoader.load(Platform.class, Platform.class.getClassLoader()).findFirst()
            .orElseThrow(() -> new IllegalStateException("No Platform for this mod loader"));

    Path configDir();

    boolean isModLoaded(String modId);

    /** Whether the player's game has this mod (can get its payloads). */
    boolean hasMod(ServerPlayer player);

    /** Sends only when the player's game has this mod. */
    void sendToPlayer(ServerPlayer player, CustomPacketPayload payload);
}
