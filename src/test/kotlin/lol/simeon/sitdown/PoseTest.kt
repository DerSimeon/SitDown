package lol.simeon.sitdown

import lol.simeon.testify.core.model.BlockPosition
import lol.simeon.testify.junit.Bot
import lol.simeon.testify.junit.TestifyContext
import lol.simeon.testify.junit.TestifyServer
import java.time.Duration
import java.util.UUID
import kotlin.math.floor
import kotlin.test.Test

/**
 * Boots one real Paper server (offline mode, flat world) with the shaded plugin and drives it with
 * protocol bots. Pose state is read back through vanilla `execute ... run say <marker>` probes:
 * a seat is an armor stand the player rides, a laying body is a mannequin.
 */
@TestifyServer(
    acceptEula = true, // https://aka.ms/MinecraftEULA
    version = "1.21.11",
    plugins = ["build/test-plugin/SitDown.jar"],
    runOnce = true,
    serverProperties = [
        "level-type=minecraft:flat",
        """generator-settings={"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],"biome":"minecraft:plains"}""",
        "generate-structures=false",
        "difficulty=peaceful",
        "spawn-protection=0",
    ],
)
class PoseTest {

    @Test
    fun `sit puts the player on a seat and sneaking stands them up`(context: TestifyContext) {
        val bot = context.connectBot("Sitter")
        context.commandUntil(bot, "sit", "Sitter seated", "as Sitter on vehicle if entity @s[type=armor_stand]")

        bot.setSneaking(true)
        context.awaitProbe("Sitter standing, seat removed", "as Sitter at @s unless entity @e[type=armor_stand,distance=..3]")
    }

    @Test
    fun `right-clicking stairs sits on them`(context: TestifyContext) {
        val bot = context.connectBot("Clicker")
        val stair = BlockPosition(floor(bot.location.x).toInt() + 1, floor(bot.location.y).toInt(), floor(bot.location.z).toInt())
        context.console.send("setblock ${stair.x} ${stair.y} ${stair.z} minecraft:oak_stairs")
        context.awaitProbe("stairs placed", "if block ${stair.x} ${stair.y} ${stair.z} minecraft:oak_stairs")

        bot.interactBlock(stair)
        context.awaitProbe("Clicker seated", "as Clicker on vehicle if entity @s[type=armor_stand]")
    }

    @Test
    fun `lay spawns a sleeping body and lay again removes it`(context: TestifyContext) {
        val bot = context.connectBot("Sleeper")
        context.commandUntil(bot, "lay", "Sleeper laying", "as Sleeper at @s if entity @e[type=mannequin,distance=..3]")

        bot.command("lay")
        context.awaitProbe("Sleeper up, body removed", "as Sleeper at @s unless entity @e[type=mannequin,distance=..3]")
    }

    /**
     * Sends [command] until `execute <condition>` holds. Right after joining, the server may not
     * count the bot as on the ground yet and refuses the pose; a refused command changes nothing,
     * so resending it is safe.
     */
    private fun TestifyContext.commandUntil(bot: Bot, command: String, description: String, condition: String) =
        await.until(description, Duration.ofSeconds(20)) {
            bot.command(command)
            probeWithin(condition, Duration.ofSeconds(3))
        }

    /** Waits until `execute <condition>` holds on the server. */
    private fun TestifyContext.awaitProbe(description: String, condition: String) =
        await.until(description, Duration.ofSeconds(15)) { probeWithin(condition, Duration.ofSeconds(1)) }

    private fun TestifyContext.probeWithin(condition: String, timeout: Duration): Boolean {
        val marker = "probe-${UUID.randomUUID()}"
        val deadline = System.nanoTime() + timeout.toNanos()
        while (System.nanoTime() < deadline) {
            console.send("execute $condition run say $marker")
            if (console.awaitLineContaining(marker, Duration.ofMillis(250)) != null) return true
        }
        return false
    }
}
