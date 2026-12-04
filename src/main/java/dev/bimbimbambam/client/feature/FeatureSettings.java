package dev.bimbimbambam.client.feature;

/**
 * Settings of the visual / HUD / utility modules. Nested under "features" in the config file.
 * Every module starts disabled, except the FPS saver (no visible effect while playing). Plain mutable fields so Gson can bind them;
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
        public boolean model = false;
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

    // ------------------------------------------------------------ performance

    /** Caps the frame rate while the game window is not focused (alt-tabbed, second monitor). */
    public static final class FpsSaverConfig extends ModuleConfig {
        public int unfocusedFps = 15;

        public FpsSaverConfig() { enabled = true; } // no visible downside: on from the start

        @Override
        void sanitize() { unfocusedFps = clamp(unfocusedFps, 5, 120); }
    }

    /** Skips rendering mobs, items, … farther than {@link #distance} blocks. */
    public static final class EntityCullConfig extends ModuleConfig {
        public int distance = 48;
        public boolean keepPlayers = true;

        @Override
        void sanitize() { distance = clamp(distance, 16, 128); }
    }

    /** Skips rendering chests, signs, banners, … farther than {@link #distance} blocks (vanilla: 64). */
    public static final class BlockEntityCullConfig extends ModuleConfig {
        public int distance = 32;

        @Override
        void sanitize() { distance = clamp(distance, 8, 64); }
    }

    /** Keeps only {@link #keep} percent of newly spawned particles. */
    public static final class ParticleConfig extends ModuleConfig {
        public int keep = 50;

        @Override
        void sanitize() { keep = clamp(keep, 0, 100); }
    }

    /**
     * One-click low-end video settings. The player's previous values are kept here while it
     * is on and put back when it is switched off.
     */
    public static final class PresetConfig extends ModuleConfig {
        public String savedPreset;
        public String savedClouds;
        public String savedParticles;
        public Boolean savedShadows;
        public Integer savedBiomeBlend;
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
    public ModuleConfig fullbright = new ModuleConfig();
    public ModuleConfig noHurtCam = new ModuleConfig();
    public LowFireConfig lowFire = new LowFireConfig();
    public ModuleConfig clearWeather = new ModuleConfig();
    public TimeConfig timeChanger = new TimeConfig();

    public ZoomConfig zoom = new ZoomConfig();
    public ModuleConfig autoSprint = new ModuleConfig();
    public ChatConfig chatTimestamps = new ChatConfig();

    public FpsSaverConfig fpsSaver = new FpsSaverConfig();
    public EntityCullConfig entityCulling = new EntityCullConfig();
    public BlockEntityCullConfig blockEntityCulling = new BlockEntityCullConfig();
    public ParticleConfig particles = new ParticleConfig();
    public PresetConfig performancePreset = new PresetConfig();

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
        if (fullbright == null) fullbright = d.fullbright;
        if (noHurtCam == null) noHurtCam = d.noHurtCam;
        if (lowFire == null) lowFire = d.lowFire;
        if (clearWeather == null) clearWeather = d.clearWeather;
        if (timeChanger == null) timeChanger = d.timeChanger;
        if (zoom == null) zoom = d.zoom;
        if (autoSprint == null) autoSprint = d.autoSprint;
        if (chatTimestamps == null) chatTimestamps = d.chatTimestamps;
        if (fpsSaver == null) fpsSaver = d.fpsSaver;
        if (entityCulling == null) entityCulling = d.entityCulling;
        if (blockEntityCulling == null) blockEntityCulling = d.blockEntityCulling;
        if (particles == null) particles = d.particles;
        if (performancePreset == null) performancePreset = d.performancePreset;

        for (ModuleConfig c : new ModuleConfig[] {watermark, arrayList, fps, cps, coords, ping, speed, clock, server,
                keystrokes, armor, potions, targetHud, notifications, crosshair, fullbright, noHurtCam, lowFire,
                clearWeather, timeChanger, zoom, autoSprint, chatTimestamps, fpsSaver, entityCulling,
                blockEntityCulling, particles, performancePreset}) {
            c.sanitize();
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
