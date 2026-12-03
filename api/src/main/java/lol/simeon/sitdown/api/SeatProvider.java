package lol.simeon.sitdown.api;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;

/**
 * Lets another plugin turn blocks into seats. Providers are asked in registration order before
 * SitDown's own config rules, both for right-clicks and {@link SitDownApi#sit(Player, Block)}.
 */
@FunctionalInterface
public interface SeatProvider {

    /**
     * @return the seat surface (where the player's bottom rests; its yaw is the direction the
     *     player faces), or {@code null} to let the next provider / the config decide.
     */
    @Nullable Location getSeat(Player player, Block block);
}
