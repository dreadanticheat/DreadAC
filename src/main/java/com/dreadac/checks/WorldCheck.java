package com.dreadac.checks;

import com.dreadac.DreadAC;
import com.dreadac.compat.Compat;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.inventory.ItemStack;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** World modules: block breaking/placing, dupe, Xray, reach on blocks and timing checks. */
public final class WorldCheck implements Listener {

    private static final Material RESPAWN_ANCHOR = Compat.material("RESPAWN_ANCHOR");

    private static final class State {
        long lastMoveTime;
        double lastMoveDistance;
        double lastHorizontal;
        double lastDy;
        long lastTeleport;
        long lastVelocity;
        long lastDamage;
        long lastRiptide;
        int phaseBlockTicks;
        int ghostTicks;
        long lastPingSample;
        int lastPing = -1;
        long lastPingSpikeTime;
        int lastPingSpikeFrom;
        int lastPingSpikeTo;
        final Deque<Long> pingJitter = new ArrayDeque<>();
        final Deque<Long> breakTimes = new ArrayDeque<>();
        final Deque<Long> placeTimes = new ArrayDeque<>();
        final Deque<Long> dropTimes = new ArrayDeque<>();
        final Deque<Long> dupeCycles = new ArrayDeque<>();
        final Deque<Boolean> breakHistory = new ArrayDeque<>();
        final Deque<Long> upwardPlaces = new ArrayDeque<>();
        long lastDropTime;
        Material lastDropType;
        String damageBlockKey;
        long damageBlockTime;
        Material damageBlockType;
        final Map<String, long[]> recentBreaks = new HashMap<>();
    }

    private final DreadAC plugin;
    private final Map<UUID, State> states = new ConcurrentHashMap<>();

