package com.dreadac.checks;

import com.dreadac.DreadAC;
import com.dreadac.compat.Compat;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.util.Vector;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Flags players who take far less knockback than the server applied. */
public final class VelocityCheck implements Listener {

    private static final class Pending {
        final double horizontal;
        final long time;

        Pending(double horizontal, long time) {
            this.horizontal = horizontal;
            this.time = time;
        }
    }

    private final DreadAC plugin;
    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();

    public VelocityCheck(DreadAC plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVelocity(PlayerVelocityEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        if (!Checks.isEnabled(plugin, "velocity")
                || player.isFlying() || Compat.isGliding(player) || player.isInsideVehicle()
                || Compat.isSwimming(player)) {
            pending.remove(id);
            return;
        }
        Vector velocity = event.getVelocity();
        double horizontal = Math.hypot(velocity.getX(), velocity.getZ());
        if (horizontal < plugin.getConfig().getDouble("checks.velocity.min-knockback", 0.2)) {
            pending.remove(id);
            return;
        }
        pending.put(id, new Pending(horizontal, System.currentTimeMillis()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        Pending data = pending.remove(player.getUniqueId());
        if (data == null) {
            return;
        }
        Location to = event.getTo();
        if (to == null || System.currentTimeMillis() - data.time > 400L) {
            return;
        }
        if (player.isFlying() || Compat.isGliding(player) || player.isInsideVehicle()
                || Compat.isSwimming(player)) {
            return;
        }

        Location from = event.getFrom();
        double moved = Math.hypot(to.getX() - from.getX(), to.getZ() - from.getZ());
        double expected = data.horizontal * 0.91; // first-tick drag
        if (expected < 0.2) {
            return;
        }
        double ratio = moved / expected;
        double minPercent = plugin.getConfig().getDouble("checks.velocity.min-percent", 0.35);

        // Knockback resistance attribute lowers the knockback a player can take.
        if (CheckSettings.respectAttributes(plugin)) {
            double resistance = CheckSettings.attributeValue(player,
                    "KNOCKBACK_RESISTANCE", "GENERIC_KNOCKBACK_RESISTANCE");
            if (resistance > 0.0) {
                minPercent *= Math.max(0.1, 1.0 - Math.min(1.0, resistance));
            }
        }
        if (ratio >= minPercent) {
            return;
        }
        CheckTrigger.hit(plugin, player, "velocity",
                String.format(Locale.ROOT, "%.0f%% knockback taken (expected %.0f%%+)",
                        ratio * 100.0, minPercent * 100.0));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pending.remove(event.getPlayer().getUniqueId());
    }
}
