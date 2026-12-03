package lol.simeon.sitdown

import com.github.retrooper.packetevents.PacketEvents
import io.github.retrooper.packetevents.factory.spigot.SpigotPacketEventsBuilder
import lol.simeon.kocon.KoconConfig
import lol.simeon.kocon.KoconOptions
import lol.simeon.kocon.useConfig
import lol.simeon.sitdown.api.SitDownApi
import lol.simeon.sitdown.commands.registerCommands
import lol.simeon.sitdown.config.Messages
import lol.simeon.sitdown.config.SitDownConfig
import lol.simeon.sitdown.listeners.InteractHandler
import lol.simeon.sitdown.listeners.PoseGuardListener
import lol.simeon.sitdown.pose.PoseManager
import lol.simeon.sitdown.pose.SeatRules
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import org.bukkit.command.CommandSender
import org.bukkit.plugin.ServicePriority
import org.bukkit.plugin.java.JavaPlugin
import java.nio.file.Files

class SitDownPlugin : JavaPlugin() {

    private lateinit var configFile: KoconConfig<SitDownConfig>
    lateinit var poses: PoseManager
        private set

    override fun onLoad() {
        PacketEvents.setAPI(SpigotPacketEventsBuilder.build(this))
        PacketEvents.getAPI().settings.checkForUpdates(false)
        PacketEvents.getAPI().load()
    }

    override fun onEnable() {
        PacketEvents.getAPI().init()
        Files.createDirectories(dataPath)
        configFile = useConfig(SitDownConfig.serializer(), KoconOptions().apply { path = dataPath.resolve("config.conf") })

        poses = PoseManager(this, SeatRules(configFile.value, logger))
        // Sweep carriers a previous crash left behind before making new ones.
        poses.cleanupOrphans()
        server.servicesManager.register(SitDownApi::class.java, poses, this, ServicePriority.Normal)

        server.pluginManager.registerEvents(InteractHandler(poses), this)
        server.pluginManager.registerEvents(PoseGuardListener(this, poses), this)
        registerCommands(this)
    }

    override fun onDisable() {
        if (::poses.isInitialized) poses.shutdown()
        PacketEvents.getAPI()?.terminate()
    }

    /** Re-reads config.conf; on failure the previous config stays active and the error is returned. */
    fun reload(): Throwable? = runCatching {
        configFile.reload()
        poses.rules = SeatRules(configFile.value, logger)
    }.exceptionOrNull()

    fun send(to: CommandSender, vararg tags: TagResolver, message: (Messages) -> String) {
        val text = message(poses.rules.config.messages)
        if (text.isNotEmpty()) to.sendMessage(MiniMessage.miniMessage().deserialize(text, *tags))
    }
}
