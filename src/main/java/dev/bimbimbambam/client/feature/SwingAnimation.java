package dev.bimbimbambam.client.feature;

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
public enum SwingAnimation implements FeatureSettings.Labeled {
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
    FLIP("flip"),
    /** Swings into the old 1.8 sword-block pose and back. */
    BLOCKHIT("blockhit"),
    /** Fast flat draw-cut across the screen. */
    SAMURAI("samurai"),
    /** Deep thrust to the crosshair with a quarter twist. */
    LUNGE("lunge"),
    /** Pulls back, then strikes forward. */
    CHARGE("charge"),
    /** Two diagonal cuts in one swing. */
    CROSS("cross"),
    /** Wide sweep with the blade turned down. */
    SCYTHE("scythe"),
    /** Raises high, smashes down, shudders on impact. */
    HAMMER("hammer"),
    /** Snaps up into a guard. */
    PARRY("parry"),
    /** Thrusts forward while spinning on its axis. */
    DRILL("drill"),
    /** Spins flat like rotor blades. */
    HELICOPTER("helicopter"),
    /** Two full rolls. */
    TORNADO("tornado"),
    /** Flies off spinning and comes back. */
    BOOMERANG("boomerang"),
    /** Tossed up, flips once and caught. */
    JUGGLE("juggle"),
    /** Three rapid chops. */
    FRENZY("frenzy"),
    /** Circles once around the hand. */
    ORBIT("orbit"),
    /** Waves side to side. */
    WAVE("wave"),
    /** Bounces up twice. */
    BOUNCE("bounce"),
    /** Swings like a pendulum from above. */
    PENDULUM("pendulum"),
    /** Spirals in while rolling. */
    SPIRAL("spiral"),
    /** Jittery glitch shake. */
    GLITCH("glitch");

    private static final float PI = (float) Math.PI;

    private final String translationKey;

    SwingAnimation(String id) {
        this.translationKey = "bimbimbambam.gui.animations.style." + id;
    }

