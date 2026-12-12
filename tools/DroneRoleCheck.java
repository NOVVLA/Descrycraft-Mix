import dev.descrycraft.descrycraft.item.DroneModules;

/** All installed masks with sampled disabled subsets on both hulls. No Minecraft runtime required. */
public final class DroneRoleCheck {
    public static void main(String[] args) {
        for (int flag : DroneModules.FLAGS) {
            boolean recon = DroneModules.has(flag, DroneModules.RECON_ONLY);
            if (DroneModules.supports(false, flag) == DroneModules.has(flag, DroneModules.PAYLOADS) || DroneModules.supports(true, flag) == recon) {
                throw new AssertionError("Wrong hull for " + flag);
            }
        }
        for (boolean attack : new boolean[] {false, true}) {
            if (DroneModules.supports(attack, 1) || DroneModules.supports(attack, 2)
                    || DroneModules.supports(attack, DroneModules.SPEED | DroneModules.FOLLOW)) {
                throw new AssertionError("Accepted retired or composite flag");
            }
            for (int mask = 0; mask < 262144; mask++) {
                for (int off = 0; off < 262144; off += 137) {
                    int result = DroneModules.running(mask, off, attack);
                    int allowed = attack ? 4 | 8 | 16 | 256 | 3072 | 8192 : 1020 | 4096 | 8192;
                    allowed |= DroneModules.LURE | DroneModules.BROADCAST | DroneModules.JET;
                    if (!attack && (mask & ~off & DroneModules.SURVEY) != 0) allowed |= DroneModules.GAUSSIAN;
                    if ((mask & ~off & 2048) != 0) allowed &= ~1024;
                    if (result != (mask & ~off & allowed)) {
                        throw new AssertionError("Unexpected active set for " + mask + "/" + off);
                    }
                }
            }
        }
        int first = DroneModules.SIGNAL_MK1;
        int second = DroneModules.SIGNAL_MK2;
        if (DroneModules.canRemove(first | second, first) || !DroneModules.canRemove(first, first)
                || DroneModules.canRemove(0, first) || !DroneModules.canRemove(first | second, second)) {
            throw new AssertionError("Invalid removal order");
        }
        System.out.println("Drone role checks passed");
    }
}
