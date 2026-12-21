package com.heledron.sky_torch

import com.heledron.sky_torch.laser.LaserPlacement
import com.heledron.sky_torch.laser.spawnLaserWithChargeUp
import com.heledron.sky_torch.utilities.interval
import com.heledron.sky_torch.utilities.isPermanentWorld
import com.heledron.sky_torch.utilities.runLater
import com.heledron.sky_torch.utilities.undoSetBlock
import org.bukkit.Location
import org.bukkit.entity.AbstractVillager
import org.bukkit.entity.Mob
import org.bukkit.entity.Player
import org.bukkit.entity.Tameable
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.util.Vector

/** Launch at impact: upward and backwards (away from the laser). */
private const val LAUNCH_UP = 1.6
private const val LAUNCH_BACK = 0.6
/** Damage dealt to the target at impact (5 hearts). It can kill. */
private const val IMPACT_DAMAGE = 10.0
/** The target is set on fire once and burns like in vanilla (water or time puts it out; landing does not). */
private const val BURN_TICKS = 160
/** Mobs within this radius of the target are damaged, pushed away and set on fire at impact. */
private const val MOB_RADIUS = 8.0
/** Each extra command on the same target while its strike is active (gift combos) widens the radius instead of firing another laser. */
private const val MOB_RADIUS_STEP = 3.0
private const val MOB_RADIUS_MAX = 40.0
private const val MOB_DAMAGE = 12.0
private const val MOB_PUSH = 1.4
private const val MOB_PUSH_UP = 0.6
private const val MOB_BURN_TICKS = 120
/** The laser lands this many ticks after the strike command (charge-up). */
private const val IMPACT_DELAY = 45L

private var latestStrike = 0
private val returnPoints = mutableMapOf<Player, Location>()

class StrikeState(val player: Player) {
    var level = 1
    var radius = MOB_RADIUS
    var impacted = false
    val hit = mutableSetOf<java.util.UUID>()   // mobs already hit by this strike
}
private val active = mutableMapOf<Player, StrikeState>()

/** Fires the laser on a player and restores the terrain after the given seconds. */
fun strike(player: Player, seconds: Int): StrikeState? {
    if (!player.isOnline || player.isDead) return null
    val ticks = seconds * 20L
    val id = ++latestStrike

    // Already striking this player (gift combo): no new laser, the damage radius grows instead
    val running = active[player]
    if (running != null) {
        running.level++
        running.radius = (MOB_RADIUS + (running.level - 1) * MOB_RADIUS_STEP).coerceAtMost(MOB_RADIUS_MAX)
        if (running.impacted) hurtMobsAround(player.location, running)
        runLater(ticks) { if (id == latestStrike) restoreAll() }
        return running
    }
    val state = StrikeState(player)
    active[player] = state
    val start = player.location.clone()
    if (!isPermanentWorld(player.world)) returnPoints.putIfAbsent(player, start)

    val direction = start.direction.setY(0.0)
    if (direction.lengthSquared() < 1.0E-6) direction.setX(1.0)
    direction.normalize()

    runLater(IMPACT_DELAY) { launch(player, direction, state) }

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
    return state
}

/** The impact hurts the target and throws it into the air, burning until it lands. */
private fun launch(player: Player, direction: Vector, state: StrikeState) {
    if (!player.isOnline || player.isDead) return

    state.impacted = true
    player.damage(IMPACT_DAMAGE)
    hurtMobsAround(player.location, state)
    if (player.isDead) return

    player.fallDistance = 0f
    player.velocity = Vector(-direction.x * LAUNCH_BACK, LAUNCH_UP, -direction.z * LAUNCH_BACK)
    player.fireTicks = BURN_TICKS
}

/** Damages, pushes away and ignites the mobs around the impact point. Spares NPCs, pets and villagers. */
private fun hurtMobsAround(center: Location, state: StrikeState) {
    val r = state.radius
    for (entity in center.world.getNearbyEntities(center, r, r, r)) {
        if (entity !is Mob || entity.isDead) continue
        if (entity.location.distanceSquared(center) > r * r) continue
        if (!state.hit.add(entity.uniqueId)) continue                 // already hit by this strike
        if (entity.hasMetadata("NPC")) continue                       // Citizens NPCs (Quake bots, etc.)
        if (entity is Tameable && entity.isTamed) continue           // pets
        if (entity is AbstractVillager) continue                       // villagers and traders

        entity.damage(MOB_DAMAGE)
        if (entity.isDead) continue
        entity.fireTicks = MOB_BURN_TICKS
        val away = entity.location.toVector().subtract(center.toVector()).setY(0.0)
        if (away.lengthSquared() < 1.0E-4) away.setX(1.0)
        away.normalize().multiply(MOB_PUSH).setY(MOB_PUSH_UP)
        entity.velocity = away
    }
}

private fun restoreAll() {
    active.clear()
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