    public WorldCheck(DreadAC plugin) {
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
        state(event.getPlayer()).lastTeleport = System.currentTimeMillis();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVelocity(PlayerVelocityEvent event) {
        state(event.getPlayer()).lastVelocity = System.currentTimeMillis();
    }

    /** Called by RiptideListener on Minecraft 1.13 and newer. */
    public void markRiptide(Player player) {
        state(player).lastRiptide = System.currentTimeMillis();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDamageToPlayer(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player) {
            state((Player) event.getEntity()).lastDamage = System.currentTimeMillis();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockDamage(BlockDamageEvent event) {
        Player player = event.getPlayer();
        State s = state(player);
        long now = System.currentTimeMillis();
        Block block = event.getBlock();
        String key = key(block);
        if (!key.equals(s.damageBlockKey) || now - s.damageBlockTime > 5000L) {
            s.damageBlockKey = key;
            s.damageBlockTime = now;
            s.damageBlockType = block.getType();
        }
    }

    /** Called by BlockDamageAbortListener on Minecraft 1.11 and newer. */
    public void handleBlockDamageAbort(Player player, Block block) {
        State s = state(player);
        if (key(block).equals(s.damageBlockKey)) {
            s.damageBlockKey = null;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        State s = state(player);
        long now = System.currentTimeMillis();
        Block block = event.getBlock();
        Material type = block.getType();
        String key = key(block);

        // Nuker: many blocks in a short burst.
        s.breakTimes.addLast(now);
        while (!s.breakTimes.isEmpty() && now - s.breakTimes.peekFirst() > 40L) {
            s.breakTimes.removeFirst();
        }
        int maxNuker = plugin.getConfig().getInt("checks.nuker.max-per-tick", 3);
        if (s.breakTimes.size() > maxNuker) {
            CheckTrigger.hit(plugin, player, "nuker",
                    "Broke " + s.breakTimes.size() + " blocks in one burst (max " + maxNuker + ")");
        }

        // Xray: too many ores in the recent break history.
        s.breakHistory.addLast(isOre(type));
        int xrayWindow = Math.max(5, plugin.getConfig().getInt("checks.xray.window", 60));
        while (s.breakHistory.size() > xrayWindow) {
            s.breakHistory.removeFirst();
        }
        int minBlocks = plugin.getConfig().getInt("checks.xray.min-blocks", 12);
        double maxRatio = plugin.getConfig().getDouble("checks.xray.max-ratio", 0.5);
        if (s.breakHistory.size() >= minBlocks) {
            int ores = 0;
            for (Boolean ore : s.breakHistory) {
                if (ore) {
                    ores++;
                }
            }
            double ratio = ores / (double) s.breakHistory.size();
            if (ratio > maxRatio) {
                CheckTrigger.hit(plugin, player, "xray",
                        String.format(Locale.ROOT, "%.0f%% of the last %d blocks were ores (max %.0f%%)",
                                ratio * 100.0, s.breakHistory.size(), maxRatio * 100.0));
                s.breakHistory.clear();
            }
        }

        // FastBreak: finished a hard block faster than the configured time.
        if (key.equals(s.damageBlockKey) && type == s.damageBlockType) {
            long elapsed = now - s.damageBlockTime;
            long minMs = plugin.getConfig().getLong("checks.fastbreak.min-break-ms", 100);
            double minHardness = plugin.getConfig().getDouble("checks.fastbreak.min-hardness", 0.5);
            float hardness = hardness(type);
            boolean boosted = CheckSettings.hasEffect(player, Compat.HASTE)
                    || CheckSettings.hasEffect(player, Compat.CONDUIT_POWER)
                    || (CheckSettings.respectAttributes(plugin)
                    && CheckSettings.attributeValue(player, "BLOCK_BREAK_SPEED",
                    "GENERIC_BLOCK_BREAK_SPEED", "PLAYER_BLOCK_BREAK_SPEED") > 1.0);
            if (elapsed < minMs && hardness >= minHardness && !boosted
                    && !hasEfficiency(Compat.mainHand(player))) {
                CheckTrigger.hit(plugin, player, "fastbreak",
                        "Broke " + type.name().toLowerCase(Locale.ROOT) + " in " + elapsed
                                + " ms (min " + minMs + ", hardness " + hardness + ")");
            }
            s.damageBlockKey = null;
        }

        // Remember the broken block for AutoReplace.
        s.recentBreaks.put(key, new long[]{now, type.ordinal()});
        if (s.recentBreaks.size() > 200) {
            s.recentBreaks.entrySet().removeIf(e -> now - e.getValue()[0] > 5000L);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        State s = state(player);
        long now = System.currentTimeMillis();
        Block block = event.getBlockPlaced();
        Location placeLoc = block.getLocation();
        String key = key(block);

        // FastPlace: several blocks in one burst.
        s.placeTimes.addLast(now);
        while (!s.placeTimes.isEmpty() && now - s.placeTimes.peekFirst() > 40L) {
            s.placeTimes.removeFirst();
        }
        int maxFastplace = plugin.getConfig().getInt("checks.fastplace.max-per-tick", 2);
        if (s.placeTimes.size() > maxFastplace) {
            CheckTrigger.hit(plugin, player, "fastplace",
                    "Placed " + s.placeTimes.size() + " blocks in one burst (max " + maxFastplace + ")");
        }

        // AutoReplace: same block and position right after breaking it.
        long[] broken = s.recentBreaks.remove(key);
        long replaceWindow = plugin.getConfig().getLong("checks.autoreplace.window-ms", 100);
        if (broken != null && now - broken[0] <= replaceWindow
                && broken[1] == block.getType().ordinal()) {
            CheckTrigger.hit(plugin, player, "autoreplace",
                    "Replaced broken " + block.getType().name().toLowerCase(Locale.ROOT)
                            + " in " + (now - broken[0]) + " ms");
        }

        // Block reach on placing: vanilla checks reach against the block that was clicked.
        Block against = event.getBlockAgainst();
        double eyeDistance = against == null ? 0.0 : player.getEyeLocation().toVector()
                .distance(against.getLocation().add(0.5, 0.5, 0.5).toVector());
        double baseReach = CheckSettings.blockReach(plugin, player,
                plugin.getConfig().getDouble("checks.block-reach.max-reach", 4.5));
        double placeLimit = baseReach + CheckSettings.pingBuffer(plugin, player, "checks.block-reach",
                plugin.getConfig().getDouble("checks.block-reach.ping-buffer", 0.3),
                plugin.getConfig().getDouble("checks.block-reach.ping-buffer-max", 0.2));
        if (eyeDistance > placeLimit) {
            CheckTrigger.hit(plugin, player, "block-reach",
                    String.format(Locale.ROOT, "Placed block %.2f blocks away (limit %.2f)", eyeDistance, placeLimit));
        }

        // PhaseBlock: placed a full solid block inside the player box.
        if (Compat.blockBox(block).getVolume() > 0.99
                && Compat.entityBox(player).overlaps(Compat.blockBox(block))) {
            CheckTrigger.hit(plugin, player, "phase-block",
                    "Placed " + block.getType().name().toLowerCase(Locale.ROOT) + " inside a player");
        }

        // Scaffold, TowerJump and Tower.
        double playerY = player.getLocation().getY();
        double blockY = block.getY();
        double horizontalToBlock = Math.hypot(placeLoc.getX() + 0.5 - player.getLocation().getX(),
                placeLoc.getZ() + 0.5 - player.getLocation().getZ());
        boolean underFeet = blockY <= playerY - 0.01 && blockY >= playerY - 1.6 && horizontalToBlock <= 1.5;
        if (underFeet && !player.isOnGround()) {
            boolean movingUp = s.lastDy > 0.1 && now - s.lastMoveTime <= 200L;
            double minScaffoldSpeed = plugin.getConfig().getDouble("checks.scaffold.min-speed", 0.1);
            if (movingUp) {
                CheckTrigger.hit(plugin, player, "tower-jump",
                        "Placed a block under the feet while jumping");
            } else if (s.lastHorizontal > minScaffoldSpeed * CheckSettings.speedFactor(plugin, player)) {
                CheckTrigger.hit(plugin, player, "scaffold",
                        String.format(Locale.ROOT, "Placed support under feet while airborne and moving (%.2f)",
                                s.lastHorizontal));
            }
        }
        if (blockY >= playerY - 1.6 && (!player.isOnGround() || player.getVelocity().getY() > 0.0)) {
            s.upwardPlaces.addLast(now);
            while (!s.upwardPlaces.isEmpty() && now - s.upwardPlaces.peekFirst() > 1000L) {
                s.upwardPlaces.removeFirst();
            }
            int maxTower = plugin.getConfig().getInt("checks.tower.max-per-second", 6);
            if (s.upwardPlaces.size() > maxTower) {
                CheckTrigger.hit(plugin, player, "tower",
                        "Placed " + s.upwardPlaces.size() + " upward blocks/s (max " + maxTower + ")");
            }
        }

        // BlinkPlace: placed a block right after a large move jump.
        long blinkWindow = plugin.getConfig().getLong("checks.blink-place.window-ms", 500);
        double maxJump = plugin.getConfig().getDouble("checks.blink-place.max-jump", 4.0);
        if (now - s.lastMoveTime <= blinkWindow && now - s.lastTeleport > 1000L
                && s.lastMoveDistance > maxJump && now - s.lastVelocity > 1200L) {
            CheckTrigger.hit(plugin, player, "blink-place",
                    String.format(Locale.ROOT, "Placed a block %.1f ms after a %.2f-block move",
                            now - s.lastMoveTime, s.lastMoveDistance));
        }

        // BedFakeLag support: ignore normal blocks.
        if (block.getType() == RESPAWN_ANCHOR && player.isOnGround()) {
            // no-op; anchor rate is checked in CombatCheck.
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (Compat.isOffHand(event)) {
            return;
        }
        if (event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK
                || event.getClickedBlock() == null) {
            return;
        }
        Block block = event.getClickedBlock();
        double distance = player.getEyeLocation().toVector()
                .distance(block.getLocation().add(0.5, 0.5, 0.5).toVector());
        double baseReach = CheckSettings.blockReach(plugin, player,
                plugin.getConfig().getDouble("checks.block-interact.max-reach", 4.5));
        double limit = baseReach + CheckSettings.pingBuffer(plugin, player, "checks.block-interact",
                plugin.getConfig().getDouble("checks.block-interact.ping-buffer", 0.3),
                plugin.getConfig().getDouble("checks.block-interact.ping-buffer-max", 0.2));

        if (isContainer(block.getType())) {
            double chestReach = CheckSettings.blockReach(plugin, player,
                    plugin.getConfig().getDouble("checks.chest-stealer.max-reach", 4.5));
            double chestLimit = chestReach + CheckSettings.pingBuffer(plugin, player, "checks.chest-stealer",
                    plugin.getConfig().getDouble("checks.chest-stealer.ping-buffer", 0.3),
                    plugin.getConfig().getDouble("checks.chest-stealer.ping-buffer-max", 0.2));
            if (distance > chestLimit) {
                CheckTrigger.hit(plugin, player, "chest-stealer",
                        String.format(Locale.ROOT, "Opened %s from %.2f blocks (limit %.2f)",
                                block.getType().name().toLowerCase(Locale.ROOT), distance, chestLimit));
            }
        } else if (isInteractable(block.getType()) && distance > limit) {
            CheckTrigger.hit(plugin, player, "block-interact",
                    String.format(Locale.ROOT, "Used %s from %.2f blocks (limit %.2f)",
                            block.getType().name().toLowerCase(Locale.ROOT), distance, limit));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        State s = state(player);
        long now = System.currentTimeMillis();
        s.lastDropTime = now;
        s.lastDropType = event.getItemDrop().getItemStack().getType();
        s.dropTimes.addLast(now);
        while (!s.dropTimes.isEmpty() && now - s.dropTimes.peekFirst() > 1000L) {
            s.dropTimes.removeFirst();
        }
        int maxDrops = plugin.getConfig().getInt("checks.dupe.max-drops-per-second", 10);
        if (s.dropTimes.size() > maxDrops) {
            CheckTrigger.hit(plugin, player, "dupe",
                    "Dropped " + s.dropTimes.size() + " items/s (max " + maxDrops + ")");
        }
    }

    /** Called by PickupListener on Minecraft 1.12 and newer. */
    public void handlePickup(Player player, ItemStack stack) {
        State s = state(player);
        long now = System.currentTimeMillis();
        long window = plugin.getConfig().getLong("checks.dupe.cycle-window-ms", 3000);
        if (stack != null && s.lastDropType != null && now - s.lastDropTime <= window
                && stack.getType() == s.lastDropType) {
            s.dupeCycles.addLast(now);
            while (!s.dupeCycles.isEmpty() && now - s.dupeCycles.peekFirst() > window) {
                s.dupeCycles.removeFirst();
            }
            int maxCycles = plugin.getConfig().getInt("checks.dupe.max-cycles", 6);
            if (s.dupeCycles.size() > maxCycles) {
                CheckTrigger.hit(plugin, player, "dupe",
                        "Dropped and picked up the same item " + s.dupeCycles.size() + " times in "
                                + (window / 1000.0) + "s");
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBedEnter(PlayerBedEnterEvent event) {
        if (!Compat.bedEnterOk(event)) {
            return;
        }
        Player player = event.getPlayer();
        State s = state(player);
        double distance = player.getEyeLocation().distance(event.getBed().getLocation().add(0.5, 0.5, 0.5));
        double maxDistance = plugin.getConfig().getDouble("checks.bed-fakelag.max-distance", 3.0);
        double maxSpeed = plugin.getConfig().getDouble("checks.bed-fakelag.max-speed", 0.3);
        if (distance > maxDistance) {
            CheckTrigger.hit(plugin, player, "bed-fakelag",
                    String.format(Locale.ROOT, "Entered bed from %.2f blocks (max %.2f)", distance, maxDistance));
        } else if (s.lastHorizontal > maxSpeed * CheckSettings.speedFactor(plugin, player)
                && System.currentTimeMillis() - s.lastMoveTime < 200L) {
            CheckTrigger.hit(plugin, player, "bed-fakelag",
                    String.format(Locale.ROOT, "Entered bed while moving at %.2f blocks/tick", s.lastHorizontal));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getDamager();
        State s = state(player);
        long now = System.currentTimeMillis();
        samplePing(player, s, now);
        long window = plugin.getConfig().getLong("checks.lag-switch.window-ms", 3000);
        if (s.lastPingSpikeTime > 0 && now - s.lastPingSpikeTime <= window) {
            CheckTrigger.hit(plugin, player, "lag-switch",
                    "Attacked " + (now - s.lastPingSpikeTime) + " ms after ping changed "
                            + s.lastPingSpikeFrom + " -> " + s.lastPingSpikeTo + " ms");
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
        if (from.getWorld() != null && to.getWorld() != null && !from.getWorld().equals(to.getWorld())) {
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
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        s.lastMoveTime = now;
        s.lastMoveDistance = dist;
        s.lastHorizontal = horizontal;
        s.lastDy = dy;

        boolean teleport = now - s.lastTeleport <= 1000L;
        boolean knocked = now - s.lastVelocity <= 700L || now - s.lastDamage <= 400L;
        boolean gliding = Compat.isGliding(player);
        boolean vehicle = player.isInsideVehicle();
        double speedFactor = CheckSettings.speedFactor(plugin, player);

        samplePing(player, s, now);

        // PhaseBlock: standing inside a solid block (real collision boxes, so slabs are fine).
        Block feet = to.getBlock();
        Block head = to.clone().add(0, 1.0, 0).getBlock();
        boolean inside = CheckSettings.overlapsSolid(player, to);
        if (inside && !teleport && !knocked && !vehicle && !gliding && !player.isFlying()) {
            s.phaseBlockTicks++;
            int minTicks = plugin.getConfig().getInt("checks.phase-block.min-ticks", 2);
            if (s.phaseBlockTicks >= minTicks) {
                CheckTrigger.hit(plugin, player, "phase-block",
                        "Stood inside " + (isSolidForPlayer(feet) ? feet.getType() : head.getType())
                                .name().toLowerCase(Locale.ROOT) + " for " + s.phaseBlockTicks + " moves");
            }
        } else {
            s.phaseBlockTicks = 0;
        }

        // GhostBlock: on ground with no block under the player box.
        Material under = blockAt(to.clone().subtract(0, 0.2, 0));
        boolean supported = hasSupportBelow(to);
        boolean onAir = player.isOnGround() && !supported && under == Material.AIR
                && !vehicle && !gliding && !Compat.isSwimming(player) && !player.isFlying()
                && !CheckSettings.hasEffect(player, Compat.LEVITATION)
                && Math.abs(dy) < 0.05;
        if (onAir && !teleport && !knocked) {
            s.ghostTicks++;
            int minTicks = plugin.getConfig().getInt("checks.ghost-block.min-ticks", 3);
            if (s.ghostTicks >= minTicks) {
                CheckTrigger.hit(plugin, player, "ghost-block",
                        "Stood on air for " + s.ghostTicks + " moves");
            }
        } else {
            s.ghostTicks = 0;
        }

        // NoSlowBlock: soul sand and water movement.
        if (!teleport && !knocked && !vehicle && !gliding) {
            String underName = under.name();
            Material footBlock = blockAt(to);
            if (underName.equals("SOUL_SAND") || underName.equals("SOUL_SOIL")
                    || footBlock.name().equals("SOUL_SAND") || footBlock.name().equals("SOUL_SOIL")) {
                double maxSoul = plugin.getConfig().getDouble("checks.noslow-block.max-soul-speed", 0.16) * speedFactor;
                if (horizontal > maxSoul) {
                    CheckTrigger.hit(plugin, player, "noslow-block",
                            String.format(Locale.ROOT, "Moved %.2f blocks/tick on soul sand (max %.2f)",
                                    horizontal, maxSoul));
                }
            }
            boolean inWater = Compat.isInWater(player) || under == Material.WATER || footBlock == Material.WATER;
            if (inWater && !Compat.isSwimming(player) && now - s.lastRiptide > 1000L
                    && !CheckSettings.hasEffect(player, Compat.DOLPHINS_GRACE)
                    && !CheckSettings.hasEffect(player, Compat.CONDUIT_POWER)) {
                double maxWater = plugin.getConfig().getDouble("checks.noslow-block.max-water-speed", 0.22) * speedFactor;
                if (horizontal > maxWater) {
                    CheckTrigger.hit(plugin, player, "noslow-block",
                            String.format(Locale.ROOT, "Moved %.2f blocks/tick in water (max %.2f)",
                                    horizontal, maxWater));
                }
            }
        }
    }

    private void samplePing(Player player, State s, long now) {
        long sampleMs = plugin.getConfig().getLong("checks.ping-spoof.sample-ms", 250);
        if (s.lastPingSample != 0 && now - s.lastPingSample < sampleMs) {
            return;
        }
        int ping = Compat.ping(player);
        if (s.lastPing >= 0) {
            int diff = Math.abs(ping - s.lastPing);
            long spikeMs = plugin.getConfig().getLong("checks.lag-switch.ping-spike-ms", 300);
            if (diff > spikeMs) {
                s.lastPingSpikeTime = now;
                s.lastPingSpikeFrom = s.lastPing;
                s.lastPingSpikeTo = ping;
            }
            long maxJitter = plugin.getConfig().getLong("checks.ping-spoof.max-jitter-ms", 400);
            if (diff > maxJitter) {
                s.pingJitter.addLast(now);
                long window = plugin.getConfig().getLong("checks.ping-spoof.window-ms", 5000);
                while (!s.pingJitter.isEmpty() && now - s.pingJitter.peekFirst() > window) {
                    s.pingJitter.removeFirst();
                }
                int minChanges = plugin.getConfig().getInt("checks.ping-spoof.min-changes", 2);
                if (s.pingJitter.size() >= minChanges) {
                    CheckTrigger.hit(plugin, player, "ping-spoof",
                            "Ping changed " + diff + " ms in one sample (" + s.lastPing + " -> " + ping + ")");
                }
            }
        }
        s.lastPing = ping;
        s.lastPingSample = now;
    }

    private static boolean hasSupportBelow(Location location) {
        int baseX = (int) Math.floor(location.getX());
        int baseY = (int) Math.floor(location.getY() - 0.2);
        int baseZ = (int) Math.floor(location.getZ());
        for (int ox = -1; ox <= 1; ox++) {
            for (int oz = -1; oz <= 1; oz++) {
                Block block = location.getWorld().getBlockAt(baseX + ox, baseY, baseZ + oz);
                if (!Compat.isPassable(block) && !block.isLiquid()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Material blockAt(Location location) {
        return location.getBlock().getType();
    }

    private static boolean isSolidForPlayer(Block block) {
        if (block == null || Compat.isPassable(block)) {
            return false;
        }
        String n = block.getType().name();
        return !n.equals("POWDER_SNOW") && !n.equals("COBWEB") && !n.equals("SWEET_BERRY_BUSH")
                && !n.equals("SCAFFOLDING") && !n.equals("SCULK_VEIN");
    }

    private static boolean isOre(Material type) {
        String n = type.name();
        return n.endsWith("_ORE") || n.equals("ANCIENT_DEBRIS");
    }

    private static boolean isContainer(Material type) {
        String n = type.name();
        return n.equals("CHEST") || n.equals("TRAPPED_CHEST") || n.equals("ENDER_CHEST")
                || n.equals("BARREL") || n.equals("HOPPER") || n.equals("DISPENSER")
                || n.equals("DROPPER") || n.equals("FURNACE") || n.equals("BLAST_FURNACE")
                || n.equals("SMOKER") || n.equals("BREWING_STAND") || n.endsWith("SHULKER_BOX");
    }

    private static boolean isInteractable(Material type) {
        String n = type.name();
        return n.endsWith("_DOOR") || n.endsWith("_TRAPDOOR") || n.endsWith("_FENCE_GATE")
                || n.endsWith("_BUTTON") || n.endsWith("_PRESSURE_PLATE") || n.endsWith("_BED")
                || n.equals("LEVER") || n.equals("CRAFTING_TABLE") || n.equals("ANVIL")
                || n.equals("CHIPPED_ANVIL") || n.equals("DAMAGED_ANVIL") || n.equals("ENCHANTING_TABLE")
                || n.equals("GRINDSTONE") || n.equals("LOOM") || n.equals("CARTOGRAPHY_TABLE")
                || n.equals("SMITHING_TABLE") || n.equals("STONECUTTER") || n.equals("COMPOSTER")
                || n.equals("LECTERN") || n.equals("JUKEBOX") || n.equals("BEACON")
                || n.equals("BELL") || n.equals("CAKE") || n.equals("RESPAWN_ANCHOR")
                || n.equals("FLOWER_POT") || n.equals("CAMPFIRE") || n.equals("SOUL_CAMPFIRE");
    }

    private static String key(Block block) {
        return block.getWorld().getName() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }

    private static boolean hasEfficiency(org.bukkit.inventory.ItemStack item) {
        if (item == null) {
            return false;
        }
        for (Object key : item.getEnchantments().keySet()) {
            String name = String.valueOf(key).toUpperCase(Locale.ROOT);
            try {
                Object value = key.getClass().getMethod("getName").invoke(key);
                name = name + " " + String.valueOf(value).toUpperCase(Locale.ROOT);
            } catch (Throwable ignored) {
                // Fall back to the key text.
            }
            if (name.contains("EFFICIENCY")) {
                return true;
            }
        }
        return false;
    }

    private static float hardness(Material material) {
        try {
            Method method = Material.class.getMethod("getHardness");
            Object value = method.invoke(material);
            return value instanceof Number ? ((Number) value).floatValue() : -1.0f;
        } catch (Throwable ignored) {
            return -1.0f;
        }
    }
}
