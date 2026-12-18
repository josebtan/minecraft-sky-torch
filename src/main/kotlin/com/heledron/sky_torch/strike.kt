package com.heledron.sky_torch

import com.heledron.sky_torch.laser.LaserPlacement
import com.heledron.sky_torch.laser.spawnLaserWithChargeUp
import com.heledron.sky_torch.utilities.interval
import com.heledron.sky_torch.utilities.runLater
import com.heledron.sky_torch.utilities.undoSetBlock
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.util.Vector

/** Damage dealt when the laser lands (2 hearts) and how long the target burns (ticks). */
private const val IMPACT_DAMAGE = 4.0
private const val BURN_TICKS = 100
/** The strike never takes the target below this health (1 heart). */
private const val MIN_HEALTH = 2.0
/** The laser lands this many ticks after the strike command (charge-up). */
private const val IMPACT_DELAY = 45L

private var latestStrike = 0
private val returnPoints = mutableMapOf<Player, Location>()

/** Fires the laser on a player and restores the terrain after the given seconds. */
fun strike(player: Player, seconds: Int) {
    val ticks = seconds * 20L
    val id = ++latestStrike
    val start = player.location.clone()
    returnPoints.putIfAbsent(player, start)

    // slow falling cancels fall damage if the hole swallows the target; fire and the impact do hurt
    player.addPotionEffect(PotionEffect(PotionEffectType.SLOW_FALLING, (ticks + 100).toInt(), 0, true, false, false))

    runLater(IMPACT_DELAY) { hurt(player) }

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

/** Impact damage plus burning, never lethal. */
private fun hurt(player: Player) {
    if (!player.isOnline || player.isDead) return
    val safeDamage = (player.health - MIN_HEALTH).coerceIn(0.0, IMPACT_DAMAGE)
    if (safeDamage > 0) player.damage(safeDamage)
    player.fireTicks = BURN_TICKS

    // keep the fire from killing: put it out when health is low
    var left = BURN_TICKS / 5 + 2
    var guard: java.io.Closeable? = null
    guard = interval(5, 5) {
        left--
        if (!player.isOnline || player.isDead || left <= 0) { guard?.close(); return@interval }
        if (player.health <= MIN_HEALTH + 1.0) player.fireTicks = 0
    }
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
