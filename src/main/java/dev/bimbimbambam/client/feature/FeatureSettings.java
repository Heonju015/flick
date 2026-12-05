package dev.bimbimbambam.client.feature;

/**
 * Settings of the visual / HUD / utility modules. Nested under "features" in the config file.
 * Every module starts disabled. Plain mutable fields so Gson can bind them;
 * {@link #sanitize()} repairs a hand-edited file.
 */
public final class FeatureSettings {
    /** Base of every module config: the click-GUI toggle. */
    public static class ModuleConfig {
        public boolean enabled = false;

        void sanitize() { }
    }

    /**
     * A movable HUD element. Until it is dragged ({@link #placed} false) it is stacked
     * automatically in the left column ({@code x < 0.5}) or the right column, so default
     * elements never overlap. Once placed, {@code x}/{@code y} are fractions of the free space
     * ({@code screen - element}): 0 hugs the left/top edge, 1 the right/bottom edge, and an
     * element can never be pushed off screen by a resize or a scale change.
     */
    public static class HudConfig extends ModuleConfig {
        public static final int MIN_SCALE = 50, MAX_SCALE = 200;

        public boolean placed = false;
        public float x;
        public float y;
        /** Percent. */
        public int scale = 100;
        public boolean background = true;

        public HudConfig() { }

        HudConfig(float x, float y) {
            this.x = x;
            this.y = y;
        }

        @Override
        void sanitize() {
            x = clamp01(x);
            y = clamp01(y);
            scale = clamp(scale, MIN_SCALE, MAX_SCALE);
        }
    }

    public static final class CoordsConfig extends HudConfig {
        public boolean facing = true;
        /** Also show the matching Overworld / Nether position. */
        public boolean otherDimension = false;

        public CoordsConfig() { super(0f, 0.08f); }
    }

    public static final class KeystrokesConfig extends HudConfig {
        public boolean mouse = true;
        public boolean space = true;

        public KeystrokesConfig() { super(0f, 0.50f); }
    }

    public static final class ArmorConfig extends HudConfig {
        public boolean durability = true;
        public boolean mainHand = true;

        public ArmorConfig() { super(1f, 0.70f); }
    }

    public static final class ClockConfig extends HudConfig {
        public boolean twentyFourHour = true;

        public ClockConfig() { super(0f, 0.38f); }
    }

    public static final class TargetHudConfig extends HudConfig {
        /** Mobs: draw the entity model in the face box (players always show their skin head). */
        public boolean model = true;
        /** Seconds the panel stays after the last hit. */
        public int holdSeconds = 3;

        public TargetHudConfig() {
            super(0.58f, 0.58f);
            placed = true; // next to the crosshair, not in a column
        }

        @Override
        void sanitize() {
            super.sanitize();
            holdSeconds = clamp(holdSeconds, 1, 10);
        }
    }

    public static final class WatermarkConfig extends HudConfig {
        public boolean fps = true;
        public boolean time = true;

        public WatermarkConfig() { super(0f, 0f); }
    }

    public static final class ArrayListConfig extends HudConfig {
        public boolean includeHud = false;

        public ArrayListConfig() { super(1f, 0f); }
    }

    public static final class CrosshairConfig extends ModuleConfig {
        public enum Style implements Labeled {
            CROSS("bimbimbambam.opt.style.cross"),
            PLUS_DOT("bimbimbambam.opt.style.plus_dot"),
            DOT("bimbimbambam.opt.style.dot"),
            CIRCLE("bimbimbambam.opt.style.circle");

            private final String key;

            Style(String key) { this.key = key; }

            @Override
            public String translationKey() { return key; }
        }

        public Style style = Style.CROSS;
        public int size = 5;
        public int gap = 2;
        public int thickness = 1;
        public int color = 0xFFFFFF;
        public boolean outline = true;
        /** Use the theme accent instead of {@link #color} while looking at an entity. */
        public boolean highlightTarget = true;

        @Override
        void sanitize() {
            if (style == null) style = Style.CROSS;
            size = clamp(size, 1, 15);
            gap = clamp(gap, 0, 10);
            thickness = clamp(thickness, 1, 4);
            color &= 0xFFFFFF;
        }
    }

    /** A glowing ring that floats up and down around the entity you last hit. Visual only. */
    public static final class TargetAuraConfig extends ModuleConfig {
        public enum Style implements Labeled {
            RING("bimbimbambam.opt.aura.ring"),
            ORBIT("bimbimbambam.opt.aura.orbit"),
            HALO("bimbimbambam.opt.aura.halo"),
            PULSE("bimbimbambam.opt.aura.pulse"),
            HELIX("bimbimbambam.opt.aura.helix");

