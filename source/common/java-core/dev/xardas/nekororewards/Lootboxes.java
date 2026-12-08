package dev.xardas.nekororewards;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

/**
 * Lootboxes: config/Nekoro/Rewards/lootboxes/<id>.json. A box costs an item (e.g. a coin) and gives one weighted entry
 * per opening; each entry is a reward (items, pool rolls, xp, commands) with a rarity. Entries whose items all
 * belong to mods that are not installed are left out, the others share their weight.
 */
public final class Lootboxes {
    public static final String[] RARITIES = {"common", "uncommon", "rare", "epic", "shiny", "legendary"};
    private static final double[] WEIGHTS = {100, 25, 6, 1.5, 0.3, 0.05};
    /** At most this many boxes in one go. */
    public static final int MAX_OPEN = 1000;
    /** How many things of one reward the box list names when pointed at (the rest is "And N more"). */
    static final int SHOWN = 24;

    public record Entry(int rarity, double weight, String name, String icon, RewardDef def) { }

    public record Box(String id, String name, int order, String icon, String cost, List<Entry> entries) { }

    private static List<Box> boxes = List.of();

    private Lootboxes() { }

    public static List<Box> all() {
        return boxes;
    }

    public static Box get(String id) {
        for (Box b : boxes) if (b.id.equals(id)) return b;
        return null;
    }

    public static int rarity(String name) {
        for (int i = 0; i < RARITIES.length; i++) if (RARITIES[i].equalsIgnoreCase(name)) return i;
        return 0;
    }

    static void load(Path dir) {
        List<Box> loaded = new ArrayList<>();
        try {
            if (Files.notExists(dir)) {
                Files.createDirectories(dir);
                Files.writeString(dir.resolve("example.json"), EXAMPLE, StandardCharsets.UTF_8);
            }
            try (Stream<Path> files = Files.list(dir)) {
                for (Path file : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                    String id = file.getFileName().toString().replaceAll("\\.json$", "").toLowerCase(Locale.ROOT);
                    JsonObject o = JsonFile.read(file, "{}");
                    if (!JsonFile.bool(o, "enabled", true)) continue;
                    List<Entry> entries = new ArrayList<>();
                    for (JsonObject e : JsonFile.objects(o, "entries")) {
                        RewardDef def = RewardDef.parse(e);
                        if (def == null) continue;
                        int r = rarity(JsonFile.string(e, "rarity", "common"));
                        double w = JsonFile.number(e, "weight", WEIGHTS[r]);
                        if (w > 0) entries.add(new Entry(r, w, JsonFile.string(e, "name", ""), JsonFile.string(e, "icon", ""), def));
                    }
                    loaded.add(new Box(id, JsonFile.string(o, "name", id), JsonFile.integer(o, "order", 0),
                            JsonFile.string(o, "icon", "minecraft:chest"), JsonFile.string(o, "cost", ""), List.copyOf(entries)));
                }
            }
        } catch (IOException e) {
            NekoroRewards.LOGGER.error("Nekoro Rewards: could not read the lootboxes folder {}", dir, e);
        }
        loaded.sort((a, b) -> a.order != b.order ? Integer.compare(a.order, b.order) : a.id.compareTo(b.id));
        boxes = List.copyOf(loaded);
    }

    static void validate(HolderLookup.Provider registries) {
        for (Box b : boxes) {
            if (!b.cost.isEmpty()) ItemText.parse(registries, b.cost);
            for (Entry e : b.entries) e.def.validate(registries);
        }
    }

    /** Whether an entry can give anything with the mods installed now. */
    static boolean usable(HolderLookup.Provider registries, Entry e) {
        RewardDef d = e.def;
        if (d.xp > 0 || !d.commands.isEmpty()) return true;
        for (String text : d.items) if (!ItemText.parse(registries, text).isEmpty()) return true;
        for (RewardDef.PoolRoll p : d.pools) {
            Pools.Pool pool = Pools.get(p.pool());
            if (pool != null && !Pools.usable(registries, pool).isEmpty()) return true;
        }
        return false;
    }

