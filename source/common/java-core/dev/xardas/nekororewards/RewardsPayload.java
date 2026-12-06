package dev.xardas.nekororewards;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: what the rewards screen shows (RewardsView), "open" the screen, or "confirm" dropping items. */
public record RewardsPayload(CompoundTag data) implements CustomPacketPayload {
    public static final Type<RewardsPayload> TYPE = new Type<>(NekoroRewards.id("rewards"));
    public static final StreamCodec<FriendlyByteBuf, RewardsPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.COMPOUND_TAG, RewardsPayload::data, RewardsPayload::new);

    @Override
    public Type<RewardsPayload> type() {
        return TYPE;
    }
}
