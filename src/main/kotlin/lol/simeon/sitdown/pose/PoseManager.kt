package lol.simeon.sitdown.pose

import com.destroystokyo.paper.ClientOption
import com.github.retrooper.packetevents.PacketEvents
import com.github.retrooper.packetevents.event.PacketListenerPriority
import io.papermc.paper.datacomponent.item.ResolvableProfile
import lol.simeon.sitdown.SitDownPlugin
import lol.simeon.sitdown.api.SeatProvider
import lol.simeon.sitdown.api.SitDownApi
import lol.simeon.sitdown.api.SitPose
import lol.simeon.sitdown.api.event.PlayerPoseEnterEvent
import lol.simeon.sitdown.api.event.PlayerPoseExitEvent
import lol.simeon.sitdown.api.event.PlayerPoseExitEvent.Reason
import lol.simeon.sitdown.config.Offset
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.type.Stairs
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Entity
import org.bukkit.entity.Interaction
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.ItemFrame
import org.bukkit.entity.Mannequin
import org.bukkit.entity.Player
import org.bukkit.entity.Pose
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.util.Vector
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

/**
 * Owns every active pose and the entities behind them, and is the [SitDownApi] implementation.
 *
 * SIT and LAY mount the player on an invisible, non-persistent [ArmorStand]; LAY also spawns a
 * sleeping [Mannequin] wearing the player's skin and hides the real player. CRAWL fixes the
 * server-side pose to SWIMMING (what others see) and keeps a client-only [CrawlBox] above the
 * crawler's head (what makes their own client crawl).
 *
 * Carrier entities are tagged with [entityKey] so ones a crash left behind get swept on enable
 * and entity load. Everything runs on the main thread, so the maps need no synchronisation.
 */
@Suppress("UnstableApiUsage")
class PoseManager(private val plugin: SitDownPlugin, var rules: SeatRules) : SitDownApi {

    private val entityKey = NamespacedKey(plugin, "seat")
    private val layingKey = NamespacedKey(plugin, "laying")

    /** [occupancy] is the seat block's Location or the furniture's UUID; null for crawling. */
    private class Session(
        val pose: SitPose,
        val returnLocation: Location,
        val occupancy: Any?,
        val seat: ArmorStand? = null,
        val body: Mannequin? = null,
        val bed: SleepingBeds.FakeBed? = null,
    ) {
        var box: CrawlBox? = null

        /** Players currently sent the fake bed. */
        val bedViewers = HashSet<UUID>()
    }

    private val sessions = HashMap<UUID, Session>()
    private val occupied = HashMap<Any, UUID>()
    private val providers = ArrayList<SeatProvider>()

    private val beds = SleepingBeds()

    init {
        PacketEvents.getAPI().eventManager.registerListener(beds, PacketListenerPriority.NORMAL)
        // Resolve now so a lookup problem shows at startup, not on the first /crawl.
        plugin.logger.fine("Entity data slots: flags=${DataSlots.sharedFlags} sleeping=${DataSlots.sleepingPos} " +
            "shulker=${DataSlots.shulkerAttachFace}/${DataSlots.shulkerPeek}")
        Bukkit.getScheduler().runTaskTimer(plugin, Runnable { tickLaying() }, 1L, 1L)
    }

    // --- API ---------------------------------------------------------------------------------

    override fun getPose(player: Player): SitPose? = sessions[player.uniqueId]?.pose

    override fun sit(player: Player, block: Block): Boolean {
        val seat = resolveBlockSeat(player, block, checkPermission = false) ?: return false
        return enter(player, SitPose.SIT, seat, block, null, block.location)
    }

    override fun sit(player: Player, seat: Location): Boolean =
        enter(player, SitPose.SIT, seat, null, null, seat.block.location)

    override fun lay(player: Player): Boolean {
        if (!player.isOnGround) return false
        val here = player.location.apply { pitch = 0f }
        return enter(player, SitPose.LAY, here, groundBlock(player), null, here.block.location)
    }

    override fun crawl(player: Player): Boolean = enter(player, SitPose.CRAWL, null, null, null, null)

    override fun standUp(player: Player): Boolean = standUp(player, Reason.PLUGIN)

    override fun registerSeatProvider(provider: SeatProvider) {
        providers += provider
    }

    override fun unregisterSeatProvider(provider: SeatProvider) {
        providers -= provider
    }

    // --- Player-facing entry points (commands / listeners) --------------------------------

