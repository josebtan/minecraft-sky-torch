package com.heledron.sky_torch.utilities

import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.data.BlockData
import org.bukkit.block.TileState


private val savedData = mutableMapOf<Block, BlockData>()

/** World names (prefix match, so "oneblock_world" also covers its nether/end) where changes are permanent. */
var permanentWorlds: List<String> = listOf("oneblock_world")

fun isPermanentWorld(world: org.bukkit.World) = permanentWorlds.any { world.name.startsWith(it) }
fun setBlock(block: Block, data: BlockData) {
    if (isProtected(block)) return
    saveAdjacentBlocks(block)
    block.setBlockData(data, false)
}

fun setBlock(block: Block, data: Material) {
    if (isProtected(block)) return
    saveAdjacentBlocks(block)
    block.setType(data, false)
}

/** Records a block that is about to be changed by something else (vanilla fire, falling blocks) while a strike is active. */
fun trackBlockChange(block: Block) {
    if (savedData.isNotEmpty()) saveBlock(block)
}

fun undoSetBlock() {
    for ((block, data) in savedData) {
        block.setBlockData(data, false)
    }
    savedData.clear()
}

private fun saveAdjacentBlocks(block: Block) {
    saveBlock(block)
    saveBlock(block.getRelative(0, 1, 0))
    saveBlock(block.getRelative(0, -1, 0))
    saveBlock(block.getRelative(1, 0, 0))
    saveBlock(block.getRelative(-1, 0, 0))
    saveBlock(block.getRelative(0, 0, 1))
    saveBlock(block.getRelative(0, 0, -1))
}

// Chests, barrels, furnaces, signs, spawners, etc. are never modified
private fun isProtected(block: Block) = block.getState(false) is TileState

private fun saveBlock(block: Block) {
    if (isPermanentWorld(block.world)) return   // not recorded: nothing will ever be restored there
    if (isProtected(block)) return
    if (block !in savedData) savedData[block] = block.blockData
}