    @Override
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
     * Applies this style's swing to the top matrix entry. Called in place of vanilla's
     * {@code applySwingOffset}, right after vanilla's swing bob translation ({@code HeldItemRenderer.swingArm});
     * that bob is cancelled first, so each style owns its whole motion.
     *
     * @param dir 1 for the right arm, -1 for the left (mirrors the motion)
     * @param swingProgress 0 at rest, rising toward 1 over the swing
     */
    public void apply(MatrixStack m, float dir, float swingProgress) {
        float p = Math.max(0f, Math.min(1f, swingProgress));
        float s1 = (float) Math.sin(p * p * PI);          // vanilla's yaw curve: late
        float s2 = (float) Math.sin(Math.sqrt(p) * PI);   // vanilla's chop curve: fast start
        float h = (float) Math.sin(p * PI);               // symmetric 0 -> 1 -> 0
        if (this == VANILLA) return;
        cancelVanillaBob(m, dir, p);
        switch (this) {
            case VANILLA -> { }
            case SPIN -> {
                // Full roll about the view axis, turning around the middle of the blade so it stays in view.
                bob(m, dir, p, 0.6f);
                pivot(m, dir, () -> rotZ(m, dir * 360f * p));
            }
            case STAB -> {
                // Straight poke toward the crosshair, no arc.
                m.translate(dir * -0.22f * h, 0.12f * h, -0.9f * h);
                rotX(m, -15f * h);
            }
            case SLASH -> {
                // Vanilla's arc, much bigger.
                bob(m, dir, p, 1.6f);
                arc(m, dir, s1, s2, 30f, 35f, 120f);
            }
            case WRIST -> {
                // Pivot at the grip: the handle stays, only the tip flicks.
                rotX(m, -25f * h);
                rotY(m, dir * 8f * h);
            }
            case SMOOTH -> {
                // Vanilla's path on an even ease: no snap at the start.
                bobEven(m, dir, h);
                arc(m, dir, h, h, 20f, 20f, 80f);
            }
            case OLD -> {
                // Low, short swing: the item dips instead of sweeping across.
                m.translate(dir * -0.1f * s2, -0.2f * h, -0.1f * h);
                arc(m, dir, s1, s2, 5f, 10f, 50f);
            }
            case DOWN -> {
                // Overhead slam: lifts a little, then chops hard down.
                float a = 40f * h - 140f * s1;
                m.translate(0f, 0.12f * h - 0.22f * s1, -0.1f * h);
                rotX(m, a);
            }
            case PUSH -> {
                // Whole item shoves forward and down toward the centre, no rotation.
                m.translate(dir * -0.15f * h, -0.3f * h, -0.6f * h);
            }
            case SLIDE -> {
                // Slides across toward the screen centre, upright.
                m.translate(dir * -0.45f * h, 0.05f * h, -0.1f * h);
            }
            case SWIPE -> {
                // Laid flat and swept sideways across the centre.
                m.translate(dir * -0.35f * s2, 0.08f * h, 0f);
                rotY(m, dir * -30f * s2);
                rotZ(m, dir * 65f * h);
            }
            case TAP -> {
                // Small, short poke.
                m.translate(0f, -0.05f * s2, -0.15f * s2);
                rotX(m, -30f * s2);
            }
            case SWANK -> {
                // Roll-dominant: the blade lies down sideways.
                bob(m, dir, p, 1f);
                m.translate(0f, 0.15f * h, 0f);
                rotZ(m, dir * -75f * s2);
                rotX(m, -30f * s2);
            }
            case SWANG -> {
                // Yaw-dominant arc.
                bob(m, dir, p, 1f);
                rotY(m, dir * (45f - 60f * s1));
                rotX(m, -50f * s2);
                rotY(m, dir * -45f);
            }
            case SWONK -> {
                // Chop with the blade rolled outward.
                m.translate(dir * 0.15f * s2, 0f, 0f);
                rotX(m, -70f * s2);
                rotZ(m, dir * 50f * s2);
            }
            case EXHIBITION -> {
                // Pulled in toward the camera and turned inward.
                m.translate(dir * -0.15f * h, 0.1f * h, 0.25f * h);
                rotY(m, dir * -50f * h);
                rotX(m, -45f * h);
            }
            case SIGMA -> {
                // Drops low while chopping.
                m.translate(0f, -0.35f * h, 0f);
                rotX(m, -40f * s2);
                rotZ(m, dir * -20f * s2);
            }
            case AVATAR -> {
                // Twirls a full turn about the vertical axis at the grip.
                rotY(m, dir * 360f * p);
                rotX(m, -20f * h);
            }
            case JELLO -> {
                // Wobbles side to side as it chops.
                rotX(m, -30f * h);
                rotZ(m, dir * 35f * (float) Math.sin(3f * PI * p));
            }
            case ZOOM -> {
                // Grows and moves toward the centre of the screen.
                m.translate(dir * -0.25f * h, 0.1f * h, 0f);
                float k = 1f + 0.45f * h;
                m.scale(k, k, k);
            }
            case REVERSE -> {
                // Vanilla's swing mirrored: sweeps outward instead of across.
                m.translate(dir * 0.15f * s2, 0.1f * h, -0.1f * h);
                rotY(m, dir * (45f + 30f * s1));
                rotZ(m, dir * 35f * s2);
                rotX(m, -60f * s2);
                rotY(m, dir * -45f);
            }
            case FLIP -> {
                // Full forward flip about the middle of the blade.
                m.translate(0f, 0.1f * h, 0f);
                pivot(m, dir, () -> rotX(m, -360f * p));
            }
            case BLOCKHIT -> {
                // Blends into the 1.8 blocking pose (sword across the screen) and back.
                m.translate(dir * -0.2f * h, 0.12f * h, 0.05f * h);
                rotY(m, dir * 30f * h);
                rotX(m, -80f * h);
                rotY(m, dir * 60f * h);
                rotZ(m, dir * 40f * h);
            }
            case SAMURAI -> {
                m.translate(dir * -0.5f * s2, 0.05f * h, -0.1f * h);
                rotZ(m, dir * 80f * h);
                rotY(m, dir * -25f * s2);
            }
            case LUNGE -> {
                m.translate(dir * -0.3f * h, 0.15f * h, -1.0f * h);
                rotX(m, -10f * h);
                pivot(m, dir, () -> rotZ(m, dir * 90f * h));
            }
            case CHARGE -> {
                float back = (float) Math.sin(window(p, 0f, 0.4f) * PI);
                float strike = (float) Math.sin(window(p, 0.3f, 1f) * PI);
                m.translate(dir * -0.15f * strike, 0.18f * back, 0.12f * back - 0.9f * strike);
                rotX(m, 25f * back - 35f * strike);
            }
            case CROSS -> {
                float k = (float) Math.sin(2f * PI * p); // + first half, - second half
                m.translate(dir * -0.2f * h, 0.05f * h, 0f);
                rotX(m, -70f * h);
                rotZ(m, dir * 45f * k);
            }
            case SCYTHE -> {
                m.translate(dir * -0.3f * s2, 0f, 0f);
                rotY(m, dir * -50f * s2);
                pivot(m, dir, () -> rotZ(m, dir * 120f * h));
            }
            case HAMMER -> {
                m.translate(0f, 0.25f * h - 0.35f * s1, 0f);
                rotX(m, 70f * h - 160f * s1);
                float shudder = p > 0.6f ? (1f - p) * (float) Math.sin(60f * p) : 0f;
                rotZ(m, dir * 20f * shudder);
            }
            case PARRY -> {
                m.translate(dir * -0.25f * s2, 0.12f * h, -0.1f * h);
                rotZ(m, dir * -35f * s2);
                rotY(m, dir * -20f * h);
            }
            case DRILL -> {
                m.translate(dir * -0.15f * h, 0.05f * h, -0.7f * h);
                pivot(m, dir, () -> rotY(m, dir * 1080f * p));
            }
            case HELICOPTER -> {
                m.translate(0f, 0.15f * h, 0f);
                pivot(m, dir, () -> rotY(m, dir * 720f * p));
            }
            case TORNADO -> {
                bob(m, dir, p, 0.5f);
                pivot(m, dir, () -> rotZ(m, dir * 720f * p));
            }
            case BOOMERANG -> {
                m.translate(dir * -0.2f * h, 0.1f * h, -1.6f * h);
                pivot(m, dir, () -> rotZ(m, dir * 720f * p));
            }
            case JUGGLE -> {
                m.translate(dir * -0.1f * h, 0.6f * 4f * p * (1f - p), 0f);
                pivot(m, dir, () -> rotX(m, -360f * p));
            }
            case FRENZY -> {
                float a = Math.abs((float) Math.sin(3f * PI * p));
                m.translate(0f, -0.05f * a, -0.1f * a);
                rotX(m, -60f * a);
            }
            case ORBIT -> {
                float a = 2f * PI * p, r = 0.25f;
                m.translate(dir * r * ((float) Math.cos(a) - 1f), r * (float) Math.sin(a), 0f);
            }
            case WAVE -> {
                m.translate(dir * -0.1f * h, 0.1f * h, 0f);
                pivot(m, dir, () -> rotZ(m, dir * 40f * (float) Math.sin(4f * PI * p)));
            }
            case BOUNCE -> m.translate(0f, 0.25f * Math.abs((float) Math.sin(2f * PI * p)), 0f);
            case PENDULUM -> {
                m.translate(0f, 0.5f, 0f);
                rotZ(m, dir * 40f * (float) Math.sin(2f * PI * p));
                m.translate(0f, -0.5f, 0f);
            }
            case SPIRAL -> {
                float a = 4f * PI * p, r = 0.2f * h;
                m.translate(dir * -r * (float) Math.sin(a), r * (1f - (float) Math.cos(a)), -0.2f * h);
                pivot(m, dir, () -> rotZ(m, dir * 360f * p));
            }
            case GLITCH -> {
                // Stepped (not smooth) jumps so it reads as a glitch rather than a wobble.
                float q = (float) Math.floor(p * 12f) / 12f;
                m.translate(0.12f * h * (float) Math.sin(97f * q), 0.08f * h * (float) Math.sin(131f * q), 0f);
                rotZ(m, 25f * h * (float) Math.sin(173f * q));
            }
        }
    }

