package com.dreadac.checks;

import com.dreadac.DreadAC;
import com.dreadac.compat.Compat;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** The full list of DreadAC checks. Each check has its own toggle in config.yml. */
public final class Checks {

    public static final class Def {
        private final String id;
        private final String name;
        private final String category;
        private final Material material;
        private final String description;
        private final boolean active;

        Def(String id, String name, String category, Material material, String description, boolean active) {
            this.id = id;
            this.name = name;
            this.category = category;
            this.material = material;
            this.description = description;
            // Every module now has a detector loop; keep the field for the GUI.
            this.active = true;
        }

        public String getId() {
            return id;
        }

        public String getName() {
            return name;
        }

        public String getCategory() {
            return category;
        }

        public Material getMaterial() {
            return material;
        }

        public String getDescription() {
            return description;
        }

        /** True when a detector in this plugin reads this toggle. */
        public boolean isActive() {
            return active;
        }

        public String getConfigPath() {
            return id.equals("vpn") ? "vpn.enabled" : "checks." + id + ".enabled";
        }
    }

    public static final List<Def> ALL;

    static {
        List<Def> list = new ArrayList<>();

        // Combat
        list.add(c("killaura", "Killaura", "Hitting entities without looking at them.", false));
        list.add(c("reach", "Reach", "Hitting entities from too far away.", true));
        list.add(c("aimbot", "Aimbot", "Hitting outside the allowed aim angle.", true));
        list.add(c("triggerbot", "Triggerbot", "Attacking the moment a target is in view.", false));
        list.add(c("autoblock", "AutoBlock", "Blocking while attacking.", false));
        list.add(c("autoclicker", "AutoClicker", "Clicking faster than a human can.", false));
        list.add(c("autocity", "AutoCity", "Building and breaking too fast in combat.", false));
        list.add(c("hitbox", "Hitbox", "Hitting outside the target hitbox.", false));
        list.add(c("velocity", "Velocity", "Taking less knockback than given.", true));
        list.add(c("criticals", "Criticals", "Critical hits without a fall.", false));
        list.add(c("nohitdelay", "NoHitDelay", "Hitting faster than the hurt cooldown.", false));
        list.add(c("noswing", "NoSwing", "Attacking without a hand swing.", false));
        list.add(c("swing", "Swing", "Bad hand swing packets.", false));
        list.add(c("killaura-aim", "KillauraAim", "Killaura style aim rotation.", false));
        list.add(c("aimassist", "AimAssist", "Small aim pull toward targets.", false));
        list.add(c("aim-snap", "AimSnap", "Instant aim jumps.", false));
        list.add(c("aim-smooth", "AimSmooth", "Robot-like smooth aim.", false));
        list.add(c("aim-gcd", "AimGCD", "Aim rotation with a constant step.", false));
        list.add(c("rotation-place", "RotationPlace", "Placing blocks with bad rotation.", false));
        list.add(c("multi-actions", "MultiActions", "Two actions in the same tick.", false));
        list.add(c("team-check", "TeamCheck", "Hitting teammates.", false));
        list.add(c("backstab", "Backstab", "Hitting from behind at a bad angle.", false));
        list.add(c("hit-accuracy", "HitAccuracy", "Hit accuracy that is too high over time.", false));
        list.add(c("attack-speed", "AttackSpeed", "Attacks above the allowed speed.", false));
        list.add(c("autocrystal", "AutoCrystal", "Automatic end crystal use.", false));
        list.add(c("autoanchor", "AutoAnchor", "Automatic respawn anchor use.", false));
        list.add(c("autoarmor", "AutoArmor", "Armor put on in the same tick.", false));
        list.add(c("autototem", "AutoTotem", "Totem used in the same tick.", false));
        list.add(c("shield-bypass", "ShieldBypass", "Hitting through a raised shield.", false));
        list.add(c("regen-aura", "RegenAura", "Healing from nearby players.", false));

        // Movement
        list.add(m("fly", "Fly", "Staying in the air without a reason.", false));
        list.add(m("speed", "Speed", "Moving faster than allowed.", false));
        list.add(m("strafe", "Strafe", "Bad sideways acceleration.", false));
        list.add(m("step", "Step", "Walking up blocks without jumping.", false));
        list.add(m("timer", "Timer", "Game time running too fast.", false));
        list.add(m("nofall", "NoFall", "No fall damage from high drops.", false));
        list.add(m("noslow", "NoSlow", "No slowdown from items or blocks.", false));
        list.add(m("jesus", "Jesus", "Walking on water.", false));
        list.add(m("phase", "Phase", "Walking through solid blocks.", false));
        list.add(m("noclip", "NoClip", "Moving through blocks.", false));
        list.add(m("blink", "Blink", "Holding movement, then sending it at once.", false));
        list.add(m("inventory-move", "InventoryMove", "Moving while an inventory is open.", false));
        list.add(m("inventory-walk", "InventoryWalk", "Moving with a chest or menu open.", false));
        list.add(m("sprint", "Sprint", "Sprinting in a way vanilla can not.", false));
        list.add(m("keep-sprint", "KeepSprint", "Sprint that does not stop when it should.", false));
        list.add(m("omnisprint", "OmniSprint", "Sprinting in all directions.", false));
        list.add(m("elytra-fly", "ElytraFly", "Flying with an elytra in a bad way.", false));
        list.add(m("trident-boost", "TridentBoost", "Trident boost without a riptide.", false));
        list.add(m("boat-fly", "BoatFly", "Flying in a boat.", false));
        list.add(m("vehicle-speed", "VehicleSpeed", "Vehicle moving too fast.", false));
        list.add(m("spider", "Spider", "Climbing walls without a ladder.", false));
        list.add(m("climb", "Climb", "Climbing too fast.", false));
        list.add(m("high-jump", "HighJump", "Jumping higher than allowed.", false));
        list.add(m("fast-ladder", "FastLadder", "Climbing ladders too fast.", false));
        list.add(m("fast-place", "FastPlace", "Placing blocks too fast.", false));
        list.add(m("fast-use", "FastUse", "Using items too fast.", false));
        list.add(m("fast-bow", "FastBow", "Shooting a bow too fast.", false));
        list.add(m("fast-eat", "FastEat", "Eating faster than allowed.", false));
        list.add(m("bunny-hop", "BunnyHop", "Jumping with extra speed on landing.", false));
        list.add(m("slime-bounce", "SlimeBounce", "Slime bounce higher than normal.", false));
        list.add(m("speed-potion", "SpeedPotion", "Speed effect above the potion limit.", false));

        // World
        list.add(w("dupe", "Dupe", "Duplicating items.", false));
        list.add(w("scaffold", "Scaffold", "Placing blocks under feet while moving.", false));
        list.add(w("tower", "Tower", "Building up faster than allowed.", false));
        list.add(w("god-mode", "GodMode", "Taking no damage from a valid hit.", false));
        list.add(w("xray", "Xray", "Mining straight to hidden ores.", false));
        list.add(w("nuker", "Nuker", "Breaking many blocks at once.", false));
        list.add(w("fastbreak", "FastBreak", "Breaking blocks faster than allowed.", false));
        list.add(w("fastplace", "FastPlace", "Placing many blocks in one tick.", false));
        list.add(w("autoreplace", "AutoReplace", "Replacing broken blocks automatically.", false));
        list.add(w("block-reach", "BlockReach", "Reaching blocks from too far.", false));
        list.add(w("block-interact", "BlockInteract", "Using blocks outside the allowed range.", false));
        list.add(w("phase-block", "PhaseBlock", "Standing inside a placed block.", false));
        list.add(w("ghost-block", "GhostBlock", "Walking on a block that is not there.", false));
        list.add(w("lag-switch", "LagSwitch", "Hitting while frozen in place.", false));
        list.add(w("ping-spoof", "PingSpoof", "Ping does not match server timing.", false));
        list.add(w("blink-place", "BlinkPlace", "Placing blocks while blinking.", false));
        list.add(w("noslow-block", "NoSlowBlock", "No slowdown on soul sand or in water.", false));
        list.add(w("chest-stealer", "ChestStealer", "Opening chests from too far away.", false));
        list.add(w("bed-fakelag", "BedFakeLag", "Sleeping or respawning with bad timing.", false));
        list.add(w("tower-jump", "TowerJump", "Jumping and placing under feet.", false));

        // Player
        list.add(p("regen", "Regen", "Health going up too fast.", false));
        list.add(p("fast-heal-aura", "FastHealAura", "Healing from nearby players too fast.", false));
        list.add(p("god-heal", "GodHeal", "Health not going down.", false));
        list.add(p("absorption", "Absorption", "Absorption hearts from nowhere.", false));
        list.add(p("invulnerable", "Invulnerable", "Ignoring hurt time.", false));
        list.add(p("health-spoof", "HealthSpoof", "Showing false health.", false));
        list.add(p("food-spoof", "FoodSpoof", "Hunger not going down.", false));
        list.add(p("saturation-spoof", "SaturationSpoof", "Saturation not going down.", false));
        list.add(p("item-spoof", "ItemSpoof", "Holding an item the server did not give.", false));
        list.add(p("slot-spoof", "SlotSpoof", "Selected slot does not match.", false));
        list.add(p("inventory-tweak", "InventoryTweak", "Moving items in a way that is not allowed.", false));
        list.add(p("bad-packets", "BadPackets", "Invalid packets from the client.", false));
        list.add(p("packet-rate", "PacketRate", "Sending too many packets.", false));
        list.add(p("timer-ability", "TimerAbility", "Ability cooldowns running too fast.", false));
        list.add(p("blink-move", "BlinkMove", "Movement packets sent in a burst.", false));
        list.add(p("teleport", "Teleport", "Teleporting a short distance.", false));
        list.add(p("tp-aura", "TpAura", "Teleporting to a target.", false));
        list.add(p("portal-god", "PortalGod", "Staying in a portal without teleporting.", false));

        // Misc
        list.add(x("vpn", "VPN", "Player uses a VPN.", true,
                Compat.materialOr(Material.COMPASS, "SHIELD", "COMPASS")));
        list.add(x("proxy", "Proxy", "Player uses an open proxy.", false));
        list.add(x("bad-client", "BadClient", "Client brand known to be modified.", false));
        list.add(x("unknown-client", "UnknownClient", "Client brand could not be read.", false));
        list.add(x("cracked-account", "CrackedAccount", "Account does not match a premium login.", false));
        list.add(x("alt-account", "AltAccount", "Account linked to a banned player.", false));
        list.add(x("bot", "Bot", "Movement that looks like a bot.", false));
        list.add(x("chat-flood", "ChatFlood", "Sending many chat messages.", false));
        list.add(x("command-spam", "CommandSpam", "Sending many commands.", false));
        list.add(x("name-spoof", "NameSpoof", "Name does not match the account.", false));
        list.add(x("ping-limit", "PingLimit", "Ping above the allowed limit.", false));
        list.add(x("client-brand", "ClientBrand", "Brand name is not vanilla or a known client.", false));
        list.add(x("launcher-check", "LauncherCheck", "Launcher is not allowed on this server.", false));
        list.add(x("cape-check", "CapeCheck", "Cape data does not match the account.", false));
        list.add(x("skin-check", "SkinCheck", "Skin data does not match the account.", false));
        list.add(x("auto-reconnect", "AutoReconnect", "Reconnect spam after a kick.", false));

        ALL = Collections.unmodifiableList(list);
    }

