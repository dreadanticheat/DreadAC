package com.dreadac.checks;

import com.dreadac.DreadAC;
import com.dreadac.compat.Compat;
import com.dreadac.gui.ConfigGui;
import com.dreadac.gui.PunishmentGui;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSprintEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.event.vehicle.VehicleMoveEvent;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Movement modules: speed, fly, jump, fall, climbing, vehicles and item timing. */
public final class MovementCheck implements Listener {

    private static final Material BUBBLE_COLUMN = Compat.material("BUBBLE_COLUMN");
    private static final Material CROSSBOW = Compat.material("CROSSBOW");
    private static final Material ELYTRA = Compat.material("ELYTRA");
    private static final Material FIREWORK = Compat.material("FIREWORK_ROCKET", "FIREWORK");

    private static final class State {
        Location lastTo;
        long lastMoveTime;
        long lastTeleport;
        long lastVelocity;
        long lastDamage;
        long lastFallDamage;
        long lastRiptide;
        long lastFireworkBoost;
        long lastAttackTime;
        int airTicks;
        boolean wasOnGround = true;
        boolean wasInsideSolid;
        int insideTicks;
        int spiderTicks;
        int omniTicks;
        int jesusTicks;
        int boatAirTicks;
        double maxFallDistance;
        double lastFallSpeed;
        double groundY;
        double jumpStartY;
        double peakY;
        double prevHoriz;
        double prevDX;
        double prevDZ;
        long lastLandTime;
        long lastJumpTime;
        long slimeLandTime;
        double slimePreSpeed;
        final Deque<Long> moveTimes = new ArrayDeque<>();
        final Deque<Long> placeTimes = new ArrayDeque<>();
        final Deque<Long> useTimes = new ArrayDeque<>();
        long lastBowShot;
        long useStartTime;
        Material useMaterial;
        boolean hasGround;
        long usingSince;
    }

    private final DreadAC plugin;
    private final Map<UUID, State> states = new ConcurrentHashMap<>();

    public MovementCheck(DreadAC plugin) {
        this.plugin = plugin;
    }

