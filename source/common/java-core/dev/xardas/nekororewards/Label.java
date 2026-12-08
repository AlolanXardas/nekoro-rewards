package dev.xardas.nekororewards;

import java.util.Locale;

import net.minecraft.network.chat.Component;

/**
 * Names of reward tiles, the same on the server (chat lines, with English fallbacks for players without the mod) and
 * in the screen. kind: daily / date / special (a = month, b = day), day (a = number), play (a = minutes),
 * total / every (a = level), skill (s = skill id, a = level).
 */
public final class Label {
    private static final String[] MONTHS = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};

    private Label() { }

    public static Component month(int month) {
        int m = Math.max(1, Math.min(12, month));
        return Component.translatableWithFallback("nekororewards.month." + m, MONTHS[m - 1]);
    }

    public static Component date(int month, int day) {
        return Component.translatableWithFallback("nekororewards.label.date", "%s %s", month(month), day);
    }

    public static Component of(String kind, int a, int b, String s) {
        return switch (kind) {
            case "daily" -> Component.translatableWithFallback("nekororewards.label.daily", "Daily reward, %s", date(a, b));
            case "date", "special" -> date(a, b);
            case "day" -> Component.translatableWithFallback("nekororewards.label.day", "Day %s", a);
            case "play" -> Component.translatableWithFallback("nekororewards.label.play", "%s h played", hours(a));
            case "online" -> Component.translatableWithFallback("nekororewards.label.online", "%s online today", time(a));
            case "total", "every" -> Component.translatableWithFallback("nekororewards.label.total", "Total level %s", a);
            case "skill" -> Component.translatableWithFallback("nekororewards.label.skill", "%s level %s", skill(s), a);
            default -> Component.literal(kind);
        };
    }

    /** "20 min", "1 h", "1 h 20 min" */
    public static String time(int minutes) {
        int h = minutes / 60, m = minutes % 60;
        if (h == 0) return m + " min";
        return m == 0 ? h + " h" : h + " h " + m + " min";
    }

    /** "20m", "1h", "1h 20m" (tile labels) */
    public static String shortTime(int minutes) {
        int h = minutes / 60, m = minutes % 60;
        if (h == 0) return m + "m";
        return m == 0 ? h + "h" : h + "h " + m + "m";
    }

    /** "1", "1.5", "0.25" */
    public static String hours(int minutes) {
        if (minutes % 60 == 0) return String.valueOf(minutes / 60);
        String text = String.format(Locale.ROOT, "%.2f", minutes / 60.0);
        return text.replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    /** A Nekoro RPG skill name (its own translation when the mod is there). */
    public static Component skill(String id) {
        String name = id.isEmpty() ? id : Character.toUpperCase(id.charAt(0)) + id.substring(1);
        return Component.translatableWithFallback("nekororpg.skill." + id, name);
    }
}
