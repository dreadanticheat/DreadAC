package com.dreadac.compat;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Cross-version helpers. Every direct Bukkit call in this class exists on 1.8.8
 * and on 26.x; anything added in later versions is called with reflection.
 */
public final class Compat {

    // Potion effect names differ between old and new Minecraft versions.
    public static final PotionEffectType SPEED = effect("SPEED");
    public static final PotionEffectType HASTE = effect("HASTE", "FAST_DIGGING");
    public static final PotionEffectType REGENERATION = effect("REGENERATION");
    public static final PotionEffectType ABSORPTION = effect("ABSORPTION");
    public static final PotionEffectType HEALTH_BOOST = effect("HEALTH_BOOST");
    public static final PotionEffectType INSTANT_HEALTH = effect("INSTANT_HEALTH", "HEAL");
    public static final PotionEffectType LEVITATION = effect("LEVITATION");
    public static final PotionEffectType SLOW_FALLING = effect("SLOW_FALLING");
    public static final PotionEffectType DOLPHINS_GRACE = effect("DOLPHINS_GRACE");
    public static final PotionEffectType CONDUIT_POWER = effect("CONDUIT_POWER");
    public static final PotionEffectType JUMP_BOOST = effect("JUMP_BOOST", "JUMP");
    public static final PotionEffectType SLOWNESS = effect("SLOWNESS", "SLOW");

    private Compat() {
    }

    // ------------------------------------------------------------------
    // Materials and items
    // ------------------------------------------------------------------

    /** Returns the first material found by name, or null when this server version has none of them. */
    public static Material material(String... names) {
        for (String name : names) {
            if (name == null || name.isEmpty()) {
                continue;
            }
            try {
                Material material = Material.matchMaterial(name);
                if (material != null) {
                    return material;
                }
            } catch (Throwable ignored) {
                // Try the next name.
            }
        }
        return null;
    }

    /** Like material(), but returns a fallback when the server has no matching material. */
    public static Material materialOr(Material fallback, String... names) {
        Material material = material(names);
        return material != null ? material : fallback;
    }

    /** Item stack with old data value support (for example stained glass pane on 1.8). */
    public static ItemStack item(String modernName, String legacyName, int legacyData) {
        Material material = material(modernName);
        if (material != null) {
            return new ItemStack(material);
        }
        Material legacy = material(legacyName);
        if (legacy != null) {
            return new ItemStack(legacy, 1, (short) legacyData);
        }
        return new ItemStack(Material.STONE);
    }

    public static ItemStack item(String modernName) {
        return item(modernName, null, 0);
    }

    // ------------------------------------------------------------------
    // Potion effects
    // ------------------------------------------------------------------

    public static PotionEffectType effect(String... names) {
        for (String name : names) {
            if (name == null || name.isEmpty()) {
                continue;
            }
            try {
                PotionEffectType type = PotionEffectType.getByName(name);
                if (type != null) {
                    return type;
                }
            } catch (Throwable ignored) {
                // Try the next name.
            }
        }
        return null;
    }

    public static boolean hasEffect(LivingEntity entity, PotionEffectType type) {
        return type != null && entity.hasPotionEffect(type);
    }

    public static PotionEffect getPotionEffect(LivingEntity entity, PotionEffectType type) {
        if (type == null) {
            return null;
        }
        Object value = call(LivingEntity.class, entity, "getPotionEffect",
                new Class<?>[]{PotionEffectType.class}, type);
        if (value instanceof PotionEffect) {
            return (PotionEffect) value;
        }
        try {
            for (PotionEffect effect : entity.getActivePotionEffects()) {
                if (type.equals(effect.getType())) {
                    return effect;
                }
            }
        } catch (Throwable ignored) {
            // No effects available.
        }
        return null;
    }

    // ------------------------------------------------------------------
    // Player helpers (added after 1.8)
    // ------------------------------------------------------------------

    public static boolean isGliding(Player player) {
        Object value = call(Player.class, player, "isGliding", new Class<?>[0]);
        return value instanceof Boolean && (Boolean) value;
    }

    public static boolean isSwimming(Player player) {
        Object value = call(Player.class, player, "isSwimming", new Class<?>[0]);
        return value instanceof Boolean && (Boolean) value;
    }

