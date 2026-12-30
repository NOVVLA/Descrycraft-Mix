package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import dev.descrycraft.descrycraft.camera.CameraRay;
import dev.descrycraft.descrycraft.camera.Photograph;
import dev.descrycraft.descrycraft.camera.Photograph.Subject;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Develop a still exactly once per page. Only the local resource pack supplies textures and models. */
final class PhotoPrint {
    private final boolean copper;
    private final int w, h;
    private final int[] rgb;
    private final float[] depth;
    private int[] layerRgb;
    private float[] layerDepth;
    private final Map<Identifier, NativeImage> skins = new HashMap<>();

    private PhotoPrint(boolean copper) {
        this.copper = copper;
        w = copper ? PlateFiles.WIDTH : 640;
        h = w * 5 / 8;
        rgb = new int[w * h];
        depth = new float[w * h];
    }

    static DynamicTexture develop(Photograph photo, boolean copper) {
        var print = new PhotoPrint(copper);
        try {
            print.background(photo);
            for (var subject : photo.subjects()) print.draw(subject);
            NativeImage image = new NativeImage(print.w, print.h, false);
            for (int i = 0; i < print.rgb.length; i++) {
                int color = print.rgb[i];
                if (copper) {
                    int luma = (red(color) * 3 + green(color) * 6 + blue(color)) / 10;
                    int grain = (Integer.rotateLeft(i * 0x9e3779b9, 11) & 15) - 7;
                    int l = Math.clamp(luma + grain, 0, 255);
                    color = color(29 + 225 * l / 255, 16 + 193 * l / 255, 11 + 142 * l / 255);
                }
                image.setPixel(i % print.w, i / print.w, color | 0xFF000000);
            }
            return new DynamicTexture(() -> "Descrycraft field photograph", image);
        } finally {
            print.skins.values().forEach(NativeImage::close);
        }
    }

    private void background(Photograph shot) {
        if (copper) {
            for (int i = 0; i < rgb.length; i++) {
                int p = (i / w / 4) * Photograph.WIDTH + (i % w) / 4;
                int v = p < shot.image().length() ? shot.image().get(p) : 0;
                rgb[i] = (v & 255) * 0x010101;
                depth[i] = (v >>> 8) / 128F;
            }
            return;
        }
        int[] cells = new int[CameraRay.MASK + 1];
        for (int i = 0; i < shot.image().length(); i++) {
            int hit = shot.image().get(i);
            cells[hit & CameraRay.MASK] = hit;
        }
        var models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        var textures = new TextureAtlasSprite[256];
        for (int i = 0; i < shot.palette().size(); i++) {
            var block = BuiltInRegistries.BLOCK.getValue(shot.palette().get(i));
            if (block != null) textures[i] = models.getParticleMaterial(block.defaultBlockState()).sprite();
        }
        var ray = new CameraRay();
        CameraRay.Cells lookup = key -> cells[key];
        long time = shot.time() % 24000;
        boolean night = time > 13000 && time < 23000;
        for (int i = 0; i < rgb.length; i++) {
            int x = i % w, y = i / w;
            int hit = ray.trace(lookup, false, (x + 0.5 - w / 2) / h, (h / 2 - y - 0.5) / h);
            var sprite = textures[(hit >> 17) & 255];
            depth[i] = (float) ray.depth;
            if (hit == 0 || sprite == null) {
                rgb[i] = night ? 0x15203A : color(116 + y / 4, 167 + y / 6, 226 + y / 16);
                continue;
            }
            int u = sprite.contents().width(), v = sprite.contents().height();
            int pixel = sprite.getPixelARGB(0, Math.clamp((int) (u * ray.u), 0, u - 1),
                    Math.clamp((int) (v * ray.v), 0, v - 1));
            float shade = (0.38F + (hit >> 25 & 15) * 0.04F) * (ray.side == 0 ? 0.74F : ray.side == 1 ? 1 : 0.88F);
            rgb[i] = shade(pixel, shade);
        }
    }

