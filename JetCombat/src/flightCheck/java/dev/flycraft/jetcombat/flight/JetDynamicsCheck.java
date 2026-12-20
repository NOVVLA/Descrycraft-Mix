package dev.flycraft.jetcombat.flight;

import org.joml.Quaterniond;
import org.joml.Vector3d;

public final class JetDynamicsCheck {
    private static final Vector3d NORTH = new Vector3d(0, 0, -1);
    private static final double CRUISE = (2.9 + 9.5 * 0.30 * 0.30) / 13;

    public static void main(String[] args) {
        cruise();
        rollAndTurn();
        arcAndStall();
        noThrustNoVectoring();
        vectoring();
        System.out.println("Verified P1 trim, three-axis inertia, banked turns, stall, engine-out glide and low-speed TVC.");
    }

    private static void cruise() {
        JetDynamics jet = aircraft(36, CRUISE);
        Vector3d position = new Vector3d();
        for (int i = 0; i < 240; i++) {
            position.add(jet.step(input(NORTH, 0, 0, CRUISE, false), 72));
            near(jet.attitude().lengthSquared(), 1, 1e-10, "Normalized quaternion");
        }
        near(position.y, 0, 0.01, "Level trim");
        near(jet.velocity().length(), 36, 0.01, "Cruise speed");
        jet.constrainMovement(new Vector3d(0.5, 0, 0));
        near(jet.velocity().x, 10, 1e-8, "Clipped movement feeds back into velocity");
    }

    private static void rollAndTurn() {
        JetDynamics straight = aircraft(36, CRUISE);
        JetDynamics banked = new JetDynamics(new Quaterniond().rotateZ(-Math.PI / 3),
                new Vector3d(0, 0, -36), CRUISE);
        banked.step(input(NORTH, 0, 0, CRUISE, false), 72);
        straight.step(input(NORTH, 0, 0, CRUISE, false), 72);
        require(banked.velocity().x > 0.25 && Math.abs(straight.velocity().x) < 1e-9,
                "Right bank must redirect lift into a right turn");

        JetDynamics rolling = aircraft(52, 0.65);
        double largestStep = 0;
        boolean inverted = false;
        for (int i = 0; i < 40; i++) {
            var old = rolling.attitude();
            rolling.step(input(NORTH, 1, 0, 0.65, false), 72);
            var pose = rolling.attitude();
            double dot = old.x * pose.x + old.y * pose.y + old.z * pose.z + old.w * pose.w;
            largestStep = Math.max(largestStep, 2 * Math.acos(Math.min(1, Math.abs(dot))));
            inverted |= pose.transform(new Vector3d(0, 1, 0)).y < -0.95;
        }
        require(inverted && largestStep < 0.5, "Roll passes inverted continuously");
        double rollRate = Math.abs(rolling.angularRate().z);
        rolling.step(input(NORTH, 0, 0, 0.65, false), 72);
        require(Math.abs(rolling.angularRate().z) > 0.15 * rollRate, "Angular rate cannot snap to zero");

        JetDynamics yaw = aircraft(36, CRUISE);
        yaw.step(input(NORTH, 0, 1, CRUISE, false), 72);
        require(yaw.angularRate().y < 0 && yaw.attitude().transform(new Vector3d(NORTH)).x > 0,
                "Right rudder must turn toward local right");
    }

    private static void arcAndStall() {
        JetDynamics jet = aircraft(36, CRUISE);
        Vector3d dive = new Vector3d(0, -0.66, -0.75).normalize();
        Vector3d path = new Vector3d();
        for (int i = 0; i < 75; i++) path.add(jet.step(input(dive, 0, 0, CRUISE, false), 72));
        require(path.y < -20 && jet.velocity().length() > 38, "Dive trades height for speed");
        Vector3d climb = new Vector3d(0, 0.5, -0.866).normalize();
        for (int i = 0; i < 8; i++) jet.step(input(climb, 0, 0, CRUISE, false), 72);
        require(jet.attitude().transform(new Vector3d(NORTH)).dot(jet.velocity().normalize()) < 0.999,
                "Nose and actual path remain separate during a pull-up");
        double peak = JetDynamics.liftCoefficient(0.30);
        require(JetDynamics.liftCoefficient(0.60) < 0.4 * peak, "Lift fades after stall");
    }

    private static void noThrustNoVectoring() {
        JetDynamics plain = aircraft(35, 0);
        JetDynamics vectored = aircraft(35, 0);
        double height = 200;
        double priorEnergy = 9.81 * height + 0.5 * 35 * 35;
        Vector3d aim = new Vector3d(0, -0.18, -0.984).normalize();
        for (int i = 0; i < 70; i++) {
            var a = plain.step(input(aim, 0, 0, 0, false), 72);
            var b = vectored.step(input(aim, 0, 0, 0, true), 72);
            near(a.distance(b), 0, 1e-10, "TVC has no effect without thrust");
            require(vectored.thrust() == 0, "Engine-out thrust");
            height += a.y;
            double energy = 9.81 * height + 0.5 * plain.velocity().lengthSquared();
            require(energy <= priorEnergy + 1e-5, "Power-off glide cannot add mechanical energy");
            priorEnergy = energy;
        }
        require(height < 199, "Power-off flight must lose altitude");
    }

    private static void vectoring() {
        double lowPlain = pitchResponse(16, false);
        double lowVectored = pitchResponse(16, true);
        double highPlain = pitchResponse(64, false);
        double highVectored = pitchResponse(64, true);
        require(lowVectored > 1.25 * lowPlain, "TVC must help pitch at low speed");
        require(highVectored / highPlain < lowVectored / lowPlain, "TVC benefit must taper at high speed");
        System.out.printf("Pitch-rate peaks at 16 and 64 blocks/s (TVC off/on): %.2f/%.2f, %.2f/%.2f rad/s.%n",
                lowPlain, lowVectored, highPlain, highVectored);
    }

    private static double pitchResponse(double speed, boolean vectoring) {
        JetDynamics jet = aircraft(speed, 0.75);
        Vector3d aim = new Vector3d(0, 0.7, -0.714).normalize();
        double peak = 0;
        for (int i = 0; i < 16; i++) {
            double lastNozzle = jet.nozzlePitch();
            jet.step(input(aim, 0, 0, 0.75, vectoring), 72);
            require(Math.abs(jet.nozzlePitch()) <= Math.toRadians(22.00001), "Nozzle angle limit");
            require(Math.abs(jet.nozzlePitch() - lastNozzle) <= Math.toRadians(5.00001), "Nozzle slew limit");
            peak = Math.max(peak, jet.angularRate().x);
        }
        return peak;
    }

    private static JetDynamics aircraft(double speed, double throttle) {
        return new JetDynamics(new Quaterniond(), new Vector3d(0, 0, -speed), throttle);
    }

    private static JetDynamics.Input input(Vector3d aim, double roll, double rudder, double throttle, boolean vectoring) {
        return new JetDynamics.Input(aim, roll, rudder, throttle, vectoring);
    }

    private static void near(double value, double expected, double tolerance, String message) {
        require(Math.abs(value - expected) <= tolerance, message + ": " + value);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
