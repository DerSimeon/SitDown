package lol.simeon.sitdown.api.event;

import lol.simeon.sitdown.api.SitPose;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/**
 * Fired before a player leaves a pose. Cancelling keeps them in it, except when
 * {@link Reason#isForced()}: then the cancel is ignored.
 */
public final class PlayerPoseExitEvent extends PlayerEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final SitPose pose;
    private final Reason reason;
    private boolean cancelled;

    public PlayerPoseExitEvent(Player player, SitPose pose, Reason reason) {
        super(player);
        this.pose = pose;
        this.reason = reason;
    }

    public SitPose getPose() {
        return pose;
    }

    public Reason getReason() {
        return reason;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    /** Has no effect when {@link Reason#isForced()}. */
    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel && !reason.isForced();
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    public enum Reason {
        /** Sneaked off the seat, or sneaked while crawling. */
        SNEAK(false),
        /** Ran the pose's command again. */
        COMMAND(false),
        /** Took damage. */
        DAMAGE(false),
        /** Another plugin called {@link lol.simeon.sitdown.api.SitDownApi#standUp}. */
        PLUGIN(false),
        /** The seat block or furniture went away. */
        SEAT_REMOVED(true),
        DEATH(true),
        QUIT(true),
        /** SitDown is disabling. */
        SHUTDOWN(true);

        private final boolean forced;

        Reason(boolean forced) {
            this.forced = forced;
        }

        public boolean isForced() {
            return forced;
        }
    }
}
