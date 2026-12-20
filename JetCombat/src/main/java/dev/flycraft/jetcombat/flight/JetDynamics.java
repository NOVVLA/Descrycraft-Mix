package dev.flycraft.jetcombat.flight;

import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/** Fixed-step airframe in blocks, seconds and radians. The model faces local -Z. */
public final class JetDynamics {
    public static final double TICK = 0.05;
    private static final int SUBSTEPS = 5;
    private static final double STEP = TICK / SUBSTEPS;
    private static final double GRAVITY = 9.81;
    private static final double STALL_ANGLE = 0.30;
    private static final double NOZZLE_LIMIT = Math.toRadians(22);
    private static final double NOZZLE_RATE = Math.toRadians(100);
    private static final Vector3dc WORLD_UP = new Vector3d(0, 1, 0);

    private final Quaterniond attitude;
    private final Vector3d velocity;
    private final Vector3d angularRate = new Vector3d();
    private double thrust;
    private double nozzlePitch;
    private double angleOfAttack;

    public JetDynamics(Quaterniondc attitude, Vector3dc velocity, double throttle) {
        this.attitude = new Quaterniond(attitude).normalize();
        this.velocity = new Vector3d(velocity);
        this.thrust = maxThrust(throttle);
    }

    public record Input(Vector3dc aim, double roll, double rudder, double throttle, boolean vectoring) {}

    public Vector3d step(Input input, double speedLimit) {
        Vector3d displacement = new Vector3d();
        for (int i = 0; i < SUBSTEPS; i++) {
            integrate(input, speedLimit);
            displacement.fma(STEP, velocity);
        }
        return displacement;
    }

    private void integrate(Input input, double speedLimit) {
        Vector3d forward = attitude.transform(new Vector3d(0, 0, -1));
        Vector3d up = attitude.transform(new Vector3d(0, 1, 0));
        Vector3d right = attitude.transform(new Vector3d(1, 0, 0));
        double speed = velocity.length();
        double pressure = Math.pow(speed / 36, 2);
        double surface = Math.min(2.2, pressure);
        Vector3d airflow = speed > 1.0e-6 ? new Vector3d(velocity).div(speed) : new Vector3d(forward);
        double sideSlip = airflow.dot(right);
        angleOfAttack = Math.atan2(-airflow.dot(up), airflow.dot(forward));

        double ahead = input.aim.dot(forward);
        double vertical = input.aim.dot(up);
        double lateral = input.aim.dot(right);
        double pitch = Math.clamp(Math.atan2(vertical, Math.max(0.12, ahead)) * 2.1, -1, 1);
        double yaw = Math.clamp(0.38 * lateral + input.rudder - sideSlip * 0.45, -1, 1);
        double roll = input.roll == 0 ? bankControl(forward, up, input.aim) : input.roll;

        thrust = approach(thrust, maxThrust(input.throttle), STEP * 31);
        double authority = 1 - Math.clamp((speed - 20) / 35, 0, 1);
        double demandedNozzle = input.vectoring ? pitch * NOZZLE_LIMIT * authority : 0;
        nozzlePitch = approach(nozzlePitch, demandedNozzle, NOZZLE_RATE * STEP);
        // Rear-mounted nozzle pushes the tail down when demanding nose-up torque.
        double deflection = thrust * Math.sin(nozzlePitch);
        double pitchTorque = deflection * 1.65;
        angularRate.x += STEP * (4.4 * surface * pitch + pitchTorque - 2.6 * angularRate.x);
        angularRate.y += STEP * (-3.4 * surface * yaw - 2.9 * angularRate.y);
        angularRate.z += STEP * (-12.0 * surface * roll - 3.2 * angularRate.z);
        double rotationSpeed = angularRate.length();
        if (rotationSpeed > 1.0e-6) {
            attitude.rotateAxis(STEP * rotationSpeed, angularRate.x / rotationSpeed,
                    angularRate.y / rotationSpeed, angularRate.z / rotationSpeed).normalize();
        }

        double liftCoefficient = liftCoefficient(angleOfAttack);
        double lift = Math.clamp(pressure * (GRAVITY / 0.30) * liftCoefficient, -50, 50);
        double drag = pressure * (2.9 + 9.5 * liftCoefficient * liftCoefficient
                + 14 * Math.pow(Math.sin(angleOfAttack), 2) + 11 * sideSlip * sideSlip);
        Vector3d liftDirection = new Vector3d(up).fma(-up.dot(airflow), airflow);
        if (liftDirection.lengthSquared() > 1.0e-8) liftDirection.normalize();
        Vector3d acceleration = new Vector3d(0, -GRAVITY, 0)
                .fma(thrust * Math.cos(nozzlePitch), forward)
                .fma(-deflection, up)
                .fma(lift, liftDirection)
                .fma(-drag, airflow)
                .fma(-Math.min(pressure, 3) * 8 * sideSlip, right);
        velocity.fma(STEP, acceleration);
        double newSpeed = velocity.length();
        if (newSpeed > speedLimit) velocity.mul(speedLimit / newSpeed);
    }

    private static double bankControl(Vector3dc forward, Vector3dc up, Vector3dc aim) {
        Vector3d levelRight = forward.cross(WORLD_UP, new Vector3d());
        if (levelRight.lengthSquared() < 0.02) return 0;
        levelRight.normalize();
        Vector3d levelUp = levelRight.cross(forward, new Vector3d());
        double bank = Math.atan2(up.dot(levelRight), up.dot(levelUp));
        double targetBank = Math.clamp(aim.dot(levelRight) * 1.65, -1.13, 1.13);
        return Math.clamp((targetBank - bank) * 1.55, -1, 1);
    }

    public static double liftCoefficient(double angle) {
        double magnitude = Math.abs(angle);
        double attached = 0.30 + 2.9 * Math.clamp(angle, -STALL_ANGLE, STALL_ANGLE);
        double separated = Math.exp(-Math.max(0, magnitude - STALL_ANGLE) * 4.2);
        return attached * separated;
    }

    private static double maxThrust(double throttle) {
        return Math.clamp(throttle, 0, 1) * 13;
    }

    private static double approach(double current, double target, double rate) {
        return current + Math.clamp(target - current, -rate, rate);
    }

    public void constrainMovement(Vector3dc actualDisplacement) {
        velocity.set(actualDisplacement).div(TICK);
    }

    public Quaterniond attitude() { return new Quaterniond(attitude); }
    public Vector3d velocity() { return new Vector3d(velocity); }
    public Vector3d angularRate() { return new Vector3d(angularRate); }
    public double thrust() { return thrust; }
    public double nozzlePitch() { return nozzlePitch; }
    public double angleOfAttack() { return angleOfAttack; }
}
