package dev.xardas.nekororewards.client;

import dev.xardas.nekorolibrary.client.FlatConfirmScreen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

import dev.xardas.nekororewards.ActionPayload;
import dev.xardas.nekororewards.RewardOption;

/** The player's own rewards as the server sent them, the key, and the messages from and to the server. */
public final class ClientRewards {
    public static final String CATEGORY = "key.categories.nekororewards";
    public static final KeyMapping OPEN_KEY = new KeyMapping("key.nekororewards.open", InputConstants.UNKNOWN.getValue(), CATEGORY);

    /** Set by the loader: sends a payload to the server when it has the mod. */
    public static Consumer<ActionPayload> sender = payload -> { };

    /** One tile of a tab, see RewardsView. */
    public record Tile(String kind, int a, int b, String s, int state, int id, boolean choice, int have,
                       List<RewardOption> options) { }

    public record Tab(String track, List<Tile> tiles) {
        boolean claimable() {
            for (Tile t : tiles) if (t.id >= 0) return true;
            return false;
        }
    }

    public static boolean known;
    static List<Tab> tabs = List.of();
    public static int waiting;
    static int todayTicks, needTicks, playedMinutes, nextTicks = -1;
    static boolean counted;
    /** The reward list of the lootbox shown now, and the result of the last opening (LootboxScreen). */
    static CompoundTag lootInfo, lootResult;
    /** Client ticks since the last data came, to count the minutes of today on. */
    static int ticksSince;

    private ClientRewards() { }

    static void send(String action, int id, int option, boolean force) {
        sender.accept(new ActionPayload(action, id, option, force));
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ticksSince++;
        while (OPEN_KEY.consumeClick()) {
            if (mc.player != null && mc.screen == null) open(null);
        }
    }

    /** Opens the screen; back is where Escape returns to (the inventory when opened from its dot), or null. */
    static void open(net.minecraft.client.gui.screens.Screen back) {
        send("sync", 0, 0, false);
        Minecraft.getInstance().setScreen(new RewardsScreen(back));
    }

    /** The Rewards menu for RewardsClientApi: asks for fresh data and returns the screen. */
    public static net.minecraft.client.gui.screens.Screen menu(net.minecraft.client.gui.screens.Screen parent) {
        send("sync", 0, 0, false);
        return new RewardsScreen(parent);
    }

    public static void reset() {
        known = false;
        tabs = List.of();
        waiting = 0;
    }

    public static void receive(CompoundTag data) {
        Minecraft mc = Minecraft.getInstance();
        if (data.contains("lootbox_info")) {
            lootInfo = data.getCompound("lootbox_info");
            return;
        }
        if (data.contains("lootbox_result")) {
            lootResult = data.getCompound("lootbox_result");
            return;
        }
        if (data.contains("confirm")) {
            CompoundTag ask = data.getCompound("confirm");
            int id = ask.getInt("id"), option = ask.getInt("option");
            boolean all = ask.getBoolean("all");
            var back = mc.screen;
            mc.setScreen(new FlatConfirmScreen(yes -> {
                if (yes) send(all ? "claim_all" : "claim", id, option, true);
                mc.setScreen(back instanceof ChoiceScreen choice ? choice.parent() : back);
            }, Component.translatable("nekororewards.confirm.title"), Component.translatable("nekororewards.confirm.text")));
            return;
        }
        HolderLookup.Provider registries = mc.level != null ? mc.level.registryAccess() : null;
        if (registries == null) return;
        List<Tab> list = new ArrayList<>();
        for (Tag t : data.getList("tabs", Tag.TAG_COMPOUND)) {
            CompoundTag tab = (CompoundTag) t;
            List<Tile> tiles = new ArrayList<>();
            for (Tag tt : tab.getList("tiles", Tag.TAG_COMPOUND)) {
                CompoundTag tile = (CompoundTag) tt;
                List<RewardOption> options = new ArrayList<>();
                for (Tag o : tile.getList("options", Tag.TAG_COMPOUND)) options.add(RewardOption.load(registries, (CompoundTag) o));
                tiles.add(new Tile(tile.getString("kind"), tile.getInt("a"), tile.getInt("b"), tile.getString("s"),
                        tile.getInt("state"), tile.getInt("id"), tile.getBoolean("choice"), tile.getInt("have"), options));
            }
            list.add(new Tab(tab.getString("track"), tiles));
        }
        tabs = list;
        waiting = data.getInt("waiting");
        todayTicks = data.getInt("today_ticks");
        needTicks = data.getInt("need_ticks");
        nextTicks = data.contains("next_ticks") ? data.getInt("next_ticks") : -1;
        counted = data.getBoolean("counted");
        playedMinutes = data.getInt("played_minutes");
        ticksSince = 0;
        known = true;
        if (data.getBoolean("open") && mc.player != null && !(mc.screen instanceof RewardsScreen)) {
            mc.setScreen(new RewardsScreen(null));
        }
    }

    /** Minutes until the next reward of today (day counting or time online); -1 when none comes today. */
    static int nextMinutes() {
        if (nextTicks < 0) return -1;
        return Math.max(1, (nextTicks - todayTicks - ticksSince + 1199) / 1200);
    }

    /** Minutes online today. */
    static int onlineMinutes() {
        return (todayTicks + ticksSince) / 1200;
    }

    /** Minutes still needed online today before the day counts; 0 when it counted. */
    static int minutesLeft() {
        if (counted) return 0;
        int left = needTicks - todayTicks - ticksSince;
        return Math.max(1, (left + 1199) / 1200);
    }
}