    private Checks() {
    }

    private static Def c(String id, String name, String description, boolean active) {
        return new Def(id, name, "Combat", Material.IRON_SWORD, description, active);
    }

    private static Def m(String id, String name, String description, boolean active) {
        return new Def(id, name, "Movement", Material.FEATHER, description, active);
    }

    private static Def w(String id, String name, String description, boolean active) {
        return new Def(id, name, "World",
                Compat.materialOr(Material.DIRT, "GRASS_BLOCK", "GRASS"), description, active);
    }

    private static Def p(String id, String name, String description, boolean active) {
        return new Def(id, name, "Player",
                Compat.materialOr(Material.PAPER, "PLAYER_HEAD", "SKULL_ITEM"), description, active);
    }

    private static Def x(String id, String name, String description, boolean active) {
        return x(id, name, description, active, Material.COMPASS);
    }

    private static Def x(String id, String name, String description, boolean active, Material material) {
        return new Def(id, name, "Misc", material, description, active);
    }

    public static Def get(String id) {
        for (Def def : ALL) {
            if (def.getId().equalsIgnoreCase(id)) {
                return def;
            }
        }
        return null;
    }

    /** Finds a module by id first, then by display name. */
    public static Def find(String idOrName) {
        if (idOrName == null) {
            return null;
        }
        Def def = get(idOrName);
        if (def != null) {
            return def;
        }
        for (Def entry : ALL) {
            if (entry.getName().equalsIgnoreCase(idOrName)) {
                return entry;
            }
        }
        return null;
    }

