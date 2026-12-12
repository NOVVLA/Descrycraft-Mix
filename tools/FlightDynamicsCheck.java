package dev.descrycraft.descrycraft.client;

/** Standalone regression checks, run with the project's JDK without a game client. */
public final class FlightDynamicsCheck {
    private static final double CRUISE = 0.24;

    private static double step(double speed, double alignment, double loss, boolean idle) {
        return FlightDynamics.step(speed, CRUISE, alignment, loss, 0.030, 0.020, idle);
    }

    private static int stoppingTicks(double loss) {
        double speed = CRUISE;
        for (int tick = 1; tick <= 100; tick++) {
            speed -= step(speed, 0, loss, true);
            if (speed <= 0) {
                return tick;
            }
        }
        throw new AssertionError("Never came to rest");
    }

    private static void check(boolean condition, String explanation) {
        if (!condition) {
            throw new AssertionError(explanation);
        }
    }

    public static void main(String[] args) {
        check(FlightDynamics.flip(16) == 0 && FlightDynamics.flip(8) == 180 && FlightDynamics.flip(0) == 0,
                "Full roll should recover upright");
        check(FlightDynamics.bump(0.05, CRUISE) == 0, "Scrape should stay level");
        check(FlightDynamics.bump(0.15, CRUISE) < FlightDynamics.bump(CRUISE, CRUISE), "Impact severity");
        check(FlightDynamics.loadedStep(0.02, true) < FlightDynamics.loadedStep(0.02, false) / 2, "Sling inertia");
        double loadedSpeed = 0;
        for (int tick = 0; tick < 150; ++tick) {
            loadedSpeed = Math.min(CRUISE, loadedSpeed + FlightDynamics.loadedStep(step(loadedSpeed, 1, 0, false), true));
        }
        check(loadedSpeed == CRUISE, "Sling must reach the same cruise speed");
        double top = CRUISE * 1.65;
        double start = FlightDynamics.rushStep(0, top, 1, 0, false);
        double surge = FlightDynamics.rushStep(top * 0.7, top, 1, 0, false);
        check(start < step(0, 1, 0, false) && surge > 4 * start, "Expected delayed surge");
        check(FlightDynamics.rushStep(top, top, 0, 0, false) < surge, "Sharp turns must keep momentum");
        check(FlightDynamics.rushStep(top, top, 1, 1, false) < surge, "Weak link reduces response");
        check(FlightDynamics.rushStep(top, top, 0, 0, true) < step(CRUISE, 0, 0, true),
                "Fast hull should coast farther");
        double turn = step(CRUISE, 0, 0, false);
        check(turn < step(CRUISE, 1, 0, false), "Turn should take longer than straight acceleration");
        check(turn < step(0.02, 0, 0, false), "Low speed turns should be easier");
        check(step(CRUISE, -1, 0, false) > 0, "Reversal must remain possible");
        check(step(CRUISE, 0, 1, false) < turn, "Weak reception should slow steering");
        check(stoppingTicks(1) > stoppingTicks(0), "Weak reception should extend coast");
        check(FlightDynamics.contact(0.18, 0.18) == 0.18, "Preserve wall tangent");
        check(FlightDynamics.contact(0.18, 0.02) < 0, "Rebound on impact");
        check(FlightDynamics.contact(-0.02, 0) == 0, "No repeated floor bounce");
        System.out.printf("Cruise to stop in %d ticks (clear), %d ticks (weak)%n",
                stoppingTicks(0), stoppingTicks(1));
    }
}
