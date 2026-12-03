package dev.bimbimbambam.client;

import org.lwjgl.glfw.GLFW;

/**
 * Root of the config file: global settings plus one nested object per module.
 * Plain mutable fields so Gson can bind them; always pass through {@link #sanitize()} after loading.
 */
public final class ModSettings {
    public static final int UNBOUND = GLFW.GLFW_KEY_UNKNOWN; // -1
    public static final int DEFAULT_MENU_KEY = GLFW.GLFW_KEY_P;

    public enum RebindResult { ASSIGNED, SWAPPED, UNBOUND, REJECTED_REQUIRED, REJECTED_INVALID }

    public int menuKey = DEFAULT_MENU_KEY;
    /** Mod text (menu, toasts, HUD, ESP names) in the rounded Jua font instead of the vanilla font. */
    public boolean smoothFont = true;
    /** Menu / toggle sound volume, percent; 0 = off. */
    public int uiVolume = 70;
    /** Menu / HUD colour theme. */
    public UiTheme theme = UiTheme.BLUEBERRY;
    /** CUSTOM theme: the two accent hues (degrees) and light / dark base. */
    public double customHue1 = 250, customHue2 = 330;
    public boolean customLight = false;
    /** Size of the click GUI (1 = full). */
    public double menuScale = 0.85;
    public FlickSettings flick = new FlickSettings();
    public SpearSettings spear = new SpearSettings();
    public LagSettings lag = new LagSettings();
    public BackTrackSettings backtrack = new BackTrackSettings();
    public KnockbackSettings knockback = new KnockbackSettings();
    public AutoMaceSettings automace = new AutoMaceSettings();
    public CritSettings crit = new CritSettings();
    public KeepDistanceSettings keepdist = new KeepDistanceSettings();
    public PearlCatchSettings pearlcatch = new PearlCatchSettings();
    public EspSettings esp = new EspSettings();
    public ViewModelSettings viewmodel = new ViewModelSettings();
    public AnimationSettings animations = new AnimationSettings();
    public PrinterSettings printer = new PrinterSettings();
    public ProxySettings proxy = new ProxySettings();
    public PlayerFreezeSettings playerfreeze = new PlayerFreezeSettings();
    public InventoryTotemSettings invtotem = new InventoryTotemSettings();
    public AuraSettings aura = new AuraSettings();
    public HitSelectSettings hitselect = new HitSelectSettings();
    public NoSlowSettings noslow = new NoSlowSettings();
    public CrystalAuraSettings crystalaura = new CrystalAuraSettings();
    public AnchorMacroSettings anchormacro = new AnchorMacroSettings();
    public SafeAnchorSettings safeanchor = new SafeAnchorSettings();
    public BlinkSettings blink = new BlinkSettings();
    public NoClipSettings noclip = new NoClipSettings();
    public TargetHudSettings targethud = new TargetHudSettings();
    public TargetAuraSettings targetaura = new TargetAuraSettings();
    public ArrayListSettings arraylist = new ArrayListSettings();
    public HitSoundSettings hitsound = new HitSoundSettings();
    public TitleSizeSettings titlesize = new TitleSizeSettings();
    public ScoreboardSettings scoreboard = new ScoreboardSettings();
    public CrosshairSettings crosshair = new CrosshairSettings();
    public KeyStrokesSettings keystrokes = new KeyStrokesSettings();
    public JumpCirclesSettings jumpcircles = new JumpCirclesSettings();