    private record Vertex(float x, float y, float invZ, float u, float v) {}

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void draw(Subject subject) {
        var mc = Minecraft.getInstance();
        var type = BuiltInRegistries.ENTITY_TYPE.getValue(subject.type());
        if (type == null || mc.level == null) {
            silhouette(subject);
            return;
        }
        try {
            // A detached model instance. Never add it to ClientLevel or look up the original mob.
            if (!(type.create(mc.level, new EntitySpawnRequest(EntitySpawnReason.LOAD, true)) instanceof Mob mob)
                    || !(mc.getEntityRenderDispatcher().getRenderer(mob) instanceof LivingEntityRenderer renderer)) {
                silhouette(subject);
                return;
            }
            // Client-side copies have no spawn packet. In 26.3 even an empty equipment
            // slot needs a nonzero ID while extracting a model for the copper print.
            if (copper) mob.setId(-1);
            mob.setPos(mc.player.position());
            mob.setBaby(subject.baby());
            mob.setXRot(subject.pitch());
            mob.setYRot(subject.yaw());
            mob.yBodyRot = mob.yHeadRot = subject.yaw();
            mob.setOldPosAndRot();
            var state = (LivingEntityRenderState) renderer.createRenderState();
            renderer.extractRenderState(mob, state, 1);
            var model = renderer.getModel();
            model.setupAnim(state);
            var texture = renderer.getTextureLocation(state);
            NativeImage skin = skins.get(texture);
            if (skin == null) {
                try (var in = mc.getResourceManager().open(texture)) {
                    skin = NativeImage.read(in);
                    skins.put(texture, skin);
                }
            }
            var pose = new PoseStack();
            float scale = subject.height() / Math.max(0.01F, mob.getBbHeight()) * state.scale;
            pose.translate(0, -subject.height() / 2, 0);
            pose.rotateDegrees(Axis.YP, 180 - subject.yaw());
            pose.scale(-scale, -scale, scale);
            pose.translate(0, -1.501F, 0);
            var basis = Photograph.Basis.of(subject.facing());
            NativeImage pixels = skin;
            // Keep one scratch pair for the whole copper print. Reset depth for each layer,
            // including after a failed model. A pixel is blended only where triangle() has
            // written both its colour and a closer depth, so stale colours are never sampled.
            if (copper) {
                if (layerDepth == null) {
                    layerDepth = new float[depth.length];
                    layerRgb = new int[rgb.length];
                }
                System.arraycopy(depth, 0, layerDepth, 0, depth.length);
            }
            float[] z = copper ? layerDepth : depth;
            int[] dest = copper ? layerRgb : rgb;
            model.root().visit(pose, (part, name, number, cube) -> {
                var node = model.root();
                if (!node.visible) return;
                if (!name.isEmpty()) for (String child : name.substring(1).split("/")) {
                    node = node.getChild(child);
                    if (!node.visible) return;
                }
                if (node.skipDraw) return;
                for (var polygon : cube.polygons) {
                    var normal = part.transformNormal(polygon.normal(), new Vector3f());
                    float light = 0.78F + normal.y * 0.15F + normal.x * 0.07F;
                    var quad = new Vertex[4];
                    int k = 0;
                    for (var v : polygon.vertices()) {
                        var t = part.pose().transformPosition(v.worldX(), v.worldY(), v.worldZ(), new Vector3f());
                        Vec3 p = subject.center().add(basis.local(new Vec3(t.x, t.y, t.z)));
                        if (p.z < 0.03) break;
                        float inv = (float) (1 / p.z);
                        quad[k++] = new Vertex(w * 0.5F + (float) p.x * h * inv, h * 0.5F - (float) p.y * h * inv,
                                inv, v.u() * inv, v.v() * inv);
                    }
                    if (k != 4) continue;
                    triangle(quad[0], quad[1], quad[2], pixels, z, dest, light);
                    triangle(quad[0], quad[2], quad[3], pixels, z, dest, light);
                }
            });
            if (copper) for (int i = 0; i < rgb.length; i++) {
                if (depth[i] > z[i]) rgb[i] = mix(rgb[i], dest[i], subject.opacity());
            }
        } catch (IOException | RuntimeException unsupported) {
            silhouette(subject);
            LogUtils.getLogger().debug("No photographic model for {}", subject.type(), unsupported);
        }
    }