    private State state(Player player) {
        return states.computeIfAbsent(player.getUniqueId(), id -> new State());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        states.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        State s = state(event.getPlayer());
        s.lastTeleport = System.currentTimeMillis();
        s.airTicks = 0;
        s.maxFallDistance = 0.0;
        s.insideTicks = 0;
        s.spiderTicks = 0;
        s.omniTicks = 0;
        s.jesusTicks = 0;
        s.boatAirTicks = 0;
        s.wasInsideSolid = false;
        s.wasOnGround = true;
        s.hasGround = false;
        s.usingSince = 0;
        s.lastTo = null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVelocity(PlayerVelocityEvent event) {
        state(event.getPlayer()).lastVelocity = System.currentTimeMillis();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamageToPlayer(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getEntity();
        State s = state(player);
        long now = System.currentTimeMillis();
        s.lastDamage = now;
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL) {
            s.lastFallDamage = now;
            s.maxFallDistance = 0.0;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player) {
            state((Player) event.getDamager()).lastAttackTime = System.currentTimeMillis();
        }
    }

    /** Called by RiptideListener on Minecraft 1.13 and newer. */
    public void markRiptide(Player player) {
        state(player).lastRiptide = System.currentTimeMillis();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShootBow(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getEntity();
        ItemStack bow = event.getBow();
        if (bow != null && bow.getType() == CROSSBOW) {
            return; // Loaded crossbows can fire fast without cheating.
        }
        double minForce = plugin.getConfig().getDouble("checks.fast-bow.min-force", 0.9);
        if (event.getForce() < minForce) {
            return;
        }
        State s = state(player);
        long now = System.currentTimeMillis();
        long minInterval = plugin.getConfig().getLong("checks.fast-bow.min-interval-ms", 800);
        if (s.lastBowShot > 0 && now - s.lastBowShot < minInterval) {
            CheckTrigger.hit(plugin, player, "fast-bow",
                    "Full-draw bow shots " + (now - s.lastBowShot) + " ms apart (min " + minInterval + ")");
        }
        s.lastBowShot = now;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        State s = state(player);
        long now = System.currentTimeMillis();
        s.placeTimes.addLast(now);
        while (!s.placeTimes.isEmpty() && now - s.placeTimes.peekFirst() > 1000L) {
            s.placeTimes.removeFirst();
        }
        int max = plugin.getConfig().getInt("checks.fast-place.max-per-second", 8);
        if (s.placeTimes.size() > max) {
            CheckTrigger.hit(plugin, player, "fast-place",
                    "Placed " + s.placeTimes.size() + " blocks/s (max " + max + ")");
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
        ItemStack item = event.getItem();
        if (Compat.isGliding(player) && item != null && item.getType() == FIREWORK) {
            s.lastFireworkBoost = now;
        }
        if (event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_AIR
                || event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) {
            s.useTimes.addLast(now);
            while (!s.useTimes.isEmpty() && now - s.useTimes.peekFirst() > 1000L) {
                s.useTimes.removeFirst();
            }
            int maxUse = plugin.getConfig().getInt("checks.fast-use.max-per-second", 8);
            if (s.useTimes.size() > maxUse) {
                CheckTrigger.hit(plugin, player, "fast-use",
                        "Used items/blocks " + s.useTimes.size() + " times/s (max " + maxUse + ")");
            }
            if (item != null && isConsumable(item.getType())) {
                if (s.useStartTime == 0 || now - s.useStartTime > 2500L) {
                    s.useStartTime = now;
                    s.useMaterial = item.getType();
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        State s = state(player);
        long now = System.currentTimeMillis();
        if (s.useStartTime > 0 && s.useMaterial == event.getItem().getType()) {
            long elapsed = now - s.useStartTime;
            long minUse = plugin.getConfig().getLong("checks.fast-eat.min-use-ms", 600);
            if (elapsed < minUse) {
                CheckTrigger.hit(plugin, player, "fast-eat",
                        "Consumed " + event.getItem().getType().name().toLowerCase(Locale.ROOT)
                                + " in " + elapsed + " ms (min " + minUse + ")");
            }
        }
        s.useStartTime = 0;
        s.useMaterial = null;
    }

    @EventHandler
    public void onToggleSprint(PlayerToggleSprintEvent event) {
        if (!event.isSprinting()) {
            return;
        }
        Player player = event.getPlayer();
        int minFood = plugin.getConfig().getInt("checks.sprint.min-food", 6);
        if (player.getFoodLevel() < minFood) {
            CheckTrigger.hit(plugin, player, "sprint",
                    "Sprinted with food level " + player.getFoodLevel() + " (min " + minFood + ")");
        } else if (player.isSneaking()) {
            CheckTrigger.hit(plugin, player, "sprint", "Sprinted while sneaking");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) {
            return;
        }
        if (from.getWorld() != null && to.getWorld() != null
                && !from.getWorld().equals(to.getWorld())) {
            resetForWorldChange(player);
            return;
        }
        double dx = to.getX() - from.getX();
        double dy = to.getY() - from.getY();
        double dz = to.getZ() - from.getZ();
        double horizontal = Math.hypot(dx, dz);
        if (horizontal < 0.0001 && Math.abs(dy) < 0.0001) {
            return;
        }

        State s = state(player);
        long now = System.currentTimeMillis();
        long gap = s.lastMoveTime == 0 ? 0 : now - s.lastMoveTime;
        s.lastTo = to;
        s.lastMoveTime = now;

        boolean teleport = now - s.lastTeleport <= 1000L;
        boolean knocked = now - s.lastVelocity <= 700L || now - s.lastDamage <= 400L;
        boolean onGround = player.isOnGround();
        boolean gliding = Compat.isGliding(player);
        boolean inVehicle = player.isInsideVehicle();
        double speedFactor = CheckSettings.speedFactor(plugin, player);
        Material under = blockAt(to.clone().subtract(0, 0.2, 0));
        Material feet = blockAt(to);
        Material head = blockAt(to.clone().add(0, 1.0, 0));
        boolean climbable = isClimbable(feet) || isClimbable(head);
        boolean levitating = CheckSettings.hasEffect(player, Compat.LEVITATION);
        boolean slowFalling = CheckSettings.hasEffect(player, Compat.SLOW_FALLING);
        boolean aquaticBoost = CheckSettings.hasEffect(player, Compat.DOLPHINS_GRACE)
                || CheckSettings.hasEffect(player, Compat.CONDUIT_POWER);
        boolean riptide = now - s.lastRiptide <= 1500L;
        boolean legitFlight = player.isFlying() || gliding || inVehicle || Compat.isSwimming(player)
                || Compat.isInWater(player) || levitating || slowFalling || riptide || climbable;

        // Timer: average move packets per second.
        s.moveTimes.addLast(now);
        int timerWindow = Math.max(1000, plugin.getConfig().getInt("checks.timer.window-ms", 3000));
        while (!s.moveTimes.isEmpty() && now - s.moveTimes.peekFirst() > timerWindow) {
            s.moveTimes.removeFirst();
        }
        long span = now - s.moveTimes.peekFirst();
        int minSamples = plugin.getConfig().getInt("checks.timer.min-samples", 30);
        double maxMps = plugin.getConfig().getDouble("checks.timer.max-moves-per-second", 23.0);
        if (s.moveTimes.size() >= minSamples && span >= 1000L) {
            double perSecond = (s.moveTimes.size() - 1) * 1000.0 / span;
            if (perSecond > maxMps) {
                CheckTrigger.hit(plugin, player, "timer",
                        String.format(Locale.ROOT, "%.1f moves/s (max %.1f)", perSecond, maxMps));
            }
        }

        // Flight: airborne too long without falling, unless a game effect or attribute allows it.
        if (!onGround) {
            s.airTicks++;
            s.maxFallDistance = Math.max(s.maxFallDistance, player.getFallDistance());
            if (dy < 0.0) {
                s.lastFallSpeed = Math.max(s.lastFallSpeed, -dy);
            }
        } else {
            s.airTicks = 0;
        }
        int maxAirTicks = plugin.getConfig().getInt("checks.fly.max-air-ticks", 80);
        if (!onGround && !legitFlight && s.airTicks > maxAirTicks
                && player.getFallDistance() < 0.5f && Math.abs(dy) < 0.2) {
            CheckTrigger.hit(plugin, player, "fly",
                    "Airborne for " + s.airTicks + " moves without falling");
        }

        // Jump / landing state.
        if (onGround && !s.hasGround) {
            s.groundY = to.getY();
            s.hasGround = true;
        }
        if (!s.hasGround) {
            s.jumpStartY = to.getY();
            s.peakY = to.getY();
        }
        boolean jumped = s.wasOnGround && !onGround && dy > 0.2;
        boolean leftGround = s.wasOnGround && !onGround;
        if (leftGround && !jumped) {
            s.jumpStartY = s.groundY;
            s.peakY = Math.max(s.groundY, to.getY());
        }
        if (jumped) {
            s.jumpStartY = s.groundY;
            s.peakY = to.getY();
            s.lastJumpTime = now;
            int maxGap = plugin.getConfig().getInt("checks.bunny-hop.max-landing-gap-ms", 80);
            double minHopSpeed = plugin.getConfig().getDouble("checks.bunny-hop.min-speed", 0.24);
            if (now - s.lastLandTime <= maxGap && horizontal > minHopSpeed * speedFactor) {
                CheckTrigger.hit(plugin, player, "bunny-hop",
                        "Jumped " + (now - s.lastLandTime) + " ms after landing");
            }
        }
        if (!onGround) {
            if (to.getY() > s.peakY) {
                s.peakY = to.getY();
            }
            double rise = s.peakY - s.jumpStartY;
            double baseJump = plugin.getConfig().getDouble("checks.high-jump.base-jump", 1.5);
            double perLevel = plugin.getConfig().getDouble("checks.high-jump.jump-boost-per-level", 0.6);
            double tolerance = plugin.getConfig().getDouble("checks.high-jump.tolerance", 0.2);
            double allowedJump = CheckSettings.jumpAllowance(plugin, player, baseJump, perLevel, tolerance);
            boolean bounceBlock = now - s.slimeLandTime <= 1500L || under == Material.SLIME_BLOCK
                    || under == BUBBLE_COLUMN || feet == BUBBLE_COLUMN;
            if (rise > allowedJump && !teleport && !knocked && !legitFlight && !bounceBlock
                    && !climbable && now - s.lastRiptide > 1500L) {
                CheckTrigger.hit(plugin, player, "high-jump",
                        String.format(Locale.ROOT, "Jumped %.2f blocks (limit %.2f)", rise, allowedJump));
            }
        }

        // Landing checks.
        if (s.wasOnGround && !onGround) {
            // leaving the ground
        }
        if (!s.wasOnGround && onGround) {
            handleLanding(player, s, to, now, slowFalling, gliding, inVehicle, levitating, riptide);
        }
        if (s.wasOnGround && !onGround && now - s.slimeLandTime <= 1000L) {
            double factor = plugin.getConfig().getDouble("checks.slime-bounce.bounce-factor", 1.0);
            double add = plugin.getConfig().getDouble("checks.slime-bounce.bounce-add", 0.4);
            double allowedBounce = Math.max(0.5, s.slimePreSpeed * factor + add);
            if (dy > 0.0 && dy > allowedBounce && !teleport && !knocked) {
                CheckTrigger.hit(plugin, player, "slime-bounce",
                        String.format(Locale.ROOT, "Bounced %.2f blocks/tick (limit %.2f)", dy, allowedBounce));
            }
        }

        // Speed.
        if (!teleport && !knocked && !gliding && !inVehicle && !player.isFlying()) {
            double maxSpeed = plugin.getConfig().getDouble("checks.speed.max-speed", 0.45) * speedFactor;
            if (isIce(under) || isIce(feet)) {
                maxSpeed *= 1.8;
            }
            if (aquaticBoost && Compat.isInWater(player)) {
                maxSpeed *= 1.6;
            }
            maxSpeed += CheckSettings.pingBuffer(plugin, player, "checks.speed",
                    plugin.getConfig().getDouble("checks.speed.ping-buffer", 0.35),
                    plugin.getConfig().getDouble("checks.speed.ping-buffer-max", 0.2));
            if (horizontal > maxSpeed && !riptide) {
                CheckTrigger.hit(plugin, player, "speed",
                        String.format(Locale.ROOT, "Moved %.2f blocks/tick (limit %.2f)", horizontal, maxSpeed));
            }
        }

        // Strafe acceleration.
        double minStrafeSpeed = plugin.getConfig().getDouble("checks.strafe.min-speed", 0.2);
        double maxAccel = plugin.getConfig().getDouble("checks.strafe.max-accel", 0.3);
        if (!teleport && !knocked && onGround && !isIce(under) && !gliding && !inVehicle
                && s.prevHoriz > 0.01 && horizontal > minStrafeSpeed) {
            if (horizontal - s.prevHoriz > maxAccel) {
                CheckTrigger.hit(plugin, player, "strafe",
                        String.format(Locale.ROOT, "Accelerated %.2f blocks/tick in one move", horizontal - s.prevHoriz));
            } else {
                double prevLen = Math.hypot(s.prevDX, s.prevDZ);
                if (prevLen > 0.05) {
                    double dot = (dx * s.prevDX + dz * s.prevDZ) / (horizontal * prevLen);
                    if (dot < -0.4 && horizontal > minStrafeSpeed + 0.05) {
                        CheckTrigger.hit(plugin, player, "strafe", "Sharp sideways direction change at speed");
                    }
                }
            }
        }

        // Step up a block without jumping.
        double maxStep = CheckSettings.stepHeight(plugin, player,
                plugin.getConfig().getDouble("checks.step.max-step", 0.6));
        if (dy > maxStep + 0.05 && dy < 1.35 && !teleport && !knocked && !climbable
                && !inVehicle && !gliding && !levitating) {
            CheckTrigger.hit(plugin, player, "step",
                    String.format(Locale.ROOT, "Rose %.2f blocks in one move without jumping (step %.2f)", dy, maxStep));
        }

        // Jesus: walking on water.
        boolean onWater = (isWater(feet) || isWater(under)) && !Compat.isSwimming(player) && !inVehicle
                && !gliding && !riptide && !isIce(under);
        if (onWater && onGround && Math.abs(dy) < 0.08
                && horizontal > plugin.getConfig().getDouble("checks.jesus.min-speed", 0.08)) {
            s.jesusTicks++;
            int minTicks = plugin.getConfig().getInt("checks.jesus.min-ticks", 3);
            if (s.jesusTicks >= minTicks) {
                CheckTrigger.hit(plugin, player, "jesus", "Walked on water for " + s.jesusTicks + " moves");
            }
        } else {
            s.jesusTicks = 0;
        }

        // Phase / NoClip: movement inside solid blocks (real collision boxes).
        boolean inside = CheckSettings.overlapsSolid(player, to);
        if (inside && !teleport && !knocked && !gliding && !inVehicle && !player.isFlying()
                && !levitating) {
            if (!s.wasInsideSolid) {
                CheckTrigger.hit(plugin, player, "phase", "Moved into a solid block");
            }
            s.insideTicks++;
            int minInside = plugin.getConfig().getInt("checks.noclip.min-inside-ticks", 4);
            if (s.insideTicks >= minInside) {
                CheckTrigger.hit(plugin, player, "noclip",
                        "Inside a solid block for " + s.insideTicks + " moves");
            }
        } else {
            s.insideTicks = 0;
        }
        s.wasInsideSolid = inside;

        // Blink: one big position jump or a burst after a long pause.
        double dist3 = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (!teleport && now - s.lastVelocity > 1200L && !gliding && !inVehicle && !riptide) {
            double maxDist = plugin.getConfig().getDouble("checks.blink.max-move-distance", 4.0);
            long minGap = plugin.getConfig().getLong("checks.blink.min-gap-ms", 500);
            double pauseDist = plugin.getConfig().getDouble("checks.blink.min-pause-distance", 2.0);
            if (dist3 > maxDist || (gap >= minGap && dist3 > pauseDist && now - s.lastVelocity > 1500L)) {
                CheckTrigger.hit(plugin, player, "blink",
                        String.format(Locale.ROOT, "Moved %.2f blocks in one move (pause %d ms)", dist3, gap));
            }
        }

        // Moving while a menu is open.
        if (!teleport) {
            InventoryView view = player.getOpenInventory();
            String type = view.getType().name();
            boolean serverMenu = !type.equals("CRAFTING") && !type.equals("CREATIVE") && !type.equals("PLAYER");
            boolean ourMenu = view.getTopInventory().getHolder() instanceof ConfigGui.Holder
                    || view.getTopInventory().getHolder() instanceof PunishmentGui.Holder;
            if (serverMenu && !ourMenu) {
                double minOpenSpeed = type.equals("CHEST") || type.equals("SHULKER_BOX")
                        || type.equals("ENDER_CHEST") || type.equals("HOPPER") || type.equals("DISPENSER")
                        || type.equals("DROPPER") || type.equals("BARREL") || type.equals("WORKBENCH")
                        || type.equals("FURNACE") || type.equals("BLAST_FURNACE") || type.equals("SMOKER")
                        || type.equals("BREWING")
                        ? plugin.getConfig().getDouble("checks.inventory-walk.min-speed", 0.05)
                        : plugin.getConfig().getDouble("checks.inventory-move.min-speed", 0.05);
                if (horizontal > minOpenSpeed) {
                    if (type.equals("CHEST") || type.equals("SHULKER_BOX") || type.equals("ENDER_CHEST")
                            || type.equals("HOPPER") || type.equals("DISPENSER") || type.equals("DROPPER")
                            || type.equals("BARREL") || type.equals("WORKBENCH") || type.equals("FURNACE")
                            || type.equals("BLAST_FURNACE") || type.equals("SMOKER") || type.equals("BREWING")) {
                        CheckTrigger.hit(plugin, player, "inventory-walk",
                                "Moved while " + type.toLowerCase(Locale.ROOT) + " was open");
                    } else {
                        CheckTrigger.hit(plugin, player, "inventory-move",
                                "Moved while " + type.toLowerCase(Locale.ROOT) + " menu was open");
                    }
                }
            }
        }

        // Sprint checks.
        if (player.isSprinting() && player.getGameMode() != GameMode.SPECTATOR) {
            int minFood = plugin.getConfig().getInt("checks.sprint.min-food", 6);
            if (Compat.isHandRaised(player) || player.isBlocking() || player.isSneaking()
                    || player.getFoodLevel() < minFood || inVehicle) {
                CheckTrigger.hit(plugin, player, "sprint", "Sprinted while blocked or using an item");
            }
            long keepWindow = plugin.getConfig().getLong("checks.keep-sprint.window-ms", 200);
            double keepSpeed = plugin.getConfig().getDouble("checks.keep-sprint.min-speed", 0.26);
            if (now - s.lastAttackTime <= keepWindow && horizontal > keepSpeed * speedFactor) {
                CheckTrigger.hit(plugin, player, "keep-sprint",
                        "Kept sprint speed right after attacking");
            }
            double omniMin = plugin.getConfig().getDouble("checks.omnisprint.min-speed", 0.12);
            double maxDot = plugin.getConfig().getDouble("checks.omnisprint.max-dot", -0.3);
            double lookX = -Math.sin(Math.toRadians(to.getYaw()));
            double lookZ = Math.cos(Math.toRadians(to.getYaw()));
            double dot = horizontal < 0.0001 ? 1.0 : (dx * lookX + dz * lookZ) / horizontal;
            if (horizontal > omniMin && dot < maxDot) {
                s.omniTicks++;
                int minTicks = plugin.getConfig().getInt("checks.omnisprint.min-ticks", 3);
                if (s.omniTicks >= minTicks) {
                    CheckTrigger.hit(plugin, player, "omnisprint",
                            String.format(Locale.ROOT, "Sprinted backward (dot %.2f) for %d moves", dot, s.omniTicks));
                }
            } else {
                s.omniTicks = 0;
            }
        } else {
            s.omniTicks = 0;
        }

        // Elytra fly.
        if (gliding) {
            ItemStack chest = player.getInventory().getChestplate();
            if (chest == null || chest.getType() != ELYTRA) {
                CheckTrigger.hit(plugin, player, "elytra-fly", "Gliding without an elytra");
            }
            double maxAscent = plugin.getConfig().getDouble("checks.elytra-fly.max-ascent", 0.2);
            if (dy > maxAscent && now - s.lastFireworkBoost > 1000L && now - s.lastRiptide > 500L
                    && now - s.lastVelocity > 1000L && now - s.lastDamage > 1000L) {
                CheckTrigger.hit(plugin, player, "elytra-fly",
                        String.format(Locale.ROOT, "Glided upward %.2f blocks/tick without a boost", dy));
            }
        }

        // Trident boost without a riptide.
        boolean bubble = feet == BUBBLE_COLUMN || under == BUBBLE_COLUMN
                || blockAt(to.clone().add(0, 1.0, 0)) == BUBBLE_COLUMN
                || blockAt(to.clone().add(0, 2.0, 0)) == BUBBLE_COLUMN;
        if (!teleport && !knocked && now - s.lastRiptide > 500L && !gliding && !inVehicle
                && !bubble && (Compat.isInWater(player) || isWater(feet) || isWater(under))) {
            double maxBoost = plugin.getConfig().getDouble("checks.trident-boost.max-boost", 0.8);
            if (dy > maxBoost) {
                CheckTrigger.hit(plugin, player, "trident-boost",
                        String.format(Locale.ROOT, "Rose %.2f blocks/tick in water without riptide", dy));
            }
        }

        // NoSlow: moving at full speed while eating, drinking, blocking or drawing a bow.
        boolean using = Compat.isHandRaised(player) || player.isBlocking();
        if (using) {
            if (s.usingSince == 0) {
                s.usingSince = now;
            }
        } else {
            s.usingSince = 0;
        }
        long useDelay = plugin.getConfig().getLong("checks.noslow.use-delay-ms", 200);
        if (using && now - s.usingSince >= useDelay && !teleport && !knocked && onGround
                && !inVehicle && !gliding && !Compat.isSwimming(player) && !Compat.isInWater(player)) {
            double maxUsing = plugin.getConfig().getDouble("checks.noslow.max-using-speed", 0.16) * speedFactor;
            if (horizontal > maxUsing) {
                CheckTrigger.hit(plugin, player, "noslow",
                        String.format(Locale.ROOT, "Moved %.2f blocks/tick while using an item (max %.2f)",
                                horizontal, maxUsing));
            }
        }

        if (!inVehicle) {
            s.boatAirTicks = 0;
        }

        // Spider: climbing a wall without a ladder.
        double spiderSpeed = plugin.getConfig().getDouble("checks.spider.min-speed", 0.08);
        if (!onGround && !legitFlight && !climbable && dy > spiderSpeed && dy < 0.36
                && isAgainstWall(to) && !CheckSettings.hasEffect(player, Compat.JUMP_BOOST)
                && now - s.lastVelocity > 500L) {
            s.spiderTicks++;
            int minTicks = plugin.getConfig().getInt("checks.spider.min-ticks", 8);
            if (s.spiderTicks >= minTicks) {
                CheckTrigger.hit(plugin, player, "spider",
                        "Climbed a wall for " + s.spiderTicks + " moves without a ladder");
            }
        } else {
            s.spiderTicks = 0;
        }

        // Climbing ladders and vines too fast.
        if (climbable && dy > 0.0 && !knocked && !teleport && !riptide) {
            double maxClimb = plugin.getConfig().getDouble("checks.climb.max-speed", 0.35);
            if (CheckSettings.hasEffect(player, Compat.JUMP_BOOST)) {
                maxClimb *= 1.6;
            }
            if (feet == Material.LADDER || head == Material.LADDER) {
                double ladderMax = plugin.getConfig().getDouble("checks.fast-ladder.max-speed", 0.35);
                if (CheckSettings.hasEffect(player, Compat.JUMP_BOOST)) {
                    ladderMax *= 1.6;
                }
                if (dy > ladderMax) {
                    CheckTrigger.hit(plugin, player, "fast-ladder",
                            String.format(Locale.ROOT, "Climbed ladder %.2f blocks/tick (max %.2f)", dy, ladderMax));
                }
            } else if (dy > maxClimb) {
                CheckTrigger.hit(plugin, player, "climb",
                        String.format(Locale.ROOT, "Climbed %.2f blocks/tick (max %.2f)", dy, maxClimb));
            }
        }

        // Speed potion / walk speed attribute above the configured limit.
        if (CheckSettings.respectAttributes(plugin)) {
            int maxLevel = plugin.getConfig().getInt("checks.speed-potion.max-level", 3);
            int level = CheckSettings.effectLevel(player, Compat.SPEED);
            if (level > maxLevel) {
                CheckTrigger.hit(plugin, player, "speed-potion",
                        "Speed level " + level + " is above the limit of " + maxLevel);
            }
            double maxWalk = plugin.getConfig().getDouble("checks.speed-potion.max-walk-speed", 0.25);
            if (player.getWalkSpeed() > maxWalk + 0.0001) {
                CheckTrigger.hit(plugin, player, "speed-potion",
                        String.format(Locale.ROOT, "Walk speed %.2f is above the limit of %.2f",
                                player.getWalkSpeed(), maxWalk));
            }
        }

        // Update history.
        s.wasOnGround = onGround;
        if (onGround) {
            s.groundY = to.getY();
        }
        if (horizontal > 0.0001) {
            s.prevHoriz = horizontal;
            s.prevDX = dx;
            s.prevDZ = dz;
        }
    }

    private void handleLanding(Player player, State s, Location to, long now,
                               boolean slowFalling, boolean gliding, boolean inVehicle,
                               boolean levitating, boolean riptide) {
        s.lastLandTime = now;
        double fell = Math.max(s.maxFallDistance, player.getFallDistance());
        Material below = blockAt(to.clone().subtract(0, 0.2, 0));
        Material feet = blockAt(to);
        boolean slime = below == Material.SLIME_BLOCK || feet == Material.SLIME_BLOCK;
        if (slime) {
            s.slimeLandTime = now;
            s.slimePreSpeed = s.lastFallSpeed;
        }
        if (below.name().endsWith("_BED")) {
            s.slimeLandTime = now;
            s.slimePreSpeed = s.lastFallSpeed * 0.5;
        }
        double minFall = plugin.getConfig().getDouble("checks.nofall.min-fall", 3.0);
        boolean safeLanding = slowFalling || levitating || gliding || inVehicle || riptide
                || Compat.isInWater(player) || Compat.isSwimming(player) || isSafeFallBlock(below) || isSafeFallBlock(feet)
                || CheckSettings.hasEffect(player, Compat.SLOW_FALLING);
        if (fell > minFall && !safeLanding) {
            final double reportedFall = fell;
            final long landingAt = now;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!player.isOnline() || player.isDead() || player.getHealth() <= 0.0) {
                    return;
                }
                long delay = System.currentTimeMillis() - s.lastFallDamage;
                if (delay > 100L) {
                    CheckTrigger.hit(plugin, player, "nofall",
                            String.format(Locale.ROOT, "Fell %.2f blocks without fall damage", reportedFall));
                }
            });
        }
        s.maxFallDistance = 0.0;
        s.lastFallSpeed = 0.0;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVehicleMove(VehicleMoveEvent event) {
        Vehicle vehicle = event.getVehicle();
        if (Compat.passengers(vehicle).isEmpty()) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        if (from.getWorld() == null || to.getWorld() == null || !from.getWorld().equals(to.getWorld())) {
            return;
        }
        double dx = to.getX() - from.getX();
        double dy = to.getY() - from.getY();
        double dz = to.getZ() - from.getZ();
        double horizontal = Math.hypot(dx, dz);
        if (horizontal < 0.01 && Math.abs(dy) < 0.01) {
            return;
        }
        long now = System.currentTimeMillis();
        Material underVehicle = blockAt(to.clone().subtract(0, 0.2, 0));
        for (Entity passenger : Compat.passengers(vehicle)) {
            if (!(passenger instanceof Player)) {
                continue;
            }
            Player player = (Player) passenger;
            State s = state(player);
            if (now - s.lastTeleport <= 1000L) {
                continue;
            }
            if (vehicle instanceof Boat) {
                if (underVehicle == Material.AIR) {
                    s.boatAirTicks++;
                } else {
                    s.boatAirTicks = 0;
                }
                int maxBoatAir = plugin.getConfig().getInt("checks.boat-fly.max-air-ticks", 20);
                double minBoatSpeed = plugin.getConfig().getDouble("checks.boat-fly.min-speed", 0.2);
                if (s.boatAirTicks > maxBoatAir && horizontal > minBoatSpeed && Math.abs(dy) < 0.25) {
                    CheckTrigger.hit(plugin, player, "boat-fly",
                            "Boat airborne for " + s.boatAirTicks + " moves");
                }
            }
            double maxVehicle = plugin.getConfig().getDouble("checks.vehicle-speed.max-speed", 1.6);
            if (isIce(underVehicle)) {
                maxVehicle *= plugin.getConfig().getDouble("checks.vehicle-speed.ice-multiplier", 2.0);
            }
            if (horizontal > maxVehicle) {
                CheckTrigger.hit(plugin, player, "vehicle-speed",
                        String.format(Locale.ROOT, "Vehicle moved %.2f blocks/tick (max %.2f)",
                                horizontal, maxVehicle));
            }
        }
    }

    private void resetForWorldChange(Player player) {
        State s = state(player);
        s.lastTo = null;
        s.lastMoveTime = 0;
        s.airTicks = 0;
        s.maxFallDistance = 0.0;
        s.wasOnGround = true;
        s.wasInsideSolid = false;
        s.insideTicks = 0;
    }

    private static Material blockAt(Location location) {
        return location.getBlock().getType();
    }

    private static boolean isWater(Material type) {
        return type == Material.WATER || type.name().equals("STATIONARY_WATER");
    }

    private static boolean isIce(Material type) {
        String n = type.name();
        return n.equals("ICE") || n.equals("PACKED_ICE") || n.equals("BLUE_ICE") || n.equals("FROSTED_ICE");
    }

    private static boolean isClimbable(Material type) {
        String n = type.name();
        return n.equals("LADDER") || n.equals("VINE") || n.equals("SCAFFOLDING")
                || n.equals("TWISTING_VINES") || n.equals("TWISTING_VINES_PLANT")
                || n.equals("WEEPING_VINES") || n.equals("WEEPING_VINES_PLANT")
                || n.equals("CAVE_VINES") || n.equals("CAVE_VINES_PLANT");
    }

    private static boolean isConsumable(Material type) {
        String n = type.name();
        return n.equals("POTION") || n.equals("MILK_BUCKET") || n.equals("HONEY_BOTTLE")
                || n.equals("CHORUS_FRUIT") || n.equals("DRIED_KELP") || n.equals("GOLDEN_APPLE")
                || n.equals("ENCHANTED_GOLDEN_APPLE") || n.equals("COOKED_BEEF") || n.equals("BREAD")
                || n.equals("APPLE") || n.equals("CARROT") || n.equals("GOLDEN_CARROT")
                || n.equals("BAKED_POTATO") || n.equals("COOKED_PORKCHOP") || n.equals("COOKED_CHICKEN")
                || n.equals("COOKED_MUTTON") || n.equals("COOKED_SALMON") || n.equals("COOKED_COD")
                || n.equals("COOKED_RABBIT") || n.equals("MUSHROOM_STEW") || n.equals("RABBIT_STEW")
                || n.equals("BEETROOT_SOUP") || n.equals("SUSPICIOUS_STEW") || n.equals("PUFFERFISH")
                || n.equals("TROPICAL_FISH") || n.equals("ROTTEN_FLESH") || n.equals("SPIDER_EYE")
                || n.equals("POISONOUS_POTATO") || n.equals("MELON_SLICE") || n.equals("SWEET_BERRIES")
                || n.equals("GLOW_BERRIES") || n.equals("HONEY_BOTTLE")
                || n.equals("PUMPKIN_PIE") || n.equals("COOKIE") || n.equals("CAKE");
    }

    private static boolean isSafeFallBlock(Material type) {
        String n = type.name();
        return n.equals("WATER") || n.equals("COBWEB") || n.equals("HAY_BLOCK")
                || n.equals("HONEY_BLOCK") || n.equals("SLIME_BLOCK") || n.equals("POWDER_SNOW")
                || n.equals("SWEET_BERRY_BUSH") || n.equals("SCAFFOLDING") || n.equals("LADDER")
                || n.equals("VINE") || n.endsWith("_BED")
                || n.equals("TWISTING_VINES") || n.equals("WEEPING_VINES") || n.equals("CAVE_VINES")
                || n.equals("BIG_DRIPLEAF") || n.equals("SMALL_DRIPLEAF");
    }

    private static boolean isSolidForPlayer(Block block) {
        if (block == null || Compat.isPassable(block)) {
            return false;
        }
        String n = block.getType().name();
        return !n.equals("POWDER_SNOW") && !n.equals("COBWEB") && !n.equals("SWEET_BERRY_BUSH")
                && !n.equals("SCAFFOLDING") && !n.equals("SCULK_VEIN");
    }

    private static boolean isAgainstWall(Location location) {
        Block feet = location.getBlock();
        Block head = location.clone().add(0, 1.0, 0).getBlock();
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : dirs) {
            if (isSolidForPlayer(feet.getRelative(d[0], 0, d[1]))
                    || isSolidForPlayer(head.getRelative(d[0], 0, d[1]))) {
                return true;
            }
        }
        return false;
    }
}
