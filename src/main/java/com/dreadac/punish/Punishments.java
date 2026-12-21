package com.dreadac.punish;

import com.dreadac.DreadAC;
import com.dreadac.checks.Checks;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Loads, saves and runs the per-check punishment rules. */
public final class Punishments {

    private Punishments() {
    }

    public static String path(String checkId) {
        return "checks." + checkId + ".punishments";
    }

    public static List<Punishment> load(DreadAC plugin, String checkId) {
        List<Punishment> out = new ArrayList<>();
        for (Map<?, ?> map : plugin.getConfig().getMapList(path(checkId))) {
            Punishment p = Punishment.fromMap(map);
            if (p != null) {
                out.add(p);
            }
        }
        out.sort(Comparator.comparingInt(Punishment::getViolations));
        return out;
    }

    public static void save(DreadAC plugin, String checkId, List<Punishment> list) {
        List<Map<String, Object>> raw = new ArrayList<>();
        for (Punishment p : list) {
            raw.add(p.toMap());
        }
        plugin.getConfig().set(path(checkId), raw);
        plugin.saveConfig();
    }

    /** Runs the highest rule that the violation level reached, if any. */
    public static void apply(DreadAC plugin, Player player, String checkName, int violations) {
        Checks.Def def = Checks.find(checkName);
        if (def == null) {
            return;
        }
        Punishment chosen = null;
        for (Punishment p : load(plugin, def.getId())) {
            if (violations >= p.getViolations()) {
                chosen = p;
            }
        }
        if (chosen != null) {
            execute(plugin, player, def, chosen, violations);
        }
    }

    private static void execute(DreadAC plugin, Player player, Checks.Def def, Punishment rule, int violations) {
        String reason = rule.getReason().isEmpty()
                ? "Unfair advantage (" + def.getName() + ")"
                : rule.getReason();
        reason = reason.replace("%check%", def.getName()).replace("%player%", player.getName());
        String colored = color("&c" + reason);

        if ("ban".equals(rule.getAction())) {
            long millis = parseDurationMillis(rule.getDuration());
            if (millis == -2) {
                plugin.getLogger().warning("Bad ban duration '" + rule.getDuration()
                        + "' for check " + def.getId() + ". Using a permanent ban.");
                millis = -1;
            }
            Date expires = millis < 0 ? null : new Date(System.currentTimeMillis() + millis);
            Bukkit.getBanList(BanList.Type.NAME).addBan(player.getName(), colored, expires, "DreadAC");
            plugin.getLogger().info("Banned " + player.getName() + " (" + def.getName() + " VL "
                    + violations + ", duration " + (rule.getDuration().isEmpty() ? "permanent" : rule.getDuration()) + ")");
            player.kickPlayer(colored);
            return;
        }

        plugin.getLogger().info("Kicked " + player.getName() + " (" + def.getName() + " VL " + violations + ")");
        player.kickPlayer(colored);
    }

    /** Returns a duration in milliseconds, -1 for permanent, or -2 when the text is bad. */
    public static long parseDurationMillis(String raw) {
        if (raw == null || raw.isEmpty()
                || raw.equalsIgnoreCase("perm") || raw.equalsIgnoreCase("permanent")) {
            return -1;
        }
        String text = raw.toLowerCase(Locale.ROOT);
        long unit;
        switch (text.charAt(text.length() - 1)) {
            case 's': unit = 1000L; break;
            case 'm': unit = 60_000L; break;
            case 'h': unit = 3_600_000L; break;
            case 'd': unit = 86_400_000L; break;
            case 'w': unit = 7L * 86_400_000L; break;
            default: return -2;
        }
        try {
            long value = Long.parseLong(text.substring(0, text.length() - 1));
            return value <= 0 ? -2 : value * unit;
        } catch (NumberFormatException e) {
            return -2;
        }
    }

    /** Parses chat input like "5 ban 30d Killaura" or "2 kick Unfair reach". */
    public static Punishment parseRule(String input) {
        if (input == null) {
            return null;
        }
        String[] parts = input.trim().split("\\s+");
        if (parts.length < 2) {
            return null;
        }
        int violations;
        try {
            violations = Integer.parseInt(parts[0]);
        } catch (NumberFormatException e) {
            return null;
        }
        if (violations < 1) {
            return null;
        }
        String action = parts[1].toLowerCase(Locale.ROOT);
        if (!action.equals("kick") && !action.equals("ban")) {
            return null;
        }
        int index = 2;
        String duration = "";
        if (action.equals("ban") && parts.length > 2) {
            String next = parts[2].toLowerCase(Locale.ROOT);
            if (next.equals("perm") || next.equals("permanent") || parseDurationMillis(next) > 0) {
                duration = parts[2];
                index = 3;
            }
        }
        StringBuilder reason = new StringBuilder();
        for (int i = index; i < parts.length; i++) {
            if (reason.length() > 0) {
                reason.append(' ');
            }
            reason.append(parts[i]);
        }
        return new Punishment(violations, action, duration, reason.toString());
    }

    private static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }
}
