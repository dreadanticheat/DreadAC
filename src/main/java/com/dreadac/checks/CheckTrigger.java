package com.dreadac.checks;

import com.dreadac.DreadAC;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Central detection counter. Every module calls hit(); it checks config, game mode,
 * attributes (through the caller), counts detections and raises a flag at min-violations.
 */
public final class CheckTrigger {

    /** state = [detections, last detection ms, last flag ms] */
    private static final Map<String, Map<UUID, long[]>> STATES = new ConcurrentHashMap<>();

    private CheckTrigger() {
    }

    /** Checks that fire once per join/rare event default to 1; repeat checks default to 2. */
    public static int defaultMin(String id) {
        switch (id) {
            case "vpn":
            case "proxy":
            case "bad-client":
            case "unknown-client":
            case "cracked-account":
            case "alt-account":
            case "launcher-check":
            case "client-brand":
            case "cape-check":
            case "skin-check":
            case "auto-reconnect":
            case "bot":
                return 1;
            default:
                return 2;
        }
    }

    public static String minPath(String id) {
        return "checks." + id + ".min-violations";
    }

    public static int minViolations(DreadAC plugin, String id) {
        return Math.max(1, plugin.getConfig().getInt(minPath(id), defaultMin(id)));
    }

    public static void setMinViolations(DreadAC plugin, String id, int value) {
        plugin.getConfig().set(minPath(id), Math.max(1, Math.min(100, value)));
        plugin.saveConfig();
    }

    public static boolean hit(DreadAC plugin, Player player, String id, String detail) {
        if (player == null || !player.isOnline()) {
            return false;
        }
        Checks.Def def = Checks.get(id);
        if (def == null) {
            return false;
        }
        if (!Checks.isEnabled(plugin, id)) {
            return false;
        }
        if (!CheckSettings.gamemodeAllowed(plugin, player, id)) {
            return false;
        }
        long now = System.currentTimeMillis();
        Map<UUID, long[]> map = STATES.computeIfAbsent(id, key -> new ConcurrentHashMap<>());
        long[] state = map.computeIfAbsent(player.getUniqueId(), key -> new long[3]);

        long resetMillis = Math.max(1, plugin.getConfig().getLong("violation-reset-seconds", 15)) * 1000L;
        long cooldown = Math.max(0, plugin.getConfig().getLong("checks." + id + ".flag-cooldown-ms",
                plugin.getConfig().getLong("behavior.flag-cooldown-ms", 1500L)));
        synchronized (state) {
            if (now - state[2] < cooldown) {
                return false;
            }
            if (now - state[1] > resetMillis) {
                state[0] = 0;
            }
            state[0]++;
            state[1] = now;
            int need = minViolations(plugin, id);
            if (state[0] < need) {
                return false;
            }
            state[0] = 0;
            state[2] = now;
        }
        plugin.flag(player, id, detail);
        return true;
    }

    public static void clear(UUID uuid) {
        for (Map<UUID, long[]> map : STATES.values()) {
            map.remove(uuid);
        }
    }

    public static void clearAll() {
        STATES.clear();
    }
}
