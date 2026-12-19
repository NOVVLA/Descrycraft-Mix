package dev.descrycraft.descrycraft.client;

import com.mojang.math.Axis;
import dev.descrycraft.descrycraft.item.PatrolItem;
import dev.descrycraft.descrycraft.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Matrix4f;

import static dev.descrycraft.descrycraft.client.PatrolOverlay.ease;

final class PatrolView {
    static final float UNIT = .043F;
    static final float RADIUS = 1.25F * UNIT;
    static final float DEPTH = .141F;

    private static void draw(RenderHandEvent event, String part) {
        var mc = Minecraft.getInstance();
        var stack = ModItems.PATROL.get().getDefaultInstance();
        stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("descrycraft", "patrol_" + part));
        var state = new ItemStackRenderState();
        mc.getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.NONE, mc.level, mc.player, 0);
        state.submit(event.getPoseStack(), event.getSubmitNodeCollector(), event.getPackedLight(), OverlayTexture.NO_OVERLAY, 0);
    }

    static void render(RenderHandEvent event) {
        if (!PatrolOverlay.firstPerson()) return;
        event.setCanceled(true);
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        var mc = Minecraft.getInstance();
        float tick = mc.player.tickCount + event.getPartialTick();
        float t = PatrolOverlay.shot(tick);
        float r = PatrolOverlay.reload(tick);
        float kick = 2 * ease(t / .65F) * ease((5.4F - t) / 4.75F);
        float shift = ease(r / .19F) * ease((1 - r) / .2F);
        float aim = PatrolOverlay.aim();
        if (aim >= .94F && net.neoforged.fml.ModList.get().isLoaded("iris")) return;
        float hip = 1 - Math.min(1, aim / .94F);
        float side = mc.player.getMainArm() == HumanoidArm.LEFT ? -1 : 1;
        float fit = BayonetOverlay.fittingTime(tick);
        float lift = BayonetOverlay.fitting() ? ease(fit / .24F) * ease((1 - fit) / .22F) : 0;
        float rush = BayonetOverlay.rush();
        float thrust = BayonetOverlay.thrust();
        float arc = 4 * rush * (1 - rush);
        float sway = rush * (1 - thrust) * (float) Math.sin(System.nanoTime() / 55_000_000.0);
        float carry = 1 - lift;
        var pose = event.getPoseStack();
        pose.pushPose();
        // Undo the vanilla bow swing and view bob. The eyepiece is the pivot of every pose.
        pose.setIdentity();
        pose.mulPose(mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.viewRotationMatrix.invert(new Matrix4f()));
        // The tip stays near the sight line while the stock sweeps out and up.
        float x = .215F - .21F * shift - .22F * lift + .03F * rush + .085F * arc - .135F * thrust;
        float y = -.174F + .145F * shift + .019F * kick - .205F * lift + .516F * rush - .231F * thrust;
        float z = -.292F * hip - .076F * shift + .062F * kick * hip - .565F * lift - .55F * rush - .32F * thrust;
        pose.translate(side * hip * (x + .009F * sway), hip * (y + .009F * sway * sway), -DEPTH + z);
        float yaw = 17 - 10 * carry + 13 * shift - 16 * lift + 4 * rush + 2 * arc - 4 * thrust;
        float pitch = 9 - 6 * carry - 17 * shift + 63 * lift - 7 * rush + 3.5F * thrust + .38F * sway;
        pose.rotateDegrees(Axis.YP, side * hip * yaw);
        pose.rotateDegrees(Axis.XP, hip * pitch + kick * (2 + 6 * hip));
        pose.rotateDegrees(Axis.ZP, side * hip * (-4 + 32 * shift + 16 * lift - 19 * rush + 12 * thrust));
        float size = 16 * UNIT * (1 - .265F * lift);
        pose.scale(size, size, size);
        float pivot = 1 + (side - 1) * hip;
        pose.translate(2.7F * pivot / 16, -1.73F / 16, -6.03F / 16);
        draw(event, "body");

        if (BayonetOverlay.fitting() ? fit > .16F
                : PatrolItem.fixed(mc.player.getMainHandItem())) {
            float draw = BayonetOverlay.fitting() ? ease((fit - .16F) / .33F) : 1;
            float align = BayonetOverlay.fitting() ? ease((fit - .43F) / .23F) : 1;
            float seat = BayonetOverlay.fitting() ? ease((fit - .65F) / .12F) : 1;
            float snap = (float) Math.sin(seat * Math.PI);
            pose.pushPose();
            pose.translate(side * (1 - align) * (17 - 7 * draw) / 16,
                    (-.22F - 3 * (1 - align) + .42F * snap) / 16,
                    (25 - 46.1F * draw - 3.6F * (1 - seat) + .32F * snap) / 16);
            pose.rotateDegrees(Axis.YP, side * (1 - align) * (78 - 56 * draw));
            pose.rotateDegrees(Axis.ZP, side * (1 - align) * -38);
            draw(event, "bayonet");
            pose.popPose();
        }

        pose.pushPose();
        float cycle = ease(t / .9F) * ease((2.9F - t) / 2);
        pose.translate(0, 0, (4.3F * shift + 2.7F * cycle) / 16);
        draw(event, "bolt");
        pose.popPose();

        if (t > .45F && t < 6) {
            float u = (t - .45F) / 5.55F;
            pose.pushPose();
            pose.translate((1 + 17 * u) / 16, (2 + 16*u - 22*u*u) / 16, (1 + u) / 16);
            pose.rotateDegrees(Axis.YP, 420 * u);
            pose.rotateDegrees(Axis.XP, 150 * u);
            draw(event, "case");
            pose.popPose();
        }
        if (r >= .19F && r < .80F && PatrolOverlay.added() > 0) {
            float index = (r - .19F) / .61F * PatrolOverlay.added();
            float u = 1 - ease(index - (float) Math.floor(index));
            pose.pushPose();
            pose.translate(4 * u / 16, (1.05F + 6 * u) / 16, (u - .08F) / 16);
            pose.rotateDegrees(Axis.XP, -30 * u);
            draw(event, "round");
            pose.popPose();
        }
        pose.popPose();

    }
}
