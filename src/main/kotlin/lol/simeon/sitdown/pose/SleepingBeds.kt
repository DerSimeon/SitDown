package lol.simeon.sitdown.pose

import com.github.retrooper.packetevents.event.PacketListener
import com.github.retrooper.packetevents.event.PacketSendEvent
import com.github.retrooper.packetevents.protocol.entity.data.EntityData
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes
import com.github.retrooper.packetevents.protocol.packettype.PacketType
import com.github.retrooper.packetevents.util.Vector3d
import com.github.retrooper.packetevents.util.Vector3i
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.block.BlockFace
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Bed
import org.bukkit.entity.Player
import java.util.Optional
import java.util.concurrent.ConcurrentHashMap

/**
 * Lays sleeping mannequins down like real sleepers (GSit's trick). A client renders a sleeper
 * from its "sleeping position" metadata plus the bed block there: the bed's facing orients the
 * body and offsets it onto the bed. Mannequins have no bed, so every metadata packet for one gets
 * a sleeping position pointing at the world's bottom block, where each viewer is sent a fake bed.
 * The client also moves a sleeper onto its bed when that metadata arrives, so each one is
 * followed by a teleport back to the body's real spot; otherwise it hangs at the world's bottom
 * until the server's next position resync, seconds later.
 *
 * [onPacketSend] runs on netty threads, hence the concurrent map.
 */
internal class SleepingBeds : PacketListener {

    private class Entry(val bed: Vector3i, val body: Vector3d, val yaw: Float)

    private val beds = ConcurrentHashMap<Int, Entry>()

    /** A body's fake bed: under its column at the world's bottom, facing away from where the body looks. */
    class FakeBed(val location: Location, val data: BlockData)

    fun register(bodyId: Int, body: Location): FakeBed {
        val location = Location(body.world, body.blockX.toDouble(), body.world.minHeight.toDouble(), body.blockZ.toDouble())
        beds[bodyId] = Entry(
            Vector3i(location.blockX, location.blockY, location.blockZ),
            Vector3d(body.x, body.y, body.z),
            body.yaw,
        )
        val data = Material.WHITE_BED.createBlockData { bed ->
            bed as Bed
            bed.facing = cardinal(body.yaw).oppositeFace
            bed.part = Bed.Part.HEAD
        }
        return FakeBed(location, data)
    }

    fun unregister(bodyId: Int) {
        beds.remove(bodyId)
    }

    fun show(bed: FakeBed, viewer: Player) = viewer.sendBlockChange(bed.location, bed.data)

    fun hide(bed: FakeBed, viewer: Player) = viewer.sendBlockChange(bed.location, bed.location.block.blockData)

    override fun onPacketSend(event: PacketSendEvent) {
        if (beds.isEmpty() || event.packetType != PacketType.Play.Server.ENTITY_METADATA) return
        val packet = WrapperPlayServerEntityMetadata(event)
        val entry = beds[packet.entityId] ?: return
        packet.entityMetadata = packet.entityMetadata.filter { it.index != DataSlots.sleepingPos } +
            EntityData(DataSlots.sleepingPos, EntityDataTypes.OPTIONAL_BLOCK_POSITION, Optional.of(entry.bed))
        event.markForReEncode(true)
        val user = event.user
        event.tasksAfterSend.add {
            user.sendPacket(WrapperPlayServerEntityTeleport(packet.entityId, entry.body, entry.yaw, 0f, false))
        }
    }

    private fun cardinal(yaw: Float): BlockFace {
        val y = ((yaw % 360) + 360) % 360
        return when {
            y < 45 || y >= 315 -> BlockFace.SOUTH
            y < 135 -> BlockFace.WEST
            y < 225 -> BlockFace.NORTH
            else -> BlockFace.EAST
        }
    }
}
