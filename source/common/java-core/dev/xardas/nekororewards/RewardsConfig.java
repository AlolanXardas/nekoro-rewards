package dev.xardas.nekororewards;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** All files in config/Nekoro/Rewards/: settings and one file per kind of reward. */
public final class RewardsConfig {
    /** A play time reward: after this many minutes played. */
    /** index: 0 for the first reward at that minute, 1, 2... for more rewards at the same minute (daily online). */
    public record Timed(int minutes, int index, RewardDef reward) {
        public Timed(int minutes, RewardDef reward) {
            this(minutes, 0, reward);
        }
    }

    /** A skill level reward: "total" (all skills together), a skill id, or "any" (every skill on its own). */
    public record LevelReward(String skill, int level, RewardDef reward) { }

    private static volatile RewardsConfig current = new RewardsConfig();

    // settings.json
    public int dayStartHour;
    public int minutesPerDay = 30;
    public String onJoin = "chat";
    public boolean notify = true;

    public RewardDef daily;
    /** Rewards for time online on the current day (daily.json "online"), sorted by minutes. */
    public List<Timed> dailyOnline = List.of();
    public boolean weeklyResetOnMiss;
    public List<RewardDef> weekly = List.of();
    public boolean monthlyCalendar = true;
    public boolean monthlyResetOnMiss;
    public List<RewardDef> monthlyDays = List.of();
    public Map<Integer, RewardDef> monthlyDates = Map.of();
    public RewardDef monthlyDefault;
    /** Special days of the year, "MM-DD". */
    public Map<String, RewardDef> special = Map.of();
    public List<Timed> playtime = List.of();
    public List<LevelReward> levels = List.of();
    public int totalEvery;
    public RewardDef totalEveryReward;

    private RewardsConfig() { }

    public static RewardsConfig get() {
        return current;
    }

    public static Path dir() {
        return Platform.INSTANCE.configDir().resolve("Nekoro").resolve("Rewards");
    }

    static void load() {
        Path dir = dir();
        RewardsConfig c = new RewardsConfig();
        JsonObject settings = JsonFile.read(dir.resolve("settings.json"), DefaultFiles.SETTINGS);
        c.dayStartHour = Math.floorMod(JsonFile.integer(settings, "day_start_hour", 0), 24);
        c.minutesPerDay = Math.max(0, JsonFile.integer(settings, "minutes_online_per_day", 30));
        c.onJoin = JsonFile.string(settings, "on_join", "chat").toLowerCase(Locale.ROOT);
        c.notify = JsonFile.bool(settings, "notify", true);

        JsonObject daily = JsonFile.read(dir.resolve("daily.json"), DefaultFiles.DAILY);
        if (JsonFile.bool(daily, "enabled", true)) {
            c.daily = RewardDef.parse(daily.get("reward"));
            c.dailyOnline = online(daily);
        }

        JsonObject weekly = JsonFile.read(dir.resolve("weekly.json"), DefaultFiles.WEEKLY);
        if (JsonFile.bool(weekly, "enabled", true)) {
            c.weeklyResetOnMiss = JsonFile.bool(weekly, "reset_on_missed_day", false);
            c.weekly = list(weekly, "days");
        }

        JsonObject monthly = JsonFile.read(dir.resolve("monthly.json"), DefaultFiles.MONTHLY);
        if (JsonFile.bool(monthly, "enabled", true)) {
            c.monthlyCalendar = !"count".equalsIgnoreCase(JsonFile.string(monthly, "mode", "calendar"));
            c.monthlyResetOnMiss = JsonFile.bool(monthly, "reset_on_missed_day", false);
            c.monthlyDays = list(monthly, "days");
            Map<Integer, RewardDef> dates = new TreeMap<>();
            JsonObject calendar = JsonFile.obj(monthly, "calendar");
            for (Map.Entry<String, JsonElement> e : calendar.entrySet()) {
                RewardDef def = RewardDef.parse(e.getValue());
                if (def == null) continue;
                if (e.getKey().equalsIgnoreCase("default")) {
                    c.monthlyDefault = def;
                } else {
                    try {
                        int day = Integer.parseInt(e.getKey().trim());
                        if (day >= 1 && day <= 31) dates.put(day, def);
                    } catch (NumberFormatException ex) {
                        NekoroRewards.LOGGER.warn("Nekoro Rewards: monthly.json: \"{}\" is not a day of the month", e.getKey());
                    }
                }
            }
            c.monthlyDates = dates;
        }

        JsonObject special = JsonFile.read(dir.resolve("special_days.json"), DefaultFiles.SPECIAL);
        if (JsonFile.bool(special, "enabled", true)) {
            Map<String, RewardDef> days = new TreeMap<>();
            for (Map.Entry<String, JsonElement> e : JsonFile.obj(special, "days").entrySet()) {
                RewardDef def = RewardDef.parse(e.getValue());
                String key = e.getKey().trim();
                if (def != null && key.matches("\\d{2}-\\d{2}")) days.put(key, def);
                else NekoroRewards.LOGGER.warn("Nekoro Rewards: special_days.json: \"{}\" is not a date like \"02-14\"", key);
            }
            c.special = days;
        }

        JsonObject playtime = JsonFile.read(dir.resolve("playtime.json"), DefaultFiles.PLAYTIME);
        if (JsonFile.bool(playtime, "enabled", true)) {
            List<Timed> timed = new ArrayList<>();
            for (JsonObject o : JsonFile.objects(playtime, "rewards")) {
                RewardDef def = RewardDef.parse(o.get("reward"));
                if (def != null) timed.add(new Timed((int) Math.round(JsonFile.number(o, "hours", 0) * 60), def));
            }
            timed.sort((a, b) -> Integer.compare(a.minutes, b.minutes));
            c.playtime = timed;
        }

        JsonObject levels = JsonFile.read(dir.resolve("levels.json"), DefaultFiles.LEVELS);
        if (JsonFile.bool(levels, "enabled", true)) {
            List<LevelReward> list = new ArrayList<>();
            for (JsonObject o : JsonFile.objects(levels, "total")) {
                RewardDef def = RewardDef.parse(o.get("reward"));
                if (def != null) list.add(new LevelReward("total", JsonFile.integer(o, "level", 1), def));
            }
            for (Map.Entry<String, JsonElement> e : JsonFile.obj(levels, "skills").entrySet()) {
                if (!e.getValue().isJsonArray()) continue;
                for (JsonElement el : e.getValue().getAsJsonArray()) {
                    if (!el.isJsonObject()) continue;
                    JsonObject o = el.getAsJsonObject();
                    RewardDef def = RewardDef.parse(o.get("reward"));
                    if (def != null) list.add(new LevelReward(e.getKey().toLowerCase(Locale.ROOT), JsonFile.integer(o, "level", 1), def));
                }
            }
            list.sort((a, b) -> a.level != b.level ? Integer.compare(a.level, b.level) : a.skill.compareTo(b.skill));
            c.levels = list;
            JsonObject every = JsonFile.obj(levels, "total_every");
            c.totalEvery = Math.max(0, JsonFile.integer(every, "every", 0));
            c.totalEveryReward = RewardDef.parse(every.get("reward"));
            if (c.totalEveryReward == null) c.totalEvery = 0;
        }
        current = c;
    }

