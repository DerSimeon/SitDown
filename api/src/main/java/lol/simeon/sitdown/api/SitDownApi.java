package lol.simeon.sitdown.api;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.jspecify.annotations.Nullable;

/**
 * Entry point for other plugins. Obtain it with {@link #get()} once SitDown is enabled.
 *
 * <p>Every method must be called from the main server thread. Calls through the API skip
 * SitDown's permission and disabled-world checks but still fire the cancellable
 * {@link lol.simeon.sitdown.api.event.PlayerPoseEnterEvent} and
 * {@link lol.simeon.sitdown.api.event.PlayerPoseExitEvent}.
 */
public interface SitDownApi {

    /** @throws IllegalStateException when SitDown is not enabled. */
    static SitDownApi get() {
        RegisteredServiceProvider<SitDownApi> registration =
            Bukkit.getServicesManager().getRegistration(SitDownApi.class);
        if (registration == null) throw new IllegalStateException("SitDown is not enabled");
        return registration.getProvider();
    }

    /** @return the player's current pose, or {@code null} when standing normally. */
    @Nullable SitPose getPose(Player player);

    /**
     * Seat the player on a block, resolved through registered {@link SeatProvider}s and then the
     * config's block rules (rule permissions are not checked).
     *
     * @return false when the block is not a seat, the seat is taken, the player is already in a
     *     pose, or the enter event was cancelled.
     */
    boolean sit(Player player, Block block);

    /**
     * Seat the player at an arbitrary surface location; its yaw is the direction the player faces.
     *
     * @return false when the player is already in a pose or the enter event was cancelled.
     */
    boolean sit(Player player, Location seat);

    /** Lay the player down where they stand. Same failure rules as {@link #sit(Player, Location)}. */
    boolean lay(Player player);

    /** Make the player crawl. Same failure rules as {@link #sit(Player, Location)}. */
    boolean crawl(Player player);

    /**
     * Return the player to a normal standing pose.
     *
     * @return false when the player was not in a pose or the exit event was cancelled.
     */
    boolean standUp(Player player);

    void registerSeatProvider(SeatProvider provider);

    void unregisterSeatProvider(SeatProvider provider);
}