    /** /sit: on the seat block underfoot if a rule matches, else on the ground right here. */
    fun sitOnGround(player: Player, ground: Block): Boolean {
        val rule = rules.blockRule(ground)
        if (rule != null && (!rule.allow || !hasPermission(player, rule.permission))) return false
        val seat = rule?.let { blockSeat(player, ground, it.height, it.offset) }
            ?: player.location.apply { pitch = 0f }
        return enter(player, SitPose.SIT, seat, ground, null, ground.location)
    }

    /** Right-click on a block. False when it is not a seat (so normal interaction proceeds). */
    fun clickSit(player: Player, block: Block): Boolean {
        if (rules.blockRule(block) == null && block.type in rules.hitboxBlocks) {
            val display = displayNear(block.location.add(0.5, 0.5, 0.5), 1.0) ?: return false
            return clickFurniture(player, display)
        }
        val seat = resolveBlockSeat(player, block, checkPermission = true) ?: return false
        if (rules.config.sit.requireHeadroom && !block.getRelative(BlockFace.UP).isPassable) return false
        return enter(player, SitPose.SIT, seat, block, null, block.location)
    }

    /** Right-click on an entity. False when no furniture rule allows sitting on it. */
    fun clickFurniture(player: Player, clicked: Entity): Boolean {
        val (furniture, item) = furnitureItem(clicked) ?: return false
        val rule = rules.furnitureRule(furniture, item) ?: return false
        if (!rule.allow || !hasPermission(player, rule.permission)) return false

        val yaw = furniture.location.yaw + rule.yaw
        val seat = furniture.location.apply {
            this.yaw = yaw
            pitch = 0f
        }.add(0.0, rule.height, 0.0).add(offsetVector(rule.offset, yaw))
        return enter(player, SitPose.SIT, seat, null, furniture, furniture.uniqueId)
    }

    /** The block the player stands on: the one at their feet if it has collision (slab, carpet), else below. */
    fun groundBlock(player: Player): Block {
        val feet = player.location.block
        return if (feet.collisionShape.boundingBoxes.isNotEmpty()) feet else feet.getRelative(BlockFace.DOWN)
    }

    // --- Leaving -----------------------------------------------------------------------------

    /** False when not posing, or a listener cancelled a non-forced exit. */
    fun standUp(player: Player, reason: Reason): Boolean {
        val session = sessions[player.uniqueId] ?: return false
        if (!PlayerPoseExitEvent(player, session.pose, reason).callEvent()) return false

        sessions.remove(player.uniqueId)
        session.occupancy?.let(occupied::remove)
        session.seat?.remove()
        session.body?.let {
            beds.unregister(it.entityId)
            it.remove()
        }
        session.bed?.let { bed -> session.bedViewers.forEach { id -> Bukkit.getPlayer(id)?.let { beds.hide(bed, it) } } }

        when (session.pose) {
            SitPose.LAY -> {
                player.isInvisible = false
                player.persistentDataContainer.remove(layingKey)
                player.trackedBy.forEach { showEquipment(player, it) }
            }
            SitPose.CRAWL -> {
                player.setPose(Pose.STANDING, false)
                session.box?.remove()
            }
            SitPose.SIT -> Unit
        }

        // Return them to where they started (out of the block), keeping their look direction.
        // Damage / death / quit let physics or respawn take over instead.
        val teleport = session.pose != SitPose.CRAWL &&
            reason != Reason.DAMAGE && reason != Reason.DEATH && reason != Reason.QUIT
        if (teleport && player.isOnline) {
            player.teleport(session.returnLocation.clone().apply {
                yaw = player.yaw
                pitch = player.pitch
            })
        }
        return true
    }

    /** Stand up whoever sits on [occupancy] (a block Location or furniture UUID). */
    fun standUpAt(occupancy: Any) {
        val uuid = occupied[occupancy] ?: return
        Bukkit.getPlayer(uuid)?.let { standUp(it, Reason.SEAT_REMOVED) }
    }

    fun shutdown() {
        for (uuid in sessions.keys.toList()) Bukkit.getPlayer(uuid)?.let { standUp(it, Reason.SHUTDOWN) }
        sessions.clear()
        occupied.clear()
        cleanupOrphans()
    }

    // --- Crawl box / lay visibility hooks (called from listeners) -----------------------------

    /** Move the crawler's box to [to] (their new position); a no-op for anyone not crawling. */
    fun updateCrawl(player: Player, to: Location = player.location) {
        sessions[player.uniqueId]?.box?.update(to)
    }

    /** After a teleport the client may have dropped the box (world change): send a fresh one. */
    fun respawnCrawlBox(player: Player) {
        val box = sessions[player.uniqueId]?.box ?: return
        box.remove()
        box.update()
    }

