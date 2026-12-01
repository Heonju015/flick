package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PearlCatchSolverTest {
    private static final PearlCatchSolver.SegmentCheck OPEN = (a, b) -> true;

    /** Simulates both projectiles with vanilla rules from the plan and checks the pearl runs into the charge. */
    private static void assertCatches(double[] eye, double[] move, double yaw, double angle, double distance) {
        PearlCatchSolver.Plan plan = PearlCatchSolver.plan(eye, move, yaw, -angle, distance, OPEN);
        assertNotNull(plan, "no plan for angle " + angle + " distance " + distance);

        double[][] pearl = PearlCatchSolver.pearlPath(PearlCatchSolver.pearlStart(eye),
                PearlCatchSolver.throwVelocity(yaw, -angle, move), PearlCatchSolver.MAX_TICKS + 1);
        double[] eyeAtThrow = PearlCatchSolver.add(eye, PearlCatchSolver.scale(move, plan.delay()));
        int steps = plan.catchTick() - plan.delay();
        PearlCatchSolver.Aim aim = PearlCatchSolver.aim(eyeAtThrow, move, plan.target(), steps);
        assertTrue(Math.abs(aim.speedError()) < 1e-6, "speed error " + aim.speedError());

        double[] wv = PearlCatchSolver.throwVelocity(aim.yaw(), aim.pitch(), move);
        double[] wind = PearlCatchSolver.add(eyeAtThrow, PearlCatchSolver.scale(wv, steps));
        double miss = PearlCatchSolver.distToSegment(wind, pearl[plan.catchTick()], pearl[plan.catchTick() + 1]);
        assertTrue(miss < 0.05, "misses by " + miss);

        // The reported contact is the first tick the pearl's segment reaches the charge's hit box.
        int first = -1;
        for (int n = plan.delay() + 1; n <= plan.catchTick() && first < 0; n++) {
            double[] w = PearlCatchSolver.add(eyeAtThrow, PearlCatchSolver.scale(wv, n - plan.delay()));
            if (PearlCatchSolver.distToSegment(w, pearl[n], pearl[n + 1]) <= PearlCatchSolver.HIT_RADIUS) first = n;
        }
        assertEquals(first, plan.contactTick());
    }

    @Test
    void catchesFromStandingAtSeveralAngles() {
        double[] eye = {0, 65.62, 0};
        double[] still = {0, 0, 0};
        for (double angle : new double[] {20, 30, 45, 60, 75}) {
            for (double dist : new double[] {10, 15, 25}) assertCatches(eye, still, 37, angle, dist);
        }
    }

    @Test
    void catchesWhileMoving() {
        assertCatches(new double[] {5, 70, -3}, new double[] {0.2, 0, -0.1}, -120, 45, 12);
        assertCatches(new double[] {5, 70, -3}, new double[] {0.1, 0.3, 0.1}, 10, 35, 15);
    }

    @Test
    void picksCatchNearRequestedDistance() {
        double[] eye = {0, 65.62, 0};
        PearlCatchSolver.Plan near = PearlCatchSolver.plan(eye, new double[3], 0, -45, 10, OPEN);
        PearlCatchSolver.Plan far = PearlCatchSolver.plan(eye, new double[3], 0, -45, 25, OPEN);
        double dn = PearlCatchSolver.dist(near.contact(), eye), df = PearlCatchSolver.dist(far.contact(), eye);
        assertTrue(dn < df, dn + " vs " + df);
        assertEquals(25, df, 3.0); // catches come in steps of about one wind-charge delay
    }

    @Test
    void blockedPathGivesNoPlan() {
        assertNull(PearlCatchSolver.plan(new double[] {0, 65.62, 0}, new double[3], 0, -45, 8, (a, b) -> false));
    }

    @Test
    void aimMatchesThrowConvention() {
        // A level throw due south (yaw 0) goes +z; looking straight up (pitch -90) goes +y.
        PearlCatchSolver.Aim south = PearlCatchSolver.aim(new double[3], new double[3], new double[] {0, 0, 3}, 2);
        assertEquals(0f, south.yaw(), 1e-4);
        assertEquals(0f, south.pitch(), 1e-4);
        PearlCatchSolver.Aim up = PearlCatchSolver.aim(new double[3], new double[3], new double[] {0, 3, 0}, 2);
        assertEquals(-90f, up.pitch(), 1e-4);
    }
}
