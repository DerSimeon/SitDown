package lol.simeon.sitdown.listeners

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent
import lol.simeon.sitdown.SitDownPlugin
import lol.simeon.sitdown.api.SitPose
import lol.simeon.sitdown.api.event.PlayerPoseExitEvent.Reason
import lol.simeon.sitdown.pose.PoseManager
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockExplodeEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityDismountEvent
import org.bukkit.event.entity.EntityExplodeEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.player.PlayerToggleSneakEvent
import org.bukkit.event.world.EntitiesLoadEvent

/** Everything that ends a pose or keeps one consistent, plus orphan cleanup. */
class PoseGuardListener(private val plugin: SitDownPlugin, private val poses: PoseManager) : Listener {

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    fun onDamage(e: EntityDamageEvent) {
        val player = e.entity as? Player ?: return
        val pose = poses.getPose(player)
        if (pose == SitPose.SIT || pose == SitPose.LAY) poses.standUp(player, Reason.DAMAGE)
    }

    /** Sneaking off the seat. A cancelled exit event keeps them seated. */
    @EventHandler(ignoreCancelled = true)
    fun onDismount(e: EntityDismountEvent) {
        val player = e.entity as? Player ?: return
        if (poses.getPose(player) == null) return
        if (!poses.standUp(player, Reason.SNEAK)) e.isCancelled = true
    }

    @EventHandler(ignoreCancelled = true)
    fun onSneak(e: PlayerToggleSneakEvent) {
        if (e.isSneaking && poses.getPose(e.player) == SitPose.CRAWL) poses.standUp(e.player, Reason.SNEAK)
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    fun onMove(e: PlayerMoveEvent) {
        if (e.hasChangedPosition()) poses.updateCrawl(e.player, e.to)
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    fun onTeleport(e: PlayerTeleportEvent) {
        if (poses.getPose(e.player) == SitPose.CRAWL) {
            plugin.server.scheduler.runTask(plugin, Runnable { poses.respawnCrawlBox(e.player) })
        }
    }

    @EventHandler
    fun onJoin(e: PlayerJoinEvent) = poses.onJoin(e.player)

    @EventHandler
    fun onQuit(e: PlayerQuitEvent) {
        poses.standUp(e.player, Reason.QUIT)
    }

    @EventHandler
    fun onDeath(e: PlayerDeathEvent) {
        poses.standUp(e.player, Reason.DEATH)
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    fun onBlockBreak(e: BlockBreakEvent) = poses.standUpAt(e.block.location)

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    fun onBlockExplode(e: BlockExplodeEvent) = e.blockList().forEach { poses.standUpAt(it.location) }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    fun onEntityExplode(e: EntityExplodeEvent) = e.blockList().forEach { poses.standUpAt(it.location) }

    /** Furniture removed (broken, unloaded, killed by another plugin). */
    @EventHandler
    fun onEntityRemove(e: EntityRemoveFromWorldEvent) = poses.standUpAt(e.entity.uniqueId)

    /** Entities load separately from chunks since 1.17; this is where crash-orphaned carriers show up. */
    @EventHandler
    fun onEntitiesLoad(e: EntitiesLoadEvent) = poses.cleanupOrphans(e.entities)
}