    // Unsupported custom renderers still leave an imprint at the recorded size and depth.
    private void silhouette(Subject s) {
        Vec3 p = s.center();
        if (!(p.z > 0.03)) return;
        double scale = h / p.z;
        int cx = (int) (w / 2.0 + p.x * scale), cy = (int) (h / 2.0 - p.y * scale);
        int rx = Math.clamp((int) (s.width() * scale / 2), 1, w);
        int ry = Math.clamp((int) (s.height() * scale / 2), 1, h);
        for (int y = Math.max(0, cy - ry); y <= Math.min(h - 1, cy + ry); y++) {
            for (int x = Math.max(0, cx - rx); x <= Math.min(w - 1, cx + rx); x++) {
                double dx = (double) (x - cx) / rx, dy = (double) (y - cy) / ry;
                int i = x + y * w;
                if (dx * dx + dy * dy > 1 || depth[i] < p.z) continue;
                rgb[i] = mix(rgb[i], 0x353033, s.opacity());
                if (!copper) depth[i] = (float) p.z;
            }
        }
    }

    private void triangle(Vertex a, Vertex b, Vertex c, NativeImage skin, float[] z, int[] dest, float light) {
        float det = (b.y - c.y) * (a.x - c.x) + (c.x - b.x) * (a.y - c.y);
        if (Math.abs(det) < 1e-5) return;
        int x0 = Math.max(0, (int) Math.min(a.x, Math.min(b.x, c.x)));
        int y0 = Math.max(0, (int) Math.min(a.y, Math.min(b.y, c.y)));
        int x1 = Math.min(w - 1, (int) Math.max(a.x, Math.max(b.x, c.x)));
        int y1 = Math.min(h - 1, (int) Math.max(a.y, Math.max(b.y, c.y)));
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
            float dx = x + 0.5F - c.x, dy = y + 0.5F - c.y;
            float s = ((b.y - c.y) * dx + (c.x - b.x) * dy) / det;
            float t = ((c.y - a.y) * dx + (a.x - c.x) * dy) / det;
            float r = 1 - s - t;
            if (s < 0 || t < 0 || r < 0) continue;
            float depthHere = 1 / (a.invZ * s + b.invZ * t + c.invZ * r);
            int i = y * w + x;
            if (depthHere >= z[i]) continue;
            int u = (int) ((a.u * s + b.u * t + c.u * r) * depthHere * skin.getWidth());
            int v = (int) ((a.v * s + b.v * t + c.v * r) * depthHere * skin.getHeight());
            int texel = skin.getPixel(Math.floorMod(u, skin.getWidth()), Math.floorMod(v, skin.getHeight()));
            if ((texel >>> 24) < 64) continue;
            dest[i] = shade(texel, light);
            z[i] = depthHere;
        }
    }

    private static int red(int c) { return c >> 16 & 255; }
    private static int green(int c) { return c >> 8 & 255; }
    private static int blue(int c) { return c & 255; }
    private static int color(int r, int g, int b) { return r << 16 | g << 8 | b; }
    private static int shade(int c, float level) {
        return color((int) (red(c) * level), (int) (green(c) * level), (int) (blue(c) * level));
    }
    private static int mix(int a, int b, float f) {
        return color((int) (red(a) * (1 - f) + red(b) * f), (int) (green(a) * (1 - f) + green(b) * f),
                (int) (blue(a) * (1 - f) + blue(b) * f));
    }
}
