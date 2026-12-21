package com.dreadac.checks;

import com.dreadac.DreadAC;
import com.dreadac.compat.Box;
import com.dreadac.compat.Compat;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;

/**
 * Shared config, game mode and attribute helpers.
 * Attributes and potion effects widen detection limits when behavior.respect-attributes is true.
 */
public final class CheckSettings {

    private CheckSettings() {
    }

    /** True when the check is allowed in the player's current game mode. */
    public static boolean gamemodeAllowed(DreadAC plugin, Player player, String checkId) {
        if (player.hasPermission("dreadac.bypass")) {
            return false;
        }
        String mode = player.getGameMode().name();
        List<String> list = plugin.getConfig().getStringList("checks." + checkId + ".gamemodes");
        if (list.isEmpty()) {
            list = plugin.getConfig().getStringList("behavior.active-gamemodes");
        }
        if (list.isEmpty()) {
            list = java.util.Arrays.asList("SURVIVAL", "ADVENTURE");
        }
        for (String entry : list) {
            if (entry.equalsIgnoreCase(mode)) {
                return true;
            }
        }
        return false;
    }

    public static boolean respectAttributes(DreadAC plugin) {
        return plugin.getConfig().getBoolean("behavior.respect-attributes", true);
    }

    /** Movement speed factor from the walk speed attribute, Speed and Slowness effects. */
    public static double speedFactor(DreadAC plugin, Player player) {
        if (!respectAttributes(plugin)) {
            return 1.0;
        }
        double factor = player.getWalkSpeed() / 0.2;
        if (Double.isNaN(factor) || factor <= 0.0) {
            factor = 1.0;
        }
        factor = Math.max(0.25, Math.min(4.0, factor));
        PotionEffect speed = Compat.getPotionEffect(player, Compat.SPEED);
        if (speed != null) {
            factor *= 1.0 + 0.2 * (speed.getAmplifier() + 1);
        }
        PotionEffect slow = Compat.getPotionEffect(player, Compat.SLOWNESS);
        if (slow != null) {
            factor *= Math.max(0.2, 1.0 - 0.15 * (slow.getAmplifier() + 1));
        }
        return Math.max(0.2, Math.min(8.0, factor));
    }

    /** Adds jump height from Jump Boost and the jump strength attribute. */
    public static double jumpAllowance(DreadAC plugin, Player player, double base, double perLevel, double tolerance) {
        double allowed = base + tolerance;
        if (!respectAttributes(plugin)) {
            return allowed;
        }
        PotionEffect jump = Compat.getPotionEffect(player, Compat.JUMP_BOOST);
        if (jump != null) {
            allowed += perLevel * (jump.getAmplifier() + 1);
        }
        double strength = attributeValue(player, "JUMP_STRENGTH", "GENERIC_JUMP_STRENGTH");
        if (strength > 0.0) {
            double ratio = strength / 0.42;
            if (ratio > 1.0) {
                allowed += base * (ratio * ratio - 1.0);
            }
        }
        return allowed;
    }

    /** Entity attack reach. Uses the entity interaction range attribute when it exists. */
    public static double entityReach(DreadAC plugin, Player player, double configuredBase) {
        if (!respectAttributes(plugin)) {
            return configuredBase;
        }
        double attr = attributeValue(player, "ENTITY_INTERACTION_RANGE", "PLAYER_ENTITY_INTERACTION_RANGE",
                "GENERIC_ENTITY_INTERACTION_RANGE");
        if (attr > 0.0) {
            // Keep at least the configured value, and add the custom range above vanilla 3.0.
            return Math.max(configuredBase, attr + 0.1);
        }
        return configuredBase;
    }

