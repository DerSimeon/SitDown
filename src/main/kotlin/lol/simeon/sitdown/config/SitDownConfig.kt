package lol.simeon.sitdown.config

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import lol.simeon.kocon.Comment

@Serializable
data class SitDownConfig(
    @Comment("Worlds where /sit, /lay, /crawl and click-to-sit are disabled (the API still works).")
    @SerialName("disabled-worlds")
    val disabledWorlds: List<String> = emptyList(),

    val sit: SitSettings = SitSettings(),

    @Comment(
        "Blocks you can sit on. The first rule matching a block wins, so put restrictions first.\n" +
            "block: a block id, a #tag, or * for any, optionally with states:\n" +
            "  minecraft:oak_stairs | #minecraft:stairs[half=bottom] | minecraft:note_block[instrument=banjo,note=5]\n" +
            "height: seat height above the block's bottom; leave out to use the block's collision top\n" +
            "offset: shifts the seat. For stairs x = right and z = forward (rotated with the stair), else world axes\n" +
            "allow: false turns the rule into a restriction (blocks it from being a seat)\n" +
            "permission: extra permission needed to click-sit on it",
    )
    val blocks: List<BlockSeatRule> = defaultBlockRules,

    val furniture: FurnitureSettings = FurnitureSettings(),

    @Comment("MiniMessage formatted; an empty message sends nothing.")
    val messages: Messages = Messages(),
)

@Serializable
data class SitSettings(
    @Comment("Right-click a seat block or furniture to sit (needs sitdown.sit.click).")
    @SerialName("click-to-sit")
    val clickToSit: Boolean = true,

    @Comment("Only click-sit with an empty main hand, so building on stairs and slabs still works.")
    @SerialName("require-empty-hand")
    val requireEmptyHand: Boolean = true,

    @Comment("Only click-sit when the block above the seat is passable.")
    @SerialName("require-headroom")
    val requireHeadroom: Boolean = true,
)

@Serializable
data class Offset(val x: Double = 0.0, val y: Double = 0.0, val z: Double = 0.0)

@Serializable
data class BlockSeatRule(
    val block: String,
    val height: Double? = null,
    val offset: Offset = Offset(),
    val allow: Boolean = true,
    val permission: String? = null,
)

@Serializable
data class FurnitureSettings(
    @Comment(
        "Blocks used as invisible furniture hitboxes. Clicking one with no block rule sits on the\n" +
            "item display inside it, if a furniture rule matches.",
    )
    @SerialName("hitbox-blocks")
    val hitboxBlocks: List<String> = listOf("minecraft:barrier"),

    @Comment(
        "Furniture you can sit on: item displays, item frames, armor stands and interaction entities\n" +
            "(an interaction uses the item display at its position). Every key is optional; set ones must match.\n" +
            "  entities: entity types, e.g. [\"minecraft:item_display\"]   material: the item's id\n" +
            "  custom-model-data: first float of the item's custom_model_data\n" +
            "  custom-model-string: first string of the item's custom_model_data\n" +
            "  item-model: the item's item_model id, e.g. \"myserver:oak_chair\"\n" +
            "  height: seat height above the entity   yaw: added to the entity's yaw\n" +
            "  offset: x = right, z = forward relative to the entity's facing\n" +
            "Example: { material = \"minecraft:paper\", custom-model-data = 1001, height = 0.4 }",
    )
    val rules: List<FurnitureSeatRule> = emptyList(),
)

@Serializable
data class FurnitureSeatRule(
    val entities: List<String> = emptyList(),
    val material: String? = null,
    @SerialName("custom-model-data")
    val customModelData: Float? = null,
    @SerialName("custom-model-string")
    val customModelString: String? = null,
    @SerialName("item-model")
    val itemModel: String? = null,
    val height: Double = 0.5,
    val yaw: Float = 0f,
    val offset: Offset = Offset(),
    val allow: Boolean = true,
    val permission: String? = null,
)

@Serializable
data class Messages(
    @SerialName("players-only") val playersOnly: String = "<red>Only players can do that.",
    @SerialName("disabled-world") val disabledWorld: String = "<red>You can't do that in this world.",
    @SerialName("no-seat") val noSeat: String = "<red>Nothing to sit on here.",
    @SerialName("cannot-sit") val cannotSit: String = "<red>You can't sit here right now.",
    @SerialName("cannot-lay") val cannotLay: String = "<red>You can't lay down here right now.",
    @SerialName("cannot-crawl") val cannotCrawl: String = "<red>You can't crawl right now.",
    val reloaded: String = "<green>SitDown config reloaded.",
    @SerialName("reload-failed") val reloadFailed: String = "<red>Reload failed: <error>",
)

private val defaultBlockRules = listOf(
    // Shift back toward the stair's backrest, like GSit (0.123).
    BlockSeatRule("#minecraft:stairs[half=bottom]", height = 0.5, offset = Offset(z = -0.123)),
    BlockSeatRule("#minecraft:stairs"),
    BlockSeatRule("#minecraft:slabs"),
    BlockSeatRule("#minecraft:wool_carpets"),
    BlockSeatRule("minecraft:moss_carpet"),
    BlockSeatRule("minecraft:pale_moss_carpet"),
)
