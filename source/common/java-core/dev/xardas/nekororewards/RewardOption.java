package dev.xardas.nekororewards;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * What one reward (or one option of a choice) gives: items, experience points and commands. An earned reward has its
 * random pools already rolled into "items"; a preview of a reward not earned yet lists them in "random" instead.
 */
public record RewardOption(String name, ItemStack icon, List<ItemStack> items, int xp, List<String> commands,
                           List<String> random) {
    public CompoundTag save(HolderLookup.Provider registries, boolean withCommands) {
        CompoundTag tag = new CompoundTag();
        if (!name.isEmpty()) tag.putString("name", name);
        if (!icon.isEmpty()) tag.put("icon", stackTag(registries, icon));
        ListTag list = new ListTag();
        for (ItemStack stack : items) if (!stack.isEmpty()) list.add(stackTag(registries, stack));
        tag.put("items", list);
        if (xp > 0) tag.putInt("xp", xp);
        ListTag cmds = new ListTag();
        if (withCommands) for (String c : commands) cmds.add(StringTag.valueOf(c));
        tag.put("commands", cmds);
        tag.putInt("command_count", commands.size());
        ListTag rnd = new ListTag();
        for (String r : random) rnd.add(StringTag.valueOf(r));
        tag.put("random", rnd);
        return tag;
    }

    public static RewardOption load(HolderLookup.Provider registries, CompoundTag tag) {
        List<ItemStack> items = new ArrayList<>();
        for (Tag t : tag.getList("items", Tag.TAG_COMPOUND)) {
            ItemStack stack = stack(registries, (CompoundTag) t);
            if (!stack.isEmpty()) items.add(stack);
        }
        List<String> commands = new ArrayList<>();
        for (Tag t : tag.getList("commands", Tag.TAG_STRING)) commands.add(t.getAsString());
        // the client only gets the number of commands, not the commands themselves
        int count = tag.getInt("command_count");
        while (commands.size() < count) commands.add("");
        List<String> random = new ArrayList<>();
        for (Tag t : tag.getList("random", Tag.TAG_STRING)) random.add(t.getAsString());
        ItemStack icon = tag.contains("icon") ? stack(registries, tag.getCompound("icon")) : ItemStack.EMPTY;
        return new RewardOption(tag.getString("name"), icon, items, tag.getInt("xp"), commands, random);
    }

    /** Minecraft's item data allows at most 99 in a stack; rewards can have more, so the count is kept apart. */
    private static CompoundTag stackTag(HolderLookup.Provider registries, ItemStack stack) {
        CompoundTag tag = (CompoundTag) stack.copyWithCount(1).save(registries);
        tag.putInt("nekoro_count", stack.getCount());
        return tag;
    }

    private static ItemStack stack(HolderLookup.Provider registries, CompoundTag tag) {
        ItemStack stack = ItemStack.parseOptional(registries, tag);
        if (!stack.isEmpty() && tag.contains("nekoro_count")) stack.setCount(Math.max(1, tag.getInt("nekoro_count")));
        return stack;
    }

    /** Whether there is anything to give. */
    public boolean isEmpty() {
        return items.isEmpty() && xp <= 0 && commands.isEmpty() && random.isEmpty();
    }
}
