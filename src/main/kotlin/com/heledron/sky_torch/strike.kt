package com.heledron.sky_torch

import com.heledron.sky_torch.laser.LaserPlacement
import com.heledron.sky_torch.laser.spawnLaserWithChargeUp
import com.heledron.sky_torch.utilities.runLater
import com.heledron.sky_torch.utilities.undoSetBlock
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.util.Vector

private var latestStrike = 0
private val returnPoints = mutableMapOf<Player, Location>()

/** Fires the laser on a player and restores the terrain after the given seconds. */
fun strike(player: Player, seconds: Int) {
    val ticks = seconds * 20L
    val id = ++latestStrike
    val start = player.location.clone()
    returnPoints.putIfAbsent(player, start)

    // no damage while the strike lasts (fall, fire, suffocation)
    player.addPotionEffect(PotionEffect(PotionEffectType.DAMAGE_RESISTANCE, (ticks + 100).toInt(), 4, true, false, false))

    val direction = start.direction.setY(0.0)
    if (direction.lengthSquared() < 1.0E-6) direction.setX(1.0)
    direction.normalize()

    val hit = start.toVector()
    val origin = hit.clone().add(direction.clone().add(Vector(0, 1, 0)).rotateAroundY(Math.PI / 6).multiply(600))

    spawnLaserWithChargeUp(LaserPlacement(
        world = player.world,
        origin = origin,
        hit = hit.clone(),
        velocityDirection = direction.clone().rotateAroundY(-Math.PI / 12),
        render = start.toVector(),
    ), AppState.options)

    // if another strike starts meanwhile, everything is restored after the last one
    runLater(ticks) { if (id == latestStrike) restoreAll() }
}

private fun restoreAll() {
    for (obj in GameObject.live.toList()) obj.remove()
    undoSetBlock()
    for ((player, location) in returnPoints) {
        if (!player.isOnline || player.isDead) continue
        player.fallDistance = 0f
        player.fireTicks = 0
        player.teleport(location)
    }
    returnPoints.clear()
}
