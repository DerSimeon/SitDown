package lol.simeon.sitdown.api.event;

import lol.simeon.sitdown.api.SitPose;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jspecify.annotations.Nullable;

/** Fired before a player sits, lays or starts crawling. Cancel to prevent it. */
public final class PlayerPoseEnterEvent extends PlayerEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final SitPose pose;
    private final @Nullable Block block;
    private final @Nullable Entity furniture;
    private @Nullable Location seat;
    private boolean cancelled;

    public PlayerPoseEnterEvent(
        Player player, SitPose pose, @Nullable Location seat, @Nullable Block block, @Nullable Entity furniture
    ) {
        super(player);
        this.pose = pose;
        this.seat = seat == null ? null : seat.clone();
        this.block = block;
        this.furniture = furniture;
    }

    public SitPose getPose() {
        return pose;
    }

    /**
     * Where the player's bottom will rest; its yaw is the direction they face. Returns a copy, so
     * use {@link #setSeat(Location)} to move it. {@code null} for {@link SitPose#CRAWL}.
     */
    public @Nullable Location getSeat() {
        return seat == null ? null : seat.clone();
    }

    /** Move the seat. Ignored for {@link SitPose#CRAWL}, which has no seat. */
    public void setSeat(Location seat) {
        if (pose != SitPose.CRAWL) this.seat = seat.clone();
    }

    /** The block being sat or laid on, if any. */
    public @Nullable Block getBlock() {
        return block;
    }

    /** The furniture entity being sat on, if any. */
    public @Nullable Entity getFurniture() {
        return furniture;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
