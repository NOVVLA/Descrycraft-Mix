package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.descrycraft.descrycraft.mixin.ScanLivingRendererAccess;
import dev.descrycraft.descrycraft.network.GogglePayload.Splat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Refines server-visible returns against loaded render geometry. Never substitutes hitboxes. */
final class ScanModels {
    @FunctionalInterface private interface Alpha { boolean visible(double u, double v); }
    record Triangle(Vec3 a, Vec3 b, Vec3 c, double au, double av, double bu, double bv, double cu, double cv, Alpha alpha) {}
    private static final java.util.LinkedHashMap<net.minecraft.resources.Identifier,
            com.mojang.blaze3d.platform.NativeImage> skins = new java.util.LinkedHashMap<>();

    static void clear() { skins.values().forEach(com.mojang.blaze3d.platform.NativeImage::close); skins.clear(); }

    private static Alpha skin(net.minecraft.resources.Identifier texture) {
        var pixels = skins.get(texture);
        if (pixels == null) {
            try (var stream = Minecraft.getInstance().getResourceManager().open(texture)) {
                pixels = com.mojang.blaze3d.platform.NativeImage.read(stream);
                if (skins.size() >= 64) skins.pollFirstEntry().getValue().close();
                skins.put(texture, pixels);
            } catch (java.io.IOException error) { return (u,v) -> false; }
        }
        var image = pixels;
        return (u,v) -> (image.getPixel(Math.clamp((int) (u * image.getWidth()), 0, image.getWidth()-1),
                Math.clamp((int) (v * image.getHeight()), 0, image.getHeight()-1)) >>> 24) >= 32;
    }

    private static Vec3 vector(org.joml.Vector3fc v) { return new Vec3(v.x(), v.y(), v.z()); }

