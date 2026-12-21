package com.dreadac.checks;

import com.dreadac.DreadAC;
import com.dreadac.compat.Box;
import com.dreadac.compat.Compat;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Vector;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Combat modules: killaura, reach support, aim helpers, click and item checks. */
public final class CombatCheck implements Listener {

    private static final Material END_CRYSTAL = Compat.material("END_CRYSTAL");
    private static final Material RESPAWN_ANCHOR = Compat.material("RESPAWN_ANCHOR");
    private static final Material SHIELD = Compat.material("SHIELD");
    private static final Material TOTEM = Compat.material("TOTEM_OF_UNDYING");

    private static final class State {
        long lastSwingTime;
        final Deque<Long> swingTimes = new ArrayDeque<>();
        final Deque<Long> accuracySwings = new ArrayDeque<>();
        final Deque<Long> hitTimes = new ArrayDeque<>();
        long swingBucket = -1;
        int swingsInBucket;
        long lastAttackTime;
        UUID lastVictim;
        long lastVictimTime;
        long lastDamageTime;
        long lastInteractTime;
        long lastPlaceTime;
        long lastBlockActionTime;
        final Deque<Long> blockActions = new ArrayDeque<>();
        final Deque<Long> crystalTimes = new ArrayDeque<>();
        final Deque<Long> anchorTimes = new ArrayDeque<>();
        final Deque<Long> armorTimes = new ArrayDeque<>();
        final Map<UUID, Long> victimAttacks = new HashMap<>();
        long lastRotationTime;
        double lastYaw;
        double lastPitch;
        double beforeYaw;
        double beforePitch;
        boolean hasRotation;
        final Deque<Double> rotSizes = new ArrayDeque<>();
        final Deque<Double> yawDeltas = new ArrayDeque<>();
        final Deque<Double> pitchDeltas = new ArrayDeque<>();
    }

    private final DreadAC plugin;
    private final Map<UUID, State> states = new ConcurrentHashMap<>();

