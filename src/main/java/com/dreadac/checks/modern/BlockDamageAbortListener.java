package com.dreadac.checks.modern;

import com.dreadac.DreadAC;
import com.dreadac.checks.WorldCheck;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDamageAbortEvent;

/** Block damage abort event, which exists on Minecraft 1.11 and newer. Loaded by reflection. */
public final class BlockDamageAbortListener implements Listener {

    private final WorldCheck world;

    public BlockDamageAbortListener(DreadAC plugin, WorldCheck world) {
        this.world = world;
    }

    @EventHandler
    public void onAbort(BlockDamageAbortEvent event) {
        world.handleBlockDamageAbort(event.getPlayer(), event.getBlock());
    }
}
