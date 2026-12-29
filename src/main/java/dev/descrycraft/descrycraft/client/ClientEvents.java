package dev.descrycraft.descrycraft.client;

import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(modid = dev.descrycraft.descrycraft.Descrycraft.MOD_ID, value = Dist.CLIENT)
public final class ClientEvents {

    private ClientEvents() {
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        ClientCommands.register(event);
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof OptionsScreen options) {
            event.addListener(new OptionsEntry(options));
        }
    }

    @SubscribeEvent
    public static void onScreenRender(ScreenEvent.Render.Pre event) {
        // OptionsScreen repositions existing widgets on resize without firing Init.Post.
        if (event.getScreen() instanceof OptionsScreen options) {
            for (var child : options.children()) {
                if (child instanceof OptionsEntry entry) {
                    entry.reposition(options);
                    break;
                }
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        // 先认引爆，再跑操控：冲击一旦开始，操控那一侧已经什么都不做了（雪花屏阶段
        // 机体归服务端冻结），顺序上谁先谁后不影响结果，但把触发点放在前面读着更顺。
        DroneShake.tick();
        DroneController.tick();
        FittingAnimation.tick();
        DroneHud.sampleFlight();
        FlightGoggles.tick();
        // 旋翼声放在最后：它只读无人机当前的状态，谁先谁后都不影响这一帧的结果。
        DroneSounds.tick();
    }

    /**
     * Runs at the head of {@code Minecraft#tick}, which is the only point early enough to stop the
     * vanilla key handler from opening the inventory or moving the hotbar selection.
     */
    @SubscribeEvent
    public static void onClientTickPre(ClientTickEvent.Pre event) {
        ScopeOverlay.input();
        BayonetOverlay.input();
        PatrolOverlay.input();
        DroneController.swallowUiKeys();
    }

    /** Per frame, so the drone's view follows the mouse at frame rate instead of at 20 Hz. */
    @SubscribeEvent
    public static void onRenderFrame(RenderFrameEvent.Pre event) {
        DroneController.syncLook();
        DroneController.tickFov();
        // 排在转向之后：转向每帧都会把无人机的朝向重写一遍，抖动放到它前面会被覆盖掉。
        DroneShake.frame();
    }

    /**
     * 操控期间把驾驶员本体的反胃/传送门扭曲挡在无人机镜头之外。
     *
     * <p>26.3 两段式渲染：这个事件在所有原版快照抽取完之后触发，{@link DroneVisor} 在这里把
     * 玩家快照里的扭曲字段清零，{@code GameRenderer#renderLevel} 之后只读这份快照，投影矩阵
     * 就不再带驾驶员的反胃/传送门摇晃。快照每帧重抽，不需要成对的"还回去"。
     */
    @SubscribeEvent
    public static void onExtractLevelRenderState(ExtractLevelRenderStateEvent event) {
        DroneVisor.suppressPilotNausea(event.getRenderState());
        BayonetOverlay.distort(event.getRenderState());
        DroneSignal.extract(event.getRenderState());
    }

    /**
     * Opens the view with speed, and yanks it open for an attack run.
     *
     * <p>Fired from {@code ClientHooks#getFieldOfView}, which is the tail of {@code
     * GameRenderer#getFov} - after the configured FOV, after the sprint and teleport animations,
     * and after {@code fovEffectScale} has already had its say. Overwriting the value here is
     * therefore the last word on the projection, which is what makes it safe: nothing downstream
     * recomputes the FOV from the options and throws the change away.
     *
     * <p>Both terms are read rather than the raw flags, so the same hook eases the view back in when
     * a run ends or the drone coasts to a stop instead of cutting it. Both scales are neutral unless
     * this player is flying a drone, so neither can leak into ordinary play.
     */
    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        BayonetOverlay.fov(event);
        if (CameraScreen.live() != null) {
            event.setFOV((float) Math.toDegrees(2 * Math.atan(0.5)));
            return;
        }
        double scale = DroneController.viewFovScale();
        if (scale != 1.0D) {
            event.setFOV((float) (event.getFOV() * scale));
        }
        // 标记覆盖层要自己算透视投影，需要这一帧真正的视场角。只认主视角那一次：
        // ComputeFov 每帧会因为手部渲染、传送动画等原因被调用多次，取值不同的几档，
        // 随手抓最后一次会让屏幕上的标记乱跳。26.3 去掉了 usedConfiguredFov 标志，
        // 改用「事件相机就是主相机」作等价守卫——投影用的正是主视角那一档。
        if (event.getCamera() == event.getRenderer().mainCamera()) {
            if (DroneController.isLinked()) {
                event.setFOV(DroneController.optics().fov(event.getFOV()));
            }
            DroneMarkerOverlay.setFov(event.getFOV());
        }
    }

    /**
     * Leans the pilot's view into a turn and rolls it through a barrel roll.
     *
     * <p>Everything else about the cockpit already moves - the picture opens with speed, the
     * airframe leans for anyone watching it - but without this the pilot's own horizon stays level
     * through every manoeuvre, which is what makes a hard turn read as sliding sideways. The value
     * is zero unless the camera is on a piloted drone, so nothing changes for a player who is
     * merely looking at one, and the reticle stays a screen space overlay rather than being dragged
     * round with the horizon.
     *
     * <p>引爆瞬间的冲击也走这里，理由一样：这三个角是镜头自己的，写在事件上不会碰实体状态，
     * 所以既不会和转向打架，也不会漏到没在开无人机的时候 - {@link DroneShake} 的每一项
     * 在窗口之外都返回精确的 0。
     */
    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (DroneController.isLinked()) {
            DroneOptics optics = DroneController.optics();
            event.setYaw(event.getYaw() + optics.yaw());
            event.setPitch(Math.clamp(event.getPitch() + optics.pitch(), -90.0F, 90.0F));
        }
        float stability = (float) (1.0D / DroneController.optics().zoom());
        float roll = DroneController.cameraRoll(event.getPartialTick()) * stability;
        if (roll != 0.0F) {
            event.setRoll(event.getRoll() + roll);
        }

        float shakePitch = DroneShake.pitchOffset() + DroneController.cameraPitch(event.getPartialTick()) * stability;
        float shakeYaw = DroneShake.yawOffset();
        float shakeRoll = DroneShake.rollOffset();
        if (shakePitch != 0.0F) {
            event.setPitch(event.getPitch() + shakePitch);
        }
        if (shakeYaw != 0.0F) {
            event.setYaw(event.getYaw() + shakeYaw);
        }
        if (shakeRoll != 0.0F) {
            event.setRoll(event.getRoll() + shakeRoll);
        }
        BayonetOverlay.angles(event);
    }

    /**
     * Runs the signal defocus.
     *
     * <p>{@code AFTER_LEVEL} is the last stage of {@code GameRenderer#renderLevel}, which puts it
     * after the world has been drawn but before {@code LevelRenderer#doEntityOutline} composites
     * the glow of every marked entity. That ordering is the whole point: blur here and the world
     * goes soft while the marks stay crisp, blur any later and the blur eats the glow.
     */
    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent.AfterLevel event) {
        DroneSignal.renderLevelStage(event.getLevelRenderState());
    }

    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        DroneController.onMovementInput(event);
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        PatrolScope.prepareHud(event.getGuiGraphics().guiHeight());
        FlightGoggles.tint(event.getGuiGraphics());
        DroneHud.render(event.getGuiGraphics());
        FlightGoggles.render(event.getGuiGraphics());
        ScopeOverlay.reticle(event.getGuiGraphics());
        FittingAnimation.hud(event.getGuiGraphics());
        // 顺序有意：面罩先铺，标记后压。这样预警的红边框落在面罩的青色边框之上，
        // 而箱子标记不会被仪表盘盖住 —— 两者在操控时是同时存在的。
        DroneMarkerOverlay.render(event.getGuiGraphics());
        // 被探测警告画在最上层：它是"立刻看一眼"的信息，压在标记与面罩之上才不会被漏掉。
        DroneDetectWarning.render(event.getGuiGraphics());
        PatrolOverlay.render(event.getGuiGraphics());
        ChargeEffects.render(event.getGuiGraphics());
    }

    /**
     * 退出世界时清掉侦察快照。
     *
     * <p>必须显式清，不能指望服务端再发一条：那些静态字段活在 JVM 里，重新进一个世界时
     * 它们还是上一次的值，屏幕上会凭空冒出上一个存档的箱子标记，直到服务端碰巧发现内容
     * 有变化为止。
     */
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        PatrolOverlay.reset();
        BayonetOverlay.clear();
        ChargeEffects.clear();
        PatrolScope.release();
        DroneMarkerOverlay.clear();
        ScopeOverlay.clear();
        FlightGoggles.clear();
        DroneDetectWarning.clear();
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        // The drone is flown from a first person camera, so the player's own arm and held item
        // must stay out of frame.
        if (DroneController.isLinked() || CameraScreen.live() != null) {
            event.setCanceled(true);
        } else if (PatrolOverlay.firstPerson() && PatrolOverlay.aim() >= .94F
                && net.neoforged.fml.ModList.get().isLoaded("iris")) {
            // Iris reroutes hand submission through its own pipeline; the scope pass supplies
            // the optic and must keep the vanilla weapon out of the magnified view.
            event.setCanceled(true);
        } else {
            PatrolView.render(event);
        }
    }

    @SubscribeEvent
    public static void onTurn(CalculatePlayerTurnEvent event) {
        PatrolOverlay.turn(event);
        BayonetOverlay.turn(event);
    }

    /**
     * While piloting, the player body is nowhere near whatever the drone is looking at, so letting
     * vanilla act on a click would use items, place blocks or swing at thin air. Every click is
     * swallowed here; a right click is re-sent to the server as a reach from the drone instead.
     */
    @SubscribeEvent
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (PatrolOverlay.held() && (event.isAttack() || BayonetOverlay.busy() && event.isUseItem())) {
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        if (FittingAnimation.active()) {
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        if (!DroneController.isLinked()) {
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(false);
        if (event.isUseItem()
                && event.getHand() == InteractionHand.MAIN_HAND
                && DroneController.beginInteract()) {
            DroneController.requestInteract();
        }
    }

    /** The hotbar is out of frame while piloting, so scrolling it would just be a blind change. */
    @SubscribeEvent
    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        if (DroneController.isLinked()) {
            DroneController.optics().scroll(event.getScrollDeltaY());
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderGuiLayer(RenderGuiLayerEvent.Pre event) {
        if (PatrolOverlay.firstPerson() && VanillaGuiLayers.CROSSHAIR.equals(event.getName())) {
            event.setCanceled(true);
            return;
        }
        if (!DroneController.isLinked()) {
            return;
        }
        Identifier name = event.getName();
        // The visor draws its own reticle and its own bottom strip, and the vanilla experience bar
        // sits exactly where that strip goes, so both are taken out of the way while piloting.
        // 26.3 把经验条并进了 contextual info bar（不再有独立的 EXPERIENCE_BAR 层），
        // 所以这里挡的是 CONTEXTUAL_INFO_BAR；经验等级数字仍是单独一层。
        if (VanillaGuiLayers.CROSSHAIR.equals(name)
                || VanillaGuiLayers.CONTEXTUAL_INFO_BAR.equals(name)
                || VanillaGuiLayers.EXPERIENCE_LEVEL.equals(name)) {
            event.setCanceled(true);
        }
    }
}
