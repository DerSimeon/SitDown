package lol.simeon.sitdown.pose

import com.github.retrooper.packetevents.PacketEvents
import com.github.retrooper.packetevents.protocol.entity.data.EntityData
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes
import com.github.retrooper.packetevents.protocol.world.BlockFace
import com.github.retrooper.packetevents.util.Vector3d
import com.github.retrooper.packetevents.wrapper.PacketWrapper
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity
import org.bukkit.Location
import org.bukkit.entity.Player
import java.util.Optional
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * An invisible Shulker that only the crawler's client knows about, held just above their head so
 * their client can't stand up and crawls instead (GSit's technique).
 *
 * The client snaps Shulkers to whole block positions, so the box hangs from the block above
 * (attached UP) and its peek lowers its bottom edge to a fractional height. That keeps the gap
 * at 0.6..1.0 blocks whatever the floor height (slabs, paths, carpet); a fake block can't, since
 * it's always a full block.
 */
internal class CrawlBox(private val player: Player) {

    private val id = ids.getAndDecrement()
    private var spawned = false
    private var lastX = 0.0
    private var lastY = 0
    private var lastZ = 0.0
    private var lastPeek = -1

    /** Re-place the box for the player's current position; sends nothing when nothing changed. */
    fun update(location: Location = player.location) {
        val floorY = floor(location.y)
        val fraction = location.y - floorY
        // Low floors (full blocks, carpet): box bottom one block above the floor block, gap 1 - fraction.
        // High floors (slab, path, stair): box one higher, lowered by peek so the gap is exactly 1.0.
        val high = fraction >= 0.4
        val boxY = floorY.toInt() + if (high) 2 else 1
        val peek = if (high) ((1.0 - fraction) * 100).roundToInt().coerceIn(0, 100) else 0
        val x = floor(location.x) + 0.5
        val z = floor(location.z) + 0.5

        if (!spawned) {
            send(
                WrapperPlayServerSpawnEntity(
                    id, Optional.of(UUID.randomUUID()), EntityTypes.SHULKER,
                    Vector3d(x, boxY.toDouble(), z), 0f, 0f, 0f, 0, Optional.empty(),
                ),
            )
            send(
                WrapperPlayServerEntityMetadata(
                    id,
                    listOf(
                        EntityData(DataSlots.sharedFlags, EntityDataTypes.BYTE, INVISIBLE),
                        EntityData(DataSlots.shulkerAttachFace, EntityDataTypes.BLOCK_FACE, BlockFace.UP),
                        EntityData(DataSlots.shulkerPeek, EntityDataTypes.BYTE, peek.toByte()),
                    ),
                ),
            )
            spawned = true
        } else {
            if (x != lastX || boxY != lastY || z != lastZ) {
                send(WrapperPlayServerEntityTeleport(id, Vector3d(x, boxY.toDouble(), z), 0f, 0f, false))
            }
            if (peek != lastPeek) {
                send(WrapperPlayServerEntityMetadata(id, listOf(EntityData(DataSlots.shulkerPeek, EntityDataTypes.BYTE, peek.toByte()))))
            }
        }
        lastX = x
        lastY = boxY
        lastZ = z
        lastPeek = peek
    }

    fun remove() {
        if (!spawned) return
        spawned = false
        if (player.isOnline) send(WrapperPlayServerDestroyEntities(id))
    }

    private fun send(packet: PacketWrapper<*>) = PacketEvents.getAPI().playerManager.sendPacket(player, packet)

    private companion object {
        /**
         * Client-only entity ids, counted down from the top so they never meet the server's ids,
         * which count up from 0. (Paper 26.2 removed UnsafeValues.nextEntityId.)
         */
        val ids = AtomicInteger(Int.MAX_VALUE)

        /** Shared-flags bit for "invisible". */
        const val INVISIBLE: Byte = 0x20
    }
}
