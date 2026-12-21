package com.dreadac.checks.modern;

import com.dreadac.DreadAC;
import com.dreadac.checks.PlayerCheck;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityEvent;
import org.bukkit.event.entity.EntityResurrectEvent;

/** Totem resurrect event, which exists on Minecraft 1.11 and newer. Loaded by reflection. */
public final class ResurrectListener implements Listener {

    private final PlayerCheck check;

    public ResurrectListener(DreadAC plugin, PlayerCheck check) {
        this.check = check;
    }

    @EventHandler
    public void onResurrect(EntityResurrectEvent event) {
        Entity entity = ((EntityEvent) event).getEntity();
        if (entity instanceof Player && !event.isCancelled()) {
            check.markLegitEffects((Player) entity);
        }
    }
}
