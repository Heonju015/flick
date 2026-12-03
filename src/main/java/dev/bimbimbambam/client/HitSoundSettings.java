package dev.bimbimbambam.client;

/** Hit Sound: a cute sound of your choice when you hit a player. */
public final class HitSoundSettings extends ModuleSettings {
    public enum Sound { SPARKLE, POP, DING, XYLO, STAR, BUBBLE, COIN, CHU, MOCHI, BOING, BBOK, PONG, DUNG, PUFF, JELLY, GULP,
        PUNCH, SLAP, SMACK, HEAVY, WHOOSH, CRUNCH, PANG, CRACK, RANDOM }
    /** CONFIRMED: when the server reports the damage. INSTANT: the moment you click. */
    public enum Timing { CONFIRMED, INSTANT }

    public Sound sound = Sound.SPARKLE;
    public Timing timing = Timing.CONFIRMED;
    public int volume = 80;
    /** Consecutive hits climb a major scale. */
    public boolean combo = true;
    public boolean playersOnly = true;

    @Override
    protected void sanitize() {
        if (sound == null) sound = Sound.SPARKLE;
        if (timing == null) timing = Timing.CONFIRMED;
        volume = (int) snap(volume, 0, 100, 5);
    }
}