            private final String key;

            Style(String key) { this.key = key; }

            @Override
            public String translationKey() { return key; }
        }

        public Style style = Style.RING;
        /** Animation speed, percent. */
        public int speed = 100;
        /** Fading trail behind the ring / orbs. */
        public boolean trail = true;

        @Override
        void sanitize() {
            if (style == null) style = Style.RING;
            speed = clamp(speed, 25, 300);
        }
    }

    /** Extra particles on every hit you land. Client-side only. */
    public static final class HitParticlesConfig extends ModuleConfig {
        public enum Style implements Labeled {
            THEME("bimbimbambam.opt.hit.theme"),
            CRIT("bimbimbambam.opt.hit.crit"),
            MAGIC("bimbimbambam.opt.hit.magic"),
            HEARTS("bimbimbambam.opt.hit.hearts"),
            FLAME("bimbimbambam.opt.hit.flame"),
            SOUL("bimbimbambam.opt.hit.soul"),
            SPARK("bimbimbambam.opt.hit.spark"),
            TOTEM("bimbimbambam.opt.hit.totem"),
            FIREWORK("bimbimbambam.opt.hit.firework"),
            BLOOD("bimbimbambam.opt.hit.blood");

            private final String key;

            Style(String key) { this.key = key; }

            @Override
            public String translationKey() { return key; }
        }

        public Style style = Style.THEME;
        public int amount = 10;
        /** Vanilla crit stars on every hit, on top of the chosen style. */
        public boolean alwaysCrit = false;

        @Override
        void sanitize() {
            if (style == null) style = Style.THEME;
            amount = clamp(amount, 1, 40);
        }
    }

    public static final class LowFireConfig extends ModuleConfig {
        /** Percent of a screen height the fire overlay is pushed down. */
        public int lower = 30;

        @Override
        void sanitize() { lower = clamp(lower, 0, 60); }
    }

    public static final class TimeConfig extends ModuleConfig {
        /** Client-side time of day, in ticks (0 = sunrise, 6000 = noon, 18000 = midnight). */
        public int time = 6000;

        @Override
        void sanitize() { time = clamp(time, 0, 23999); }
    }

    public static final class ZoomConfig extends ModuleConfig {
        public static final int MIN_FACTOR = 2, MAX_FACTOR = 12;

        public int key = org.lwjgl.glfw.GLFW.GLFW_KEY_C;
        public int factor = 4;
        public boolean scroll = true;
        public boolean smoothCamera = true;
        public boolean animate = true;

        @Override
        void sanitize() { factor = clamp(factor, MIN_FACTOR, MAX_FACTOR); }
    }

    public static final class ChatConfig extends ModuleConfig {
        public boolean twentyFourHour = true;
        public boolean seconds = false;
    }

    /** Custom first-person swing motion (see {@link SwingAnimation}). */
    public static final class AnimationConfig extends ModuleConfig {
        public SwingAnimation swing = SwingAnimation.SPIN;

        @Override
        void sanitize() { if (swing == null) swing = SwingAnimation.SPIN; }
    }

    /** First-person item offset / rotation / scale per hand, and the local swing speed. */
    public static final class ViewModelConfig extends ModuleConfig {
        public static final class Hand {
            /** Hundredths of a block. */
            public int offX, offY, offZ;
            /** Degrees about the item's X / Y / Z axes at the hand. */
            public int rotX, rotY, rotZ;
            /** Percent. */
            public int scale = 100;

            void sanitize() {
                offX = clamp(offX, -100, 100);
                offY = clamp(offY, -100, 100);
                offZ = clamp(offZ, -100, 100);
                rotX = clamp(rotX, -180, 180);
                rotY = clamp(rotY, -180, 180);
                rotZ = clamp(rotZ, -180, 180);
                scale = clamp(scale, 50, 200);
            }
        }

        public Hand right = new Hand();
        public Hand left = new Hand();
        /** Which hand the settings sliders edit (not saved). */
        public transient boolean editLeft;

        public Hand editing() {
            return editLeft ? left : right;
        }
        /** Pin the local player's swing to {@link #swingTicks} (vanilla 6; lower is faster). */
        public boolean swing = false;
        public int swingTicks = 6;

        @Override
        void sanitize() {
            if (right == null) right = new Hand();
            if (left == null) left = new Hand();
            right.sanitize();
            left.sanitize();
            swingTicks = clamp(swingTicks, 1, 12);
        }
    }