    public static boolean isEnabled(DreadAC plugin, String id) {
        Def def = get(id);
        if (def == null) {
            return false;
        }
        return plugin.getConfig().getBoolean(def.getConfigPath(), true);
    }

    /** Adds any missing check toggles and punishment lists to config.yml and saves the file. */
    public static void syncConfig(DreadAC plugin) {
        boolean changed = false;
        for (Def def : ALL) {
            String path = def.getConfigPath();
            if (!plugin.getConfig().isSet(path)) {
                plugin.getConfig().set(path, true);
                changed = true;
            }
            String punishPath = com.dreadac.punish.Punishments.path(def.getId());
            if (!plugin.getConfig().isSet(punishPath)) {
                plugin.getConfig().set(punishPath, defaultPunishments(def.getId()));
                changed = true;
            }
            String minPath = CheckTrigger.minPath(def.getId());
            if (!plugin.getConfig().isSet(minPath)) {
                plugin.getConfig().set(minPath, CheckTrigger.defaultMin(def.getId()));
                changed = true;
            }
        }
        if (CheckDefaults.apply(plugin)) {
            changed = true;
        }
        if (changed) {
            plugin.saveConfig();
        }
    }

    private static List<java.util.Map<String, Object>> defaultPunishments(String id) {
        List<java.util.Map<String, Object>> list = new ArrayList<>();
        switch (id) {
            case "reach":
                list.add(rule(2, "kick", "", "Unfair reach"));
                break;
            case "aimbot":
                list.add(rule(3, "kick", "", "Unfair aim"));
                break;
            case "velocity":
                list.add(rule(3, "kick", "", "Unfair knockback"));
                break;
            case "killaura":
                list.add(rule(5, "ban", "30d", "Killaura"));
                break;
            default:
                break;
        }
        return list;
    }

    private static java.util.Map<String, Object> rule(int violations, String action, String duration, String reason) {
        java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
        map.put("violations", violations);
        map.put("action", action);
        map.put("duration", duration);
        map.put("reason", reason);
        return map;
    }

    public static List<String> names() {
        List<String> names = new ArrayList<>();
        for (Def def : ALL) {
            names.add(def.getId().toLowerCase(Locale.ROOT));
        }
        return names;
    }
}
