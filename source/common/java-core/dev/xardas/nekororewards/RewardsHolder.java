package dev.xardas.nekororewards;

import net.minecraft.server.level.ServerPlayer;

/** Added to ServerPlayer by ServerPlayerMixin. */
public interface RewardsHolder {
    PlayerRewards nekororewards$data();

    static PlayerRewards of(ServerPlayer player) {
        return ((RewardsHolder) player).nekororewards$data();
    }
}
