package com.dreadac.checks;

import com.dreadac.DreadAC;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Default tuning values written into config.yml for every module. */
public final class CheckDefaults {

    private static final Map<String, Map<String, Object>> VALUES = new LinkedHashMap<>();

    private CheckDefaults() {
    }

    private static void d(String id, String key, Object value) {
        VALUES.computeIfAbsent(id, k -> new LinkedHashMap<>()).put(key, value);
    }

    static {
        // Combat
        d("reach", "max-reach", 3.1);
        d("reach", "ping-buffer", 0.25);
        d("reach", "ping-buffer-max", 0.4);
        d("aimbot", "max-angle", 70.0);
        d("killaura", "max-angle", 80.0);
        d("killaura", "multi-target-ms", 150);
        d("triggerbot", "enter-angle", 20.0);
        d("triggerbot", "max-angle", 8.0);
        d("triggerbot", "max-reaction-ms", 60);
        d("autoclicker", "max-cps", 22);
        d("autoclicker", "min-samples", 8);
        d("autocity", "max-actions", 6);
        d("autocity", "window-ms", 1000);
        d("autocity", "combat-ms", 5000);
        d("hitbox", "max-offset", 0.3);
        d("velocity", "min-knockback", 0.2);
        d("velocity", "min-percent", 0.35);
        d("nohitdelay", "min-hurt-ticks", 10);
        d("noswing", "max-swing-gap-ms", 400);
        d("swing", "max-per-tick", 2);
        d("killaura-aim", "max-angle", 65.0);
        d("aimassist", "min-angle", 25.0);
        d("aimassist", "max-angle", 70.0);
        d("aim-snap", "max-snap-angle", 60.0);
        d("aim-snap", "combat-ms", 1000);
        d("aim-smooth", "samples", 6);
        d("aim-smooth", "max-variance", 0.4);
        d("aim-smooth", "min-step", 0.15);
        d("aim-gcd", "samples", 8);
        d("aim-gcd", "tolerance", 0.02);
        d("rotation-place", "max-angle", 75.0);
        d("multi-actions", "window-ms", 10);
        d("backstab", "max-angle", 45.0);
        d("hit-accuracy", "min-samples", 20);
        d("hit-accuracy", "max-accuracy", 0.9);
        d("hit-accuracy", "window-ms", 5000);
        d("attack-speed", "min-cooldown", 0.15);
        d("autocrystal", "max-per-second", 6);
        d("autoanchor", "max-per-second", 5);
        d("autoarmor", "max-interval-ms", 100);
        d("autoarmor", "min-pieces", 2);
        d("autototem", "max-reaction-ms", 250);
        d("shield-bypass", "max-angle", 90.0);
        d("regen-aura", "min-heal", 5.0);
        d("regen-aura", "range", 8.0);
        d("regen-aura", "window-ms", 1000);

        // Movement
        d("fly", "max-air-ticks", 80);
        d("speed", "max-speed", 0.45);
        d("speed", "ping-buffer", 0.35);
        d("speed", "ping-buffer-max", 0.2);
        d("strafe", "max-accel", 0.3);
        d("strafe", "min-speed", 0.2);
        d("step", "max-step", 0.6);
        d("timer", "max-moves-per-second", 23);
        d("timer", "window-ms", 3000);
        d("timer", "min-samples", 30);
        d("nofall", "min-fall", 3.0);
        d("noslow", "max-using-speed", 0.16);
        d("noslow", "use-delay-ms", 200);
        d("jesus", "min-speed", 0.08);
        d("jesus", "min-ticks", 3);
        d("noclip", "min-inside-ticks", 4);
        d("blink", "max-move-distance", 4.0);
        d("blink", "min-gap-ms", 500);
        d("blink", "min-pause-distance", 2.0);
        d("inventory-move", "min-speed", 0.05);
        d("inventory-walk", "min-speed", 0.05);
        d("sprint", "min-food", 6);
        d("keep-sprint", "window-ms", 200);
        d("keep-sprint", "min-speed", 0.26);
        d("omnisprint", "min-speed", 0.12);
        d("omnisprint", "max-dot", -0.3);
        d("omnisprint", "min-ticks", 3);
        d("elytra-fly", "max-ascent", 0.2);
        d("trident-boost", "max-boost", 0.8);
        d("boat-fly", "max-air-ticks", 20);
        d("boat-fly", "min-speed", 0.2);
        d("vehicle-speed", "max-speed", 1.6);
        d("vehicle-speed", "ice-multiplier", 2.0);
        d("spider", "min-speed", 0.08);
        d("spider", "min-ticks", 8);
        d("climb", "max-speed", 0.35);
        d("high-jump", "base-jump", 1.5);
        d("high-jump", "jump-boost-per-level", 0.6);
        d("high-jump", "tolerance", 0.2);
        d("fast-ladder", "max-speed", 0.35);
        d("fast-place", "max-per-second", 8);
        d("fast-use", "max-per-second", 8);
        d("fast-bow", "min-interval-ms", 800);
        d("fast-bow", "min-force", 0.9);
        d("fast-eat", "min-use-ms", 600);
        d("bunny-hop", "max-landing-gap-ms", 80);
        d("bunny-hop", "min-speed", 0.24);
        d("slime-bounce", "bounce-factor", 1.0);
        d("slime-bounce", "bounce-add", 0.4);
        d("speed-potion", "max-level", 3);
        d("speed-potion", "max-walk-speed", 0.25);

        // World
        d("dupe", "max-cycles", 6);
        d("dupe", "cycle-window-ms", 3000);
        d("dupe", "max-drops-per-second", 10);
        d("scaffold", "min-speed", 0.1);
        d("tower", "max-per-second", 6);
        d("xray", "min-blocks", 30);
        d("xray", "max-ratio", 0.55);
        d("xray", "window", 60);
        d("nuker", "max-per-tick", 3);
        d("fastbreak", "min-break-ms", 80);
        d("fastbreak", "min-hardness", 0.5);
        d("fastplace", "max-per-tick", 2);
        d("autoreplace", "window-ms", 100);
        d("block-reach", "max-reach", 4.5);
        d("block-reach", "ping-buffer", 0.3);
        d("block-reach", "ping-buffer-max", 0.2);
        d("block-interact", "max-reach", 4.5);
        d("block-interact", "ping-buffer", 0.3);
        d("block-interact", "ping-buffer-max", 0.2);
        d("phase-block", "min-ticks", 2);
        d("ghost-block", "min-ticks", 3);
        d("lag-switch", "ping-spike-ms", 300);
        d("lag-switch", "window-ms", 3000);
        d("lag-switch", "ping-sample-ms", 250);
        d("ping-spoof", "max-jitter-ms", 400);
        d("ping-spoof", "window-ms", 5000);
        d("ping-spoof", "min-changes", 2);
        d("ping-spoof", "sample-ms", 250);
        d("blink-place", "max-jump", 4.0);
        d("blink-place", "window-ms", 500);
        d("noslow-block", "max-soul-speed", 0.16);
        d("noslow-block", "max-water-speed", 0.22);
        d("chest-stealer", "max-reach", 4.5);
        d("chest-stealer", "ping-buffer", 0.3);
        d("chest-stealer", "ping-buffer-max", 0.2);
        d("bed-fakelag", "max-distance", 4.5);
        d("bed-fakelag", "max-speed", 0.3);

        // Player
        d("god-mode", "min-damage", 0.5);
        d("god-mode", "window-ticks", 2);
        d("regen", "max-heal-per-second", 5.0);
        d("regen", "legit-window-ms", 1500);
        d("fast-heal-aura", "min-heal", 3.0);
        d("fast-heal-aura", "range", 8.0);
        d("fast-heal-aura", "window-ms", 1500);
        d("god-heal", "window-ms", 300);
        d("god-heal", "min-damage", 0.5);
        d("absorption", "legit-window-ms", 2000);
        d("invulnerable", "max-hurt-ticks", 200);
        d("food-spoof", "seconds", 90);
        d("saturation-spoof", "seconds", 120);
        d("item-spoof", "check-interval-ms", 1000);
        d("slot-spoof", "max-switches-per-second", 25);
        d("inventory-tweak", "max-clicks-per-tick", 3);
        d("bad-packets", "max-y", 2000.0);
        d("packet-rate", "max-per-second", 80);
        d("timer-ability", "min-cooldown-ticks", 5);
        d("timer-ability", "min-interval-ms", 250);
        d("blink-move", "max-moves-in-window", 4);
        d("blink-move", "window-ms", 50);
        d("teleport", "min-distance", 1.5);
        d("tp-aura", "target-radius", 4.0);
        d("portal-god", "max-portal-ms", 6000);

        // Misc
        d("bad-client", "blocked-brands", Arrays.asList("wurst", "meteor", "impact", "future",
                "aristois", "seppuku", "sigma", "rusherhack", "lambda", "bleachhack", "entropy",
                "gamesense", "inertia", "konas"));
        d("unknown-client", "wait-ticks", 60);
        d("cracked-account", "flag-offline-mode", false);
        d("alt-account", "max-accounts-per-ip", 2);
        d("bot", "min-seconds", 30);
        d("bot", "min-distance", 40.0);
        d("chat-flood", "max-messages", 6);
        d("chat-flood", "window-seconds", 4);
        d("command-spam", "max-commands", 10);
        d("command-spam", "window-seconds", 5);
        d("ping-limit", "max-ping", 600);
        d("client-brand", "allowed-brands", Arrays.asList("vanilla", "fabric", "forge", "neoforge",
                "quilt", "lunarclient", "lunar", "badlion", "blc", "labymod", "feather", "optifine"));
        d("launcher-check", "allowed-launchers", Arrays.asList("Vanilla", "Lunar Client",
                "Badlion Client", "LabyMod", "Feather Client", "NeoForge", "Fabric", "Quilt",
                "Forge", "OptiFine"));
        d("cape-check", "require-cape", false);
        d("skin-check", "require-skin", true);
        d("skin-check", "skip-offline", true);
        d("auto-reconnect", "window-seconds", 60);
        d("auto-reconnect", "min-reconnects", 2);
    }

