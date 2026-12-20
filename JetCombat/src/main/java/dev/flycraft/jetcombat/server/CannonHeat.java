package dev.flycraft.jetcombat.server;

final class CannonHeat {
    static final int MAX = 100;
    private static final int PER_SHOT = 20;
    private static final int REARM_AT = 30;
    private static final int COOLING_PER_TICK = 3;
    private static final int COOLING_DELAY = 9;
    private static final int SHOT_INTERVAL = 4;

    private int heat;
    private int ticksSinceShot = COOLING_DELAY;
    private boolean overheated;

    void tick() {
        if (ticksSinceShot < COOLING_DELAY) {
            ticksSinceShot++;
        }
        if (ticksSinceShot >= COOLING_DELAY) {
            heat = Math.max(0, heat - COOLING_PER_TICK);
            if (heat <= REARM_AT) {
                overheated = false;
            }
        }
    }

    boolean tryFire() {
        if (overheated || ticksSinceShot < SHOT_INTERVAL) {
            return false;
        }
        heat = Math.min(MAX, heat + PER_SHOT);
        overheated = heat == MAX;
        ticksSinceShot = 0;
        return true;
    }

    int value() {
        return heat;
    }

    boolean overheated() {
        return overheated;
    }
}
