package dev.xardas.nekororewards;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.ItemStack;

/** One player's rewards: which days counted, progress of week and month, what was earned, what waits. */
public final class PlayerRewards {
    private static int configGeneration;

    /** Reward day (epoch day) that counted last, and the online ticks of the current day. */
    private long countedDay = Long.MIN_VALUE;
    private long todayDay = Long.MIN_VALUE;
    private int todayTicks;
    private int weekProgress;
    private long weekLastDay = Long.MIN_VALUE;
    private int monthProgress;
    private long monthLastDay = Long.MIN_VALUE;
    /** Keys of everything earned (daily:<date>, online:<date>:<minutes>, month:<yyyy-MM>:<day>, special:<date>, play:<minutes>, level:...). */
    private final Set<String> earned = new HashSet<>();
    private final List<Pending> pending = new ArrayList<>();
    private int nextId = 1;

    // not saved
    private int ticks;
    private int sinceJoin;
    private boolean joinDone;
    private boolean dirty = true;
    private int sentGeneration = -1;
    private final List<Pending> fresh = new ArrayList<>();

    public static void configChanged() {
        configGeneration++;
    }

    // ----- saving

    public void save(CompoundTag root, HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("counted_day", countedDay);
        tag.putLong("today_day", todayDay);
        tag.putInt("today_ticks", todayTicks);
        tag.putInt("week_progress", weekProgress);
        tag.putLong("week_last_day", weekLastDay);
        tag.putInt("month_progress", monthProgress);
        tag.putLong("month_last_day", monthLastDay);
        ListTag keys = new ListTag();
        for (String k : earned) keys.add(StringTag.valueOf(k));
        tag.put("earned", keys);
        ListTag list = new ListTag();
        for (Pending p : pending) list.add(p.save(registries, true));
        tag.put("pending", list);
        tag.putInt("next_id", nextId);
        root.put(NekoroRewards.MOD_ID, tag);
    }

    public void load(CompoundTag root, HolderLookup.Provider registries) {
        if (!root.contains(NekoroRewards.MOD_ID)) return;
        CompoundTag tag = root.getCompound(NekoroRewards.MOD_ID);
        countedDay = tag.getLong("counted_day");
        todayDay = tag.getLong("today_day");
        todayTicks = tag.getInt("today_ticks");
        weekProgress = tag.getInt("week_progress");
        weekLastDay = tag.getLong("week_last_day");
        monthProgress = tag.getInt("month_progress");
        monthLastDay = tag.getLong("month_last_day");
        earned.clear();
        for (Tag t : tag.getList("earned", Tag.TAG_STRING)) earned.add(t.getAsString());
        pending.clear();
        for (Tag t : tag.getList("pending", Tag.TAG_COMPOUND)) pending.add(Pending.load(registries, (CompoundTag) t));
        nextId = Math.max(1, tag.getInt("next_id"));
        dirty = true;
    }

    /** After death the new player object takes over everything (also that the join was handled). */
    public void copyFrom(PlayerRewards old) {
        countedDay = old.countedDay;
        todayDay = old.todayDay;
        todayTicks = old.todayTicks;
        weekProgress = old.weekProgress;
        weekLastDay = old.weekLastDay;
        monthProgress = old.monthProgress;
        monthLastDay = old.monthLastDay;
        earned.clear();
        earned.addAll(old.earned);
        pending.clear();
        pending.addAll(old.pending);
        nextId = old.nextId;
        sinceJoin = old.sinceJoin;
        joinDone = old.joinDone;
        dirty = true;
    }

    // ----- earning

