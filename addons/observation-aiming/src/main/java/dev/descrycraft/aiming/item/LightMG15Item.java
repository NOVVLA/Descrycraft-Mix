package dev.descrycraft.aiming.item;

import dev.descrycraft.aiming.AmmoComponents;
import dev.descrycraft.aiming.ObservationAiming;
import java.util.WeakHashMap;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

public final class LightMG15Item extends Item {
    private static final Map<ServerPlayer, Long> LAST_SHOT = new WeakHashMap<>();
    public LightMG15Item(Properties properties) { super(properties); }
    public static int rounds(ItemStack stack) { return stack.getOrDefault(AmmoComponents.ROUNDS.get(), 0); }
    // A zero-valued component represents a mounted, spent drum. Absence means no drum.
    public static boolean hasDrum(ItemStack stack) { return stack.has(AmmoComponents.ROUNDS.get()); }

    @Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player.isShiftKeyDown() && hasDrum(stack) && rounds(stack) == 0) {
            if (!level.isClientSide()) {
                stack.remove(AmmoComponents.ROUNDS.get());
                player.getInventory().placeItemBackInInventory(new ItemStack(ObservationAiming.ASSAULT_DRUM.get()),
                        net.minecraft.util.Prediction.SERVER_ONLY);
                player.inventoryMenu.broadcastChanges();
            }
            return InteractionResult.CONSUME;
        }
        if (player.getOffhandItem().is(ObservationAiming.ASSAULT_DRUM.get())) {
            var drum = player.getOffhandItem();
            if (AssaultDrumItem.rounds(drum) == 0) {
                player.sendOverlayMessage(Component.translatable("item.descryaiming.drum_empty"));
                return InteractionResult.FAIL;
            }
            if (hasDrum(stack)) {
                player.sendOverlayMessage(Component.translatable("item.descryaiming.drum_already"));
                return InteractionResult.FAIL;
            }
            if (!level.isClientSide()) {
                stack.set(AmmoComponents.ROUNDS.get(), AssaultDrumItem.rounds(drum));
                drum.shrink(1);
                player.inventoryMenu.broadcastChanges();
            }
            return InteractionResult.CONSUME;
        }
        if (rounds(stack) == 0) {
            player.sendOverlayMessage(Component.translatable(hasDrum(stack) ? "item.descryaiming.drum_already" : "item.descryaiming.no_drum"));
            return InteractionResult.FAIL;
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }
    @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return 72000; }
    @Override public ItemUseAnimation getUseAnimation(ItemStack stack) { return ItemUseAnimation.NONE; }
    @Override public boolean isBarVisible(ItemStack stack) { return rounds(stack) > 0; }
    @Override public int getBarWidth(ItemStack stack) { return Math.round(13F * rounds(stack) / 100); }
    @Override public int getBarColor(ItemStack stack) { return 0xDBB452; }

    public static boolean braced(Player player) {
        if (!player.isShiftKeyDown() || !player.onGround()) return false;
        // Probe the actual collision surface, including diagonal and partial blocks.
        Vec3 front = player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(.86));
        var level = player.level();
        var surface = level.clip(new ClipContext(front.add(0, 1.45, 0), front.add(0, .93, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return surface.getType() == HitResult.Type.BLOCK
                && surface.getDirection() == net.minecraft.core.Direction.UP
                && Math.abs(surface.getLocation().y - front.y - 1) < .06
                && level.noCollision(new AABB(front.add(-.08, 1.06, -.08), front.add(.08, 1.7, .08)));
    }

    public static void shoot(ServerPlayer player) {
        var stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof LightMG15Item) || !player.isAlive() || player.isSpectator()
                || rounds(stack) <= 0 || (player.isUsingItem() && player.getUseItem() != stack)) return;
        long now = player.level().getGameTime();
        if (now - LAST_SHOT.getOrDefault(player, Long.MIN_VALUE / 2) < 2) return;
        LAST_SHOT.put(player, now);
        var level = player.level();
        Vec3 from = player.getEyePosition();
        Vec3 look = player.getViewVector(1);
        Vec3 side = Vec3.directionFromRotation(0, player.getYRot() + 90);
        Vec3 up = side.cross(look).normalize();
        boolean aimed = player.isUsingItem() && player.getTicksUsingItem() >= 4;
        double scatter = aimed ? (braced(player) ? .0075 : .032) : .28;
        Vec3 direction = look.add(side.scale((player.getRandom().nextDouble() - .5) * scatter))
                .add(up.scale((player.getRandom().nextDouble() - .5) * scatter)).normalize();
        Vec3 end = from.add(direction.scale(128));
        var block = level.clip(new ClipContext(from, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, CollisionContext.empty()));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
        var hit = ProjectileUtil.getEntityHitResult(level, player, from, end,
                new AABB(from, end).inflate(.3),
                e -> e instanceof LivingEntity living && living.isAlive() && !living.isSpectator()
                        && e != player && e.isPickable(), 0F);
        stack.set(AmmoComponents.ROUNDS.get(), rounds(stack) - 1);
        player.level().playSound(null, player.blockPosition(), SoundEvents.CROSSBOW_SHOOT,
                SoundSource.PLAYERS, .6F, .9F + player.getRandom().nextFloat() * .12F);
        if (hit != null && hit.getEntity() instanceof LivingEntity living
                && (!(living instanceof Player victim) || player.canHarmPlayer(victim))) {
            living.hurtServer(level, level.damageSources().playerAttack(player), 5.5F);
        }
        player.inventoryMenu.broadcastChanges();
    }
}