    /** One of the mod's own sounds when you hit something. Only you hear it. */
    public static final class HitSoundConfig extends ModuleConfig {
        public enum Sound implements Labeled {
            SPARKLE, POP, DING, XYLO, STAR, BUBBLE, COIN, CHU, MOCHI, BOING, BBOK, PONG, DUNG, PUFF, JELLY, GULP,
            PUNCH, SLAP, SMACK, HEAVY, WHOOSH, CRUNCH, PANG, CRACK, RANDOM;

            @Override
            public String translationKey() {
                return "bimbimbambam.gui.hitsound.sound." + name().toLowerCase(java.util.Locale.ROOT);
            }
        }

        public enum Timing implements Labeled {
            /** When the server reports the damage. */
            CONFIRMED,
            /** The moment you click. */
            INSTANT;

            @Override
            public String translationKey() {
                return "bimbimbambam.gui.hitsound.timing." + name().toLowerCase(java.util.Locale.ROOT);
            }
        }

        public Sound sound = Sound.SPARKLE;
        public Timing timing = Timing.CONFIRMED;
        public int volume = 80;
        /** Consecutive hits climb a major scale. */
        public boolean combo = true;
        public boolean playersOnly = false;

        @Override
        void sanitize() {
            if (sound == null) sound = Sound.SPARKLE;
            if (timing == null) timing = Timing.CONFIRMED;
            volume = clamp(volume, 0, 100);
        }
    }

    /** A ring that spreads and fades at your feet each time you jump. */
    public static final class JumpCirclesConfig extends ModuleConfig {
        public enum Color implements Labeled {
            RAINBOW, THEME, WHITE;

            @Override
            public String translationKey() {
                return this == THEME ? "bimbimbambam.gui.jumpcircles.color.accent"
                        : "bimbimbambam.gui.jumpcircles.color." + name().toLowerCase(java.util.Locale.ROOT);
            }
        }

        /** Centimetres (hundredths of a block). */
        public int radius = 100;
        public int lifetimeMs = 800;
        public Color color = Color.RAINBOW;
        public boolean others = false;

        @Override
        void sanitize() {
            radius = clamp(radius, 30, 300);
            lifetimeMs = clamp(lifetimeMs, 200, 3000);
            if (color == null) color = Color.RAINBOW;
        }
    }

    /** Shrinks (or grows) the big title / subtitle servers send. */
    public static final class TitleSizeConfig extends ModuleConfig {
        /** Percent. */
        public int scale = 50;
        /** GUI pixels; negative moves it up. */
        public int offsetY = 0;

        @Override
        void sanitize() {
            scale = clamp(scale, 20, 150);
            offsetY = clamp(offsetY, -120, 120);
        }
    }

    /** Menu click / open / close sounds. */
    public static final class UiSoundsConfig extends ModuleConfig {
        public int volume = 70;

        public UiSoundsConfig() { enabled = true; }

        @Override
        void sanitize() { volume = clamp(volume, 0, 100); }
    }

    /** The vanilla sidebar scoreboard, moved and scaled in the HUD editor. */
    public static final class ScoreboardConfig extends HudConfig {
        public ScoreboardConfig() {
            super(1f, 0.5f);
            placed = true; // where vanilla puts it, not in a column
        }

        @Override
        void sanitize() {
            super.sanitize();
            placed = true;
        }
    }

    public WatermarkConfig watermark = new WatermarkConfig();
    public ArrayListConfig arrayList = new ArrayListConfig();
    public HudConfig fps = new HudConfig(0f, 0.14f);
    public HudConfig cps = new HudConfig(0f, 0.20f);
    public CoordsConfig coords = new CoordsConfig();
    public HudConfig ping = new HudConfig(0f, 0.26f);
    public HudConfig speed = new HudConfig(0f, 0.32f);
    public ClockConfig clock = new ClockConfig();
    public HudConfig server = new HudConfig(0f, 0.44f);
    public KeystrokesConfig keystrokes = new KeystrokesConfig();
    public ArmorConfig armor = new ArmorConfig();
    public HudConfig potions = new HudConfig(1f, 0.50f);
    public TargetHudConfig targetHud = new TargetHudConfig();
    public ModuleConfig notifications = new ModuleConfig();

    public CrosshairConfig crosshair = new CrosshairConfig();
    public TargetAuraConfig targetAura = new TargetAuraConfig();
    public HitParticlesConfig hitParticles = new HitParticlesConfig();
    public ModuleConfig fullbright = new ModuleConfig();
    public ModuleConfig noHurtCam = new ModuleConfig();
    public LowFireConfig lowFire = new LowFireConfig();
    public ModuleConfig clearWeather = new ModuleConfig();
    public TimeConfig timeChanger = new TimeConfig();

