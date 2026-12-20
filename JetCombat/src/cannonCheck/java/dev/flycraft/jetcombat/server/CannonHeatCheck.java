package dev.flycraft.jetcombat.server;

public final class CannonHeatCheck {
    public static void main(String[] args) {
        var cannon = new CannonHeat();
        for (int shot = 1; shot <= 5; shot++) {
            require(cannon.tryFire(), "Expected shot " + shot);
            require(cannon.value() == shot * 20, "Heat must rise once per shot");
            require(!cannon.tryFire(), "A second shot in the same tick must be blocked");
            if (shot < 5) tick(cannon, 4);
        }
        require(cannon.overheated(), "Burst must overheat the cannon");
        tick(cannon, 8);
        require(cannon.value() == 100 && !cannon.tryFire(), "Cooling delay must hold heat");
        tick(cannon, 24);
        require(cannon.value() == 28 && !cannon.overheated(), "Lockout must last until heat is at most 30");
        require(cannon.tryFire() && cannon.value() == 48, "Cannon must rearm after cooling");
        tick(cannon, 100);
        require(cannon.value() == 0, "Heat must settle at zero");
        System.out.println("Verified cannon cadence, heat cap, cooling delay, overheat lockout and rearm.");
    }

    private static void tick(CannonHeat cannon, int ticks) {
        for (int i = 0; i < ticks; i++) cannon.tick();
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