    /**
     * Every tick for each laying player: mirror their equipment onto the mannequin and re-send
     * empty equipment for the real player. Any equipment change, or a viewer coming into range,
     * makes the server send the real items again; re-sending every tick (as GSit does) covers
     * both without tracking which happened.
     * ponytail: one small packet per viewer per laying player per tick; diff first if lay gets popular.
     */
    private fun tickLaying() {
        for ((uuid, session) in sessions) {
            val body = session.body ?: continue
            val player = Bukkit.getPlayer(uuid) ?: continue
            for (slot in BODY_SLOTS) {
                val item = player.equipment.getItem(slot)
                if (body.equipment.getItem(slot) != item) body.equipment.setItem(slot, item)
            }
            session.bed?.let { syncBed(session, it, body) }
            player.trackedBy.forEach { hideEquipment(player, it) }
        }
    }

    /** A crash while laying leaves the player invisible; undo that when they come back. */
    fun onJoin(player: Player) {
        if (player.persistentDataContainer.has(layingKey)) {
            player.isInvisible = false
            player.persistentDataContainer.remove(layingKey)
        }
    }

    fun cleanupOrphans() {
        for (world in Bukkit.getWorlds()) cleanupOrphans(world.entities)
    }

    fun cleanupOrphans(entities: Collection<Entity>) {
        for (entity in entities) {
            if ((entity is ArmorStand || entity is Mannequin) &&
                entity.persistentDataContainer.has(entityKey, PersistentDataType.BYTE)
            ) {
                entity.remove()
            }
        }
    }

    // --- Internals ---------------------------------------------------------------------------

    private fun enter(
        player: Player,
        pose: SitPose,
        seat: Location?,
        block: Block?,
        furniture: Entity?,
        occupancy: Any?,
    ): Boolean {
        if (player.uniqueId in sessions) return false
        if (player.isInsideVehicle || player.passengers.isNotEmpty()) return false
        if (occupancy != null && occupancy in occupied) return false

        val event = PlayerPoseEnterEvent(player, pose, seat, block, furniture)
        if (!event.callEvent()) return false

        val session = if (pose == SitPose.CRAWL) {
            player.setPose(Pose.SWIMMING, true)
            Session(pose, player.location, null)
        } else {
            mount(player, pose, event.seat ?: return false, occupancy) ?: return false
        }

        sessions[player.uniqueId] = session
        occupancy?.let { occupied[it] = player.uniqueId }

        when (pose) {
            SitPose.CRAWL -> session.box = CrawlBox(player).also { it.update() }
            SitPose.LAY -> {
                player.isInvisible = true
                player.persistentDataContainer.set(layingKey, PersistentDataType.BYTE, 1)
                player.trackedBy.forEach { hideEquipment(player, it) }
            }
            SitPose.SIT -> Unit
        }
        return true
    }

    private fun mount(player: Player, pose: SitPose, seat: Location, occupancy: Any?): Session? {
        val stand = spawnSeat(seat.clone().add(0.0, STAND_LIFT, 0.0))
        var bed: SleepingBeds.FakeBed? = null
        val body = if (pose == SitPose.LAY) {
            spawnBody(player, seat.clone().add(0.0, BODY_LIFT, 0.0)) { bed = it }
        } else {
            null
        }
        val returnLocation = player.location
        if (!stand.addPassenger(player)) {
            stand.remove()
            body?.let {
                beds.unregister(it.entityId)
                it.remove()
            }
            return null
        }
        return Session(pose, returnLocation, occupancy, stand, body, bed)
    }

    /** Send the fake bed to whoever newly sees [body]; restore the real block for whoever stopped. */
    private fun syncBed(session: Session, bed: SleepingBeds.FakeBed, body: Mannequin) {
        val viewers = body.trackedBy
        for (viewer in viewers) if (session.bedViewers.add(viewer.uniqueId)) beds.show(bed, viewer)
        val current = viewers.mapTo(HashSet()) { it.uniqueId }
        session.bedViewers.removeIf { id ->
            (id !in current).also { gone -> if (gone) Bukkit.getPlayer(id)?.let { beds.hide(bed, it) } }
        }
    }

    private fun resolveBlockSeat(player: Player, block: Block, checkPermission: Boolean): Location? {
        providers.firstNotNullOfOrNull { it.getSeat(player, block) }?.let { return it }
        val rule = rules.blockRule(block) ?: return null
        if (!rule.allow || (checkPermission && !hasPermission(player, rule.permission))) return null
        return blockSeat(player, block, rule.height, rule.offset)
    }

