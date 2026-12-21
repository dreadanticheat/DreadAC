package com.dreadac.checks.modern;

import com.dreadac.DreadAC;
import com.dreadac.checks.WorldCheck;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;

/** Item pickup event, which exists on Minecraft 1.12 and newer. Loaded by reflection. */
public final class PickupListener implements Listener {

    private final WorldCheck world;

    public PickupListener(DreadAC plugin, WorldCheck world) {
        this.world = world;
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent event) {
        Entity entity = ((EntityEvent) event).getEntity();
        if (entity instanceof Player) {
            world.handlePickup((Player) entity, event.getItem().getItemStack());
        }
    }
}
