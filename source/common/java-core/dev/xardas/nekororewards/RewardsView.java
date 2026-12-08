package dev.xardas.nekororewards;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * What the rewards screen shows, built on the server: one tab per kind of reward, each with tiles. A tile is
 * claimable (its waiting reward), claimed, missed, "today" (counts after the online time) or still to come.
 */
public final class RewardsView {
    public static final int FUTURE = 0, CLAIMABLE = 1, CLAIMED = 2, MISSED = 3, TODAY = 4;

    private RewardsView() { }

    static CompoundTag build(PlayerRewards data, ServerPlayer player) {
        RewardsConfig cfg = RewardsConfig.get();
        HolderLookup.Provider reg = player.registryAccess();
        LocalDate date = cfg.today();
        CompoundTag root = new CompoundTag();
        root.putInt("today_ticks", data.todayTicks());
        root.putInt("need_ticks", cfg.minutesPerDay * 1200);
        root.putBoolean("counted", data.countedToday());
        root.putInt("waiting", data.pendingCount());
        root.putInt("played_minutes", player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) / 1200);
        ListTag tabs = new ListTag();
        boolean counted = data.countedToday();

        // daily: waiting ones, then today
        // the next reward of today: the day counting (daily, weekly, monthly, special day) or time online
        int nextAt = -1;
        if (!counted && (cfg.daily != null || !cfg.weekly.isEmpty() || cfg.monthlyOn() || !cfg.special.isEmpty())) {
            nextAt = cfg.minutesPerDay * 1200;
        }
        for (RewardsConfig.Timed t : cfg.dailyOnline) {
            int at = t.minutes() * 1200;
            if (at > data.todayTicks()) {
                if (nextAt < 0 || at < nextAt) nextAt = at;
                break;
            }
        }
        root.putInt("next_ticks", nextAt);

