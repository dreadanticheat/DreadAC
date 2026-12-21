package com.dreadac.checks;

import com.dreadac.DreadAC;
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

/** Flags hits on entities that are far outside the attacker's view direction. */
public final class AimCheck implements Listener {

    private final DreadAC plugin;

    public AimCheck(DreadAC plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!Checks.isEnabled(plugin, "aimbot")) {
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
        if (victim == attacker) {
            return;
        }

        Location eye = attacker.getEyeLocation();
        Location center = victim.getLocation().add(0, Compat.height(victim) / 2.0, 0);
        Vector toTarget = center.toVector().subtract(eye.toVector());
        double distance = toTarget.length();
        if (distance < 1.0) {
            return;
        }

        Vector look = eye.getDirection().normalize();
        double dot = look.dot(toTarget.normalize());
        dot = Math.max(-1.0, Math.min(1.0, dot));
        double angle = Math.toDegrees(Math.acos(dot));

        double maxAngle = plugin.getConfig().getDouble("checks.aimbot.max-angle",
                plugin.getConfig().getDouble("checks.aim.max-angle", 70.0));
        if (angle <= maxAngle) {
            return;
        }
        CheckTrigger.hit(plugin, attacker, "aimbot",
                String.format(Locale.ROOT, "%.1f deg off target (limit %.1f)", angle, maxAngle));
    }
}
