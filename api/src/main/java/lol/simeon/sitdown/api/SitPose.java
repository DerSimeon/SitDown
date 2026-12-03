package lol.simeon.sitdown.api;

/** The poses SitDown can put a player in. */
public enum SitPose {
    /** Seated on a block, furniture or arbitrary location. */
    SIT,
    /** Lying on the ground, rendered by a sleeping mannequin. */
    LAY,
    /** Crawling (swimming pose on land); the player keeps moving freely. */
    CRAWL
}
