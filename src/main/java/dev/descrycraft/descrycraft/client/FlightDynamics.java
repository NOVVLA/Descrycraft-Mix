package dev.descrycraft.descrycraft.client;

/** Fixed tick response for manual flight. Units are blocks and game ticks. */
final class FlightDynamics {
    private FlightDynamics() {}

    static double step(double speed, double cruise, double alignment, double signal,
                       double acceleration, double braking, boolean idle) {
        double load = Math.clamp(speed / cruise, 0.0, 1.0);
        // A right angle turn spends longer shedding the old velocity at cruise.
        double turn = load * (1.0 - Math.max(0.0, alignment));
        double thrust = idle ? braking * 0.74 : acceleration * (0.65 - 0.31 * turn);
        return Math.max(0.001, thrust) / (1.0 + 0.85 * signal * signal);
    }

    /** Slow pickup, sharp surge at mid-speed, then long coast. Independent of the recon sliders. */
    static double rushStep(double speed, double cruise, double alignment, double loss, boolean idle) {
        double load = Math.clamp(speed / cruise, 0.0, 1.0);
        double ramp = Math.clamp((load - 0.12) / 0.52, 0.0, 1.0);
        double surge = ramp * ramp * (3.0 - 2.0 * ramp);
        double forward = Math.clamp(alignment, 0.0, 1.0);
        double thrust = idle ? 0.011 : 0.010 + 0.048 * surge * forward * forward;
        return thrust / (1.0 + 0.65 * loss * loss);
    }

    static double loadedStep(double step, boolean carrying) {
        return carrying ? step * 0.32 : step;
    }

    static double flip(int remaining) {
        if (remaining <= 0) return 0;
        double t = 1 - remaining / 16.0;
        return 360 * t * t * (3 - 2 * t);
    }

    static double bump(double blocked, double cruise) {
        double ratio = Math.clamp((blocked - 0.06) / Math.max(0.01, cruise - 0.06), 0.0, 1.0);
        return 39 * ratio * ratio;
    }

    static double contact(double requested, double moved) {
        if (Math.abs(requested - moved) < 1.0E-6) {
            return requested;
        }
        // Settle against floors and walls instead of bouncing on held input.
        return Math.abs(requested) < 0.075 ? 0.0 : -0.19 * requested;
    }
}