    /** Parses every item text once, so mistakes show in the log at start. */
    void validate(net.minecraft.core.HolderLookup.Provider registries) {
        List<RewardDef> all = new ArrayList<>();
        if (daily != null) all.add(daily);
        for (Timed t : dailyOnline) all.add(t.reward());
        all.addAll(weekly);
        all.addAll(monthlyDays);
        all.addAll(monthlyDates.values());
        if (monthlyDefault != null) all.add(monthlyDefault);
        all.addAll(special.values());
        for (Timed t : playtime) all.add(t.reward());
        for (LevelReward l : levels) all.add(l.reward());
        if (totalEveryReward != null) all.add(totalEveryReward);
        for (RewardDef def : all) def.validate(registries);
    }

    /** daily.json "online": [{ "minutes": 20, "every": 20, "until": 600, "reward": {...} }]; "every" repeats it. */
    private static List<Timed> online(JsonObject o) {
        // several entries may give a reward at the same minute (every 20 minutes and every hour): all of them count
        Map<Integer, List<RewardDef>> byMinute = new TreeMap<>();
        for (JsonObject e : JsonFile.objects(o, "online")) {
            RewardDef def = RewardDef.parse(e.get("reward"));
            int first = JsonFile.integer(e, "minutes", 0);
            if (def == null || first <= 0) continue;
            int every = JsonFile.integer(e, "every", 0);
            int until = every > 0 ? Math.min(JsonFile.integer(e, "until", first), 24 * 60) : first;
            for (int m = first; m <= until; m += Math.max(every, 1)) {
                byMinute.computeIfAbsent(m, k -> new ArrayList<>()).add(def);
                if (every <= 0) break;
            }
        }
        List<Timed> out = new ArrayList<>();
        byMinute.forEach((m, defs) -> {
            for (int i = 0; i < defs.size(); i++) out.add(new Timed(m, i, defs.get(i)));
        });
        return out;
    }

    private static List<RewardDef> list(JsonObject o, String key) {
        List<RewardDef> out = new ArrayList<>();
        if (!o.has(key) || !o.get(key).isJsonArray()) return out;
        for (JsonElement e : o.getAsJsonArray(key)) {
            RewardDef def = RewardDef.parse(e);
            if (def != null) out.add(def);
        }
        return out;
    }

    /** The reward day of now: the date, moved back by day_start_hour (with 6, a day goes from 6:00 to 6:00). */
    public LocalDate today() {
        return LocalDateTime.now().minusHours(dayStartHour).toLocalDate();
    }

    /** The monthly reward of a calendar day, or null. */
    public RewardDef monthlyFor(int dayOfMonth) {
        RewardDef def = monthlyDates.get(dayOfMonth);
        return def != null ? def : monthlyDefault;
    }

    public boolean monthlyOn() {
        return monthlyCalendar ? !monthlyDates.isEmpty() || monthlyDefault != null : !monthlyDays.isEmpty();
    }
}
