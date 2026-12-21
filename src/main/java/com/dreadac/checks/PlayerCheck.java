package com.dreadac.checks;

import com.dreadac.DreadAC;
import com.dreadac.compat.Compat;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Player modules: health, healing, absorption, inventory, packets and teleports. */
public final class PlayerCheck implements Listener {

    private static final Material CHORUS_FRUIT = Compat.material("CHORUS_FRUIT");

    private static final class State {
        boolean healthInit;
        double lastHealth;
        double lastAbsorption;
        final Deque<long[]> healEvents = new ArrayDeque<>();
        long lastLegitHeal;
        long lastLegitAbsorption;
        long lastDamageTime;
        long lastItemCheck;
        long fullFoodSince;
        float lastTrackedSaturation = -1.0f;
        long saturationStableSince;
        long portalStart;
        long packetWindowStart;
        int packetCount;
        final Deque<Long> moveTimes = new ArrayDeque<>();
        final Deque<Long> slotSwitches = new ArrayDeque<>();
        long clickBucket = -1;
        int clicksInBucket;
        int expectedSlot = -1;
        boolean slotCheckScheduled;
        long lastAbilityUse;
    }

    private static final class PendingDamage {
        final double preHealth;
        final double preAbsorption;
        final long time;

        PendingDamage(double preHealth, double preAbsorption, long time) {
            this.preHealth = preHealth;
            this.preAbsorption = preAbsorption;
            this.time = time;
        }
    }

    private final DreadAC plugin;
    private final Map<UUID, State> states = new ConcurrentHashMap<>();

    public PlayerCheck(DreadAC plugin) {
        this.plugin = plugin;
    }

