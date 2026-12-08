package dev.xardas.nekororewards;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.HolderLookup;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * One reward of the config:
 * { "name": "...", "icon": "minecraft:iron_pickaxe", "items": ["minecraft:bread 8"], "pool": "basic", "rolls": 2,
 *   "xp": 50, "commands": ["..."] } or { "choose": [ reward, reward, ... ] } (the player picks one).
 */
public final class RewardDef {
    public record PoolRoll(String pool, int rolls) { }

    final String name;
    final String icon;
    final List<String> items;
    final List<PoolRoll> pools;
    final int xp;
    final List<String> commands;
    final List<RewardDef> choose;

    private RewardDef(JsonObject o) {
        name = JsonFile.string(o, "name", "");
        icon = JsonFile.string(o, "icon", "");
        items = JsonFile.strings(o, "items");
        pools = new ArrayList<>();
        if (o.has("pool")) pools.add(new PoolRoll(JsonFile.string(o, "pool", ""), Math.max(1, JsonFile.integer(o, "rolls", 1))));
        for (JsonObject p : JsonFile.objects(o, "pools")) {
            pools.add(new PoolRoll(JsonFile.string(p, "pool", ""), Math.max(1, JsonFile.integer(p, "rolls", 1))));
        }
        xp = Math.max(0, JsonFile.integer(o, "xp", 0));
        commands = JsonFile.strings(o, "commands");
        choose = new ArrayList<>();
        for (JsonObject c : JsonFile.objects(o, "choose")) choose.add(new RewardDef(c));
    }

    /** null for anything that is not a JSON object. */
    public static RewardDef parse(JsonElement e) {
        return e != null && e.isJsonObject() ? new RewardDef(e.getAsJsonObject()) : null;
    }

    void validate(HolderLookup.Provider registries) {
        for (String text : items) ItemText.parse(registries, text);
        if (!icon.isEmpty()) ItemText.parse(registries, icon);
        for (PoolRoll p : pools) {
            if (Pools.get(p.pool) == null) NekoroRewards.LOGGER.warn("Nekoro Rewards: no pool \"{}\" in config/Nekoro/Rewards/pools", p.pool);
        }
        for (RewardDef c : choose) c.validate(registries);
    }

    public boolean isChoice() {
        return !choose.isEmpty();
    }

    /** The options as they are given: pools rolled now. One option unless it is a choice. */
    public List<RewardOption> earn(HolderLookup.Provider registries, RandomSource random) {
        List<RewardOption> out = new ArrayList<>();
        if (isChoice()) {
            for (RewardDef c : choose) out.add(c.option(registries, random, true));
        } else {
            out.add(option(registries, random, true));
        }
        return out;
    }

    /** The options as the screen shows them before they are earned: pools named, not rolled. */
    public List<RewardOption> preview(HolderLookup.Provider registries) {
        List<RewardOption> out = new ArrayList<>();
        if (isChoice()) {
            for (RewardDef c : choose) out.add(c.option(registries, null, false));
        } else {
            out.add(option(registries, null, false));
        }
        return out;
    }

    private RewardOption option(HolderLookup.Provider registries, RandomSource random, boolean roll) {
        List<ItemStack> stacks = new ArrayList<>();
        for (String text : items) {
            ItemStack stack = ItemText.parse(registries, text);
            if (!stack.isEmpty()) stacks.add(stack);
        }
        List<String> randomList = new ArrayList<>();
        List<String> cmds = new ArrayList<>(commands);
        for (PoolRoll p : pools) {
            if (roll) {
                for (int i = 0; i < p.rolls; i++) {
                    Pools.Rolled r = Pools.rollAny(registries, p.pool, random);
                    if (r == null) continue;
                    if (!r.stack().isEmpty()) merge(stacks, r.stack());
                    if (!r.command().isEmpty()) cmds.add(r.command());
                }
            } else {
                randomList.add(p.pool + ":" + p.rolls);
            }
        }
        ItemStack iconStack = icon.isEmpty() ? ItemStack.EMPTY : ItemText.parse(registries, icon);
        if (iconStack.isEmpty() && !stacks.isEmpty()) iconStack = stacks.get(0).copyWithCount(1);
        if (iconStack.isEmpty() && !pools.isEmpty()) {
            Pools.Pool pool = Pools.get(pools.get(0).pool);
            if (pool != null) iconStack = ItemText.parse(registries, pool.icon());
        }
        if (iconStack.isEmpty()) iconStack = new ItemStack(xp > 0 ? Items.EXPERIENCE_BOTTLE : Items.CHEST);
        iconStack.setCount(1);
        return new RewardOption(name, iconStack, stacks, xp, List.copyOf(cmds), randomList);
    }

    /** Rolled items of the same kind are put together (3 rolls of 2 coins = 6 coins). */
    private static void merge(List<ItemStack> stacks, ItemStack add) {
        for (ItemStack s : stacks) {
            if (ItemStack.isSameItemSameComponents(s, add)) {
                s.grow(add.getCount());
                return;
            }
        }
        stacks.add(add);
    }
}