    /**
     * Repairs values from a hand-edited or partially written file. Invalid keys become unbound
     * (required slots fall back to their default), and duplicate keys are resolved in
     * {@link KeySlot} declaration order: the earlier slot keeps the key.
     */
    public ModSettings sanitize() {
        uiVolume = (int) ModuleSettings.snap(uiVolume, 0, 100, 10);
        if (theme == null) theme = UiTheme.BLUEBERRY;
        customHue1 = snap360(customHue1);
        customHue2 = snap360(customHue2);
        menuScale = ModuleSettings.snap(menuScale, 0.6, 1.2, 0.05);
        theme.apply(this);
        if (flick == null) flick = new FlickSettings();
        flick.sanitize();
        if (spear == null) spear = new SpearSettings();
        spear.sanitize();
        if (lag == null) lag = new LagSettings();
        lag.sanitize();
        if (backtrack == null) backtrack = new BackTrackSettings();
        backtrack.sanitize();
        if (knockback == null) knockback = new KnockbackSettings();
        knockback.sanitize();
        if (automace == null) automace = new AutoMaceSettings();
        automace.sanitize();
        if (esp == null) esp = new EspSettings();
        esp.sanitize();
        if (viewmodel == null) viewmodel = new ViewModelSettings();
        viewmodel.sanitize();
        if (animations == null) animations = new AnimationSettings();
        animations.sanitize();
        if (crit == null) crit = new CritSettings();
        crit.sanitize();
        if (keepdist == null) keepdist = new KeepDistanceSettings();
        keepdist.sanitize();
        if (pearlcatch == null) pearlcatch = new PearlCatchSettings();
        pearlcatch.sanitize();
        if (printer == null) printer = new PrinterSettings();
        printer.sanitize();
        if (proxy == null) proxy = new ProxySettings();
        proxy.sanitize();
        if (playerfreeze == null) playerfreeze = new PlayerFreezeSettings();
        playerfreeze.sanitize();
        if (invtotem == null) invtotem = new InventoryTotemSettings();
        invtotem.sanitize();
        if (aura == null) aura = new AuraSettings();
        aura.sanitize();
        if (hitselect == null) hitselect = new HitSelectSettings();
        hitselect.sanitize();
        if (noslow == null) noslow = new NoSlowSettings();
        noslow.sanitize();
        if (crystalaura == null) crystalaura = new CrystalAuraSettings();
        crystalaura.sanitize();
        if (anchormacro == null) anchormacro = new AnchorMacroSettings();
        anchormacro.sanitize();
        if (safeanchor == null) safeanchor = new SafeAnchorSettings();
        safeanchor.sanitize();
        if (blink == null) blink = new BlinkSettings();
        blink.sanitize();
        if (noclip == null) noclip = new NoClipSettings();
        noclip.sanitize();
        if (targethud == null) targethud = new TargetHudSettings();
        targethud.sanitize();
        if (targetaura == null) targetaura = new TargetAuraSettings();
        targetaura.sanitize();
        if (arraylist == null) arraylist = new ArrayListSettings();
        arraylist.sanitize();
        if (hitsound == null) hitsound = new HitSoundSettings();
        hitsound.sanitize();
        if (titlesize == null) titlesize = new TitleSizeSettings();
        titlesize.sanitize();
        if (scoreboard == null) scoreboard = new ScoreboardSettings();
        scoreboard.sanitize();
        if (crosshair == null) crosshair = new CrosshairSettings();
        crosshair.sanitize();
        if (keystrokes == null) keystrokes = new KeyStrokesSettings();
        keystrokes.sanitize();
        if (jumpcircles == null) jumpcircles = new JumpCirclesSettings();
        jumpcircles.sanitize();

        if (!isAssignable(menuKey)) menuKey = DEFAULT_MENU_KEY;
        KeySlot[] slots = KeySlot.values();
        for (int i = 0; i < slots.length; i++) {
            int key = slots[i].get(this);
            if (key == UNBOUND) continue;
            boolean taken = false;
            for (int j = 0; j < i; j++) taken |= slots[j].get(this) == key;
            if (!isAssignable(key) || taken) slots[i].set(this, UNBOUND);
        }
        return this;
    }

    /**
     * Binds {@code key} to {@code target}. If another slot already holds the key, the two swap.
     * A swap that would leave a required slot unbound is refused and nothing changes.
     */
    public RebindResult rebind(KeySlot target, int key) {
        if (!isAssignable(key)) return RebindResult.REJECTED_INVALID;
        int previous = target.get(this);
        if (previous == key) return RebindResult.ASSIGNED;

        for (KeySlot other : KeySlot.values()) {
            if (other == target || other.get(this) != key) continue;
            if (other.required() && previous == UNBOUND) return RebindResult.REJECTED_REQUIRED;
            other.set(this, previous);
            target.set(this, key);
            return RebindResult.SWAPPED;
        }
        target.set(this, key);
        return RebindResult.ASSIGNED;
    }

    public RebindResult unbind(KeySlot target) {
        if (target.required()) return RebindResult.REJECTED_REQUIRED;
        target.set(this, UNBOUND);
        return RebindResult.UNBOUND;
    }

    /**
     * Keyboard keys a binding may use: GLFW codes 32 (space) .. GLFW_KEY_LAST, except Escape,
     * which the settings screens reserve for back/close.
     */
    public static boolean isAssignable(int key) {
        return key >= GLFW.GLFW_KEY_SPACE && key <= GLFW.GLFW_KEY_LAST && key != GLFW.GLFW_KEY_ESCAPE;
    }

    private static double snap360(double v) {
        return Double.isNaN(v) ? 0 : ((Math.round(v) % 360) + 360) % 360;
    }
}