    public void tick(ServerPlayer player) {
        if (++ticks % 20 != 0) return;
        RewardsConfig cfg = RewardsConfig.get();
        LocalDate date = cfg.today();
        long today = date.toEpochDay();
        if (today != todayDay) {
            todayDay = today;
            todayTicks = 0;
            prune(date);
            dirty = true;
        }
        todayTicks += 20;
        if (countedDay != today && todayTicks >= cfg.minutesPerDay * 1200) countDay(player, date);
        for (RewardsConfig.Timed t : cfg.dailyOnline) {
            if (t.minutes() * 1200 > todayTicks) break;
            earn(player, "daily", onlineKey(date, t), "online", t.minutes(), 0, "", t.reward());
        }
        playtime(player, cfg);
        if (ticks % 100 == 0) levels(player, cfg);

        if (!joinDone && (sinceJoin += 20) >= 60) {
            joinDone = true;
            fresh.clear();
            onJoin(player, cfg);
        }
        if (!fresh.isEmpty()) {
            if (cfg.notify && joinDone) notifyNew(player);
            fresh.clear();
        }
        if (dirty || sentGeneration != configGeneration) sync(player, false);
    }

    /** The player was online long enough today: daily, weekly, monthly and special day rewards. */
    void countDay(ServerPlayer player, LocalDate date) {
        RewardsConfig cfg = RewardsConfig.get();
        long today = date.toEpochDay();
        countedDay = today;
        int month = date.getMonthValue(), day = date.getDayOfMonth();
        if (cfg.daily != null) earn(player, "daily", "daily:" + date, "daily", month, day, "", cfg.daily);
        if (!cfg.weekly.isEmpty()) {
            if (cfg.weeklyResetOnMiss && weekLastDay != Long.MIN_VALUE && today - weekLastDay > 1) weekProgress = 0;
            if (weekLastDay != today) {
                int i = Math.floorMod(weekProgress, cfg.weekly.size());
                earn(player, "weekly", null, "day", i + 1, 0, "", cfg.weekly.get(i));
                weekProgress = (i + 1) % cfg.weekly.size();
                weekLastDay = today;
            }
        }
        if (cfg.monthlyOn()) {
            if (cfg.monthlyCalendar) {
                RewardDef def = cfg.monthlyFor(day);
                if (def != null) earn(player, "monthly", monthKey(date, day), "date", month, day, "", def);
            } else if (monthLastDay != today) {
                if (cfg.monthlyResetOnMiss && monthLastDay != Long.MIN_VALUE && today - monthLastDay > 1) monthProgress = 0;
                int i = Math.floorMod(monthProgress, cfg.monthlyDays.size());
                earn(player, "monthly", null, "day", i + 1, 0, "", cfg.monthlyDays.get(i));
                monthProgress = (i + 1) % cfg.monthlyDays.size();
                monthLastDay = today;
            }
        }
        RewardDef special = cfg.special.get(String.format("%02d-%02d", month, day));
        if (special != null) earn(player, "special", "special:" + date, "special", month, day, "", special);
        dirty = true;
    }