    public ZoomConfig zoom = new ZoomConfig();
    public ModuleConfig autoSprint = new ModuleConfig();
    public ChatConfig chatTimestamps = new ChatConfig();
    public AnimationConfig animations = new AnimationConfig();
    public ViewModelConfig viewModel = new ViewModelConfig();
    public HitSoundConfig hitSound = new HitSoundConfig();
    public JumpCirclesConfig jumpCircles = new JumpCirclesConfig();
    public TitleSizeConfig titleSize = new TitleSizeConfig();
    public ScoreboardConfig scoreboard = new ScoreboardConfig();
    public UiSoundsConfig uiSounds = new UiSoundsConfig();


    /**
     * Version of the default module set. A fresh config (0) gets {@link #applyDefaults()}; so does
     * an older config that never had any module on (everything used to start off, so the HUD
     * looked missing). Configs where the player turned things on are left as they are.
     */
    public int defaultsRev = 0;
    static final int DEFAULTS_REV = 1;

    private ModuleConfig[] defaultOn() {
        return new ModuleConfig[] {watermark, arrayList, fps, cps, ping, keystrokes, armor, potions, targetHud,
                notifications, targetAura, hitParticles, zoom};
    }

    void applyDefaults() {
        for (ModuleConfig c : defaultOn()) c.enabled = true;
    }

    public FeatureSettings sanitize() {
        FeatureSettings d = new FeatureSettings();
        if (watermark == null) watermark = d.watermark;
        if (arrayList == null) arrayList = d.arrayList;
        if (fps == null) fps = d.fps;
        if (cps == null) cps = d.cps;
        if (coords == null) coords = d.coords;
        if (ping == null) ping = d.ping;
        if (speed == null) speed = d.speed;
        if (clock == null) clock = d.clock;
        if (server == null) server = d.server;
        if (keystrokes == null) keystrokes = d.keystrokes;
        if (armor == null) armor = d.armor;
        if (potions == null) potions = d.potions;
        if (targetHud == null) targetHud = d.targetHud;
        if (notifications == null) notifications = d.notifications;
        if (crosshair == null) crosshair = d.crosshair;
        if (targetAura == null) targetAura = d.targetAura;
        if (hitParticles == null) hitParticles = d.hitParticles;
        if (fullbright == null) fullbright = d.fullbright;
        if (noHurtCam == null) noHurtCam = d.noHurtCam;
        if (lowFire == null) lowFire = d.lowFire;
        if (clearWeather == null) clearWeather = d.clearWeather;
        if (timeChanger == null) timeChanger = d.timeChanger;
        if (zoom == null) zoom = d.zoom;
        if (autoSprint == null) autoSprint = d.autoSprint;
        if (chatTimestamps == null) chatTimestamps = d.chatTimestamps;
        if (animations == null) animations = d.animations;
        if (viewModel == null) viewModel = d.viewModel;
        if (hitSound == null) hitSound = d.hitSound;
        if (jumpCircles == null) jumpCircles = d.jumpCircles;
        if (titleSize == null) titleSize = d.titleSize;
        if (scoreboard == null) scoreboard = d.scoreboard;
        if (uiSounds == null) uiSounds = d.uiSounds;
        for (ModuleConfig c : new ModuleConfig[] {animations, viewModel, hitSound, jumpCircles, titleSize, scoreboard,
                uiSounds}) {
            c.sanitize();
        }

        for (ModuleConfig c : new ModuleConfig[] {watermark, arrayList, fps, cps, coords, ping, speed, clock, server,
                keystrokes, armor, potions, targetHud, notifications, crosshair, targetAura, hitParticles, fullbright, noHurtCam, lowFire,
                clearWeather, timeChanger, zoom, autoSprint, chatTimestamps}) {
            c.sanitize();
        }
        if (defaultsRev < DEFAULTS_REV) {
            boolean anyOn = false;
            for (ModuleConfig c : new ModuleConfig[] {watermark, arrayList, fps, cps, coords, ping, speed, clock, server,
                    keystrokes, armor, potions, targetHud, notifications, crosshair, targetAura, hitParticles, fullbright,
                    noHurtCam, lowFire, clearWeather, timeChanger, zoom, autoSprint, chatTimestamps}) {
                anyOn |= c.enabled;
            }
            if (!anyOn) applyDefaults();
            defaultsRev = DEFAULTS_REV;
        }
        return this;
    }

    /** Enum values shown in the GUI by translation key. */
    public interface Labeled {
        String translationKey();
    }

    public static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    static float clamp01(float v) {
        return Float.isFinite(v) ? Math.max(0f, Math.min(1f, v)) : 0f;
    }
}
