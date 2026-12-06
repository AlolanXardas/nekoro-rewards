package dev.xardas.nekororewards;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * An earned reward that waits to be claimed. Its pools are already rolled, so the player sees what it gives.
 * key: what it was earned for ("daily:2026-12-03", "weekly:2", "play:60"...), kind/a/b/s: its label (see Label).
 */
public record Pending(int id, String track, String key, String kind, int a, int b, String s, boolean choice,
                      List<RewardOption> options) {
    public CompoundTag save(HolderLookup.Provider registries, boolean withCommands) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("id", id);
        tag.putString("track", track);
        tag.putString("key", key);
        tag.putString("kind", kind);
        tag.putInt("a", a);
        tag.putInt("b", b);
        tag.putString("s", s);
        tag.putBoolean("choice", choice);
        ListTag list = new ListTag();
        for (RewardOption o : options) list.add(o.save(registries, withCommands));
        tag.put("options", list);
        return tag;
    }

    public static Pending load(HolderLookup.Provider registries, CompoundTag tag) {
        List<RewardOption> options = new ArrayList<>();
        for (Tag t : tag.getList("options", Tag.TAG_COMPOUND)) options.add(RewardOption.load(registries, (CompoundTag) t));
        return new Pending(tag.getInt("id"), tag.getString("track"), tag.getString("key"), tag.getString("kind"),
                tag.getInt("a"), tag.getInt("b"), tag.getString("s"), tag.getBoolean("choice"), options);
    }
}