    static List<Entry> usable(HolderLookup.Provider registries, Box box) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : box.entries) if (usable(registries, e)) out.add(e);
        return out;
    }

    private static ItemStack cost(HolderLookup.Provider registries, Box box) {
        return box.cost.isEmpty() ? ItemStack.EMPTY : ItemText.parse(registries, box.cost);
    }

    private static int count(ServerPlayer player, ItemStack cost) {
        int n = 0;
        for (ItemStack s : player.getInventory().items) if (ItemStack.isSameItemSameComponents(s, cost)) n += s.getCount();
        return n;
    }

    private static void take(ServerPlayer player, ItemStack cost, int amount) {
        for (ItemStack s : player.getInventory().items) {
            if (amount <= 0) return;
            if (!ItemStack.isSameItemSameComponents(s, cost)) continue;
            int t = Math.min(amount, s.getCount());
            s.shrink(t);
            amount -= t;
        }
    }

    /** Opens up to count boxes (as many as the player can pay for); every box is rolled on its own. */
    static void open(ServerPlayer player, String id, int count) {
        Box box = get(id);
        if (box == null) return;
        HolderLookup.Provider reg = player.registryAccess();
        List<Entry> usable = usable(reg, box);
        if (usable.isEmpty()) return;
        int n = Math.max(1, Math.min(count, MAX_OPEN));
        ItemStack cost = cost(reg, box);
        if (!cost.isEmpty()) {
            n = Math.min(n, count(player, cost) / Math.max(1, cost.getCount()));
            if (n <= 0) {
                player.sendSystemMessage(Component.translatableWithFallback("nekororewards.lootbox.no_cost",
                        "You need %s x %s to open this.", cost.getCount(), cost.getHoverName()).withStyle(ChatFormatting.RED));
                return;
            }
            take(player, cost, n * cost.getCount());
        }
        double total = 0;
        for (Entry e : usable) total += e.weight;
        RandomSource random = player.getRandom();
        // results: one line per thing won, added up
        Map<String, Object[]> won = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            double pick = random.nextDouble() * total;
            Entry entry = usable.get(usable.size() - 1);
            for (Entry e : usable) {
                pick -= e.weight;
                if (pick < 0) {
                    entry = e;
                    break;
                }
            }
            give(player, entry, random, won);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5f, 1.2f);
        CompoundTag tag = new CompoundTag();
        CompoundTag result = new CompoundTag();
        result.putString("box", id);
        result.putInt("opened", n);
        ListTag list = new ListTag();
        for (Object[] w : won.values()) {
            CompoundTag t = new CompoundTag();
            t.put("icon", ((ItemStack) w[0]).copyWithCount(1).save(reg));
            t.putString("label", (String) w[1]);
            t.putInt("count", (int) w[2]);
            t.putInt("rarity", (int) w[3]);
            list.add(t);
        }
        result.put("list", list);
        tag.put("lootbox_result", result);
        Platform.INSTANCE.sendToPlayer(player, new RewardsPayload(tag));
    }

    private static void give(ServerPlayer player, Entry entry, RandomSource random, Map<String, Object[]> won) {
        HolderLookup.Provider reg = player.registryAccess();
        RewardDef d = entry.def;
        var server = player.server;
        String name = player.getGameProfile().getName();
        for (String text : d.items) {
            ItemStack stack = ItemText.parse(reg, text);
            if (stack.isEmpty()) continue;
            add(won, stack, "", stack.getCount(), entry.rarity);
            Inventories.give(player, stack);
        }
        List<String> commands = new ArrayList<>(d.commands);
        for (RewardDef.PoolRoll p : d.pools) {
            for (int i = 0; i < p.rolls(); i++) {
                Pools.Rolled r = Pools.rollAny(reg, p.pool(), random);
                if (r == null) continue;
                if (!r.stack().isEmpty()) {
                    add(won, r.stack(), "", r.stack().getCount(), entry.rarity);
                    Inventories.give(player, r.stack());
                }
                if (!r.command().isEmpty()) {
                    commands.add(r.command());
                    ItemStack icon = r.icon().isEmpty() ? ItemStack.EMPTY : ItemText.parse(reg, r.icon());
                    add(won, icon, r.name().isEmpty() ? entry.name : r.name(), 1, entry.rarity);
                }
            }
        }
        if (d.xp > 0) {
            player.giveExperiencePoints(d.xp);
            add(won, new ItemStack(net.minecraft.world.item.Items.EXPERIENCE_BOTTLE), "XP", d.xp, entry.rarity);
        }
        if (!d.commands.isEmpty()) {
            ItemStack icon = entry.icon.isEmpty() ? ItemStack.EMPTY : ItemText.parse(reg, entry.icon);
            add(won, icon, entry.name, 1, entry.rarity);
        }
        for (String command : commands) {
            if (command.isBlank()) continue;
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                    command.replace("{player}", name));
        }
    }

    private static void add(Map<String, Object[]> won, ItemStack icon, String label, int count, int rarity) {
        String key = (label.isEmpty() ? icon.getItem().toString() + icon.getComponentsPatch() : label) + "|" + rarity;
        Object[] w = won.get(key);
        if (w == null) won.put(key, new Object[] {icon.copyWithCount(1), label, count, rarity});
        else w[2] = (int) w[2] + count;
    }

    /** The full list of a box for its screen: every usable entry with its chance and what it can give. */
    static void info(ServerPlayer player, String id) {
        Box box = get(id);
        if (box == null) return;
        HolderLookup.Provider reg = player.registryAccess();
        List<Entry> usable = usable(reg, box);
        double total = 0;
        for (Entry e : usable) total += e.weight;
        CompoundTag info = new CompoundTag();
        info.putString("box", id);
        info.putString("name", box.name);
        ItemStack cost = cost(reg, box);
        if (!cost.isEmpty()) {
            info.put("cost", cost.copyWithCount(1).save(reg));
            info.putInt("cost_count", cost.getCount());
        }
        ListTag entries = new ListTag();
        for (Entry e : usable) {
            CompoundTag t = new CompoundTag();
            t.putInt("rarity", e.rarity);
            t.putDouble("chance", e.weight / total);
            ListTag contents = new ListTag();
            int more = 0;
            ItemStack firstIcon = ItemStack.EMPTY;
            String firstName = "";
            for (String text : e.def.items) {
                ItemStack s = ItemText.parse(reg, text);
                if (s.isEmpty()) continue;
                if (firstIcon.isEmpty()) firstIcon = s;
                if (contents.size() < SHOWN) contents.add(content(reg, s, "", s.getCount()));
                else more++;
            }
            for (RewardDef.PoolRoll p : e.def.pools) {
                Pools.Pool pool = Pools.get(p.pool());
                if (pool == null) continue;
                if (firstName.isEmpty()) firstName = p.pool();
                for (Pools.Entry pe : Pools.usable(reg, pool)) {
                    ItemStack s = pe.isCommand() ? (pe.icon().isEmpty() ? ItemStack.EMPTY : ItemText.parse(reg, pe.icon())) : Pools.sample(reg, pe);
                    if (firstIcon.isEmpty() && !s.isEmpty()) firstIcon = s;
                    if (contents.size() < SHOWN) contents.add(content(reg, s, pe.isCommand() ? pe.name() : "", pe.isCommand() ? 1 : s.getCount()));
                    else more++;
                }
            }
            if (e.def.xp > 0 && contents.size() < SHOWN) contents.add(content(reg, new ItemStack(net.minecraft.world.item.Items.EXPERIENCE_BOTTLE), "XP", e.def.xp));
            ItemStack icon = e.icon.isEmpty() ? firstIcon : ItemText.parse(reg, e.icon);
            t.put("icon", (icon.isEmpty() ? new ItemStack(net.minecraft.world.item.Items.CHEST) : icon).copyWithCount(1).save(reg));
            String name = !e.name.isEmpty() ? e.name : e.def.items.size() == 1 && !firstIcon.isEmpty() ? "" : firstName;
            t.putString("name", name);
            if (name.isEmpty() && !firstIcon.isEmpty()) t.putInt("count", firstIcon.getCount());
            t.put("contents", contents);
            t.putInt("more", more);
            entries.add(t);
        }
        info.put("entries", entries);
        CompoundTag tag = new CompoundTag();
        tag.put("lootbox_info", info);
        Platform.INSTANCE.sendToPlayer(player, new RewardsPayload(tag));
    }

    private static CompoundTag content(HolderLookup.Provider reg, ItemStack icon, String label, int count) {
        CompoundTag c = new CompoundTag();
        if (!icon.isEmpty()) c.put("icon", icon.copyWithCount(1).save(reg));
        c.putString("label", label);
        c.putInt("count", count);
        return c;
    }

    private static final String EXAMPLE = """
            // A lootbox for Nekoro Rewards (the Lootboxes tab of the Rewards menu). Every .json file in this folder is
            // one lootbox, named by "name"; the file name is its id. This example is off ("enabled": false).
            //   "cost": the item that opening one box takes, as in /give with a count ("minecraft:emerald 2")
            //   "order": the place in the list, "icon": the item shown for the box
            //   "entries": what one opening can give, one entry per opening:
            //     "rarity": common, uncommon, rare, epic, shiny or legendary (sets the color and the default weight
            //               100, 25, 6, 1.5, 0.3, 0.05), "weight" overrides it
            //     "name" and "icon": how the entry looks in the list (default: its item or pool)
            //     and the reward: "items", "pool" + "rolls", "pools", "xp", "commands" ({player} = the player)
            //   Pools (pools/<name>.json) may also have command entries: { "command": "...", "name": "...", "icon": "..." }.
            // Entries whose items belong to mods that are not installed are left out.
            {
              "enabled": false,
              "name": "Example Lootbox",
              "order": 0,
              "icon": "minecraft:chest",
              "cost": "minecraft:emerald 1",
              "entries": [
                { "rarity": "common", "items": ["minecraft:bread 8"] },
                { "rarity": "uncommon", "items": ["minecraft:iron_ingot 4"] },
                { "rarity": "rare", "name": "Random Basic Item", "pool": "basic" },
                { "rarity": "epic", "items": ["minecraft:diamond 2"] },
                { "rarity": "shiny", "items": ["minecraft:netherite_scrap"] },
                { "rarity": "legendary", "items": ["minecraft:enchanted_golden_apple"] }
              ]
            }
            """;
}
