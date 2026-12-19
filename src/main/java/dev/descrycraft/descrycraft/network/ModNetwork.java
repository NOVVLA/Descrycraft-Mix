package dev.descrycraft.descrycraft.network;

import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.server.DroneSettings;
import dev.descrycraft.descrycraft.server.ScopeMarks;
import dev.descrycraft.descrycraft.server.DroneFitting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class ModNetwork {
    public static final String VERSION = "19";

    private ModNetwork() {
    }

    /**
     * 三个方向各注册各的。
     *
     * <p>服务端 -> 客户端的包在客户端上带着真正的处理逻辑注册（见
     * {@code DescrycraftClient#registerPayloads}），但<b>专用服务器上还得再登记一次编码器</b>：
     * 注册表是发送侧唯一的编码器来源 —— {@code NetworkRegistry#getCodec} 在查不到登记时
     * 直接返回 {@code null}，于是服务器发出去的每一个快照都会编码失败。客户端那份注册只在
     * 客户端存在，专用服务器上没人替它登记。
     *
     * <p>这里给的是永远不会被调用的空处理：服务器不会收到自己发出的客户端包。写成
     * {@code DEDICATED_SERVER} 分支而不是无条件登记，是因为客户端上两处都会跑，重复登记
     * 会直接抛 "already registered"。
     */
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(VERSION);
        registrar.playToServer(ScanRequest.TYPE, ScanRequest.STREAM_CODEC, ScanRequest::handle);
        registrar.playToServer(FireControlShot.TYPE, FireControlShot.STREAM_CODEC, FireControlShot::handle);
        registrar.playToServer(CameraClose.TYPE, CameraClose.STREAM_CODEC, CameraClose::handle);
        registrar.playToServer(LaunchRequest.TYPE, LaunchRequest.STREAM_CODEC, LaunchRequest::handle);
        registrar.playToServer(FitRequest.TYPE, FitRequest.STREAM_CODEC, DroneFitting::request);
        registrar.playToServer(DroneActionPayload.TYPE, DroneActionPayload.STREAM_CODEC, ModNetwork::handleAction);
        registrar.playToServer(DroneMovePayload.TYPE, DroneMovePayload.STREAM_CODEC, ModNetwork::handleMove);
        registrar.playToServer(DroneLoadoutPayload.TYPE, DroneLoadoutPayload.STREAM_CODEC,
                ModNetwork::handleLoadout);

        if (FMLEnvironment.getDist() == Dist.DEDICATED_SERVER) {
            registrar.playToClient(ScanState.TYPE, ScanState.STREAM_CODEC, ModNetwork::ignore);
            registrar.playToClient(DroneLinkPayload.TYPE, DroneLinkPayload.STREAM_CODEC, ModNetwork::ignore);
            registrar.playToClient(DroneScanPayload.TYPE, DroneScanPayload.STREAM_CODEC, ModNetwork::ignore);
            registrar.playToClient(CameraAlbum.TYPE, CameraAlbum.STREAM_CODEC, ModNetwork::ignore);
            registrar.playToClient(ScopePayload.TYPE, ScopePayload.STREAM_CODEC, ModNetwork::ignore);
            registrar.playToClient(ModelView.TYPE, ModelView.STREAM_CODEC, ModNetwork::ignore);
            registrar.playToClient(RackStatus.TYPE, RackStatus.STREAM_CODEC, ModNetwork::ignore);
            registrar.playToClient(BayonetState.TYPE, BayonetState.STREAM_CODEC, ModNetwork::ignore);
            registrar.playToClient(BayonetEvent.TYPE, BayonetEvent.STREAM_CODEC, ModNetwork::ignore);
            registrar.playToClient(GogglePayload.TYPE, GogglePayload.STREAM_CODEC, ModNetwork::ignore);
            registrar.playToClient(FleetPayload.TYPE, FleetPayload.STREAM_CODEC, ModNetwork::ignore);
            registrar.playToClient(FitProgress.TYPE, FitProgress.STREAM_CODEC, ModNetwork::ignore);
            registrar.playToClient(SmokePayload.TYPE, SmokePayload.STREAM_CODEC, ModNetwork::ignore);
            registrar.playToClient(DroneAlertPayload.TYPE, DroneAlertPayload.STREAM_CODEC, ModNetwork::ignore);
        }
    }

    /** 专用服务器上客户端包的占位处理。它不会被调用 —— 服务器不会收到客户端包。 */
    private static <T extends CustomPacketPayload> void ignore(T payload, IPayloadContext context) {
        // 故意为空。
    }

    public static void sendLinkState(ServerPlayer player, int droneId, boolean linked) {
        PacketDistributor.sendToPlayer(player, new DroneLinkPayload(droneId, linked));
    }

    // ------------------------------------------------------------------ server bound

    /**
     * {@return the drone behind {@code droneId}, but only if this player is the one flying it}
     *
     * <p>Every cockpit message has to pass through this first. The id is chosen by the client, so
     * without the pilot half of the check anyone could drive somebody else's airframe simply by
     * guessing a number.
     *
     * <p>引爆后的雪花屏阶段一并挡住。那时候链路还在（镜头正停在残骸上等着画面烧完），
     * 但机体已经炸了：再让驾驶员用它的触及距离去开门、或者往服务端报位移，都是在操作一具残骸。
     */
    @Nullable
    private static ReconDroneEntity piloted(ServerLevel level, ServerPlayer player, int droneId) {
        return level.getEntity(droneId) instanceof ReconDroneEntity drone
                && drone.isPilotedBy(player)
                && !drone.isDetonated()
                ? drone
                : null;
    }

    /**
     * 改装界面上的一次开关。
     *
     * <p>客户端只发「翻哪一位、要开还是要关」，掩码由这里重算 —— 见
     * {@link DroneLoadoutPayload} 的说明。规则和界面那一侧是同一套
     * （{@code DroneModules#isSatisfied} / {@code #pruneUnsatisfied}），所以两边算出来的
     * 结果一致，客户端那个只是预演。
     */
    private static void handleLoadout(DroneLoadoutPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        InteractionHand hand = payload.offHand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack stack = player.getItemInHand(hand);
        if (!DroneModules.isDrone(stack)) {
            return;
        }

        int installed = DroneModules.of(stack);
        int flag = payload.flag();
        // 只接受「装着的、单独的一位」。多位的值没有任何一次点击会产生它。
        if (Integer.bitCount(flag) != 1 || !DroneModules.has(installed, flag)) {
            return;
        }
        if (payload.remove()) {
            ItemStack board = DroneModules.remove(stack, flag);
            if (!board.isEmpty()) {
                player.getInventory().placeItemBackInInventory(board, Prediction.SERVER_ONLY);
                player.containerMenu.broadcastChanges();
            }
            return;
        }
        if (!DroneModules.supports(DroneModules.attackHull(stack), flag)) {
            return;
        }

        int active = DroneModules.activeOf(stack);
        if (payload.enabled()) {
            // 前置没满足就不许开。界面上那颗开关本来就是灰的，这一条是防改包。
            if (!DroneModules.isSatisfied(active | flag, flag)) {
                return;
            }
            active |= flag;
        } else {
            active &= ~flag;
        }
        // 关掉一个前置要连它的下游一起关，否则掩码会描述出一个跑不起来的配装。
        active = DroneModules.pruneUnsatisfied(active);
        DroneModules.setOff(stack, installed & ~active);
        player.containerMenu.broadcastChanges();
    }

    private static void handleAction(DroneActionPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        ServerLevel level = player.level();

        switch (payload.action()) {
            case DroneActionPayload.ACTION_BAYONET, DroneActionPayload.ACTION_WIND, DroneActionPayload.ACTION_RELEASE ->
                    dev.descrycraft.descrycraft.server.BayonetCharge.request(player, payload.action(), payload.droneId());
            case DroneActionPayload.ACTION_LOCK_TARGET ->
                    dev.descrycraft.descrycraft.server.BayonetCharge.toggleLock(player);
            case DroneActionPayload.ACTION_PATROL, DroneActionPayload.ACTION_RELOAD ->
                    dev.descrycraft.descrycraft.item.PatrolItem.action(player, payload.action() == DroneActionPayload.ACTION_RELOAD);
            case DroneActionPayload.ACTION_ENTER -> {
                ReconDroneEntity drone = ReconDroneEntity.findLinkable(level, player, payload.droneId());
                if (drone == null) {
                    player.sendOverlayMessage(Component.translatable("message.descrycraft.no_drone"));
                    return;
                }
                if (drone.isPiloted() && !drone.isPilotedBy(player)) {
                    player.sendOverlayMessage(Component.translatable("message.descrycraft.busy"));
                    return;
                }
                // Drop any other link this player holds first.
                releasePlayerLink(level, player);
                drone.setPilotId(player.getId());
                drone.setDeltaMovement(Vec3.ZERO);
                sendLinkState(player, drone.getId(), true);
            }
            case DroneActionPayload.ACTION_MARK, DroneActionPayload.ACTION_SPOT ->
                    ScopeMarks.mark(player, payload.action() == DroneActionPayload.ACTION_SPOT);
            case DroneActionPayload.ACTION_SCOUT, DroneActionPayload.ACTION_LURE, DroneActionPayload.ACTION_IMPACT -> {
                BlockPos point = ScopeMarks.waypoint(player, payload.markId());
                boolean sent = point != null && LaunchRequest.authorized(player)
                        && level.getEntity(payload.droneId()) instanceof ReconDroneEntity drone
                        && drone.dispatch(player, point, payload.action());
                player.sendOverlayMessage(Component.translatable(sent ? "scope.descrycraft.sent" : "scope.descrycraft.unavailable"));
            }
            case DroneActionPayload.ACTION_SPACING -> {
                if (LaunchRequest.authorized(player) && level.getEntity(payload.droneId()) instanceof ReconDroneEntity drone
                        && drone.isOwnedBy(player) && drone.swarm.leaderId() >= 0) {
                    drone.swarm.cycleSpacing();
                    dev.descrycraft.descrycraft.item.RemoteItem.open(player);
                }
            }
            case DroneActionPayload.ACTION_EXIT -> {
                releasePlayerLink(level, player);
                sendLinkState(player, -1, false);
            }
            case DroneActionPayload.ACTION_THROW -> throwOne(level, player);
            case DroneActionPayload.ACTION_RECALL -> recall(player, payload.droneId());
            case DroneActionPayload.ACTION_INTERACT -> interact(level, player, payload.droneId());
            case DroneActionPayload.ACTION_CHARGE -> charge(level, player, payload.droneId());
            case DroneActionPayload.ACTION_DETONATE -> detonate(level, player, payload.droneId());
            case DroneActionPayload.ACTION_MODEL -> {
                var drone = piloted(level, player, payload.droneId());
                if (drone != null) drone.compute.toggle(player, drone);
            }
            case DroneActionPayload.ACTION_FOLLOW -> toggleFollow(level, player);
            default -> {
            }
        }
    }

    /**
     * Attack run request.
     *
     * <p>Deliberately thin. Everything that decides whether the run may happen - the warhead
     * being fitted, the caller being the pilot, the cooldown - lives in
     * {@link ReconDroneEntity#startCharge}, on the authority side. This only has to stop a request
     * for somebody else's drone from reaching that check.
     */
    private static void charge(ServerLevel level, ServerPlayer player, int droneId) {
        if (level.getEntity(droneId) instanceof ReconDroneEntity drone) {
            drone.startCharge(player);
        }
    }

    /**
     * 手动引爆请求。和冲刺一样薄：权限、模块、是否正在冲刺都在
     * {@link ReconDroneEntity#detonateManually} 里判定。
     */
    private static void detonate(ServerLevel level, ServerPlayer player, int droneId) {
        if (level.getEntity(droneId) instanceof ReconDroneEntity drone) {
            drone.detonateManually(player);
        }
    }

    /**
     * Right click from the cockpit. The reach is cast from the drone rather than from the operator,
     * so the pilot can hold a door open for the drone to fly through. Only door-like blocks react;
     * boats, beds, chests, workbenches and everything else stay out of reach by design.
     */
    private static void interact(ServerLevel level, ServerPlayer player, int droneId) {
        ReconDroneEntity drone = piloted(level, player, droneId);
        if (drone == null) {
            return;
        }
        MinecraftServer server = player.level().getServer();
        if (server == null || !DroneSettings.get(server).isDoorInteraction()) {
            return;
        }

        // Each member checks its own reach. A shared door must toggle only once.
        var touched = new java.util.HashSet<net.minecraft.core.BlockPos>();
        for (var member : drone.swarm.members()) interactDoor(level, player, member, touched);
    }

    private static void interactDoor(ServerLevel level, ServerPlayer player, ReconDroneEntity drone,
                                     java.util.Set<net.minecraft.core.BlockPos> touched) {
        Vec3 eye = drone.getEyePosition();
        Vec3 end = eye.add(drone.getViewVector(1.0F).scale(ReconDroneEntity.INTERACT_RANGE));
        BlockHitResult hit = level.clip(new ClipContext(
                eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, drone));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockState state = level.getBlockState(hit.getBlockPos());
        Block block = state.getBlock();
        if (!(block instanceof DoorBlock
                || block instanceof TrapDoorBlock
                || block instanceof FenceGateBlock)) {
            return;
        }

        var pos = hit.getBlockPos();
        if (block instanceof DoorBlock && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)
                == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER) pos = pos.below();
        if (!touched.add(pos)) return;

        // Runs the vanilla open/close logic: state flip, sound and the BLOCK_OPEN game event.
        boolean wasOpen = state.getValue(BlockStateProperties.OPEN);
        state.useWithoutItem(level, player, hit);
        if (level.getBlockState(hit.getBlockPos()).getValue(BlockStateProperties.OPEN) == wasOpen) {
            // Iron doors and anything else that refused the interaction: nothing to echo.
            return;
        }
        echoDoorSound(player, block, !wasOpen);
    }

    /**
     * Re-sends the door sound straight to the pilot.
     *
     * <p>This is not a distance problem, and it is worth spelling out because the obvious reading
     * is wrong. {@code DoorBlock#playSound} hands the player to {@code Level#playSound} as the
     * <em>except</em> argument, and that overload turns a Player argument into a recipient to
     * exclude from the broadcast. The pilot is therefore filtered out of the vanilla sound no
     * matter how close they are standing - opening a door from the cockpit is silent by
     * construction. The echo is unconditional; the vanilla broadcast still covers everyone else.
     */
    private static void echoDoorSound(ServerPlayer player, Block block, boolean opening) {
        SoundEvent sound;
        if (block instanceof DoorBlock door) {
            sound = opening ? door.type().doorOpen() : door.type().doorClose();
        } else if (block instanceof FenceGateBlock gate) {
            sound = opening ? gate.openSound : gate.closeSound;
        } else if (block == Blocks.IRON_TRAPDOOR) {
            sound = opening ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE;
        } else {
            // TrapDoorBlock keeps its BlockSetType private, so fall back to the vanilla wooden pair.
            sound = opening ? SoundEvents.WOODEN_TRAPDOOR_OPEN : SoundEvents.WOODEN_TRAPDOOR_CLOSE;
        }
        // 26.3 删了 playNotifySound。它原本就是给本人发一个位于玩家自身位置的音效包，
        // 这里直接发同一个包，语义不变：只发给驾驶员本人，而不是 level.playSound 的"除本人外广播"。
        player.connection.send(new ClientboundSoundPacket(
                Holder.direct(sound), SoundSource.BLOCKS,
                player.getX(), player.getY(), player.getZ(),
                1.0F, 0.9F + player.getRandom().nextFloat() * 0.1F,
                player.getRandom().nextLong()));
    }

    private static void recall(ServerPlayer player, int id) {
        ReconDroneEntity drone = id < 0 ? ReconDroneEntity.findDeployed(player)
                : player.level().getEntity(id) instanceof ReconDroneEntity selected && selected.isOwnedBy(player)
                ? selected : null;
        if (drone == null) {
            player.sendOverlayMessage(Component.translatable("message.descrycraft.nothing_to_recall"));
            return;
        }
        // Winding in takes a few seconds now, and the drone is frozen while it happens - so this
        // only starts the process. The completion message is sent when it actually lands.
        if (drone.swarm.recall()) {
            player.sendOverlayMessage(Component.translatable("message.descrycraft.recalling"));
        }
    }

    /**
     * 切换跟随。不收 droneId：服务端自己找放飞者名下的那一架 —— 这个键的意义就是
     * 玩家在别处做别的事时也能用，那时他并不知道也不关心机体的实体 id。
     */
    private static void toggleFollow(ServerLevel level, ServerPlayer player) {
        ReconDroneEntity drone = ReconDroneEntity.findDeployed(player);
        if (drone == null) {
            return;
        }
        // 跟随是一块板子的功能，不是机体自带的。没装就明确说一声，别让玩家以为键坏了。
        if (!drone.hasModule(DroneModules.FOLLOW)) {
            player.sendOverlayMessage(
                    Component.translatable("message.descrycraft.follow_no_module"));
            return;
        }
        boolean following = drone.toggleFollow(player);
        player.sendOverlayMessage(Component.translatable(
                following ? "message.descrycraft.follow_on" : "message.descrycraft.follow_off"));
    }

    private static void handleMove(DroneMovePayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        ServerLevel level = player.level();
        ReconDroneEntity drone = piloted(level, player, payload.droneId());
        if (drone == null) {
            return;
        }
        // 雪花屏阶段机体已经炸了，位置由服务端冻结。这时候驾驶员那侧还会继续发包，
        // 直接丢掉，否则镜头会被拖回它最后飞过的地方。
        if (drone.isDetonated()) {
            return;
        }
        // 没装电池的机体不接受操控：客户端那边已经不发了，这一条是防改包 —— 位置和朝向
        // 都不该由玩家决定。装电池走的是 shift+右键，和驾驶是两条路。
        if (!drone.hasBattery()) {
            return;
        }
        // One packet per tick. A stock client sends exactly one; anything more is a client trying
        // to buy speed, because MAX_STEP bounds a single packet rather than the packet rate.
        if (!drone.claimMoveSlot(drone.tickCount)) {
            return;
        }
        if (drone.hasModule(DroneModules.GAUSSIAN)) {
            drone.survey.setLens(Byte.toUnsignedInt(payload.verticalFov()), Byte.toUnsignedInt(payload.aspect64()) / 64.0);
        }
        if (drone.hasModule(DroneModules.MODEL))
            drone.compute.lens(Byte.toUnsignedInt(payload.verticalFov()), Byte.toUnsignedInt(payload.aspect64()) / 64.0);

        if (drone.jet()) {
            drone.steerJet(payload.yRot(), payload.xRot(), payload.throttleInput());
            return;
        }
        Vec3 target = new Vec3(payload.x(), payload.y(), payload.z());
        if (!Double.isFinite(target.x) || !Double.isFinite(target.y) || !Double.isFinite(target.z)) {
            return;
        }
        // On a charge the server owns the position; the client's reported position is discarded.
        // Do NOT run the ordinary MAX_STEP test against it first: the server flies 1.45 blocks/tick,
        // while the client chases a delayed position echo. A few ticks of network latency can put
        // those two copies more than 1.8 blocks apart, dropping legitimate steering packets and
        // making small corrections land in jerks. Ownership, finite coordinates and the one-packet-
        // per-tick limit have already been checked. steerCharge validates the angles and clamps
        // them to the server's cone. The leash is skipped for the committed run as before.
        if (drone.isCharging()) {
            drone.setRoll(payload.roll());
            drone.steerCharge(player, payload.yRot(), payload.xRot());
            return;
        }

        // In ordinary flight the client does own movement, so keep the per-packet speed and
        // block-collision checks exactly as before. Only the charge skips this position check.
        Vec3 from = drone.position();
        double stepSqr = from.distanceToSqr(target);
        if (stepSqr > ReconDroneEntity.MAX_STEP * ReconDroneEntity.MAX_STEP) {
            return;
        }

        // Cosmetic roll is only applied after ordinary flight passes its movement checks.
        drone.setRoll(payload.roll());

        // 链路距离：越线是"飞不出去"，不是把玩家从座舱里踢出来。
        //
        // ⚠️ 这里以前是 drone.disconnectPilot() —— 玩家一顶着上限往外飞就被弹出画面，只剩无人机
        // 自己在天上（冲刺撞击尤其明显，那条 run 本来就允许飞出链路）。用户明确不要这个行为
        // （2026-10-17）：超距应该拦在移动这一侧，画面继续留着，让"信号丢失"那两档读得出来。
        //
        // 夹取规则放在实体上，客户端在自己的本地移动里用同一条（见 DroneController#fly），
        // 两边读的是同一个 linkRange()（同步过的模块掩码），所以不需要额外通信。
        // 返回 null 表示这一步整个拒掉（机体已经在圈外、这一步只会把它往回拽），但朝向照旧接受 ——
        // 顶在圈上的时候玩家还得能转头。
        Vec3 clamped = ReconDroneEntity.clampToLeash(from, target, player.position(), drone.linkRange());
        if (clamped == null) {
            drone.setYRot(payload.yRot());
            drone.setXRot(payload.xRot());
            drone.setDeltaMovement(Vec3.ZERO);
            return;
        }
        target = clamped;

        // Blocks are resolved here the same way Entity#move resolves them, by sweeping the
        // airframe's own bounding box along the requested delta. A stock client has already run
        // that exact sweep before it sent the position, so for it this is a no-op; a client that
        // claims to be on the far side of a wall gets clamped to the wall instead of through it.
        Vec3 delta = drone.avoidScannedTerrain(target.subtract(from));
        Vec3 allowed = delta.lengthSqr() == 0.0D
                ? delta
                : Entity.collideBoundingBox(drone, delta, drone.getBoundingBox(), level, List.of());

        allowed = drone.clipSling(allowed);
        drone.setPos(from.x + allowed.x, from.y + allowed.y, from.z + allowed.z);
        drone.setYRot(payload.yRot());
        drone.setXRot(payload.xRot());
        drone.clampToWorld(level);
        drone.setDeltaMovement(Vec3.ZERO);
    }

    /**
     * Drops whatever link this player is holding.
     *
     * <p>There is never more than one, but the link is found by search rather than by remembering
     * an id: a drone can be left behind by a disconnect, and a stale id would leave it listening
     * to a player who has long since moved on to something else.
     */
    private static void releasePlayerLink(ServerLevel level, ServerPlayer player) {
        for (var drone : ReconDroneEntity.fleet(player)) {
            if (drone.level() == level && drone.isPilotedBy(player)) {
                drone.setPilotId(-1);
                drone.setRoll(0);
            }
        }
    }

    private static void throwOne(ServerLevel level, ServerPlayer player) {
        if (ReconDroneEntity.atDeploymentLimit(player)) {
            player.sendOverlayMessage(Component.translatable("message.descrycraft.limit", ReconDroneEntity.MAX_DEPLOYED));
            return;
        }
        Inventory inventory = player.getInventory();
        int selected = inventory.getSelectedSlot();
        ItemStack stack = inventory.getItem(selected);
        if (!DroneModules.isDrone(stack)) {
            stack = ItemStack.EMPTY;
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack candidate = inventory.getItem(slot);
                if (DroneModules.isDrone(candidate)) {
                    stack = candidate;
                    break;
                }
            }
        }
        if (stack.isEmpty()) {
            player.sendOverlayMessage(Component.translatable("message.descrycraft.no_item"));
            return;
        }
        ReconDroneEntity.throwFrom(level, player, stack);
    }
}