    public CombatCheck(DreadAC plugin) {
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
    public void onAnimation(PlayerAnimationEvent event) {
        Player player = event.getPlayer();
        State s = state(player);
        long now = System.currentTimeMillis();
        s.lastSwingTime = now;

        s.swingTimes.addLast(now);
        while (!s.swingTimes.isEmpty() && now - s.swingTimes.peekFirst() > 1000L) {
            s.swingTimes.removeFirst();
        }
        s.accuracySwings.addLast(now);
        int accuracyWindowMs = plugin.getConfig().getInt("checks.hit-accuracy.window-ms", 5000);
        while (!s.accuracySwings.isEmpty() && now - s.accuracySwings.peekFirst() > accuracyWindowMs) {
            s.accuracySwings.removeFirst();
        }
        int maxCps = plugin.getConfig().getInt("checks.autoclicker.max-cps", 22);
        int minSamples = plugin.getConfig().getInt("checks.autoclicker.min-samples", 8);
        if (s.swingTimes.size() >= minSamples && s.swingTimes.size() > maxCps) {
            CheckTrigger.hit(plugin, player, "autoclicker", s.swingTimes.size() + " clicks/s (max " + maxCps + ")");
        }

        long bucket = now / 50L;
        if (bucket == s.swingBucket) {
            s.swingsInBucket++;
        } else {
            s.swingBucket = bucket;
            s.swingsInBucket = 1;
        }
        int maxPerTick = plugin.getConfig().getInt("checks.swing.max-per-tick", 2);
        if (s.swingsInBucket > maxPerTick) {
            CheckTrigger.hit(plugin, player, "swing", s.swingsInBucket + " swings in one tick");
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) {
            return;
        }
        double dyaw = wrapYaw(to.getYaw() - from.getYaw());
        double dpitch = to.getPitch() - from.getPitch();
        if (Math.abs(dyaw) < 0.01 && Math.abs(dpitch) < 0.01) {
            return;
        }
        State s = state(player);
        long now = System.currentTimeMillis();
        double size = Math.hypot(dyaw, dpitch);
        s.beforeYaw = s.hasRotation ? s.lastYaw : from.getYaw();
        s.beforePitch = s.hasRotation ? s.lastPitch : from.getPitch();
        s.lastYaw = to.getYaw();
        s.lastPitch = to.getPitch();
        s.hasRotation = true;
        s.lastRotationTime = now;

        if (size > 0.01) {
            s.rotSizes.addLast(size);
            while (s.rotSizes.size() > 12) {
                s.rotSizes.removeFirst();
            }
            s.yawDeltas.addLast(dyaw);
            s.pitchDeltas.addLast(dpitch);
            while (s.yawDeltas.size() > 12) {
                s.yawDeltas.removeFirst();
            }
        }

        // Aim snap: huge single-tick turn while fighting.
        int combatMs = plugin.getConfig().getInt("checks.aim-snap.combat-ms", 1000);
        double maxSnap = plugin.getConfig().getDouble("checks.aim-snap.max-snap-angle", 60.0);
        if (size > maxSnap && now - Math.max(s.lastAttackTime, s.lastDamageTime) <= combatMs) {
            CheckTrigger.hit(plugin, player, "aim-snap",
                    String.format(Locale.ROOT, "%.1f deg turn in one move (max %.1f)", size, maxSnap));
        }

        // Aim smooth: several turns with nearly the same size.
        int samples = Math.max(3, plugin.getConfig().getInt("checks.aim-smooth.samples", 6));
        double maxVariance = plugin.getConfig().getDouble("checks.aim-smooth.max-variance", 0.4);
        double minStep = plugin.getConfig().getDouble("checks.aim-smooth.min-step", 0.15);
        if (s.rotSizes.size() >= samples
                && now - Math.max(s.lastAttackTime, s.lastDamageTime) <= 1500L) {
            double sum = 0.0;
            int count = 0;
            boolean bigEnough = true;
            for (Double value : s.rotSizes) {
                if (value < minStep) {
                    bigEnough = false;
                    break;
                }
                sum += value;
                count++;
            }
            if (bigEnough && count >= samples) {
                double mean = sum / count;
                double variance = 0.0;
                for (Double value : s.rotSizes) {
                    variance += (value - mean) * (value - mean);
                }
                variance /= count;
                if (variance < maxVariance) {
                    CheckTrigger.hit(plugin, player, "aim-smooth",
                            String.format(Locale.ROOT, "Constant %.2f deg steps (variance %.3f)", mean, variance));
                }
            }
        }

        // Aim GCD: deltas are near-even multiples of one small step.
        int gcdSamples = Math.max(4, plugin.getConfig().getInt("checks.aim-gcd.samples", 8));
        double gcdTol = plugin.getConfig().getDouble("checks.aim-gcd.tolerance", 0.02);
        if (s.yawDeltas.size() >= gcdSamples) {
            Double min = null;
            double max = 0.0;
            for (Double d : s.yawDeltas) {
                double abs = Math.abs(d);
                if (abs > 0.01) {
                    if (min == null || abs < min) {
                        min = abs;
                    }
                    if (abs > max) {
                        max = abs;
                    }
                }
            }
            if (min != null && max > min * 2.0) {
                boolean quantized = true;
                for (Double d : s.yawDeltas) {
                    double abs = Math.abs(d);
                    if (abs < 0.01) {
                        continue;
                    }
                    double multiple = Math.round(abs / min);
                    if (multiple < 1 || Math.abs(abs - multiple * min) > gcdTol) {
                        quantized = false;
                        break;
                    }
                }
                if (quantized) {
                    CheckTrigger.hit(plugin, player, "aim-gcd",
                            String.format(Locale.ROOT, "Aim steps are multiples of %.3f deg", min));
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        long now = System.currentTimeMillis();
        if (event.getEntity() instanceof Player) {
            State vs = state((Player) event.getEntity());
            vs.lastDamageTime = now;
        }
        if (!(event.getDamager() instanceof Player)) {
            return;
        }
        Player attacker = (Player) event.getDamager();
        if (!(event.getEntity() instanceof LivingEntity)) {
            return;
        }
        LivingEntity victim = (LivingEntity) event.getEntity();
        if (victim == attacker || victim.isDead()) {
            return;
        }
        State s = state(attacker);
        s.lastAttackTime = now;
        s.lastDamageTime = now;
        Long previousAttack = s.victimAttacks.get(victim.getUniqueId());
        s.victimAttacks.put(victim.getUniqueId(), now);
        s.hitTimes.addLast(now);
        while (!s.hitTimes.isEmpty() && now - s.hitTimes.peekFirst() > 5000L) {
            s.hitTimes.removeFirst();
        }

        Location eye = attacker.getEyeLocation();
        Location targetCenter = victim.getLocation().add(0, Compat.height(victim) / 2.0, 0);
        Vector toTarget = targetCenter.toVector().subtract(eye.toVector());
        double targetDistance = toTarget.length();
        Vector look = eye.getDirection().normalize();
        double angle = angle(look, toTarget);

        // Killaura: bad angle or switching targets in the same moment.
        double killauraAngle = plugin.getConfig().getDouble("checks.killaura.max-angle", 80.0);
        if (angle > killauraAngle) {
            CheckTrigger.hit(plugin, attacker, "killaura",
                    String.format(Locale.ROOT, "Hit %.1f deg off target (max %.1f)", angle, killauraAngle));
        }
        int multiMs = plugin.getConfig().getInt("checks.killaura.multi-target-ms", 150);
        if (s.lastVictim != null && !s.lastVictim.equals(victim.getUniqueId())
                && now - s.lastVictimTime <= multiMs) {
            CheckTrigger.hit(plugin, attacker, "killaura", "Attacked two entities within " + multiMs + " ms");
        }
        s.lastVictim = victim.getUniqueId();
        s.lastVictimTime = now;

        // Killaura aim variant uses its own stricter angle.
        double kaAimAngle = plugin.getConfig().getDouble("checks.killaura-aim.max-angle", 65.0);
        if (angle > kaAimAngle) {
            CheckTrigger.hit(plugin, attacker, "killaura-aim",
                    String.format(Locale.ROOT, "Rotation %.1f deg off target (max %.1f)", angle, kaAimAngle));
        }

        // Aim assist: hit is in the soft-assist window.
        double assistMin = plugin.getConfig().getDouble("checks.aimassist.min-angle", 25.0);
        double assistMax = plugin.getConfig().getDouble("checks.aimassist.max-angle", 70.0);
        if (angle >= assistMin && angle < assistMax) {
            CheckTrigger.hit(plugin, attacker, "aimassist",
                    String.format(Locale.ROOT, "Hit %.1f deg off target (assist window %.1f-%.1f)",
                            angle, assistMin, assistMax));
        }

        // Triggerbot: target was outside the view, then a fast turn and hit.
        double tbEnter = plugin.getConfig().getDouble("checks.triggerbot.enter-angle", 20.0);
        double tbMax = plugin.getConfig().getDouble("checks.triggerbot.max-angle", 8.0);
        int tbReaction = plugin.getConfig().getInt("checks.triggerbot.max-reaction-ms", 60);
        if (s.hasRotation && now - s.lastRotationTime <= tbReaction && angle <= tbMax) {
            Vector beforeLook = lookFrom(s.beforeYaw, s.beforePitch);
            double beforeAngle = angle(beforeLook, toTarget);
            if (beforeAngle > tbEnter) {
                CheckTrigger.hit(plugin, attacker, "triggerbot",
                        String.format(Locale.ROOT, "Reacted in %d ms (%.1f -> %.1f deg)",
                                now - s.lastRotationTime, beforeAngle, angle));
            }
        }

        // Hitbox: ray from the eyes passes outside the victim box.
        double maxOffset = plugin.getConfig().getDouble("checks.hitbox.max-offset", 0.3);
        double miss = distanceRayToBox(eye.toVector(), look,
                Compat.entityBox(victim).clone().expand(0.05, 0.05, 0.05));
        if (miss > maxOffset) {
            CheckTrigger.hit(plugin, attacker, "hitbox",
                    String.format(Locale.ROOT, "Hit %.2f blocks outside hitbox (max %.2f)", miss, maxOffset));
        }

        // AutoBlock: blocking with a sword while hitting (1.8 style). Shield blocking is normal.
        if (attacker.isBlocking() && !hasShield(attacker)) {
            CheckTrigger.hit(plugin, attacker, "autoblock", "Attacked while blocking without a shield");
        }

        // Criticals without a fall.
        if (isCritical(event) && attacker.getFallDistance() <= 0.0f) {
            CheckTrigger.hit(plugin, attacker, "criticals", "Critical hit without falling");
        }

        // NoHitDelay: hit while the victim still has hurt immunity.
        int minHurtTicks = plugin.getConfig().getInt("checks.nohitdelay.min-hurt-ticks", 10);
        if (victim.getNoDamageTicks() > minHurtTicks && previousAttack != null
                && now - previousAttack < 400L) {
            CheckTrigger.hit(plugin, attacker, "nohitdelay",
                    "Attacked during hurt immunity (" + victim.getNoDamageTicks() + " ticks left)");
        }

        // NoSwing: no arm swing close to the hit.
        int maxGap = plugin.getConfig().getInt("checks.noswing.max-swing-gap-ms", 400);
        if (s.lastSwingTime == 0 || now - s.lastSwingTime > maxGap) {
            CheckTrigger.hit(plugin, attacker, "noswing", "Hit without an arm swing");
        }

        // Hit accuracy over the recent window.
        int accuracyWindow = plugin.getConfig().getInt("checks.hit-accuracy.window-ms", 5000);
        while (!s.hitTimes.isEmpty() && now - s.hitTimes.peekFirst() > accuracyWindow) {
            s.hitTimes.removeFirst();
        }
        while (!s.accuracySwings.isEmpty() && now - s.accuracySwings.peekFirst() > accuracyWindow) {
            s.accuracySwings.removeFirst();
        }
        int minSamples = plugin.getConfig().getInt("checks.hit-accuracy.min-samples", 20);
        double maxAccuracy = plugin.getConfig().getDouble("checks.hit-accuracy.max-accuracy", 0.9);
        if (s.accuracySwings.size() >= minSamples) {
            double accuracy = s.hitTimes.size() / (double) s.accuracySwings.size();
            if (accuracy > maxAccuracy) {
                CheckTrigger.hit(plugin, attacker, "hit-accuracy",
                        String.format(Locale.ROOT, "%.0f%% accuracy over %d swings",
                                accuracy * 100.0, s.accuracySwings.size()));
            }
        }

        // Attack speed: cooldown is based on the attack speed attribute.
        float rawCooldown = Compat.attackCooldown(attacker);
        double cooldown = rawCooldown > 1.001f ? Math.min(1.0, rawCooldown / 20.0) : rawCooldown;
        double minCooldown = plugin.getConfig().getDouble("checks.attack-speed.min-cooldown", 0.15);
        if (cooldown < minCooldown) {
            CheckTrigger.hit(plugin, attacker, "attack-speed",
                    String.format(Locale.ROOT, "Attacked at %.0f%% cooldown (min %.0f%%)",
                            cooldown * 100.0, minCooldown * 100.0));
        }

        // Team check.
        if (victim instanceof Player) {
            Team team = attacker.getScoreboard().getEntryTeam(attacker.getName());
            if (team != null && team.getEntries().contains(victim.getName())) {
                CheckTrigger.hit(plugin, attacker, "team-check", "Hit teammate " + victim.getName());
            }
        }

        // Backstab: behind the victim while not looking at them.
        Vector victimLook = victim.getLocation().getDirection().setY(0);
        Vector toAttacker = attacker.getLocation().toVector().subtract(victim.getLocation().toVector()).setY(0);
        double backstabAngle = plugin.getConfig().getDouble("checks.backstab.max-angle", 45.0);
        if (victimLook.lengthSquared() > 0.01 && toAttacker.lengthSquared() > 0.01
                && victimLook.normalize().dot(toAttacker.normalize()) < -0.5 && angle > backstabAngle) {
            CheckTrigger.hit(plugin, attacker, "backstab",
                    String.format(Locale.ROOT, "Hit from behind at %.1f deg off target", angle));
        }

        // Shield bypass: victim blocks toward the attacker and still takes damage.
        if (victim instanceof Player && ((Player) victim).isBlocking()) {
            Player defender = (Player) victim;
            Vector defenseLook = defender.getEyeLocation().getDirection().setY(0);
            Vector towardAttacker = attacker.getLocation().toVector()
                    .subtract(defender.getLocation().toVector()).setY(0);
            double maxShieldAngle = plugin.getConfig().getDouble("checks.shield-bypass.max-angle", 90.0);
            if (defenseLook.lengthSquared() > 0.01 && towardAttacker.lengthSquared() > 0.01) {
                double dot = defenseLook.normalize().dot(towardAttacker.normalize());
                if (dot >= Math.cos(Math.toRadians(maxShieldAngle)) && Compat.finalDamage(event) > 0.0) {
                    CheckTrigger.hit(plugin, attacker, "shield-bypass",
                            "Shield hit landed from the front while blocking");
                }
            }
        }

        // MultiActions: attack and block action in the same moment.
        int actionWindow = plugin.getConfig().getInt("checks.multi-actions.window-ms", 10);
        if (now - Math.max(s.lastInteractTime, s.lastPlaceTime) <= actionWindow) {
            CheckTrigger.hit(plugin, attacker, "multi-actions", "Attack and block action in the same tick");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        State s = state(player);
        long now = System.currentTimeMillis();
        s.lastPlaceTime = now;
        s.lastBlockActionTime = now;
        s.blockActions.addLast(now);
        while (!s.blockActions.isEmpty() && now - s.blockActions.peekFirst() > 1000L) {
            s.blockActions.removeFirst();
        }
        int windowMs = plugin.getConfig().getInt("checks.autocity.window-ms", 1000);
        int maxActions = plugin.getConfig().getInt("checks.autocity.max-actions", 6);
        int combatMs = plugin.getConfig().getInt("checks.autocity.combat-ms", 5000);
        if (now - s.lastDamageTime <= combatMs && s.blockActions.size() > maxActions) {
            CheckTrigger.hit(plugin, player, "autocity",
                    "Placed " + s.blockActions.size() + " blocks in " + windowMs + " ms during combat");
        }
        int actionWindow = plugin.getConfig().getInt("checks.multi-actions.window-ms", 10);
        if (now - s.lastAttackTime <= actionWindow) {
            CheckTrigger.hit(plugin, player, "multi-actions", "Block place and attack in the same tick");
        }
        double placeAngle = angle(player.getEyeLocation().getDirection().normalize(),
                event.getBlockPlaced().getLocation().add(0.5, 0.5, 0.5).toVector()
                        .subtract(player.getEyeLocation().toVector()));
        double maxPlaceAngle = plugin.getConfig().getDouble("checks.rotation-place.max-angle", 75.0);
        if (placeAngle > maxPlaceAngle) {
            CheckTrigger.hit(plugin, player, "rotation-place",
                    String.format(Locale.ROOT, "Placed block %.1f deg off look (max %.1f)",
                            placeAngle, maxPlaceAngle));
        }
        if (event.getBlockPlaced().getType() == RESPAWN_ANCHOR) {
            s.anchorTimes.addLast(now);
            checkRate(player, s.anchorTimes, 1000L,
                    plugin.getConfig().getInt("checks.autoanchor.max-per-second", 5), "autoanchor",
                    "Used respawn anchors");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        State s = state(player);
        long now = System.currentTimeMillis();
        s.lastBlockActionTime = now;
        s.blockActions.addLast(now);
        while (!s.blockActions.isEmpty() && now - s.blockActions.peekFirst() > 1000L) {
            s.blockActions.removeFirst();
        }
        int windowMs = plugin.getConfig().getInt("checks.autocity.window-ms", 1000);
        int maxActions = plugin.getConfig().getInt("checks.autocity.max-actions", 6);
        int combatMs = plugin.getConfig().getInt("checks.autocity.combat-ms", 5000);
        if (now - s.lastDamageTime <= combatMs && s.blockActions.size() > maxActions) {
            CheckTrigger.hit(plugin, player, "autocity",
                    "Broke " + s.blockActions.size() + " blocks in " + windowMs + " ms during combat");
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (Compat.isOffHand(event)) {
            return;
        }
        State s = state(player);
        long now = System.currentTimeMillis();
        s.lastInteractTime = now;
        int actionWindow = plugin.getConfig().getInt("checks.multi-actions.window-ms", 10);
        if (now - s.lastAttackTime <= actionWindow) {
            CheckTrigger.hit(plugin, player, "multi-actions", "Interact and attack in the same tick");
        }
        ItemStack item = event.getItem();
        if (item != null && item.getType() == END_CRYSTAL) {
            s.crystalTimes.addLast(now);
            checkRate(player, s.crystalTimes, 1000L,
                    plugin.getConfig().getInt("checks.autocrystal.max-per-second", 6), "autocrystal",
                    "Used end crystals");
        }
        boolean anchor = (item != null && item.getType() == RESPAWN_ANCHOR)
                || (event.getClickedBlock() != null
                && event.getClickedBlock().getType() == RESPAWN_ANCHOR);
        if (anchor) {
            s.anchorTimes.addLast(now);
            checkRate(player, s.anchorTimes, 1000L,
                    plugin.getConfig().getInt("checks.autoanchor.max-per-second", 5), "autoanchor",
                    "Used respawn anchors");
        }
        if (item != null && isArmor(item.getType())
                && event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_AIR) {
            s.armorTimes.addLast(now);
            checkArmor(player, s, now);
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        State s = state(player);
        long now = System.currentTimeMillis();
        int raw = event.getRawSlot();
        boolean playerInventory = event.getView().getType() == InventoryType.CRAFTING;
        if (playerInventory && raw >= 5 && raw <= 8) {
            s.armorTimes.addLast(now);
            checkArmor(player, s, now);
        }
        int reactMs = plugin.getConfig().getInt("checks.autototem.max-reaction-ms", 250);
        ItemStack cursor = event.getCursor();
        boolean totem = cursor != null && cursor.getType() == TOTEM;
        if (playerInventory && raw == 45 && totem && now - s.lastDamageTime <= reactMs) {
            CheckTrigger.hit(plugin, player, "autototem",
                    "Moved a totem to the off hand " + (now - s.lastDamageTime) + " ms after damage");
        }
    }

    /** Called by SwapHandsListener on Minecraft 1.9 and newer. */
    public void handleSwapHands(Player player, ItemStack off, ItemStack main) {
        State s = state(player);
        long now = System.currentTimeMillis();
        int reactMs = plugin.getConfig().getInt("checks.autototem.max-reaction-ms", 250);
        if (off != null && off.getType() == TOTEM && now - s.lastDamageTime <= reactMs
                && (main == null || main.getType() != TOTEM)) {
            CheckTrigger.hit(plugin, player, "autototem",
                    "Swapped a totem to the off hand " + (now - s.lastDamageTime) + " ms after damage");
        }
    }

    private void checkArmor(Player player, State s, long now) {
        long interval = plugin.getConfig().getLong("checks.autoarmor.max-interval-ms", 100);
        int minPieces = Math.max(2, plugin.getConfig().getInt("checks.autoarmor.min-pieces", 2));
        s.armorTimes.removeIf(t -> now - t > 1000L);
        int count = 0;
        for (Long t : s.armorTimes) {
            if (now - t <= interval) {
                count++;
            }
        }
        if (count >= minPieces) {
            CheckTrigger.hit(plugin, player, "autoarmor",
                    "Equipped " + count + " armor pieces within " + interval + " ms");
        }
    }

    private void checkRate(Player player, Deque<Long> times, long windowMs, int max,
                           String id, String what) {
        long now = System.currentTimeMillis();
        times.removeIf(t -> now - t > windowMs);
        if (times.size() > max) {
            CheckTrigger.hit(plugin, player, id,
                    what + " " + times.size() + " times per " + (windowMs / 1000.0) + "s (max " + max + ")");
        }
    }

    private static boolean hasShield(Player player) {
        ItemStack main = Compat.mainHand(player);
        ItemStack off = Compat.offHand(player);
        return (main != null && main.getType() == SHIELD)
                || (off != null && off.getType() == SHIELD);
    }

    private static boolean isArmor(Material type) {
        String n = type.name();
        return n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS")
                || n.endsWith("_BOOTS") || n.equals("ELYTRA") || n.equals("CARVED_PUMPKIN")
                || n.equals("PLAYER_HEAD") || n.equals("TURTLE_HELMET");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onAnyDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player) {
            state((Player) event.getEntity()).lastDamageTime = System.currentTimeMillis();
        }
    }

    private static Vector lookFrom(double yaw, double pitch) {
        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(pitch);
        double x = -Math.sin(yawRad) * Math.cos(pitchRad);
        double y = -Math.sin(pitchRad);
        double z = Math.cos(yawRad) * Math.cos(pitchRad);
        return new Vector(x, y, z).normalize();
    }

    private static double angle(Vector a, Vector b) {
        if (a.lengthSquared() == 0 || b.lengthSquared() == 0) {
            return 0.0;
        }
        double dot = a.clone().normalize().dot(b.clone().normalize());
        dot = Math.max(-1.0, Math.min(1.0, dot));
        return Math.toDegrees(Math.acos(dot));
    }

    private static double wrapYaw(double yaw) {
        while (yaw > 180.0) {
            yaw -= 360.0;
        }
        while (yaw < -180.0) {
            yaw += 360.0;
        }
        return yaw;
    }

    private static double distanceRayToBox(Vector origin, Vector dir, Box box) {
        Vector center = new Vector((box.getMinX() + box.getMaxX()) / 2.0,
                (box.getMinY() + box.getMaxY()) / 2.0, (box.getMinZ() + box.getMaxZ()) / 2.0);
        double t = Math.max(0.0, center.clone().subtract(origin).dot(dir));
        Vector point = origin.clone().add(dir.clone().multiply(t));
        Vector nearest = clamp(point, box);
        t = Math.max(0.0, nearest.clone().subtract(origin).dot(dir));
        point = origin.clone().add(dir.clone().multiply(t));
        nearest = clamp(point, box);
        return point.distance(nearest);
    }

    private static Vector clamp(Vector point, Box box) {
        return new Vector(Math.max(box.getMinX(), Math.min(box.getMaxX(), point.getX())),
                Math.max(box.getMinY(), Math.min(box.getMaxY(), point.getY())),
                Math.max(box.getMinZ(), Math.min(box.getMaxZ(), point.getZ())));
    }

    private static boolean isCritical(EntityDamageByEntityEvent event) {
        try {
            Method method = EntityDamageByEntityEvent.class.getMethod("isCritical");
            Object value = method.invoke(event);
            return value instanceof Boolean && (Boolean) value;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