    /** Stairs face away from their back and rotate the offset with them; everything else faces the player's way. */
    private fun blockSeat(player: Player, block: Block, height: Double?, offset: Offset): Location {
        val top = height ?: block.collisionShape.boundingBoxes.maxOfOrNull { it.maxY } ?: 1.0
        val facing = (block.blockData as? Stairs)?.facing?.oppositeFace
        val yaw = facing?.let { Location(null, 0.0, 0.0, 0.0).setDirection(it.direction).yaw } ?: player.yaw
        return Location(block.world, block.x + 0.5, block.y + top, block.z + 0.5, yaw, 0f)
            .add(offsetVector(offset, facing?.let { yaw }))
    }

    /** With a [yaw], x is to the seat's right and z forward; without one, world axes. */
    private fun offsetVector(offset: Offset, yaw: Float?): Vector {
        if (yaw == null) return Vector(offset.x, offset.y, offset.z)
        val radians = Math.toRadians(yaw.toDouble())
        val forward = Vector(-sin(radians), 0.0, cos(radians))
        val right = Vector(-cos(radians), 0.0, -sin(radians))
        return forward.multiply(offset.z).add(right.multiply(offset.x)).setY(offset.y)
    }

    /** The entity whose item identifies the furniture, plus that item. */
    private fun furnitureItem(entity: Entity): Pair<Entity, ItemStack>? {
        val found = when (entity) {
            is ItemDisplay -> entity to entity.itemStack
            is ItemFrame -> entity to entity.item
            is ArmorStand -> {
                if (entity.persistentDataContainer.has(entityKey)) return null
                val equipment = entity.equipment
                entity to equipment.helmet.takeUnless { it.isEmpty }.let { it ?: equipment.itemInMainHand }
            }
            is Interaction -> displayNear(entity.location, 1.0)?.let { it to it.itemStack }
            else -> null
        }
        return found?.takeUnless { it.second.isEmpty }
    }

    private fun displayNear(location: Location, radius: Double): ItemDisplay? =
        location.world.getNearbyEntitiesByType(ItemDisplay::class.java, location, radius)
            .minByOrNull { it.location.distanceSquared(location) }

    private fun hasPermission(player: Player, permission: String?) =
        permission.isNullOrEmpty() || player.hasPermission(permission)

    private fun hideEquipment(player: Player, viewer: Player) =
        viewer.sendEquipmentChange(player, BODY_SLOTS.associateWith { ItemStack.empty() })

    private fun showEquipment(player: Player, viewer: Player) =
        viewer.sendEquipmentChange(player, BODY_SLOTS.associateWith { player.equipment.getItem(it) })

    private fun spawnSeat(location: Location): ArmorStand =
        location.world.spawn(location, ArmorStand::class.java) { stand ->
            stand.isVisible = false
            stand.isSmall = true
            stand.isMarker = true
            stand.setBasePlate(false)
            stand.setGravity(false)
            stand.isInvulnerable = true
            stand.isCollidable = false
            stand.isSilent = true
            stand.isPersistent = false
            stand.persistentDataContainer.set(entityKey, PersistentDataType.BYTE, 1)
        }

    /** [onBed] gets the body's fake bed; registered before the spawn packets go out, so they carry it. */
    private fun spawnBody(player: Player, location: Location, onBed: (SleepingBeds.FakeBed) -> Unit): Mannequin =
        location.world.spawn(location, Mannequin::class.java) { body ->
            onBed(beds.register(body.entityId, location))
            body.profile = ResolvableProfile.resolvableProfile(player.playerProfile)
            body.setSkinParts(player.getClientOption(ClientOption.SKIN_PARTS))
            body.mainHand = player.mainHand
            body.description = null
            body.isCustomNameVisible = false
            body.isImmovable = true
            body.setGravity(false)
            body.isInvulnerable = true
            body.isCollidable = false
            body.isSilent = true
            body.isPersistent = false
            body.bodyYaw = location.yaw
            body.setPose(Pose.SLEEPING, true)
            for (slot in BODY_SLOTS) body.equipment.setItem(slot, player.equipment.getItem(slot))
            body.persistentDataContainer.set(entityKey, PersistentDataType.BYTE, 1)
        }

    private companion object {
        /**
         * Height of the carrier above the seat surface. A small marker armour stand has no
         * hitbox, so since 1.20.2 its rider attaches at its own position; GSit's tuned value.
         * The knob to turn if seats look too high or low.
         */
        const val STAND_LIFT = 0.025

        /** Height of the sleeping mannequin above the surface (GSit's lay NPC offset). */
        const val BODY_LIFT = 0.1125

        val BODY_SLOTS = listOf(
            EquipmentSlot.HAND, EquipmentSlot.OFF_HAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
        )
    }
}