    private void playtime(ServerPlayer player, RewardsConfig cfg) {
        if (cfg.playtime.isEmpty()) return;
        int minutes = player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) / 1200;
        for (RewardsConfig.Timed t : cfg.playtime) {
            if (t.minutes() > minutes) break;
            earn(player, "playtime", "play:" + t.minutes(), "play", t.minutes(), 0, "", t.reward());
        }
    }

    private void levels(ServerPlayer player, RewardsConfig cfg) {
        if (cfg.levels.isEmpty() && cfg.totalEvery <= 0) return;
        Map<String, Integer> levels = RpgLink.levels(player);
        if (levels.isEmpty()) return;
        int total = 0;
        for (int l : levels.values()) total += l;
        for (RewardsConfig.LevelReward r : cfg.levels) {
            switch (r.skill()) {
                case "total" -> {
                    if (total >= r.level()) earn(player, "levels", "level:total:" + r.level(), "total", r.level(), 0, "", r.reward());
                }
                case "any" -> {
                    for (Map.Entry<String, Integer> e : levels.entrySet()) {
                        if (e.getValue() >= r.level()) {
                            earn(player, "levels", "level:any:" + e.getKey() + ":" + r.level(), "skill", r.level(), 0, e.getKey(), r.reward());
                        }
                    }
                }
                default -> {
                    Integer l = levels.get(r.skill());
                    if (l != null && l >= r.level()) {
                        earn(player, "levels", "level:" + r.skill() + ":" + r.level(), "skill", r.level(), 0, r.skill(), r.reward());
                    }
                }
            }
        }
        if (cfg.totalEvery > 0) {
            for (int n = cfg.totalEvery; n <= total; n += cfg.totalEvery) {
                earn(player, "levels", "level:every:" + n, "every", n, 0, "", cfg.totalEveryReward);
            }
        }
    }

    /** Adds a waiting reward unless this key was earned before (key null: always, for week and month counts). */
    private void earn(ServerPlayer player, String track, String key, String kind, int a, int b, String s, RewardDef def) {
        if (key != null && !earned.add(key)) return;
        List<RewardOption> options = def.earn(player.registryAccess(), player.getRandom());
        options.removeIf(RewardOption::isEmpty);
        if (options.isEmpty()) return;
        String k = key != null ? key : track + ":" + kind + ":" + a;
        Pending p = new Pending(nextId++, track, k, kind, a, b, s, def.isChoice() && options.size() > 1, options);
        pending.add(p);
        fresh.add(p);
        dirty = true;
    }

    static String onlineKey(LocalDate date, RewardsConfig.Timed t) {
        return "online:" + date + ":" + t.minutes() + (t.index() > 0 ? "#" + t.index() : "");
    }

    private static String monthKey(LocalDate date, int day) {
        return String.format("month:%04d-%02d:%d", date.getYear(), date.getMonthValue(), day);
    }

    /** Keys of past days are not needed any more (only the current month and year are shown). */
    private void prune(LocalDate today) {
        String month = String.format("month:%04d-%02d:", today.getYear(), today.getMonthValue());
        String year = "special:" + today.getYear() + "-";
        earned.removeIf(k -> (k.startsWith("daily:") && !k.equals("daily:" + today))
                || (k.startsWith("online:") && !k.startsWith("online:" + today + ":"))
                || (k.startsWith("month:") && !k.startsWith(month))
                || (k.startsWith("special:") && !k.startsWith(year)));
    }

    // ----- messages

    private void onJoin(ServerPlayer player, RewardsConfig cfg) {
        sync(player, false);
        if (pending.isEmpty() || cfg.onJoin.equals("none")) return;
        if (cfg.onJoin.equals("screen") && Platform.INSTANCE.hasMod(player)) {
            sync(player, true);
        } else {
            player.sendSystemMessage(Component.translatableWithFallback("nekororewards.chat.waiting",
                    "You have %s rewards waiting. %s", pending.size(), openLink()).withStyle(ChatFormatting.GOLD));
        }
    }

    private void notifyNew(ServerPlayer player) {
        for (Pending p : fresh) {
            player.sendSystemMessage(Component.translatableWithFallback("nekororewards.chat.new", "New reward: %s. %s",
                    Label.of(p.kind(), p.a(), p.b(), p.s()), openLink()).withStyle(ChatFormatting.GOLD));
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.4f, 1.4f);
    }

    private static MutableComponent openLink() {
        return Component.translatableWithFallback("nekororewards.chat.open", "[Open]").withStyle(style -> style
                .withColor(ChatFormatting.GREEN).withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/n rewards"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("/n rewards"))));
    }

    // ----- claiming

    /** From the screen: claim one waiting reward (option = the picked one of a choice). */
    public void claim(ServerPlayer player, int id, int option, boolean force) {
        Pending p = find(id);
        if (p == null) return;
        RewardOption o = p.options().get(Math.max(0, Math.min(option, p.options().size() - 1)));
        if (!force && !Inventories.fits(player, o.items())) {
            askDrop(player, id, option, false);
            return;
        }
        pending.remove(p);
        give(player, o);
        dirty = true;
        sync(player, false);
    }

    /** Every waiting reward that is not a choice. */
    public void claimAll(ServerPlayer player, boolean force) {
        List<Pending> all = new ArrayList<>();
        List<ItemStack> items = new ArrayList<>();
        for (Pending p : pending) {
            if (p.choice()) continue;
            all.add(p);
            items.addAll(p.options().get(0).items());
        }
        if (all.isEmpty()) return;
        if (!force && !Inventories.fits(player, items)) {
            askDrop(player, -1, 0, true);
            return;
        }
        for (Pending p : all) {
            pending.remove(p);
            give(player, p.options().get(0));
        }
        dirty = true;
        sync(player, false);
    }

    private Pending find(int id) {
        for (Pending p : pending) if (p.id() == id) return p;
        return null;
    }

    private static void give(ServerPlayer player, RewardOption o) {
        for (ItemStack stack : o.items()) Inventories.give(player, stack);
        if (o.xp() > 0) player.giveExperiencePoints(o.xp());
        var server = player.server;
        for (String command : o.commands()) {
            if (command.isBlank()) continue;
            String c = command.replace("{player}", player.getGameProfile().getName());
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.6f, 1.0f);
    }

    private static void askDrop(ServerPlayer player, int id, int option, boolean all) {
        CompoundTag tag = new CompoundTag();
        CompoundTag ask = new CompoundTag();
        ask.putInt("id", id);
        ask.putInt("option", option);
        ask.putBoolean("all", all);
        tag.put("confirm", ask);
        Platform.INSTANCE.sendToPlayer(player, new RewardsPayload(tag));
    }

    // ----- commands for operators

    public void reset() {
        countedDay = Long.MIN_VALUE;
        todayDay = Long.MIN_VALUE;
        todayTicks = 0;
        weekProgress = 0;
        weekLastDay = Long.MIN_VALUE;
        monthProgress = 0;
        monthLastDay = Long.MIN_VALUE;
        earned.clear();
        pending.clear();
        dirty = true;
    }

    /** Counts today now, as if the player had been online long enough (for testing). */
    public void countNow(ServerPlayer player) {
        LocalDate date = RewardsConfig.get().today();
        if (countedDay == date.toEpochDay()) {
            // already counted: count again for week and month (daily and special keys stay once per day)
            weekLastDay = Long.MIN_VALUE;
            monthLastDay = Long.MIN_VALUE;
        }
        countDay(player, date);
    }

    public int pendingCount() {
        return pending.size();
    }

    // ----- sync to the player's screen

    public void requestSync(ServerPlayer player, boolean open) {
        sync(player, open);
    }

    private void sync(ServerPlayer player, boolean open) {
        dirty = false;
        sentGeneration = configGeneration;
        if (!Platform.INSTANCE.hasMod(player)) return;
        CompoundTag tag = RewardsView.build(this, player);
        if (open) tag.putBoolean("open", true);
        Platform.INSTANCE.sendToPlayer(player, new RewardsPayload(tag));
    }

    // read by RewardsView
    List<Pending> pending() {
        return pending;
    }

    boolean earned(String key) {
        return earned.contains(key);
    }

    boolean countedToday() {
        return countedDay == todayDay;
    }

    int todayTicks() {
        return todayTicks;
    }

    int weekProgress() {
        return weekProgress;
    }

    int monthProgress() {
        return monthProgress;
    }

    static String monthKeyOf(LocalDate date, int day) {
        return monthKey(date, day);
    }

    /** Waiting rewards of a track that are not one of the given keys (shown in front of the tab's tiles). */
    List<Pending> otherPending(String track, Set<String> shownKeys) {
        List<Pending> out = new ArrayList<>();
        for (Pending p : pending) if (p.track().equals(track) && !shownKeys.contains(p.key())) out.add(p);
        return out;
    }

    Pending pendingFor(String track, String key) {
        for (Iterator<Pending> it = pending.iterator(); it.hasNext(); ) {
            Pending p = it.next();
            if (p.track().equals(track) && p.key().equals(key)) return p;
        }
        return null;
    }
}
