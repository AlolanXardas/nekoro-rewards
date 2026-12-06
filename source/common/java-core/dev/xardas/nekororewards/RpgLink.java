package dev.xardas.nekororewards;

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.server.level.ServerPlayer;

/** Skill levels of Nekoro RPG, read through its RpgApi by reflection, so Rewards does not need RPG. */
public final class RpgLink {
    private static boolean looked;
    private static Method skillIds, enabled, xp, level;

    private RpgLink() { }

    public static boolean present() {
        if (!looked) {
            looked = true;
            try {
                Class<?> api = Class.forName("dev.xardas.nekororpg.api.RpgApi");
                skillIds = api.getMethod("skillIds");
                enabled = api.getMethod("enabled", String.class);
                xp = api.getMethod("xp", ServerPlayer.class, String.class);
                level = api.getMethod("level", double.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                xp = null;
            }
        }
        return xp != null;
    }

    /** Level of every skill that is on, in the screen's order; empty without RPG. */
    @SuppressWarnings("unchecked")
    public static Map<String, Integer> levels(ServerPlayer player) {
        Map<String, Integer> out = new LinkedHashMap<>();
        if (!present()) return out;
        try {
            for (String id : (List<String>) skillIds.invoke(null)) {
                if (!(boolean) enabled.invoke(null, id)) continue;
                out.put(id, (int) level.invoke(null, (double) xp.invoke(null, player, id)));
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            out.clear();
        }
        return out;
    }
}
