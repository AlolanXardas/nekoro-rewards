package dev.xardas.nekororewards;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Client to server: "claim" one reward (id, option of a choice), "claim_all", "sync" (the screen was opened),
 *  "open:<box>" (option = how many lootboxes) or "info:<box>" (the reward list of a lootbox). */
public record ActionPayload(String action, int id, int option, boolean force) implements CustomPacketPayload {
    public static final Type<ActionPayload> TYPE = new Type<>(NekoroRewards.id("action"));
    public static final StreamCodec<FriendlyByteBuf, ActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, ActionPayload::action, ByteBufCodecs.VAR_INT, ActionPayload::id,
            ByteBufCodecs.VAR_INT, ActionPayload::option, ByteBufCodecs.BOOL, ActionPayload::force, ActionPayload::new);

    @Override
    public Type<ActionPayload> type() {
        return TYPE;
    }

    /** On the server thread. */
    public void handle(ServerPlayer player) {
        PlayerRewards data = RewardsHolder.of(player);
        switch (action) {
            case "claim" -> data.claim(player, id, option, force);
            case "claim_all" -> data.claimAll(player, force);
            case "sync" -> data.requestSync(player, false);
            default -> {
                if (action.startsWith("open:")) Lootboxes.open(player, action.substring(5), option);
                else if (action.startsWith("info:")) Lootboxes.info(player, action.substring(5));
            }
        }
    }
}
