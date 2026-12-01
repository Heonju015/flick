package dev.bimbimbambam.client;

/**
 * Pure math for the Pearl Catch module: predicts an ender pearl's flight and finds when and where to
 * throw a wind charge so the pearl's path runs through it. The pearl then lands on the wind charge and
 * teleports its owner to that point in the air.
 *
 * <p>Vanilla 1.21.11 constants, read from the game code (yarn 1.21.11+build.6):
 * <ul>
 *   <li>Both items throw at {@code POWER} 1.5 ({@code EnderPearlItem}, {@code WindChargeItem}) with
 *       divergence 1.0 and add the thrower's movement (vertical only while airborne)
 *       ({@code ProjectileEntity.setVelocity(Entity, ...)}).</li>
 *   <li>The pearl spawns at eye height - 0.1 ({@code ThrownItemEntity}), the wind charge at eye height
 *       ({@code WindChargeItem}).</li>
 *   <li>Pearl tick ({@code ThrownEntity.tick}): velocity.y -= 0.03, velocity *= 0.99, then it moves by
 *       the velocity, hitting entities along that segment.</li>
 *   <li>Wind charge: drag 1.0 and acceleration 0 ({@code AbstractWindChargeEntity}), no gravity, so it
 *       flies straight at constant velocity.</li>
 *   <li>Projectile entity hits use the target box grown by {@code ProjectileUtil.DEFAULT_MARGIN} 0.3;
 *       the wind charge box is 0.3125 wide.</li>
 * </ul>
 *
 * <p>Tick model: the pearl is thrown on tick 0 and the wind charge on tick {@code delay}. Both move once
 * in the tick they spawn. On tick n the pearl (spawned first, so it ticks first) moves from P(n) to P(n+1)
 * while the wind charge still sits at W(n - delay), the point after n - delay moves.
 *
 * <p>Not modelled: throw divergence (random, server-side; about +/-1 degree, well inside the hit margin
 * over these ranges), entity tick order other than spawn order, and water.
 */
public final class PearlCatchSolver {
    public static final double SPEED = 1.5;
    public static final double PEARL_GRAVITY = 0.03;
    public static final double PEARL_DRAG = 0.99;
    public static final double PEARL_EYE_DROP = 0.1;
    /** Half-width of the wind charge box plus the projectile hit margin. */
    public static final double HIT_RADIUS = 0.3125 / 2 + 0.3;
    public static final int MAX_DELAY = 8;
    public static final int MAX_TICKS = 40;

    private PearlCatchSolver() {}

    /** Line-of-flight check supplied by the caller (block raycast in game, always clear in tests). */
    @FunctionalInterface
    public interface SegmentCheck {
        boolean clear(double[] from, double[] to);
    }

    /**
     * @param delay ticks after the pearl to throw the wind charge
     * @param catchTick tick the wind charge is aimed for: it is sent to {@code target} on the pearl's path
     * @param target the point on the pearl's path the wind charge is sent to
     * @param contactTick first tick the pearl's path comes within {@link #HIT_RADIUS} of the charge (the
     *        catch happens here; it can be a tick or two before {@code catchTick}, as the charge chases the
     *        pearl along nearly the same line)
     * @param contact the pearl's position at first contact: roughly where its owner ends up
     */
    public record Plan(int delay, int catchTick, double[] target, int contactTick, double[] contact) {}

    /** Yaw / pitch in degrees plus how far the required speed is from 1.5 (0 when exact). */
    public record Aim(float yaw, float pitch, double speedError) {}