    public static boolean isHandRaised(Player player) {
        Object value = call(Player.class, player, "isHandRaised", new Class<?>[0]);
        return value instanceof Boolean && (Boolean) value;
    }

    public static int ping(Player player) {
        Object value = call(Player.class, player, "getPing", new Class<?>[0]);
        return value instanceof Number ? ((Number) value).intValue() : 0;
    }

    public static boolean isInWater(org.bukkit.entity.Entity entity) {
        Object value = call(org.bukkit.entity.Entity.class, entity, "isInWater", new Class<?>[0]);
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        try {
            String name = entity.getLocation().getBlock().getType().name();
            return name.equals("WATER") || name.equals("STATIONARY_WATER");
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Absorption health. Returns 0 on 1.8 where the API has no absorption value. */
    public static double absorption(Player player) {
        Object value = call(LivingEntity.class, player, "getAbsorptionAmount", new Class<?>[0]);
        return value instanceof Number ? ((Number) value).doubleValue() : 0.0;
    }

    /** Passengers of a vehicle. Handles the 1.8 single-passenger API. */
    public static List<org.bukkit.entity.Entity> passengers(org.bukkit.entity.Entity vehicle) {
        Object value = call(org.bukkit.entity.Entity.class, vehicle, "getPassengers", new Class<?>[0]);
        if (value instanceof List) {
            List<org.bukkit.entity.Entity> out = new ArrayList<org.bukkit.entity.Entity>();
            for (Object item : (List<?>) value) {
                if (item instanceof org.bukkit.entity.Entity) {
                    out.add((org.bukkit.entity.Entity) item);
                }
            }
            return out;
        }
        Object one = call(org.bukkit.entity.Entity.class, vehicle, "getPassenger", new Class<?>[0]);
        if (one instanceof org.bukkit.entity.Entity) {
            return Collections.singletonList((org.bukkit.entity.Entity) one);
        }
        return Collections.emptyList();
    }

    /** Attack cooldown 0..1. Old servers without a cooldown return 1.0 (full). */
    public static float attackCooldown(Player player) {
        Object value = call(Player.class, player, "getAttackCooldown", new Class<?>[0]);
        if (value instanceof Number) {
            return ((Number) value).floatValue();
        }
        return 1.0f;
    }

    public static int cooldown(Player player, Material material) {
        Object value = call(Player.class, player, "getCooldown",
                new Class<?>[]{Material.class}, material);
        return value instanceof Number ? ((Number) value).intValue() : 0;
    }

    public static String clientBrand(Player player) {
        Object value = call(Player.class, player, "getClientBrandName", new Class<?>[0]);
        return value instanceof String ? (String) value : null;
    }

    public static int protocol(Player player) {
        Object value = call(Player.class, player, "getProtocolVersion", new Class<?>[0]);
        return value instanceof Number ? ((Number) value).intValue() : -1;
    }

    public static ItemStack mainHand(Player player) {
        try {
            return player.getInventory().getItemInHand();
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static ItemStack offHand(Player player) {
        PlayerInventory inventory = player.getInventory();
        Object value = call(PlayerInventory.class, inventory, "getItemInOffHand", new Class<?>[0]);
        return value instanceof ItemStack ? (ItemStack) value : null;
    }

    /** True for the off-hand pass of PlayerInteractEvent on 1.9+. */
    public static boolean isOffHand(PlayerInteractEvent event) {
        Object value = call(PlayerInteractEvent.class, event, "getHand", new Class<?>[0]);
        return value != null && !"HAND".equals(String.valueOf(value));
    }

    public static boolean bedEnterOk(PlayerBedEnterEvent event) {
        Object value = call(PlayerBedEnterEvent.class, event, "getBedEnterResult", new Class<?>[0]);
        if (value != null) {
            return "OK".equals(String.valueOf(value));
        }
        return !event.isCancelled();
    }

    public static double height(Entity entity) {
        Object value = call(Entity.class, entity, "getHeight", new Class<?>[0]);
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        if (entity instanceof LivingEntity) {
            return 1.8;
        }
        return 0.98;
    }

    public static double finalDamage(EntityDamageEvent event) {
        try {
            return event.getFinalDamage();
        } catch (Throwable ignored) {
            return event.getDamage();
        }
    }

    public static void playClick(Player player) {
        try {
            String sound = ServerVersion.isLegacy() ? "random.click" : "ui.button.click";
            player.playSound(player.getLocation(), sound, 1.0f, 1.0f);
        } catch (Throwable ignored) {
            // Sound is optional.
        }
    }

    public static boolean isPassable(Block block) {
        if (block == null) {
            return true;
        }
        Object value = call(Block.class, block, "isPassable", new Class<?>[0]);
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        try {
            return !block.getType().isSolid();
        } catch (Throwable ignored) {
            return true;
        }
    }

    // ------------------------------------------------------------------
    // Bounding boxes (Bukkit BoundingBox is 1.13+)
    // ------------------------------------------------------------------

    public static Box entityBox(Entity entity) {
        Object box = call(Entity.class, entity, "getBoundingBox", new Class<?>[0]);
        Box read = readBox(box);
        if (read != null) {
            return read;
        }
        Location location = entity.getLocation();
        double halfWidth = 0.3;
        double height = height(entity);
        return new Box(location.getX() - halfWidth, location.getY(), location.getZ() - halfWidth,
                location.getX() + halfWidth, location.getY() + height, location.getZ() + halfWidth);
    }

    public static Box blockBox(Block block) {
        if (block == null) {
            return new Box(0, 0, 0, 0, 0, 0);
        }
        Object box = call(Block.class, block, "getBoundingBox", new Class<?>[0]);
        Box read = readBox(box);
        if (read != null) {
            return read;
        }
        return legacyBlockBox(block);
    }

    private static Box readBox(Object box) {
        if (box == null) {
            return null;
        }
        try {
            Class<?> type = box.getClass();
            double minX = ((Number) type.getMethod("getMinX").invoke(box)).doubleValue();
            double minY = ((Number) type.getMethod("getMinY").invoke(box)).doubleValue();
            double minZ = ((Number) type.getMethod("getMinZ").invoke(box)).doubleValue();
            double maxX = ((Number) type.getMethod("getMaxX").invoke(box)).doubleValue();
            double maxY = ((Number) type.getMethod("getMaxY").invoke(box)).doubleValue();
            double maxZ = ((Number) type.getMethod("getMaxZ").invoke(box)).doubleValue();
            return new Box(minX, minY, minZ, maxX, maxY, maxZ);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Rough block shapes for 1.8 to 1.12, where Bukkit has no collision box API. */
    private static Box legacyBlockBox(Block block) {
        double x = block.getX();
        double y = block.getY();
        double z = block.getZ();
        if (isPassable(block)) {
            return new Box(0, 0, 0, 0, 0, 0);
        }
        String name = block.getType().name();
        int data = legacyData(block);
        double height = 1.0;
        if (name.equals("STEP") || name.equals("WOOD_STEP") || name.equals("STONE_SLAB2")) {
            if (data == 0) {
                height = 0.5;
            } else if (data == 8) {
                return new Box(x, y + 0.5, z, x + 1.0, y + 1.0, z + 1.0);
            }
        } else if (name.endsWith("_STAIRS")) {
            if (data == 0) {
                height = 0.5;
            } else if (data == 4) {
                return new Box(x, y + 0.5, z, x + 1.0, y + 1.0, z + 1.0);
            }
        } else if (name.equals("CARPET")) {
            height = 0.0625;
        } else if (name.equals("SNOW")) {
            height = Math.max(0.0, data * 0.125);
        } else if (name.equals("SOUL_SAND")) {
            height = 0.875;
        } else if (name.equals("FARMLAND") || name.equals("BED_BLOCK") || name.equals("CAKE_BLOCK")) {
            height = 0.9375;
        } else if (name.equals("AIR") || name.equals("WATER") || name.equals("STATIONARY_WATER")) {
            return new Box(0, 0, 0, 0, 0, 0);
        }
        return new Box(x, y, z, x + 1.0, y + height, z + 1.0);
    }

    private static int legacyData(Block block) {
        Object value = call(Block.class, block, "getData", new Class<?>[0]);
        return value instanceof Number ? ((Number) value).intValue() & 0xFF : 0;
    }

    // ------------------------------------------------------------------
    // Reflection helper
    // ------------------------------------------------------------------

    private static Object call(Class<?> api, Object target, String name, Class<?>[] types, Object... args) {
        if (target == null) {
            return null;
        }
        try {
            Method method = api.getMethod(name, types);
            return method.invoke(target, args);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
