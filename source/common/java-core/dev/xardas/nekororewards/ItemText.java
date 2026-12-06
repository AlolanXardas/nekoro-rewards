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
                if (REPORTED.add(spec)) NekoroRewards.LOGGER.warn("Nekoro Rewards: no item \"{}\" ({}), left out", spec, e.getMessage());
            }
            return ItemStack.EMPTY;
        }
    }

    static void clearReported() {
        synchronized (REPORTED) {
            REPORTED.clear();
        }
    }
}