    /** Block place/interact reach. Uses the block interaction range attribute when it exists. */
    public static double blockReach(DreadAC plugin, Player player, double configuredBase) {
        if (!respectAttributes(plugin)) {
            return configuredBase;
        }
        double attr = attributeValue(player, "BLOCK_INTERACTION_RANGE", "PLAYER_BLOCK_INTERACTION_RANGE",
                "GENERIC_BLOCK_INTERACTION_RANGE");
        if (attr > 0.0) {
            return Math.max(configuredBase, attr + 0.1);
        }
        return configuredBase;
    }

    public static double stepHeight(DreadAC plugin, Player player, double configuredBase) {
        if (!respectAttributes(plugin)) {
            return configuredBase;
        }
        double attr = attributeValue(player, "STEP_HEIGHT", "GENERIC_STEP_HEIGHT");
        if (attr > 0.0) {
            return Math.max(configuredBase, attr);
        }
        return configuredBase;
    }

    public static double pingBuffer(DreadAC plugin, Player player, String path, double perSecond, double max) {
        double ping = Math.max(0, Compat.ping(player)) / 1000.0;
        double buffer = Math.min(max, ping * perSecond);
        return Math.max(0.0, buffer);
    }

    public static boolean hasEffect(Player player, PotionEffectType type) {
        return Compat.hasEffect(player, type);
    }

    public static int effectLevel(Player player, PotionEffectType type) {
        PotionEffect effect = Compat.getPotionEffect(player, type);
        return effect == null ? 0 : effect.getAmplifier() + 1;
    }

    /**
     * Reads an attribute value by trying old and new Bukkit attribute names.
     * Returns -1 when the server version does not have the attribute.
     */
    public static double attributeValue(Player player, String... names) {
        try {
            Class<?> attrClass = Class.forName("org.bukkit.attribute.Attribute");
            Object attr = null;
            for (String name : names) {
                try {
                    attr = attrClass.getField(name).get(null);
                    if (attr != null) {
                        break;
                    }
                } catch (NoSuchFieldException ignored) {
                    // Try the next version name.
                }
            }
            if (attr == null) {
                return -1.0;
            }
            Method getAttribute = player.getClass().getMethod("getAttribute", attrClass);
            Object instance = getAttribute.invoke(player, attr);
            if (instance == null) {
                return -1.0;
            }
            Class<?> instanceClass = Class.forName("org.bukkit.attribute.AttributeInstance");
            Method getValue = instanceClass.getMethod("getValue");
            Object value = getValue.invoke(instance);
            return value instanceof Number ? ((Number) value).doubleValue() : -1.0;
        } catch (Throwable ignored) {
            return -1.0;
        }
    }

    /** Normalised block name for simple material checks. */
    public static String name(org.bukkit.Material material) {
        return material == null ? "" : material.name().toUpperCase(Locale.ROOT);
    }

    /**
     * True when the player's collision box at the given location overlaps a solid block.
     * Uses real block collision boxes, so slabs, stairs, carpets and snow layers do not count.
     */
    public static boolean overlapsSolid(Player player, Location location) {
        World world = location.getWorld();
        if (world == null) {
            return false;
        }
        double height = player.isSneaking() && !Compat.isSwimming(player) ? 1.48 : 1.78;
        Box box = new Box(location.getX() - 0.29, location.getY() + 0.02,
                location.getZ() - 0.29, location.getX() + 0.29, location.getY() + height,
                location.getZ() + 0.29);
        int minX = (int) Math.floor(box.getMinX());
        int maxX = (int) Math.floor(box.getMaxX());
        int minY = (int) Math.floor(box.getMinY());
        int maxY = (int) Math.floor(box.getMaxY());
        int minZ = (int) Math.floor(box.getMinZ());
        int maxZ = (int) Math.floor(box.getMaxZ());
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    Block block = world.getBlockAt(x, y, z);
                    if (Compat.isPassable(block)) {
                        continue;
                    }
                    Box blockBox = Compat.blockBox(block);
                    if (blockBox.getVolume() > 1.0E-6 && box.overlaps(blockBox)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