    /** Velocity of an item thrown at {@code yaw}/{@code pitch} (degrees) by a thrower moving at {@code move}. */
    public static double[] throwVelocity(double yaw, double pitch, double[] move) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        return new double[] {
                -Math.sin(y) * Math.cos(p) * SPEED + move[0],
                -Math.sin(p) * SPEED + move[1],
                Math.cos(y) * Math.cos(p) * SPEED + move[2]};
    }

    /** Pearl positions P(0..ticks): P(0) is the spawn point. */
    public static double[][] pearlPath(double[] start, double[] velocity, int ticks) {
        double[][] path = new double[ticks + 1][];
        double[] pos = start.clone();
        double[] v = velocity.clone();
        path[0] = pos.clone();
        for (int t = 1; t <= ticks; t++) {
            v[1] -= PEARL_GRAVITY;
            for (int i = 0; i < 3; i++) v[i] *= PEARL_DRAG;
            for (int i = 0; i < 3; i++) pos[i] += v[i];
            path[t] = pos.clone();
        }
        return path;
    }

    /** Pearl spawn point for a thrower whose eyes are at {@code eye}. */
    public static double[] pearlStart(double[] eye) {
        return new double[] {eye[0], eye[1] - PEARL_EYE_DROP, eye[2]};
    }

    /**
     * Finds the catch whose point is closest to {@code catchDistance} blocks from the eye. The thrower is
     * assumed to keep moving at {@code move} until the wind charge goes out; {@link #aim} re-aims with the
     * real position at that moment.
     *
     * @return the plan, or null when no wind charge throw at 1.5 blocks/tick meets the pearl
     */
    public static Plan plan(double[] eye, double[] move, double yaw, double pitch, double catchDistance, SegmentCheck check) {
        double[][] path = pearlPath(pearlStart(eye), throwVelocity(yaw, pitch, move), MAX_TICKS + 1);
        Plan best = null;
        double bestScore = Double.MAX_VALUE;
        for (int d = 1; d <= MAX_DELAY; d++) {
            double[] eyeAtThrow = add(eye, scale(move, d));
            for (int n = d + 1; n <= MAX_TICKS; n++) {
                if (!check.clear(path[n], path[n + 1])) break; // the pearl lands before this point
                double[] target = meetPoint(path[n], path[n + 1], eyeAtThrow, move, n - d);
                if (target == null) continue;
                Plan plan = withContact(path, d, n, target, eyeAtThrow, move);
                double score = Math.abs(dist(plan.contact(), eye) - catchDistance) + 0.01 * d;
                if (score < bestScore && check.clear(eyeAtThrow, plan.contact())) {
                    bestScore = score;
                    best = plan;
                }
            }
        }
        return best;
    }

    /** Fills in the first tick the pearl runs into the charge, simulating the charge's straight flight. */
    private static Plan withContact(double[][] path, int d, int n, double[] target, double[] eyeAtThrow, double[] move) {
        Aim a = aim(eyeAtThrow, move, target, n - d);
        double[] wv = throwVelocity(a.yaw(), a.pitch(), move);
        for (int k = d + 1; k <= n; k++) {
            double[] w = add(eyeAtThrow, scale(wv, k - d));
            if (distToSegment(w, path[k], path[k + 1]) <= HIT_RADIUS) return new Plan(d, n, target, k, path[k + 1].clone());
        }
        return new Plan(d, n, target, n, target.clone());
    }

    /** Aim for a wind charge thrown from {@code eye} (moving at {@code move}) to reach {@code target} in {@code steps} moves. */
    public static Aim aim(double[] eye, double[] move, double[] target, int steps) {
        double[] u = new double[3];
        for (int i = 0; i < 3; i++) u[i] = (target[i] - eye[i]) / steps - move[i];
        double len = Math.sqrt(u[0] * u[0] + u[1] * u[1] + u[2] * u[2]);
        if (len < 1e-9) return new Aim(0f, 0f, SPEED);
        float yaw = (float) Math.toDegrees(Math.atan2(-u[0], u[2]));
        float pitch = (float) Math.toDegrees(-Math.asin(Math.max(-1, Math.min(1, u[1] / len))));
        return new Aim(yaw, pitch, len - SPEED);
    }

    /**
     * The point on segment a..b that a wind charge leaving {@code from} reaches in exactly {@code steps}
     * moves at speed 1.5 (plus the thrower's movement), or null if no point on the segment works.
     */
    static double[] meetPoint(double[] a, double[] b, double[] from, double[] move, int steps) {
        double ga = speedNeeded(a, from, move, steps) - SPEED;
        double gb = speedNeeded(b, from, move, steps) - SPEED;
        if (ga == 0) return a.clone();
        if (gb == 0) return b.clone();
        if (Math.signum(ga) == Math.signum(gb)) return null;
        double lo = 0, hi = 1;
        for (int i = 0; i < 40; i++) {
            double mid = (lo + hi) / 2;
            double gm = speedNeeded(lerp(a, b, mid), from, move, steps) - SPEED;
            if (Math.signum(gm) == Math.signum(ga)) lo = mid;
            else hi = mid;
        }
        return lerp(a, b, (lo + hi) / 2);
    }

    private static double speedNeeded(double[] point, double[] from, double[] move, int steps) {
        double sum = 0;
        for (int i = 0; i < 3; i++) {
            double c = (point[i] - from[i]) / steps - move[i];
            sum += c * c;
        }
        return Math.sqrt(sum);
    }

    static double[] lerp(double[] a, double[] b, double t) {
        return new double[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    static double[] add(double[] a, double[] b) {
        return new double[] {a[0] + b[0], a[1] + b[1], a[2] + b[2]};
    }

    static double[] scale(double[] a, double k) {
        return new double[] {a[0] * k, a[1] * k, a[2] * k};
    }

    static double dist(double[] a, double[] b) {
        double dx = a[0] - b[0], dy = a[1] - b[1], dz = a[2] - b[2];
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Distance from {@code p} to segment a..b (used by tests to check a planned catch connects). */
    static double distToSegment(double[] p, double[] a, double[] b) {
        double[] ab = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
        double len2 = ab[0] * ab[0] + ab[1] * ab[1] + ab[2] * ab[2];
        double t = len2 == 0 ? 0 : ((p[0] - a[0]) * ab[0] + (p[1] - a[1]) * ab[1] + (p[2] - a[2]) * ab[2]) / len2;
        return dist(p, lerp(a, b, Math.max(0, Math.min(1, t))));
    }
}
