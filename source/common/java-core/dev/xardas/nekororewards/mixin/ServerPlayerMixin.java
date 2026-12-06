package dev.xardas.nekororewards.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.xardas.nekororewards.PlayerRewards;
import dev.xardas.nekororewards.RewardsHolder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

/** Keeps each player's rewards: saved with the player, kept after death, ticked. */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin implements RewardsHolder {
    @Unique
    private final PlayerRewards nekororewards$data = new PlayerRewards();

    @Override
    public PlayerRewards nekororewards$data() {
        return nekororewards$data;
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void nekororewards$save(CompoundTag tag, CallbackInfo ci) {
        nekororewards$data.save(tag, ((ServerPlayer) (Object) this).registryAccess());
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void nekororewards$load(CompoundTag tag, CallbackInfo ci) {
        nekororewards$data.load(tag, ((ServerPlayer) (Object) this).registryAccess());
    }

    @Inject(method = "restoreFrom", at = @At("TAIL"))
    private void nekororewards$restore(ServerPlayer old, boolean keepEverything, CallbackInfo ci) {
        nekororewards$data.copyFrom(((RewardsHolder) old).nekororewards$data());
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void nekororewards$tick(CallbackInfo ci) {
        nekororewards$data.tick((ServerPlayer) (Object) this);
    }
}
