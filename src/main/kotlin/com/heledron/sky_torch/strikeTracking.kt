package com.heledron.sky_torch

import com.heledron.sky_torch.utilities.addEventListener
import com.heledron.sky_torch.utilities.trackBlockChange
import org.bukkit.Material
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBurnEvent
import org.bukkit.event.block.BlockIgniteEvent
import org.bukkit.event.block.BlockSpreadEvent
import org.bukkit.event.entity.EntityChangeBlockEvent

/**
 * Fire started by the laser spreads with normal Minecraft rules and can burn blocks the plugin never touched.
 * While a strike is active, every such change is recorded first so the terrain is restored completely.
 */
fun registerStrikeTracking() {
    addEventListener(object : Listener {
        @EventHandler(priority = EventPriority.LOWEST)
        fun onBurn(event: BlockBurnEvent) = trackBlockChange(event.block)

        @EventHandler(priority = EventPriority.LOWEST)
        fun onIgnite(event: BlockIgniteEvent) = trackBlockChange(event.block)

        @EventHandler(priority = EventPriority.LOWEST)
        fun onSpread(event: BlockSpreadEvent) {
            if (event.newState.type == Material.FIRE || event.newState.type == Material.SOUL_FIRE) trackBlockChange(event.block)
        }

        @EventHandler(priority = EventPriority.LOWEST)
        fun onFalling(event: EntityChangeBlockEvent) = trackBlockChange(event.block)
    })
}
