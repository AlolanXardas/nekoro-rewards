package dev.xardas.nekororewards;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Random pools: config/Nekoro/Rewards/pools/<name>.json, each with weighted entries. A reward rolls a pool a number of
 * times ("pool" + "rolls") and gets one entry per roll.
 */
public final class Pools {
    /** One entry: an item text (or #tag for a random item of the tag), its count and its weight; or a command
     *  ({player} = the player) with a name and an icon item for the screen (e.g. a Pokemon). */
    public record Entry(String item, int min, int max, int weight, String command, String name, String icon) {
        boolean isCommand() {
            return !command.isEmpty();
        }
    }

    /** What one roll gave: a stack, or a command with its name and icon. */
    public record Rolled(ItemStack stack, String command, String name, String icon) { }

    public record Pool(String name, String icon, List<Entry> entries) {
        int totalWeight() {
            int sum = 0;
            for (Entry e : entries) sum += e.weight;
            return sum;
        }
    }

    private static Map<String, Pool> pools = Map.of();

    private Pools() { }

    public static Pool get(String name) {
        return pools.get(name.toLowerCase(Locale.ROOT));
    }

    static void load(Path dir) {
        Map<String, Pool> loaded = new HashMap<>();
        try {
            if (Files.notExists(dir)) {
                Files.createDirectories(dir);
                Files.writeString(dir.resolve("basic.json"), BASIC, StandardCharsets.UTF_8);
            }
            try (Stream<Path> files = Files.list(dir)) {
                for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                    String name = file.getFileName().toString().replaceAll("\\.json$", "").toLowerCase(Locale.ROOT);
                    JsonObject o = JsonFile.read(file, "{}");
                    List<Entry> entries = new ArrayList<>();
                    for (JsonObject e : JsonFile.objects(o, "entries")) {
                        String item = JsonFile.string(e, "item", "");
                        String command = JsonFile.string(e, "command", "");
                        if (item.isEmpty() && command.isEmpty()) continue;
                        int min = 1, max = 1;
                        JsonElement count = e.get("count");
                        if (count != null && count.isJsonArray()) {
                            JsonArray a = count.getAsJsonArray();
                            min = a.size() > 0 ? a.get(0).getAsInt() : 1;
                            max = a.size() > 1 ? a.get(1).getAsInt() : min;
                        } else if (count != null) {
                            min = max = count.getAsInt();
                        } else {
                            min = max = 0; // the count of the item text
                        }
                        entries.add(new Entry(item, Math.max(0, min), Math.max(min, max), Math.max(1, JsonFile.integer(e, "weight", 1)),
                                command, JsonFile.string(e, "name", ""), JsonFile.string(e, "icon", "")));
                    }
                    loaded.put(name, new Pool(name, JsonFile.string(o, "icon", "minecraft:chest"), List.copyOf(entries)));
                }
            }
        } catch (IOException e) {
            NekoroRewards.LOGGER.error("Nekoro Rewards: could not read the pools folder {}", dir, e);
        }
        pools = Map.copyOf(loaded);
    }

    static void validate(HolderLookup.Provider registries) {
        for (Pool pool : pools.values()) {
            for (Entry e : pool.entries) if (!e.isCommand() && !e.item.startsWith("#")) ItemText.parse(registries, e.item);
            ItemText.parse(registries, pool.icon);
        }
    }

    /** One roll: a stack, or EMPTY when the pool is missing or the picked item does not exist (commands are skipped). */
    public static ItemStack roll(HolderLookup.Provider registries, String poolName, RandomSource random) {
        Rolled r = rollAny(registries, poolName, random);
        return r == null ? ItemStack.EMPTY : r.stack();
    }

    /** One roll of items or commands; null when the pool is missing or has nothing usable. */
    public static Rolled rollAny(HolderLookup.Provider registries, String poolName, RandomSource random) {
        Pool pool = get(poolName);
        if (pool == null) {
            NekoroRewards.LOGGER.warn("Nekoro Rewards: no pool \"{}\" in config/Nekoro/Rewards/pools", poolName);
            return null;
        }
        List<Entry> usable = usable(registries, pool);
        int total = 0;
        for (Entry e : usable) total += e.weight;
        if (total <= 0) return null;
        int pick = random.nextInt(total);
        for (Entry e : usable) {
            pick -= e.weight;
            if (pick < 0) {
                if (e.isCommand()) return new Rolled(ItemStack.EMPTY, e.command, e.name, e.icon);
                return new Rolled(stack(registries, e, random), "", "", "");
            }
        }
        return null;
    }

    /** Entries of mods that are not installed are skipped, the others share their weight. */
    public static List<Entry> usable(HolderLookup.Provider registries, Pool pool) {
        List<Entry> usable = new ArrayList<>();
        RandomSource random = RandomSource.create(0);
        for (Entry e : pool.entries) {
            // a command counts only when its icon item exists, so commands of a mod that is not installed are left out
            if (e.isCommand() ? e.icon.isEmpty() || !ItemText.parse(registries, e.icon).isEmpty() : !stack(registries, e, random).isEmpty()) usable.add(e);
        }
        return usable;
    }

    /** The stack of an item entry with its smallest count (for lists on the screen). */
    public static ItemStack sample(HolderLookup.Provider registries, Entry e) {
        ItemStack stack = stack(registries, e, RandomSource.create(0));
        if (!stack.isEmpty() && e.max > 0) stack.setCount(Math.max(1, e.min));
        return stack;
    }

    private static ItemStack stack(HolderLookup.Provider registries, Entry e, RandomSource random) {
        ItemStack stack;
        if (e.item.startsWith("#")) {
            String[] parts = e.item.substring(1).trim().split(" ");
            ResourceLocation id = ResourceLocation.tryParse(parts[0]);
            if (id == null) return ItemStack.EMPTY;
            var tag = registries.lookupOrThrow(Registries.ITEM).get(TagKey.create(Registries.ITEM, id));
            if (tag.isEmpty() || tag.get().size() == 0) return ItemStack.EMPTY;
            Holder<Item> item = tag.get().get(random.nextInt(tag.get().size()));
            stack = new ItemStack(item, parts.length > 1 && parts[1].matches("\\d+") ? Integer.parseInt(parts[1]) : 1);
        } else {
            stack = ItemText.parse(registries, e.item);
        }
        if (stack.isEmpty()) return stack;
        if (e.max > 0) stack.setCount(e.min + (e.max > e.min ? random.nextInt(e.max - e.min + 1) : 0));
        return stack.getCount() > 0 ? stack : ItemStack.EMPTY;
    }

    private static final String BASIC = """
            // A random pool for Nekoro Rewards. A reward with "pool": "basic" gets one of these entries per roll.
            // Every .json file in this folder is a pool named after the file.
            //   "item": an item as in /give ("minecraft:bread 8", components in [...] work too), or "#tag" for a random
            //           item of an item tag; items of mods that are not installed are left out
            //   "count": a number or [min, max] (leave it out to use the count of "item")
            //   "weight": how likely it is compared with the other entries (default 1)
            //   "command", "name", "icon": instead of "item", a command run by the server ({player} = the player's name)
            //           with the name and icon shown for it; left out when the icon item does not exist
            //   "icon" of the pool: the item shown for "random from this pool" before the reward is earned
            {
              "icon": "minecraft:chest",
              "entries": [
                { "item": "minecraft:bread", "count": [4, 8], "weight": 10 },
                { "item": "minecraft:iron_ingot", "count": [2, 5], "weight": 8 },
                { "item": "minecraft:gold_ingot", "count": [1, 3], "weight": 5 },
                { "item": "minecraft:emerald", "count": [1, 3], "weight": 4 },
                { "item": "minecraft:experience_bottle", "count": [2, 6], "weight": 4 },
                { "item": "minecraft:diamond", "weight": 1 }
              ]
            }
            """;
}
