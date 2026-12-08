package dev.xardas.nekororewards;

import java.util.HashSet;
import java.util.Set;

import com.mojang.brigadier.StringReader;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;

/** Item texts of the config: the same as in /give, with a count after a space: "minecraft:bread 8". */
public final class ItemText {
    /** Texts already reported as wrong, so the log gets each one once. */
    private static final Set<String> REPORTED = new HashSet<>();
    /** Item texts of mods that are not installed: left out without a warning each, counted for one summary line. */
    private static final Set<String> MISSING_MODS = new HashSet<>();

    private ItemText() { }

    /** The stack, or EMPTY when the item does not exist (a mod that is not installed) or the text is wrong. */
    public static ItemStack parse(HolderLookup.Provider registries, String spec) {
        String s = spec.trim();
        int count = 1;
        int space = s.lastIndexOf(' ');
        if (space > 0 && s.substring(space + 1).matches("\\d+")) {
            count = Math.max(1, Integer.parseInt(s.substring(space + 1)));
            s = s.substring(0, space).trim();
        }
        try {
            ItemParser.ItemResult result = new ItemParser(registries).parse(new StringReader(s));
            ItemStack stack = new ItemStack(result.item(), count);
            stack.applyComponents(result.components());
            return stack;
        } catch (Exception e) {
            synchronized (REPORTED) {
                String missing = missingMod(s);
                if (missing != null) {
                    MISSING_MODS.add(missing);
                    REPORTED.add(spec);
                } else if (REPORTED.add(spec)) NekoroRewards.LOGGER.warn("Nekoro Rewards: no item \"{}\" ({}), left out", spec, e.getMessage());
            }
            return ItemStack.EMPTY;
        }
    }

    /** IDS: every "namespace:path" in an item text (the item and the ids inside its components, e.g. enchantments). */
    private static final java.util.regex.Pattern IDS = java.util.regex.Pattern.compile("([a-z0-9_.-]+):[a-z0-9_./-]+");

    /** The first mod named in the text that is not installed, or null. */
    private static String missingMod(String text) {
        java.util.regex.Matcher m = IDS.matcher(text);
        while (m.find()) {
            String ns = m.group(1);
            if (!ns.equals("minecraft") && !ns.equals("c") && !Platform.INSTANCE.isModLoaded(ns)) return ns;
        }
        return null;
    }

    static void clearReported() {
        synchronized (REPORTED) {
            REPORTED.clear();
            MISSING_MODS.clear();
        }
    }

    /** One log line naming the mods whose items were left out because they are not installed. */
    static void reportMissingMods() {
        synchronized (REPORTED) {
            if (!MISSING_MODS.isEmpty()) NekoroRewards.LOGGER.info("Nekoro Rewards: items of mods that are not installed are left out: {}", String.join(", ", new java.util.TreeSet<>(MISSING_MODS)));
        }
    }
}