        // daily: waiting ones, then today, then the rewards for time online today
        if (cfg.daily != null || !cfg.dailyOnline.isEmpty()) {
            Tab tab = new Tab("daily", data, reg);
            String key = "daily:" + date;
            Set<String> keys = new HashSet<>();
            keys.add(key);
            for (RewardsConfig.Timed t : cfg.dailyOnline) keys.add(PlayerRewards.onlineKey(date, t));
            tab.others(keys);
            if (cfg.daily != null) {
                Pending today = data.pendingFor("daily", key);
                if (today != null) tab.tile(today);
                else tab.tile("daily", date.getMonthValue(), date.getDayOfMonth(), "", data.earned(key) ? CLAIMED : TODAY, cfg.daily, 0);
            }
            for (RewardsConfig.Timed t : cfg.dailyOnline) {
                String k = PlayerRewards.onlineKey(date, t);
                Pending p = data.pendingFor("daily", k);
                if (p != null) tab.tile(p);
                else tab.tile("online", t.minutes(), 0, "", data.earned(k) ? CLAIMED : FUTURE, t.reward(), 0);
            }
            tabs.add(tab.save());
        }
        // lootboxes: one tile per box (opened in its own screen)
        if (!Lootboxes.all().isEmpty()) {
            Tab tab = new Tab("lootboxes", data, reg);
            for (Lootboxes.Box b : Lootboxes.all()) {
                ItemStack icon = ItemText.parse(reg, b.icon());
                RewardOption o = new RewardOption(b.name(), icon.isEmpty() ? new ItemStack(Items.CHEST) : icon.copyWithCount(1),
                        List.of(), 0, List.of(), List.of());
                CompoundTag t = Tab.base("lootbox", b.order(), 0, b.id(), FUTURE, 0);
                t.putInt("id", -1);
                t.putBoolean("choice", false);
                ListTag options = new ListTag();
                options.add(o.save(reg, false));
                t.put("options", options);
                tab.tiles.add(t);
            }
            tabs.add(tab.save());
        }
        // weekly: the 7 (or more) days of the current week
        if (!cfg.weekly.isEmpty()) {
            Tab tab = counted(cfg.weekly, "weekly", data.weekProgress(), counted, data, reg);
            tabs.add(tab.save());
        }
        // monthly: the days of this month with a reward, or the count list
        if (cfg.monthlyOn()) {
            if (cfg.monthlyCalendar) {
                Tab tab = new Tab("monthly", data, reg);
                Set<String> keys = new HashSet<>();
                List<Runnable> later = new ArrayList<>();
                for (int day = 1; day <= date.lengthOfMonth(); day++) {
                    RewardDef def = cfg.monthlyFor(day);
                    if (def == null) continue;
                    String key = PlayerRewards.monthKeyOf(date, day);
                    keys.add(key);
                    int d = day;
                    later.add(() -> {
                        Pending p = data.pendingFor("monthly", key);
                        if (p != null) {
                            tab.tile(p);
                            return;
                        }
                        int state = data.earned(key) ? CLAIMED : d < date.getDayOfMonth() ? MISSED
                                : d == date.getDayOfMonth() ? TODAY : FUTURE;
                        tab.tile("date", date.getMonthValue(), d, "", state, def, 0);
                    });
                }
                tab.others(keys);
                later.forEach(Runnable::run);
                tabs.add(tab.save());
            } else {
                tabs.add(counted(cfg.monthlyDays, "monthly", data.monthProgress(), counted, data, reg).save());
            }
        }
        // special days, from today on through the year
        if (!cfg.special.isEmpty()) {
            Tab tab = new Tab("special", data, reg);
            List<Object[]> days = new ArrayList<>();
            Set<String> keys = new HashSet<>();
            for (Map.Entry<String, RewardDef> e : cfg.special.entrySet()) {
                int m = Integer.parseInt(e.getKey().substring(0, 2)), d = Integer.parseInt(e.getKey().substring(3, 5));
                if (m < 1 || m > 12 || d < 1 || d > 31) continue;
                String key = "special:" + date.getYear() + "-" + e.getKey();
                keys.add(key);
                // order: today and later this year first, then the days that come next year
                int order = (m * 32 + d) - (date.getMonthValue() * 32 + date.getDayOfMonth());
                if (order < 0) order += 13 * 32;
                days.add(new Object[] {order, m, d, key, e.getValue()});
            }
            days.sort((a, b) -> Integer.compare((int) a[0], (int) b[0]));
            tab.others(keys);
            for (Object[] o : days) {
                String key = (String) o[3];
                Pending p = data.pendingFor("special", key);
                if (p != null) {
                    tab.tile(p);
                    continue;
                }
                int order = (int) o[0];
                int state = data.earned(key) ? CLAIMED : order == 0 ? TODAY : FUTURE;
                tab.tile("special", (int) o[1], (int) o[2], "", state, (RewardDef) o[4], 0);
            }
            tabs.add(tab.save());
        }
        // play time
        if (!cfg.playtime.isEmpty()) {
            Tab tab = new Tab("playtime", data, reg);
            Set<String> keys = new HashSet<>();
            for (RewardsConfig.Timed t : cfg.playtime) keys.add("play:" + t.minutes());
            tab.others(keys);
            for (RewardsConfig.Timed t : cfg.playtime) {
                String key = "play:" + t.minutes();
                Pending p = data.pendingFor("playtime", key);
                if (p != null) tab.tile(p);
                else tab.tile("play", t.minutes(), 0, "", data.earned(key) ? CLAIMED : FUTURE, t.reward(), 0);
            }
            tabs.add(tab.save());
        }
        // skill levels (with Nekoro RPG)
        if ((!cfg.levels.isEmpty() || cfg.totalEvery > 0) && RpgLink.present()) {
            Map<String, Integer> levels = RpgLink.levels(player);
            int total = 0;
            for (int l : levels.values()) total += l;
            Tab tab = new Tab("levels", data, reg);
            List<Object[]> tiles = new ArrayList<>();
            Set<String> keys = new HashSet<>();
            for (RewardsConfig.LevelReward r : cfg.levels) {
                if (r.skill().equals("total")) {
                    tiles.add(new Object[] {"level:total:" + r.level(), "total", r.level(), "", r.reward()});
                } else if (r.skill().equals("any")) {
                    for (String skill : levels.keySet()) {
                        tiles.add(new Object[] {"level:any:" + skill + ":" + r.level(), "skill", r.level(), skill, r.reward()});
                    }
                } else if (levels.containsKey(r.skill())) {
                    tiles.add(new Object[] {"level:" + r.skill() + ":" + r.level(), "skill", r.level(), r.skill(), r.reward()});
                }
            }
            if (cfg.totalEvery > 0) {
                int next = (total / cfg.totalEvery + 1) * cfg.totalEvery;
                tiles.add(new Object[] {"level:every:" + next, "every", next, "", cfg.totalEveryReward});
            }
            for (Object[] o : tiles) keys.add((String) o[0]);
            tab.others(keys);
            for (Object[] o : tiles) {
                String key = (String) o[0];
                Pending p = data.pendingFor("levels", key);
                if (p != null) {
                    tab.tile(p);
                    continue;
                }
                String kind = (String) o[1], skill = (String) o[3];
                int level = (int) o[2];
                int have = kind.equals("skill") ? levels.getOrDefault(skill, 0) : total;
                tab.tile(kind, level, 0, skill, data.earned(key) ? CLAIMED : FUTURE, (RewardDef) o[4], have);
            }
            tabs.add(tab.save());
        }
        root.put("tabs", tabs);
        return root;
    }

    /** Week or month counted by days online: the list, with the next one marked. */
    private static Tab counted(List<RewardDef> list, String track, int progress, boolean countedToday, PlayerRewards data,
                               HolderLookup.Provider reg) {
        Tab tab = new Tab(track, data, reg);
        Set<String> keys = new HashSet<>();
        for (int i = 0; i < list.size(); i++) keys.add(track + ":day:" + (i + 1));
        tab.others(keys);
        for (int i = 0; i < list.size(); i++) {
            Pending p = data.pendingFor(track, track + ":day:" + (i + 1));
            if (p != null) {
                tab.tile(p);
                continue;
            }
            int state = i < progress ? CLAIMED : i == progress && !countedToday ? TODAY : FUTURE;
            tab.tile("day", i + 1, 0, "", state, list.get(i), 0);
        }
        return tab;
    }

    private static final class Tab {
        final String track;
        final PlayerRewards data;
        final HolderLookup.Provider reg;
        final ListTag tiles = new ListTag();

        Tab(String track, PlayerRewards data, HolderLookup.Provider reg) {
            this.track = track;
            this.data = data;
            this.reg = reg;
        }

        /** Waiting rewards of this kind that have no tile of their own (an older day, last week...). */
        void others(Set<String> keys) {
            for (Pending p : data.otherPending(track, keys)) tile(p);
        }

        void tile(Pending p) {
            CompoundTag t = base(p.kind(), p.a(), p.b(), p.s(), CLAIMABLE, 0);
            t.putInt("id", p.id());
            t.putBoolean("choice", p.choice());
            ListTag options = new ListTag();
            for (RewardOption o : p.options()) options.add(o.save(reg, false));
            t.put("options", options);
            tiles.add(t);
        }

        void tile(String kind, int a, int b, String s, int state, RewardDef def, int have) {
            CompoundTag t = base(kind, a, b, s, state, have);
            t.putInt("id", -1);
            t.putBoolean("choice", def.isChoice());
            ListTag options = new ListTag();
            for (RewardOption o : def.preview(reg)) options.add(o.save(reg, false));
            t.put("options", options);
            tiles.add(t);
        }

        static CompoundTag base(String kind, int a, int b, String s, int state, int have) {
            CompoundTag t = new CompoundTag();
            t.putString("kind", kind);
            t.putInt("a", a);
            t.putInt("b", b);
            t.putString("s", s);
            t.putInt("state", state);
            if (have > 0) t.putInt("have", have);
            return t;
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("track", track);
            t.put("tiles", tiles);
            return t;
        }
    }
}
