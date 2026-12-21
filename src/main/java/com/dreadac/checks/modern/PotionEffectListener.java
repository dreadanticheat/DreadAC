package com.dreadac.checks.modern;

import com.dreadac.DreadAC;
import com.dreadac.checks.PlayerCheck;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;

/** Potion effect event, which exists on Minecraft 1.13 and newer. Loaded by reflection. */
public final class PotionEffectListener implements Listener {

    private final PlayerCheck check;

    public PotionEffectListener(DreadAC plugin, PlayerCheck check) {
        this.check = check;
    }

    @EventHandler
    public void onPotionEffect(EntityPotionEffectEvent event) {
        Entity entity = ((EntityEvent) event).getEntity();
        if (!(entity instanceof Player)) {
            return;
        }
        if (event.getAction() == EntityPotionEffectEvent.Action.REMOVED
                || event.getAction() == EntityPotionEffectEvent.Action.CLEARED) {
            return;
        }
        if (event.getNewEffect() == null) {
            return;
        }
        check.handlePotionEffect((Player) entity, event.getNewEffect().getType());
    }
}