    /** Adds behavior keys and all missing module tuning keys to the config. */
    public static boolean apply(DreadAC plugin) {
        boolean changed = false;
        // Remove the old custom GUI resource pack section from existing configs.
        if (plugin.getConfig().isSet("resource-pack")) {
            plugin.getConfig().set("resource-pack", null);
            changed = true;
        }
        if (!plugin.getConfig().isSet("behavior.active-gamemodes")) {
            plugin.getConfig().set("behavior.active-gamemodes", Arrays.asList("SURVIVAL", "ADVENTURE"));
            changed = true;
        }
        if (!plugin.getConfig().isSet("behavior.respect-attributes")) {
            plugin.getConfig().set("behavior.respect-attributes", true);
            changed = true;
        }
        if (!plugin.getConfig().isSet("behavior.flag-cooldown-ms")) {
            plugin.getConfig().set("behavior.flag-cooldown-ms", 1500);
            changed = true;
        }
        for (Map.Entry<String, Map<String, Object>> entry : VALUES.entrySet()) {
            String base = "checks." + entry.getKey() + ".";
            for (Map.Entry<String, Object> option : entry.getValue().entrySet()) {
                String path = base + option.getKey();
                if (!plugin.getConfig().isSet(path)) {
                    Object value = option.getValue();
                    if (value instanceof List) {
                        value = new ArrayList<>((List<?>) value);
                    }
                    plugin.getConfig().set(path, value);
                    changed = true;
                }
            }
        }
        return changed;
    }

    public static Map<String, Object> forCheck(String id) {
        return Collections.unmodifiableMap(VALUES.getOrDefault(id, Collections.emptyMap()));
    }
}
