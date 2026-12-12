package dev.descrycraft.descrycraft.item;

import dev.descrycraft.descrycraft.registry.ModDataComponents;
import dev.descrycraft.descrycraft.registry.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The drone's loadout, as a bit mask on the drone's item stack.
 *
 * <p>A mask rather than a list of stacks: the drone is a single item, so there is no room for a
 * container of fitted parts, and a mask is what makes "one of each, and only in the right order"
 * fall out of plain arithmetic instead of a pile of special cases.
 *
 * <p>Every module carries one bit. Ordering is expressed by
 * {@link DroneModuleItem#requires()} rather than by position in the mask, so adding a third module
 * later is a new bit plus a prerequisite, and nothing else has to change.
 */
public final class DroneModules {

    /** Legacy save only. Bit 1 was the old mount, bit 2 identifies converted drone stacks. */
    public static final int LEGACY_ATTACK = 2;
    /** Signal booster, first tier: thirty-two more blocks of link. */
    public static final int SIGNAL_MK1 = 4;
    /** Signal booster, second tier: another thirty-two. Needs {@link #SIGNAL_MK1} fitted first. */
    public static final int SIGNAL_MK2 = 8;
    /** Governor removal: raises the cruise ceiling to the speed module's target. */
    public static final int SPEED = 16;
    /** Optional range and field-of-view upgrade. */
    public static final int RECON_BOOST = 32;
    /** Radar: tells the owner when hostiles - and players - are closing in. */
    public static final int ALERT_RADAR = 64;
    /** Container scanner: marks chests, barrels and the like on the owner's screen. */
    public static final int CONTAINER_MARKER = 128;
    /**
     * Follow package: the drone flies the owner's own trail instead of hovering where it was left.
     *
     * <p>It does not need {@link #RECON_BOOST}: following is about where the drone goes, not about
     * how far it can see, so a short-sighted airframe can still keep up with you.
     */
    public static final int FOLLOW = 256;

    public static final int GIMBAL = 512;
    public static final int HIGH_EXPLOSIVE = 1024;
    public static final int SMOKE = 2048;
    public static final int SURVEY = 4096;
    public static final int SLING = 8192;
    public static final int BROADCAST = 16384;
    public static final int JET = 32768;
    public static final int GAUSSIAN = 65536;
    public static final int LURE = 131072;
    public static final int COMPUTE = 1 << 18;
    // Configuration travels in the existing synced loadout, not as a removable board.
    public static final int MODEL = 1 << 19;
    public static final int JET_LIFE = 6000 * 10;
    public static final int PAYLOADS = HIGH_EXPLOSIVE | SMOKE;
    public static final int RECON_ONLY = GAUSSIAN | SURVEY | GIMBAL | RECON_BOOST | ALERT_RADAR | CONTAINER_MARKER;

    public static boolean supports(boolean attack, int flag) {
        return flag != MODEL && Integer.bitCount(flag) == 1 && has(ALL, flag) && !has(flag, attack ? RECON_ONLY : PAYLOADS);
    }

    public static int running(int installed, int off, boolean attack) {
        int active = installed & ALL & ~off & (attack ? ~RECON_ONLY : ~PAYLOADS);
        if (!has(active, SURVEY)) active &= ~GAUSSIAN;
        if (!has(active, COMPUTE)) active &= ~MODEL;
        // Malformed old stacks never combine effects.
        return has(active, SMOKE) ? active & ~HIGH_EXPLOSIVE : active;
    }

    /**
     * Every bit this build knows about.
     *
     * <p>Two places need the whole set rather than one flag: the entity masks what it syncs to the
     * client, and the drone's tooltip walks the fitted bits. Both used to spell the flags out by
     * hand, which silently drops a new module the moment one is added - so they read this instead.
     */
    public static final int ALL = LURE | BROADCAST | JET | GAUSSIAN | SURVEY | SLING | PAYLOADS | GIMBAL | SIGNAL_MK1 | SIGNAL_MK2 | SPEED
            | RECON_BOOST | ALERT_RADAR | CONTAINER_MARKER | FOLLOW | COMPUTE | MODEL;

    /**
     * The same flags, in the order they should be listed.
     *
     * <p>Declaration order is not usable here - the constants are primitives and carry no order of
     * their own - so the sequence is written out once and shared by the tooltip and the item
     * lookup below. It matches the creative tab's order, so a drone's tooltip lists its modules in
     * the same sequence the player picked them up in.
     */
    public static final int[] FLAGS = {SURVEY, GAUSSIAN, LURE, SLING, HIGH_EXPLOSIVE, SMOKE, GIMBAL, RECON_BOOST, CONTAINER_MARKER, ALERT_RADAR,
            SIGNAL_MK1, SIGNAL_MK2, SPEED, FOLLOW, BROADCAST, JET, COMPUTE};

    public static boolean programmable(ItemStack stack) {
        return stack.getCount() == 1 && (stack.is(ModItems.COMPUTE_MODULE.get())
                || isDrone(stack) && has(of(stack), COMPUTE));
    }

    public static void program(ItemStack stack, boolean enabled) {
        if (!programmable(stack)) return;
        set(stack, enabled ? of(stack) | MODEL : of(stack) & ~MODEL);
        setOff(stack, offOf(stack) & ~MODEL);
    }

    public static Component modelName(ItemStack stack) {
        return Component.translatable(has(of(stack), MODEL) ? "compute.descrycraft.model" : "compute.descrycraft.empty");
    }

    private DroneModules() {
    }

    /** {@return the mask of modules fitted to the given drone stack, or zero if it is bare} */
    public static int of(ItemStack stack) {
        Integer mask = stack.get(ModDataComponents.DRONE_MODULES.get());
        return mask == null ? 0 : mask & ALL;
    }

    public static boolean isDrone(ItemStack stack) {
        return stack.getItem() instanceof ReconDroneItem;
    }

    public static boolean attackHull(ItemStack stack) {
        Integer stored = stack.get(ModDataComponents.DRONE_MODULES.get());
        return stack.is(ModItems.ATTACK_DRONE.get()) || (stored != null && has(stored, LEGACY_ATTACK));
    }

    /**
     * {@return the fitted modules switched off at the loadout screen}
     *
     * <p>Kept apart from {@link #of} rather than folded into it: "fitted" and "running" are two
     * different questions. The bench must still refuse a second copy of a module that is merely
     * switched off, and the screen must be able to show a part that is present but idle. Only
     * {@link #activeOf} folds the two together, and that is what gameplay reads.
     */
    public static int offOf(ItemStack stack) {
        Integer mask = stack.get(ModDataComponents.DRONE_MODULES_OFF.get());
        return mask == null ? 0 : mask;
    }

    /** {@return the modules actually running: fitted, minus the ones switched off} */
    public static int activeOf(ItemStack stack) {
        return running(of(stack), offOf(stack), attackHull(stack));
    }

    /**
     * Writes a mask onto a drone stack.
     *
     * <p>An empty mask clears the component rather than storing a zero. Two bare drones should be
     * identical stacks - storing an explicit zero would make them differ, and stacks that differ
     * refuse to merge in an inventory.
     */
    private static void set(ItemStack stack, int mask) {
        mask &= ALL;
        if (stack.is(ModItems.RECON_DRONE.get()) && attackHull(stack)) {
            mask |= LEGACY_ATTACK;
        }
        if (mask == 0) {
            stack.remove(ModDataComponents.DRONE_MODULES.get());
        } else {
            stack.set(ModDataComponents.DRONE_MODULES.get(), mask);
        }
    }

    public static void install(ItemStack stack, int flag) {
        if (flag == GAUSSIAN && !has(activeOf(stack), SURVEY)) return;
        if (supports(attackHull(stack), flag) && !(has(flag, PAYLOADS) && has(of(stack), PAYLOADS))) {
            set(stack, of(stack) | flag);
        }
    }

    public static int jetWear(ItemStack drone) {
        return Math.clamp(drone.getOrDefault(ModDataComponents.JET_WEAR.get(), 0), 0, JET_LIFE - 1);
    }

    public static void setJetWear(ItemStack drone, int wear) {
        if (wear > 0 && has(of(drone), JET)) drone.set(ModDataComponents.JET_WEAR.get(), wear);
        else drone.remove(ModDataComponents.JET_WEAR.get());
    }

    public static boolean canRemove(int installed, int flag) {
        return flag != MODEL && Integer.bitCount(flag) == 1 && has(ALL, flag) && has(installed, flag)
                && !(flag == SIGNAL_MK1 && has(installed, SIGNAL_MK2))
                && !(flag == SURVEY && has(installed, GAUSSIAN));
    }

    public static ItemStack remove(ItemStack stack, int flag) {
        if (!isDrone(stack) || stack.getCount() != 1 || !canRemove(of(stack), flag)) {
            return ItemStack.EMPTY;
        }
        ItemStack board = moduleStack(flag);
        if (!board.isEmpty()) {
            if (flag == COMPUTE) {
                program(board, has(of(stack), MODEL));
                program(stack, false);
            }
            if (flag == JET) {
                board.setDamageValue(jetWear(stack));
                stack.remove(ModDataComponents.JET_WEAR.get());
            }
            set(stack, of(stack) & ~flag);
            setOff(stack, offOf(stack) & of(stack));
        }
        return board;
    }

    /** Writes the switched-off mask; zero clears the component, for the same reason as {@link #set}. */
    public static void setOff(ItemStack stack, int mask) {
        mask &= ALL & ~MODEL;
        if (mask == 0) {
            stack.remove(ModDataComponents.DRONE_MODULES_OFF.get());
        } else {
            stack.set(ModDataComponents.DRONE_MODULES_OFF.get(), mask & ALL);
        }
    }

    public static boolean has(int mask, int flag) {
        return (mask & flag) != 0;
    }

    /** {@return a fresh drone item carrying the given loadout} */
    public static ItemStack droneStack(int mask, boolean attack) {
        ItemStack stack = new ItemStack(attack ? ModItems.ATTACK_DRONE.get() : ModItems.RECON_DRONE.get());
        set(stack, mask);
        return stack;
    }

    /** {@return the item that installs the given single-bit flag, or an empty stack} */
    public static ItemStack moduleStack(int flag) {
        return switch (flag) {
            case COMPUTE -> new ItemStack(ModItems.COMPUTE_MODULE.get());
            case LURE -> new ItemStack(ModItems.LURE_MODULE.get());
            case SURVEY -> new ItemStack(ModItems.SURVEY.get());
            case GAUSSIAN -> new ItemStack(ModItems.GAUSSIAN_MODULE.get());
            case SLING -> new ItemStack(ModItems.SLING.get());
            case HIGH_EXPLOSIVE -> new ItemStack(ModItems.HIGH_EXPLOSIVE.get());
            case SMOKE -> new ItemStack(ModItems.SMOKE.get());
            case GIMBAL -> new ItemStack(ModItems.GIMBAL_MODULE.get());
            case SIGNAL_MK1 -> new ItemStack(ModItems.SIGNAL_MODULE_MK1.get());
            case SIGNAL_MK2 -> new ItemStack(ModItems.SIGNAL_MODULE_MK2.get());
            case BROADCAST -> new ItemStack(ModItems.BROADCAST_MODULE.get());
            case JET -> new ItemStack(ModItems.JET_MODULE.get());
            case SPEED -> new ItemStack(ModItems.SPEED_MODULE.get());
            case RECON_BOOST -> new ItemStack(ModItems.RECON_BOOST_MODULE.get());
            case ALERT_RADAR -> new ItemStack(ModItems.ALERT_RADAR_MODULE.get());
            case CONTAINER_MARKER -> new ItemStack(ModItems.CONTAINER_MARKER_MODULE.get());
            case FOLLOW -> new ItemStack(ModItems.FOLLOW_MODULE.get());
            default -> ItemStack.EMPTY;
        };
    }

    /**
     * {@return the bits {@code flag} requires before it may run}
     *
     * <p>Read off the module item, so the prerequisite table stays in one place - the same
     * {@link DroneModuleItem#requires()} the bench uses to gate installation.
     */
    public static int requiresOf(int flag) {
        ItemStack module = moduleStack(flag);
        return module.getItem() instanceof DroneModuleItem board ? board.requires() : 0;
    }

    /** {@return whether every prerequisite of {@code flag} is present in {@code active}} */
    public static boolean isSatisfied(int active, int flag) {
        int need = requiresOf(flag);
        return (active & need) == need;
    }

    /**
     * Switches modules off until every remaining one has its prerequisites met.
     *
     * <p>Turning off a prerequisite has to take its dependants with it, or the mask would describe
     * a state the game cannot run - a signal booster II with no booster I under it. Rather than
     * refusing the click, the dependants are switched off too and the screen shows them greyed
     * out: the player can see exactly what a part was holding up.
     *
     * @return the mask with every unsatisfiable module cleared
     */
    public static int pruneUnsatisfied(int active) {
        int result = active;
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int flag : FLAGS) {
                if (!has(result, flag) || isSatisfied(result, flag)) {
                    continue;
                }
                result &= ~flag;
                changed = true;
            }
        }
        return result;
    }

    /**
     * {@return the display names of the modules in {@code mask}, in {@link #FLAGS} order}
     *
     * <p>Read off the module items rather than from a second set of language keys, so a new module
     * is picked up here as soon as it is registered. Used to spell out a prerequisite on the
     * module's own tooltip.
     */
    public static List<Component> names(int mask) {
        List<Component> names = new ArrayList<>();
        for (int flag : FLAGS) {
            if (!has(mask, flag)) {
                continue;
            }
            ItemStack module = moduleStack(flag);
            if (!module.isEmpty()) {
                names.add(module.getHoverName());
            }
        }
        return names;
    }
}
