package com.dreadac.checks.modern;

import com.dreadac.DreadAC;
import com.dreadac.checks.CombatCheck;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;

/** Off-hand swap event, which exists on Minecraft 1.9 and newer. Loaded by reflection. */
public final class SwapHandsListener implements Listener {

    private final CombatCheck combat;

    public SwapHandsListener(DreadAC plugin, CombatCheck combat) {
        this.combat = combat;
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        // Call through PlayerEvent so the method descriptor is the same on every version.
        combat.handleSwapHands(((PlayerEvent) event).getPlayer(),
                event.getOffHandItem(), event.getMainHandItem());
    }
}
