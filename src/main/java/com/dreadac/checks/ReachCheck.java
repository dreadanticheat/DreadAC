package com.dreadac.checks;

import com.dreadac.DreadAC;
import com.dreadac.compat.Box;
import com.dreadac.compat.Compat;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.util.Vector;

import java.util.Locale;

/** Flags attacks that land farther than the allowed reach distance. */
public final class ReachCheck implements Listener {

    private final DreadAC plugin;

    public ReachCheck(DreadAC plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!Checks.isEnabled(plugin, "reach")) {
            return;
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

        Location eye = attacker.getEyeLocation();
        Box box = Compat.entityBox(victim).clone().expand(0.1, 0.1, 0.1);
        double distance = distanceToBox(eye.toVector(), box);

        // The entity interaction range attribute (and game mode) can widen reach legitimately.
        double maxReach = CheckSettings.entityReach(plugin, attacker,
                plugin.getConfig().getDouble("checks.reach.max-reach", 3.1));
        double pingBuffer = CheckSettings.pingBuffer(plugin, attacker, "checks.reach",
                plugin.getConfig().getDouble("checks.reach.ping-buffer", 0.25),
                plugin.getConfig().getDouble("checks.reach.ping-buffer-max", 0.4));
        double limit = maxReach + pingBuffer;

        if (distance <= limit) {
            return;
        }
        CheckTrigger.hit(plugin, attacker, "reach",
                String.format(Locale.ROOT, "%.2f blocks (limit %.2f)", distance, limit));
    }

    private static double distanceToBox(Vector point, Box box) {
        double x = clamp(point.getX(), box.getMinX(), box.getMaxX());
        double y = clamp(point.getY(), box.getMinY(), box.getMaxY());
        double z = clamp(point.getZ(), box.getMinZ(), box.getMaxZ());
        double dx = point.getX() - x;
        double dy = point.getY() - y;
        double dz = point.getZ() - z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
