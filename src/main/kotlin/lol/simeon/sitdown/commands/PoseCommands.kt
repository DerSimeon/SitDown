package lol.simeon.sitdown.commands

import lol.simeon.polyglot.annotation.Command
import lol.simeon.polyglot.annotation.Default
import lol.simeon.polyglot.annotation.Permission
import lol.simeon.polyglot.paper.PaperSender
import lol.simeon.polyglot.paper.modern.ModernPaperPlatform
import lol.simeon.sitdown.SitDownPlugin
import lol.simeon.sitdown.api.event.PlayerPoseExitEvent.Reason
import lol.simeon.sitdown.config.Messages
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.entity.Player

// Polyglot discovers these through kotlin-reflect.

fun registerCommands(plugin: SitDownPlugin) {
    val manager = ModernPaperPlatform.createManager(plugin)
    manager.register(SitCommand(plugin))
    manager.register(LayCommand(plugin))
    manager.register(CrawlCommand(plugin))
    manager.register(SitDownCommand(plugin))
    manager.install()
}

/** Shared toggle: stands a posing player up, otherwise runs [action] and reports [failure]. */
private fun SitDownPlugin.togglePose(sender: PaperSender, failure: (Messages) -> String, action: (Player) -> Boolean) {
    val player = sender.player ?: return send(sender.bukkitSender) { it.playersOnly }
    if (poses.getPose(player) != null) {
        poses.standUp(player, Reason.COMMAND)
        return
    }
    if (poses.rules.isDisabled(player.world)) return send(player) { it.disabledWorld }
    if (!action(player)) send(player, message = failure)
}

@Command("sit", description = "Sit down where you stand, or stand back up.")
@Permission("sitdown.sit")
class SitCommand(private val plugin: SitDownPlugin) {
    @Default
    fun execute(sender: PaperSender) = plugin.togglePose(sender, { it.cannotSit }) { player ->
        if (!player.isOnGround) {
            plugin.send(player) { it.noSeat }
            return@togglePose true
        }
        plugin.poses.sitOnGround(player, plugin.poses.groundBlock(player))
    }
}

@Command("lay", description = "Lay down where you stand, or get back up.")
@Permission("sitdown.lay")
class LayCommand(private val plugin: SitDownPlugin) {
    @Default
    fun execute(sender: PaperSender) = plugin.togglePose(sender, { it.cannotLay }, plugin.poses::lay)
}

@Command("crawl", description = "Start or stop crawling.")
@Permission("sitdown.crawl")
class CrawlCommand(private val plugin: SitDownPlugin) {
    @Default
    fun execute(sender: PaperSender) = plugin.togglePose(sender, { it.cannotCrawl }, plugin.poses::crawl)
}

@Command("sitdown", description = "SitDown administration.")
@Permission("sitdown.reload")
class SitDownCommand(private val plugin: SitDownPlugin) {
    @Command("reload", description = "Reload config.conf.")
    @Permission("sitdown.reload")
    fun reload(sender: PaperSender) {
        val error = plugin.reload()
        if (error == null) {
            plugin.send(sender.bukkitSender) { it.reloaded }
        } else {
            plugin.send(sender.bukkitSender, Placeholder.unparsed("error", error.message.orEmpty())) { it.reloadFailed }
        }
    }
}
