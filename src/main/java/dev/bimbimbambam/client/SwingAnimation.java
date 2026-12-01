package dev.bimbimbambam.client;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

/**
 * First-person swing motion styles for the Animations module. Each style replaces vanilla's
 * {@code HeldItemRenderer.applySwingOffset} (the rotation part of the swing; vanilla's small
 * translation bob is applied before it and stays).
 *
 * <p>Every style is the identity at swingProgress 0, so the resting item sits exactly where vanilla
 * puts it; only the motion differs. Names after VANILLA..WRIST follow the styles common to PvP clients;
 * they are this mod's own takes, tuned by eye, not copies of any client's exact curves.
 */
public enum SwingAnimation {
    /** Vanilla swing; the module leaves the render untouched. */
    VANILLA("vanilla"),
    /** Weapon rolls a full 360 degrees over the swing. */
    SPIN("spin"),
    /** Forward thrust in and back. */
    STAB("stab"),
    /** Exaggerated vanilla arc. */
    SLASH("slash"),
    /** Wrist snap: the handle end stays put and only the blade tip flicks a little. */
    WRIST("wrist"),
    /** Vanilla's arc on a symmetric ease instead of the fast start. */
    SMOOTH("smooth"),
    /** Old-version feel: wider roll, slight lift. */
    OLD("old"),
    /** Straight chop downward. */
    DOWN("down"),
    /** Pushes forward and down, then back. */
    PUSH("push"),
    /** Slides sideways toward the screen centre. */
    SLIDE("slide"),
    /** Flat horizontal sweep across the screen. */
    SWIPE("swipe"),
    /** Small, short tap. */
    TAP("tap"),
    /** Arc with a heavy roll. */
    SWANK("swank"),
    /** Arc with a wide yaw. */
    SWANG("swang"),
    /** Chop with the roll turned outward. */
    SWONK("swonk"),
    /** Lifted, inward-turning chop. */
    EXHIBITION("exhibition"),
    /** Low, rolled chop. */
    SIGMA("sigma"),
    /** Wide rolled arc held at an angle. */
    AVATAR("avatar"),
    /** Chop with a wobble. */
    JELLO("jello"),
    /** Item grows toward the camera and back. */
    ZOOM("zoom"),
    /** Arc swung upward instead of down. */
    REVERSE("reverse"),
    /** Full forward flip. */
    FLIP("flip");

    private static final float PI = (float) Math.PI;

    private final String translationKey;

    SwingAnimation(String id) {
        this.translationKey = "bimbimbambam.gui.animations.style." + id;
    }

    public String translationKey() {
        return translationKey;
    }

    public SwingAnimation next() {
        SwingAnimation[] v = values();
        return v[(ordinal() + 1) % v.length];
    }

    public SwingAnimation previous() {
        SwingAnimation[] v = values();
        return v[(ordinal() - 1 + v.length) % v.length];
    }

    /**
     * Applies this style's swing to the top matrix entry.
     *
     * @param dir 1 for the right arm, -1 for the left (mirrors the motion)
     * @param swingProgress 0 at rest, rising toward 1 over the swing
     */
    public void apply(MatrixStack m, float dir, float swingProgress) {
        float p = Math.max(0f, Math.min(1f, swingProgress));
        float s1 = (float) Math.sin(p * p * PI);          // vanilla's yaw curve
        float s2 = (float) Math.sin(Math.sqrt(p) * PI);   // vanilla's chop curve: fast start
        float h = (float) Math.sin(p * PI);               // symmetric 0 -> 1 -> 0
        switch (this) {
            case VANILLA -> { }
            case SPIN -> {
                bob(m, p, 1f);
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(dir * p * 360f));
            }
            case STAB -> {
                m.translate(0f, 0f, -0.55f * h);
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-20f * h));
            }
            case SLASH -> bob(m, p, 1.8f);
            case WRIST -> {
                // Rotated about the grip (current origin): the handle stays, only the tip flicks.
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-25f * h));
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(dir * 8f * h));
            }
            case SMOOTH -> arc(m, dir, h, h, 20f, 20f, 80f);
            case OLD -> {
                m.translate(0f, 0.06f * s2, 0f);
                arc(m, dir, s1, s2, 20f, 28f, 72f);
            }
            case DOWN -> {
                m.translate(0f, -0.12f * s2, 0f);
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-110f * s2));
            }
            case PUSH -> {
                m.translate(0f, -0.18f * h, -0.30f * h);
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-35f * h));
            }
            case SLIDE -> {
                m.translate(dir * -0.30f * h, 0.04f * h, 0f);
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(dir * 20f * h));
            }
            case SWIPE -> {
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(dir * -70f * s2));
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(dir * -15f * s2));
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-15f * s2));
            }
            case TAP -> {
                m.translate(0f, 0f, -0.08f * s2);
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-30f * s2));
            }
            case SWANK -> arc(m, dir, s1, s2, 20f, 50f, 55f);
            case SWANG -> arc(m, dir, s1, s2, 45f, 30f, 65f);
            case SWONK -> {
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-70f * s2));
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(dir * 35f * s2));
            }
            case EXHIBITION -> {
                m.translate(0f, 0.08f * s2, -0.05f * s2);
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(dir * -25f * s2));
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-60f * s2));
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(dir * -10f * s2));
            }
            case SIGMA -> {
                m.translate(0f, -0.06f * s2, 0f);
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(dir * -15f * s2));
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(dir * -30f * s2));
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-50f * s2));
            }
            case AVATAR -> {
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(dir * 45f));
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(dir * -45f * s2));
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-45f * s2));
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(dir * -45f));
            }
            case JELLO -> {
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-50f * h));
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(dir * 25f * (float) Math.sin(p * 2f * PI)));
            }
            case ZOOM -> {
                m.translate(0f, 0f, 0.15f * h);
                float k = 1f + 0.35f * h;
                m.scale(k, k, k);
            }
            case REVERSE -> arc(m, dir, s1, s2, 20f, -20f, -70f);
            case FLIP -> m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-360f * p));
        }
    }

    /**
     * Vanilla's rotation sequence with its amplitudes as parameters (vanilla is 20, 20, 80): yaw in by 45,
     * swing, yaw back by 45. With {@code yawCurve} and {@code chopCurve} at 0 it is the identity.
     */
    private static void arc(MatrixStack m, float dir, float yawCurve, float chopCurve, float yawAmp, float rollAmp, float chopAmp) {
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(dir * (45f - yawAmp * yawCurve)));
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(dir * -rollAmp * chopCurve));
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-chopAmp * chopCurve));
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(dir * -45f));
    }

    /** Vanilla-style swing bob, scaled by {@code amp}. */
    private static void bob(MatrixStack m, float p, float amp) {
        float root = (float) Math.sqrt(p);
        float x = amp * -0.4f * (float) Math.sin(root * PI);
        float y = amp * 0.2f * (float) Math.sin(root * PI * 2);
        float z = amp * -0.2f * (float) Math.sin(p * PI);
        m.translate(x, y, z);
    }
}
