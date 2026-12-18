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

/** Launch at impact: upward and backwards (away from the laser), then slow falling brings the target down. */
private const val LAUNCH_UP = 1.6
private const val LAUNCH_BACK = 0.6
/** Damage dealt at impact (2 hearts). The strike never takes the target below MIN_HEALTH (1 heart). */
private const val IMPACT_DAMAGE = 4.0
private const val MIN_HEALTH = 2.0
/** The target burns while airborne; it is put out on landing (or after this many ticks). */
private const val MAX_BURN_TICKS = 400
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

    // slow falling lets the launched target float down without fall damage
    player.addPotionEffect(PotionEffect(PotionEffectType.SLOW_FALLING, (ticks + 100).toInt(), 0, true, false, false))

    val direction = start.direction.setY(0.0)
    if (direction.lengthSquared() < 1.0E-6) direction.setX(1.0)
    direction.normalize()

    runLater(IMPACT_DELAY) { launch(player, direction) }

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

/** The impact hurts the target and throws it into the air, burning until it lands. */
private fun launch(player: Player, direction: Vector) {
    if (!player.isOnline || player.isDead) return

    val safeDamage = (player.health - MIN_HEALTH).coerceIn(0.0, IMPACT_DAMAGE)
    if (safeDamage > 0) player.damage(safeDamage)

    player.fallDistance = 0f
    player.velocity = Vector(-direction.x * LAUNCH_BACK, LAUNCH_UP, -direction.z * LAUNCH_BACK)

    var age = 0
    var task: java.io.Closeable? = null
    task = interval(2, 2) {
        age += 2
        val landed = age > 10 && player.isOnGround
        if (!player.isOnline || player.isDead || landed || age > MAX_BURN_TICKS) {
            if (player.isOnline) player.fireTicks = 0
            task?.close()
            return@interval
        }
        // fire never kills: with low health it stays off
        if (player.health <= MIN_HEALTH + 1.0) player.fireTicks = 0 else player.fireTicks = 60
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
