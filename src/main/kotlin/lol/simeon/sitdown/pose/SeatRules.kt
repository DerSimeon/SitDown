package lol.simeon.sitdown.pose

import io.papermc.paper.datacomponent.DataComponentTypes
import lol.simeon.sitdown.config.BlockSeatRule
import lol.simeon.sitdown.config.FurnitureSeatRule
import lol.simeon.sitdown.config.SitDownConfig
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Registry
import org.bukkit.Tag
import org.bukkit.block.Block
import org.bukkit.entity.Entity
import org.bukkit.entity.EntityType
import org.bukkit.inventory.ItemStack
import java.util.logging.Logger

/**
 * The config's seat rules, parsed once per (re)load. Bad ids are logged and their rule skipped,
 * so one typo never disables every seat.
 */
@Suppress("UnstableApiUsage")
class SeatRules(val config: SitDownConfig, logger: Logger) {

    /** [materials] null = any block; [states] is the `[...]` suffix, checked per block. */
    private class BlockMatcher(val materials: Set<Material>?, val states: String?, val rule: BlockSeatRule) {
        fun matches(block: Block): Boolean {
            if (materials != null && block.type !in materials) return false
            if (states == null) return true
            // createBlockData throws when this material lacks one of the states: then it's no match.
            return runCatching { block.blockData.matches(block.type.createBlockData(states)) }.getOrDefault(false)
        }
    }

    private class FurnitureMatcher(val types: Set<EntityType>, val material: Material?, val rule: FurnitureSeatRule) {
        fun matches(entity: Entity, item: ItemStack): Boolean {
            if (types.isNotEmpty() && entity.type !in types) return false
            if (material != null && item.type != material) return false
            if (rule.customModelData != null || rule.customModelString != null) {
                val data = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA) ?: return false
                if (rule.customModelData != null && data.floats().firstOrNull() != rule.customModelData) return false
                if (rule.customModelString != null && data.strings().firstOrNull() != rule.customModelString) return false
            }
            if (rule.itemModel != null && item.getData(DataComponentTypes.ITEM_MODEL)?.asString() != rule.itemModel) return false
            return true
        }
    }

    private val blocks = config.blocks.mapNotNull { rule ->
        val bracket = rule.block.indexOf('[')
        val id = if (bracket < 0) rule.block else rule.block.substring(0, bracket)
        val states = if (bracket < 0) null else rule.block.substring(bracket)
        val materials = if (id == "*") null else parseBlocks(id) ?: run {
            logger.warning("Skipping seat rule '${rule.block}': unknown block or tag '$id'")
            return@mapNotNull null
        }
        BlockMatcher(materials, states, rule)
    }

    private val furniture = config.furniture.rules.mapNotNull { rule ->
        val types = rule.entities.mapNotNull { id ->
            NamespacedKey.fromString(id.lowercase())?.let(Registry.ENTITY_TYPE::get)
                ?: run { logger.warning("Furniture rule: unknown entity type '$id', ignored"); null }
        }.toSet()
        val material = rule.material?.let {
            Material.matchMaterial(it) ?: run {
                logger.warning("Skipping furniture rule: unknown material '$it'")
                return@mapNotNull null
            }
        }
        FurnitureMatcher(types, material, rule)
    }

    val hitboxBlocks: Set<Material> = config.furniture.hitboxBlocks.flatMap { parseBlocks(it).orEmpty() }.toSet()

    fun blockRule(block: Block): BlockSeatRule? = blocks.firstOrNull { it.matches(block) }?.rule

    fun furnitureRule(entity: Entity, item: ItemStack): FurnitureSeatRule? =
        furniture.firstOrNull { it.matches(entity, item) }?.rule

    fun isDisabled(world: org.bukkit.World): Boolean = world.name in config.disabledWorlds

    private fun parseBlocks(id: String): Set<Material>? {
        if (id.startsWith("#")) {
            val key = NamespacedKey.fromString(id.substring(1).lowercase()) ?: return null
            return Bukkit.getTag(Tag.REGISTRY_BLOCKS, key, Material::class.java)?.values
        }
        return Material.matchMaterial(id)?.takeIf { it.isBlock }?.let(::setOf)
    }
}