    static Vec3 intersection(Vec3 origin, Vec3 direction, Triangle triangle) {
        Vec3 e1 = triangle.b.subtract(triangle.a), e2 = triangle.c.subtract(triangle.a);
        Vec3 h = direction.cross(e2);
        double determinant = e1.dot(h);
        if (Math.abs(determinant) < 1e-10) return null;
        Vec3 s = origin.subtract(triangle.a);
        double u = s.dot(h) / determinant;
        if (u < 0 || u > 1) return null;
        Vec3 q = s.cross(e1);
        double v = direction.dot(q) / determinant;
        if (v < 0 || u + v > 1) return null;
        if (!triangle.alpha.visible(triangle.au * (1-u-v) + triangle.bu*u + triangle.cu*v,
                triangle.av * (1-u-v) + triangle.bv*u + triangle.cv*v)) return null;
        double distance = e2.dot(q) / determinant;
        return distance > .001 ? origin.add(direction.scale(distance)) : null;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static List<Triangle> living(LivingEntity entity) {
        var mc = Minecraft.getInstance();
        if (!(mc.getEntityRenderDispatcher().getRenderer(entity) instanceof LivingEntityRenderer renderer)) return List.of();
        var state = (LivingEntityRenderState) renderer.createRenderState();
        renderer.extractRenderState(entity, state, 1);
        var model = renderer.getModel();
        model.setupAnim(state);
        Alpha texture = skin(renderer.getTextureLocation(state));
        var pose = new PoseStack();
        Vec3 origin = entity.position().add(renderer.getRenderOffset(state));
        if (state.bedOrientation != null) {
            var direction = state.bedOrientation;
            pose.translate(-direction.getStepX() * (state.eyeHeight - .1), 0,
                    -direction.getStepZ() * (state.eyeHeight - .1));
        }
        pose.scale(state.scale, state.scale, state.scale);
        var access = (ScanLivingRendererAccess) renderer;
        access.descrycraft$scanRotations(state, pose, state.bodyRot, state.scale);
        pose.scale(-1, -1, 1);
        access.descrycraft$scanScale(state, pose);
        pose.translate(0, -1.501, 0);
        var triangles = new ArrayList<Triangle>();
        model.root().visit(pose, (part, name, number, cube) -> {
            var node = model.root();
            if (!node.visible) return;
            if (!name.isEmpty()) for (String child : name.substring(1).split("/")) {
                node = node.getChild(child);
                if (!node.visible) return;
            }
            if (node.skipDraw) return;
            for (var polygon : cube.polygons) {
                var vertices = new Vec3[4];
                int i = 0;
                for (var vertex : polygon.vertices()) {
                    var p = part.pose().transformPosition(vertex.worldX(), vertex.worldY(), vertex.worldZ(), new Vector3f());
                    vertices[i++] = origin.add(p.x, p.y, p.z);
                }
                var uv = polygon.vertices();
                triangles.add(new Triangle(vertices[0], vertices[1], vertices[2], uv[0].u(), uv[0].v(),
                        uv[1].u(), uv[1].v(), uv[2].u(), uv[2].v(), texture));
                triangles.add(new Triangle(vertices[0], vertices[2], vertices[3], uv[0].u(), uv[0].v(),
                        uv[2].u(), uv[2].v(), uv[3].u(), uv[3].v(), texture));
            }
        });
        return triangles;
    }

    private static List<Triangle> block(BlockPos pos) {
        var mc = Minecraft.getInstance();
        var state = mc.level.getBlockState(pos);
        var parts = new ArrayList<BlockStateModelPart>();
        mc.getModelManager().getBlockStateModelSet().get(state).collectParts(
                mc.level, pos, state, RandomSource.create(state.getSeed(pos)), parts);
        Vec3 offset = Vec3.atLowerCornerOf(pos).add(state.getOffset(pos));
        var result = new ArrayList<Triangle>();
        var directions = new ArrayList<Direction>();
        directions.add(null);
        directions.addAll(List.of(Direction.values()));
        for (var part : parts) for (var direction : directions) for (var quad : part.getQuads(direction)) {
            Vec3 a = vector(quad.position0()).add(offset), b = vector(quad.position1()).add(offset);
            Vec3 c = vector(quad.position2()).add(offset), d = vector(quad.position3()).add(offset);
            var sprite = quad.materialInfo().sprite();
            Alpha texture = (u,v) -> (sprite.getPixelARGB(0,
                    Math.clamp((int) ((u - sprite.getU0()) / (sprite.getU1()-sprite.getU0()) * sprite.contents().width()),
                            0, sprite.contents().width()-1),
                    Math.clamp((int) ((v - sprite.getV0()) / (sprite.getV1()-sprite.getV0()) * sprite.contents().height()),
                            0, sprite.contents().height()-1)) >>> 24) >= 32;
            double[] u = new double[4], v = new double[4];
            for (int i = 0; i < 4; i++) {
                u[i] = net.minecraft.client.model.geom.builders.UVPair.unpackU(quad.packedUV(i));
                v[i] = net.minecraft.client.model.geom.builders.UVPair.unpackV(quad.packedUV(i));
            }
            result.add(new Triangle(a,b,c,u[0],v[0],u[1],v[1],u[2],v[2],texture));
            result.add(new Triangle(a,c,d,u[0],v[0],u[2],v[2],u[3],v[3],texture));
        }
        return result;
    }

    static List<Splat> refine(List<Splat> observations, Vec3 eye) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return List.of();
        var blocks = new HashMap<BlockPos, List<Triangle>>();
        var bodies = new HashMap<Integer, List<Triangle>>();
        var result = new ArrayList<Splat>(observations.size());
        for (var hit : observations) {
            List<Triangle> triangles;
            try {
                if (hit.living()) {
                    if (!(mc.level.getEntity(hit.entityId()) instanceof LivingEntity entity)) continue;
                    triangles = bodies.computeIfAbsent(hit.entityId(), id -> living(entity));
                } else {
                    if (!mc.level.hasChunkAt(hit.pos())) continue;
                    // Fluid surfaces have no baked mesh. Their server hit already uses the fluid shape.
                    if (!mc.level.getBlockState(hit.pos()).getFluidState().isEmpty()) { result.add(hit); continue; }
                    triangles = blocks.computeIfAbsent(hit.pos(), ScanModels::block);
                }
            } catch (RuntimeException unsupported) {
                // Custom renderers without model geometry are omitted, never drawn as a box.
                continue;
            }
            Vec3 ray = hit.point().subtract(eye).normalize(), nearest = null;
            double distance = Double.MAX_VALUE;
            for (var triangle : triangles) {
                Vec3 point = intersection(eye, ray, triangle);
                if (point != null && point.distanceToSqr(eye) < distance) {
                    nearest = point;
                    distance = point.distanceToSqr(eye);
                }
            }
            if (nearest == null) continue;
            // Only refine the already-authorized surface, never march into hidden blocks.
            if (!hit.living() && nearest.distanceToSqr(hit.point()) > 2) continue;
            result.add(Splat.of(hit.living() ? BlockPos.containing(nearest) : hit.pos(), nearest,
                    hit.living() ? null : Direction.from3DDataValue(hit.normal()), hit.full(), hit.focused(),
                    hit.solid(), hit.entityId()));
        }
        return result;
    }
}
