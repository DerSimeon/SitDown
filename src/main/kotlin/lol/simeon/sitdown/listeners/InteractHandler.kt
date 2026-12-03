package lol.simeon.sitdown.listeners

import lol.simeon.sitdown.pose.PoseManager
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.event.Cancellable
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractAtEntityEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot

/** Right-click to sit on seat blocks and furniture. */
class InteractHandler(private val poses: PoseManager) : Listener {

    @EventHandler(ignoreCancelled = true)
    fun onInteract(e: PlayerInteractEvent) {
        if (e.action != Action.RIGHT_CLICK_BLOCK || e.hand != EquipmentSlot.HAND) return
        val block = e.clickedBlock ?: return
        if (!canClickSit(e.player)) return

        if (poses.clickSit(e.player, block)) {
            e.setUseInteractedBlock(Event.Result.DENY)
            e.setUseItemInHand(Event.Result.DENY)
        }
    }

    // Armor stands only fire the "at" variant, other entities the plain one; each has its own handler list.
    @EventHandler(ignoreCancelled = true)
    fun onInteractEntity(e: PlayerInteractEntityEvent) = onEntity(e.player, e.rightClicked, e.hand, e)

    @EventHandler(ignoreCancelled = true)
    fun onInteractAtEntity(e: PlayerInteractAtEntityEvent) = onEntity(e.player, e.rightClicked, e.hand, e)

    private fun onEntity(player: Player, entity: Entity, hand: EquipmentSlot, event: Cancellable) {
        if (hand != EquipmentSlot.HAND || !canClickSit(player)) return
        if (poses.clickFurniture(player, entity)) event.isCancelled = true
    }

    private fun canClickSit(player: Player): Boolean {
        val settings = poses.rules.config.sit
        return settings.clickToSit &&
            !player.isSneaking &&
            (!settings.requireEmptyHand || player.inventory.itemInMainHand.isEmpty) &&
            poses.getPose(player) == null &&
            !poses.rules.isDisabled(player.world) &&
            player.hasPermission("sitdown.sit.click")
    }
}