    /**
     * Runs {@code rotation} about the middle of the blade instead of the grip (the origin here), so a full
     * turn keeps the item on screen. The point is the item model's centre after the vanilla handheld
     * first-person display transform (translation 1.13, 3.2, 1.13 pixels), mirrored for the left hand.
     */
    private static void pivot(MatrixStack m, float dir, Runnable rotation) {
        float px = dir * 0.07f, py = 0.2f, pz = 0.07f;
        m.translate(px, py, pz);
        rotation.run();
        m.translate(-px, -py, -pz);
    }

    /** 0 before {@code a}, rising linearly to 1 at {@code b}, 1 after. */
    private static float window(float p, float a, float b) {
        return Math.max(0f, Math.min(1f, (p - a) / (b - a)));
    }

        /** Undoes the translation vanilla applies just before the swing rotation. */
    private static void cancelVanillaBob(MatrixStack m, float dir, float p) {
        float root = (float) Math.sqrt(p);
        m.translate(dir * 0.4f * (float) Math.sin(root * PI), -0.2f * (float) Math.sin(root * PI * 2), 0.2f * (float) Math.sin(p * PI));
    }

    /** Vanilla's swing bob, scaled by {@code amp}. */
    private static void bob(MatrixStack m, float dir, float p, float amp) {
        float root = (float) Math.sqrt(p);
        m.translate(dir * amp * -0.4f * (float) Math.sin(root * PI), amp * 0.2f * (float) Math.sin(root * PI * 2),
                amp * -0.2f * (float) Math.sin(p * PI));
    }

    /** Vanilla's bob shape on the symmetric curve {@code h}. */
    private static void bobEven(MatrixStack m, float dir, float h) {
        m.translate(dir * -0.4f * h, 0.1f * h, -0.2f * h);
    }

    /**
     * Vanilla's rotation sequence with its amplitudes as parameters (vanilla is 20, 20, 80): yaw in by 45,
     * swing, yaw back by 45. With both curves at 0 it is the identity.
     */
    private static void arc(MatrixStack m, float dir, float yawCurve, float chopCurve, float yawAmp, float rollAmp, float chopAmp) {
        rotY(m, dir * (45f - yawAmp * yawCurve));
        rotZ(m, dir * -rollAmp * chopCurve);
        rotX(m, -chopAmp * chopCurve);
        rotY(m, dir * -45f);
    }

    private static void rotX(MatrixStack m, float deg) {
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(deg));
    }

    private static void rotY(MatrixStack m, float deg) {
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(deg));
    }

    private static void rotZ(MatrixStack m, float deg) {
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(deg));
    }
}
