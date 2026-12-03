package lol.simeon.sitdown.pose

import org.bukkit.Bukkit

/**
 * Entity metadata slot numbers for the fake packets, read from the running server. Paper runs
 * Mojang-named since 1.20.5 and 26.x isn't obfuscated, so the accessor fields keep these names
 * even when a version shifts their numbers; nothing needs updating per Minecraft version.
 * A failed lookup logs a warning and falls back to the 1.21.11 to 26.3 values.
 */
internal object DataSlots {
    val sharedFlags = slot("net.minecraft.world.entity.Entity", "DATA_SHARED_FLAGS_ID", 0)
    val sleepingPos = slot("net.minecraft.world.entity.LivingEntity", "SLEEPING_POS_ID", 14)
    val shulkerAttachFace = slot("net.minecraft.world.entity.monster.Shulker", "DATA_ATTACH_FACE_ID", 16)
    val shulkerPeek = slot("net.minecraft.world.entity.monster.Shulker", "DATA_PEEK_ID", 17)

    private fun slot(owner: String, field: String, fallback: Int): Int = runCatching {
        val accessor = Class.forName(owner, true, Bukkit.getServer().javaClass.classLoader)
            .getDeclaredField(field)
            .apply { isAccessible = true }
            .get(null)
        accessor.javaClass.getMethod("id").invoke(accessor) as Int
    }.getOrElse { error ->
        Bukkit.getLogger().warning("[SitDown] Could not read $owner.$field ($error); assuming slot $fallback")
        fallback
    }
}
