package com.dreadac.checks.modern;

import com.dreadac.DreadAC;
import com.dreadac.checks.MovementCheck;
import com.dreadac.checks.WorldCheck;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.event.player.PlayerRiptideEvent;

/** Riptide event, which exists on Minecraft 1.13 and newer. Loaded by reflection. */
public final class RiptideListener implements Listener {

    private final MovementCheck movement;
    private final WorldCheck world;

    public RiptideListener(DreadAC plugin, MovementCheck movement, WorldCheck world) {
        this.movement = movement;
        this.world = world;
    }

    @EventHandler
    public void onRiptide(PlayerRiptideEvent event) {
        Player player = ((PlayerEvent) event).getPlayer();
        movement.markRiptide(player);
        world.markRiptide(player);
    }
}