    private State state(Player player) {
        return states.computeIfAbsent(player.getUniqueId(), id -> new State());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        states.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        State s = state(event.getPlayer());
        long now = System.currentTimeMillis();
        s.healthInit = false;
        s.healEvents.clear();
        s.lastLegitHeal = now;
        s.lastLegitAbsorption = now;
        s.portalStart = 0;
        s.lastHealth = 0.0;
        s.lastAbsorption = 0.0;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.isCancelled()) {
            return;
        }
        Player player = event.getPlayer();
        State s = state(player);
        s.portalStart = 0;
        Location to = event.getTo();
        if (to == null) {
            return;
        }
        if (event.getCause() == PlayerTeleportEvent.TeleportCause.UNKNOWN) {
            Location from = player.getLocation();
            double distance = from.getWorld() != null && from.getWorld().equals(to.getWorld())
                    ? from.distance(to) : 0.0;
            double minDistance = plugin.getConfig().getDouble("checks.teleport.min-distance", 1.5);
            if (distance >= minDistance) {
                CheckTrigger.hit(plugin, player, "teleport",
                        String.format(Locale.ROOT, "Teleported %.2f blocks (cause UNKNOWN)", distance));
                double radius = plugin.getConfig().getDouble("checks.tp-aura.target-radius", 4.0);
                for (Player other : Bukkit.getOnlinePlayers()) {
                    if (other.equals(player) || other.getWorld() != to.getWorld()) {
                        continue;
                    }
                    double near = other.getLocation().distance(to);
                    if (near <= radius) {
                        CheckTrigger.hit(plugin, player, "tp-aura",
                                String.format(Locale.ROOT, "Teleported %.2f blocks from %s",
                                        near, other.getName()));
                        break;
                    }
                }
            }
        }
    }

    @EventHandler
    public void onPortal(PlayerPortalEvent event) {
        state(event.getPlayer()).portalStart = 0;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        State s = state(event.getPlayer());
        long now = System.currentTimeMillis();
        s.lastLegitHeal = now;
        s.lastLegitAbsorption = now;
    }

    /** Called by PotionEffectListener on Minecraft 1.13 and newer. */
    public void handlePotionEffect(Player player, PotionEffectType type) {
        if (type == null) {
            return;
        }
        if (Compat.REGENERATION != null && type.equals(Compat.REGENERATION)
                || Compat.ABSORPTION != null && type.equals(Compat.ABSORPTION)
                || Compat.HEALTH_BOOST != null && type.equals(Compat.HEALTH_BOOST)
                || Compat.INSTANT_HEALTH != null && type.equals(Compat.INSTANT_HEALTH)) {
            markLegitEffects(player);
        }
    }

    /** Called by ResurrectListener and by healing potion effects. */
    public void markLegitEffects(Player player) {
        State s = state(player);
        long now = System.currentTimeMillis();
        s.lastLegitHeal = now;
        s.lastLegitAbsorption = now;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDamage(EntityDamageEvent event) {
        if (event.isCancelled() || !(event.getEntity() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getEntity();
        State s = state(player);
        long now = System.currentTimeMillis();
        s.lastDamageTime = now;
        double minDamage = plugin.getConfig().getDouble("checks.god-mode.min-damage", 0.5);
        if (event.getFinalDamage() < minDamage) {
            return;
        }
        final PendingDamage pending = new PendingDamage(player.getHealth(), Compat.absorption(player), now);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || player.isDead()) {
                return;
            }
            double healthAfter = player.getHealth();
            double absAfter = Compat.absorption(player);
            boolean lostHealth = healthAfter < pending.preHealth - 0.001;
            boolean lostAbsorption = absAfter < pending.preAbsorption - 0.01;
            if (player.getHealth() > 0.0 && !lostHealth && !lostAbsorption) {
                CheckTrigger.hit(plugin, player, "god-mode",
                        String.format(Locale.ROOT, "Took %.1f damage but health did not drop",
                                event.getFinalDamage()));
            } else if (lostHealth) {
                long windowMs = Math.max(50, plugin.getConfig().getLong("checks.god-heal.window-ms", 300));
                long minHealDamage = (long) Math.ceil(
                        plugin.getConfig().getDouble("checks.god-heal.min-damage", 0.5));
                if (pending.preHealth - healthAfter >= minHealDamage) {
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!player.isOnline() || player.isDead() || player.getHealth() <= 0.0) {
                            return;
                        }
                        if (player.getHealth() >= pending.preHealth - 0.001) {
                            CheckTrigger.hit(plugin, player, "god-heal",
                                    String.format(Locale.ROOT, "Healed %.1f health back within %d ms of damage",
                                            pending.preHealth - healthAfter, windowMs));
                        }
                    }, Math.max(1L, windowMs / 50L));
                }
            }
        });
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        Location to = event.getTo();
        if (to == null) {
            return;
        }
        State s = state(player);
        long now = System.currentTimeMillis();

        // BadPackets: NaN, infinite or out-of-range movement and look values.
        double maxY = plugin.getConfig().getDouble("checks.bad-packets.max-y", 2000.0);
        boolean bad = !Double.isFinite(to.getX()) || !Double.isFinite(to.getY()) || !Double.isFinite(to.getZ())
                || !Float.isFinite(to.getYaw()) || !Float.isFinite(to.getPitch())
                || Math.abs(to.getY()) > maxY || Math.abs(to.getPitch()) > 90.01f;
        if (bad) {
            CheckTrigger.hit(plugin, player, "bad-packets",
                    String.format(Locale.ROOT, "Invalid move values x=%.2f y=%.2f z=%.2f pitch=%.1f",
                            to.getX(), to.getY(), to.getZ(), to.getPitch()));
            return;
        }

        bumpPacket(player, s, now, true);

        // PortalGod: staying inside a portal without teleporting.
        String feetName = to.getBlock().getType().name();
        String headName = to.clone().add(0, 1.0, 0).getBlock().getType().name();
        boolean inPortal = feetName.equals("NETHER_PORTAL") || feetName.equals("END_PORTAL")
                || headName.equals("NETHER_PORTAL") || headName.equals("END_PORTAL");
        if (inPortal) {
            if (s.portalStart == 0) {
                s.portalStart = now;
            }
            long maxPortalMs = plugin.getConfig().getLong("checks.portal-god.max-portal-ms", 6000);
            if (now - s.portalStart > maxPortalMs) {
                CheckTrigger.hit(plugin, player, "portal-god",
                        "Stayed in portal for " + ((now - s.portalStart) / 1000.0) + "s without teleporting");
                s.portalStart = now;
            }
        } else {
            s.portalStart = 0;
        }

        // Health and absorption polling.
        double health = player.getHealth();
        double absorption = Compat.absorption(player);
        double maxHealth = player.getMaxHealth();
        if (health > maxHealth + 0.01 || health < 0.0 || absorption < 0.0) {
            CheckTrigger.hit(plugin, player, "health-spoof",
                    String.format(Locale.ROOT, "Health %.1f / max %.1f, absorption %.1f",
                            health, maxHealth, absorption));
        }
        if (!s.healthInit) {
            s.healthInit = true;
            s.lastHealth = health;
            s.lastAbsorption = absorption;
        } else {
            double deltaHealth = health - s.lastHealth;
            double deltaAbsorption = absorption - s.lastAbsorption;
            if (deltaHealth > 0.001) {
                handleHeal(player, s, deltaHealth, now);
            }
            if (deltaAbsorption > 0.01) {
                long legitWindow = plugin.getConfig().getLong("checks.absorption.legit-window-ms", 2000);
                if (now - s.lastLegitAbsorption > legitWindow) {
                    CheckTrigger.hit(plugin, player, "absorption",
                            String.format(Locale.ROOT, "Gained %.1f absorption hearts without a source",
                                    deltaAbsorption / 2.0));
                }
            }
            s.lastHealth = health;
            s.lastAbsorption = absorption;
        }

        // FoodSpoof: full hunger without dropping while sprinting.
        if (player.getFoodLevel() >= 20 && player.getSaturation() <= 0.001f && player.isSprinting()) {
            if (s.fullFoodSince == 0) {
                s.fullFoodSince = now;
            }
            long seconds = plugin.getConfig().getLong("checks.food-spoof.seconds", 90);
            if (now - s.fullFoodSince > seconds * 1000L) {
                CheckTrigger.hit(plugin, player, "food-spoof",
                        "Food stayed at 20 for " + (seconds) + "s while sprinting");
                s.fullFoodSince = now;
            }
        } else {
            s.fullFoodSince = 0;
        }

        // SaturationSpoof: saturation does not move while sprinting.
        float saturation = player.getSaturation();
        if (player.isSprinting() && saturation > 0.05f) {
            if (s.lastTrackedSaturation < 0.0f || Math.abs(saturation - s.lastTrackedSaturation) > 0.01f) {
                s.lastTrackedSaturation = saturation;
                s.saturationStableSince = now;
            } else {
                long seconds = plugin.getConfig().getLong("checks.saturation-spoof.seconds", 120);
                if (now - s.saturationStableSince > seconds * 1000L) {
                    CheckTrigger.hit(plugin, player, "saturation-spoof",
                            String.format(Locale.ROOT, "Saturation stayed at %.2f for %ds while sprinting",
                                    saturation, seconds));
                    s.saturationStableSince = now;
                }
            }
        } else {
            s.lastTrackedSaturation = -1.0f;
            s.saturationStableSince = 0;
        }

        // ItemSpoof: overstacked or invalid stacks.
        long itemInterval = plugin.getConfig().getLong("checks.item-spoof.check-interval-ms", 1000);
        if (now - s.lastItemCheck >= itemInterval) {
            s.lastItemCheck = now;
            for (ItemStack item : player.getInventory().getContents()) {
                if (item == null || item.getType() == Material.AIR) {
                    continue;
                }
                int maxStack = item.getMaxStackSize();
                if (item.getAmount() > maxStack || item.getAmount() <= 0) {
                    CheckTrigger.hit(plugin, player, "item-spoof",
                            "Stack of " + item.getType().name().toLowerCase(Locale.ROOT) + " x"
                                    + item.getAmount() + " (max " + maxStack + ")");
                    break;
                }
            }
        }

        // Invulnerable: hurt immunity timer stays far above the vanilla value.
        int maxHurt = plugin.getConfig().getInt("checks.invulnerable.max-hurt-ticks", 200);
        if (player.getNoDamageTicks() > maxHurt) {
            CheckTrigger.hit(plugin, player, "invulnerable",
                    "Hurt immunity timer " + player.getNoDamageTicks() + " ticks (max " + maxHurt + ")");
        }
    }

    private void handleHeal(Player player, State s, double delta, long now) {
        s.healEvents.addLast(new long[]{now, Math.round(delta * 1000.0)});
        while (!s.healEvents.isEmpty() && now - s.healEvents.peekFirst()[0] > 1000L) {
            s.healEvents.removeFirst();
        }
        double perSecond = 0.0;
        for (long[] entry : s.healEvents) {
            perSecond += entry[1] / 1000.0;
        }
        long legitWindow = plugin.getConfig().getLong("checks.regen.legit-window-ms", 1500);
        boolean legit = now - s.lastLegitHeal <= legitWindow
                || Compat.hasEffect(player, Compat.REGENERATION);
        if (legit) {
            return;
        }
        double maxHeal = plugin.getConfig().getDouble("checks.regen.max-heal-per-second", 5.0);
        if (perSecond > maxHeal) {
            CheckTrigger.hit(plugin, player, "regen",
                    String.format(Locale.ROOT, "Healed %.1f hp/s (max %.1f)", perSecond, maxHeal));
        }
        Player nearby = nearbyPlayer(player, plugin.getConfig().getDouble("checks.regen-aura.range", 8.0));
        if (nearby != null) {
            double regenAuraMin = plugin.getConfig().getDouble("checks.regen-aura.min-heal", 5.0);
            double fastHealMin = plugin.getConfig().getDouble("checks.fast-heal-aura.min-heal", 3.0);
            if (perSecond >= fastHealMin) {
                CheckTrigger.hit(plugin, player, "fast-heal-aura",
                        String.format(Locale.ROOT, "Healed %.1f hp/s near %s (min %.1f)",
                                perSecond, nearby.getName(), fastHealMin));
            }
            if (perSecond >= regenAuraMin) {
                CheckTrigger.hit(plugin, player, "regen-aura",
                        String.format(Locale.ROOT, "Healed %.1f hp/s near %s (min %.1f)",
                                perSecond, nearby.getName(), regenAuraMin));
            }
        }
    }

    private Player nearbyPlayer(Player player, double range) {
        double squared = range * range;
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other.equals(player) || !other.getWorld().equals(player.getWorld())) {
                continue;
            }
            if (other.getLocation().distanceSquared(player.getLocation()) <= squared) {
                return other;
            }
        }
        return null;
    }

    @EventHandler
    public void onItemHeld(PlayerItemHeldEvent event) {
        if (event.isCancelled()) {
            return;
        }
        Player player = event.getPlayer();
        State s = state(player);
        long now = System.currentTimeMillis();
        bumpPacket(player, s, now, false);
        s.slotSwitches.addLast(now);
        while (!s.slotSwitches.isEmpty() && now - s.slotSwitches.peekFirst() > 1000L) {
            s.slotSwitches.removeFirst();
        }
        int maxSwitches = plugin.getConfig().getInt("checks.slot-spoof.max-switches-per-second", 25);
        if (s.slotSwitches.size() > maxSwitches) {
            CheckTrigger.hit(plugin, player, "slot-spoof",
                    "Switched held slot " + s.slotSwitches.size() + " times/s (max " + maxSwitches + ")");
        }
        s.expectedSlot = event.getNewSlot();
        if (!s.slotCheckScheduled) {
            s.slotCheckScheduled = true;
            Bukkit.getScheduler().runTask(plugin, () -> {
                s.slotCheckScheduled = false;
                int expected = s.expectedSlot;
                if (expected >= 0 && player.isOnline()
                        && player.getInventory().getHeldItemSlot() != expected) {
                    CheckTrigger.hit(plugin, player, "slot-spoof",
                            "Server held slot " + player.getInventory().getHeldItemSlot()
                                    + " does not match selected slot " + expected);
                }
            });
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (Compat.isOffHand(event)) {
            return;
        }
        ItemStack item = event.getItem();
        if (item == null) {
            return;
        }
        Material type = item.getType();
        if (type != Material.ENDER_PEARL && type != CHORUS_FRUIT) {
            return;
        }
        State s = state(player);
        long now = System.currentTimeMillis();
        int cooldown = Compat.cooldown(player, type);
        int minCooldown = plugin.getConfig().getInt("checks.timer-ability.min-cooldown-ticks", 5);
        long minInterval = plugin.getConfig().getLong("checks.timer-ability.min-interval-ms", 250);
        if (cooldown > minCooldown) {
            CheckTrigger.hit(plugin, player, "timer-ability",
                    "Used " + type.name().toLowerCase(Locale.ROOT) + " with " + cooldown
                            + " cooldown ticks left (max " + minCooldown + ")");
        } else if (s.lastAbilityUse > 0 && now - s.lastAbilityUse < minInterval) {
            CheckTrigger.hit(plugin, player, "timer-ability",
                    "Reused " + type.name().toLowerCase(Locale.ROOT) + " after "
                            + (now - s.lastAbilityUse) + " ms (min " + minInterval + ")");
        }
        s.lastAbilityUse = now;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        State s = state(player);
        long now = System.currentTimeMillis();
        bumpPacket(player, s, now, false);
        if (event.getAction() == InventoryAction.UNKNOWN) {
            CheckTrigger.hit(plugin, player, "inventory-tweak", "Unknown inventory click action");
        }
        long bucket = now / 50L;
        if (bucket == s.clickBucket) {
            s.clicksInBucket++;
        } else {
            s.clickBucket = bucket;
            s.clicksInBucket = 1;
        }
        int maxClicks = plugin.getConfig().getInt("checks.inventory-tweak.max-clicks-per-tick", 3);
        if (s.clicksInBucket > maxClicks) {
            CheckTrigger.hit(plugin, player, "inventory-tweak",
                    s.clicksInBucket + " inventory clicks in one tick (max " + maxClicks + ")");
        }
    }

    @EventHandler
    public void onAnimation(PlayerAnimationEvent event) {
        Player player = event.getPlayer();
        bumpPacket(player, state(player), System.currentTimeMillis(), false);
    }

    private void bumpPacket(Player player, State s, long now, boolean move) {
        if (now - s.packetWindowStart >= 1000L) {
            s.packetWindowStart = now;
            s.packetCount = 0;
        }
        s.packetCount++;
        int maxPackets = plugin.getConfig().getInt("checks.packet-rate.max-per-second", 80);
        if (s.packetCount > maxPackets) {
            CheckTrigger.hit(plugin, player, "packet-rate",
                    "Sent " + s.packetCount + " packets/s (max " + maxPackets + ")");
        }
        if (move) {
            s.moveTimes.addLast(now);
            long window = plugin.getConfig().getLong("checks.blink-move.window-ms", 50);
            while (!s.moveTimes.isEmpty() && now - s.moveTimes.peekFirst() > window) {
                s.moveTimes.removeFirst();
            }
            int maxMoves = plugin.getConfig().getInt("checks.blink-move.max-moves-in-window", 4);
            if (s.moveTimes.size() > maxMoves) {
                CheckTrigger.hit(plugin, player, "blink-move",
                        s.moveTimes.size() + " moves in " + window + " ms (max " + maxMoves + ")");
            }
        }
    }
}
