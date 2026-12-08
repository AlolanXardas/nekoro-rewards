package dev.xardas.nekororewards;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

/** Shared names; the entry points are NekoroRewardsNeoForge and NekoroRewardsFabric. */
public final class NekoroRewards {
    public static final String MOD_ID = "nekororewards";
    public static final Logger LOGGER = LogUtils.getLogger();

    private NekoroRewards() { }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    /** Loads every config file again (server start and /reload); wrong item texts are logged at once. */
    public static void reload(net.minecraft.core.HolderLookup.Provider registries) {
        RewardsConfig.load();
        Pools.load(RewardsConfig.dir().resolve("pools"));
        Lootboxes.load(RewardsConfig.dir().resolve("lootboxes"));
        ItemText.clearReported();
        if (registries != null) {
            RewardsConfig.get().validate(registries);
            Pools.validate(registries);
            Lootboxes.validate(registries);
            ItemText.reportMissingMods();
        }
        PlayerRewards.configChanged();
    }
}
