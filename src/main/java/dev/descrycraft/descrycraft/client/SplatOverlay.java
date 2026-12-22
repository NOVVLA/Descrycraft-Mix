package dev.descrycraft.descrycraft.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** Submit one immutable GUI batch, not one GUI layer per overlapping splat. */
final class SplatOverlay {
    static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("descrycraft", "pipeline/splats"))
            .withVertexShader("core/position_tex_color")
            .withFragmentShader(Identifier.fromNamespaceAndPath("descrycraft", "core/splats"))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false).build();

    private record Point(float x, float y, float scale) {}
    private record Quad(Point a, Point b, Point c, Point d, int color, boolean dot) {
        void emit(VertexConsumer v) {
            float uv = dot ? 1 : 0;
            v.addVertex(a.x, a.y, 0).setUv(-uv, -uv).setColor(color);
            v.addVertex(b.x, b.y, 0).setUv(-uv, uv).setColor(color);
            v.addVertex(c.x, c.y, 0).setUv(uv, uv).setColor(color);
            v.addVertex(d.x, d.y, 0).setUv(uv, -uv).setColor(color);
        }
    }
    private record Batch(ScreenRectangle bounds, List<Quad> quads) implements GuiElementRenderState {
        @Override public RenderPipeline pipeline() { return PIPELINE; }
        @Override public TextureSetup textureSetup() { return TextureSetup.noTexture(); }
        @Override public ScreenRectangle scissorArea() { return null; }
        @Override public void buildVertices(VertexConsumer vertices) {
            for (var q : quads) q.emit(vertices);
        }
    }

    private final FlightGoggles.Projection view;
    private final int tick;
    private final List<Quad> quads = new ArrayList<>();

    SplatOverlay(FlightGoggles.Projection view, int tick) {
        this.view = view;
        this.tick = tick;
    }

    private Point project(Vec3 point) {
        var camera = view.camera();
        Vec3 delta = point.subtract(camera.position());
        double depth = FlightGoggles.Projection.dot(delta, camera.forwardVector());
        if (depth < 0.15) return null;
        double sx = FlightGoggles.Projection.dot(delta, camera.leftVector()) / depth;
        double sy = FlightGoggles.Projection.dot(delta, camera.upVector()) / depth;
        double lens = PatrolScope.markerFocal(view.focal(), sx, sy);
        if (lens == 0) return null;
        return new Point((float) (view.width() * .5 - sx * lens),
                (float) (view.height() * .5 - sy * lens), (float) (lens / depth));
    }

    void add(SplatHistory.Patch patch) {
        if (quads.size() >= 24000) return;
        var hit = patch.first;
        var center = Vec3.atCenterOf(hit.pos());
        var mid = project(center);
        if (mid == null || mid.x < -mid.scale || mid.x > view.width() + mid.scale
                || mid.y < -mid.scale || mid.y > view.height() + mid.scale) return;
        // Let nearby geometry show through, even when a whole face fills the lens.
        float proximity = Math.clamp((float) ((center.distanceTo(view.camera().position()) - 1.5) / 4), 0F, 1F);
        float surface = 0.24F + 0.76F * proximity;
        float alpha = patch.dotAlpha(tick) * (hit.living() ? 1 : surface);
        int tint = 0x459FFF;
        for (Vec3 point : patch.points) {
            Point p = project(point);
            if (p == null || p.x < -5 || p.x > view.width() + 5 || p.y < -5 || p.y > view.height() + 5) continue;
            if (quads.size() >= 24000) break;
            float r = Math.clamp(p.scale * 0.008F, 0.32F, 0.72F);
            int color = ((int) (alpha * 220) << 24) | tint;
            quads.add(new Quad(new Point(p.x-r,p.y-r,0), new Point(p.x-r,p.y+r,0),
                    new Point(p.x+r,p.y+r,0), new Point(p.x+r,p.y-r,0), color, true));
        }
    }

    void pulse(Vec3 origin, SplatHistory.Pulse pulse) {
        int age = tick - pulse.tick();
        if (age < 0 || age > 1 || quads.size() >= 24000) return;
        // Offset the emitter below the optical axis so rays remain visible from the pilot's lens.
        var forward = view.camera().forwardVector();
        Point start = project(origin.add(0, -.16, 0).add(
                new Vec3(forward.x(), forward.y(), forward.z()).scale(.45)));
        Point end = project(pulse.point());
        if (start != null && end != null) line(start, end, (age == 0 ? 0x48 : 0x20) << 24 | 0x459FFF);
    }

    private void contour(SplatHistory.Patch patch, Vec3 center, float alpha, int tint) {
        Vec3 normal = Direction.from3DDataValue(patch.first.normal()).getUnitVec3();
        Vec3 u = normal.y == 0 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 v = normal.cross(u);
        Vec3 origin = center.add(normal.scale(patch.first.point().subtract(center).dot(normal)));
        double left = -0.5, right = 0.5, top = -0.5, bottom = 0.5;
        if (!patch.first.full()) {
            // Slabs and irregular blocks only fill the observed span, never a whole cube.
            left = top = 0.5;
            right = bottom = -0.5;
            for (Vec3 point : patch.points) {
                var delta = point.subtract(origin);
                left = Math.min(left, delta.dot(u));
                right = Math.max(right, delta.dot(u));
                top = Math.min(top, delta.dot(v));
                bottom = Math.max(bottom, delta.dot(v));
            }
        }
        Point a = project(origin.add(u.scale(left)).add(v.scale(top)));
        Point b = project(origin.add(u.scale(left)).add(v.scale(bottom)));
        Point c = project(origin.add(u.scale(right)).add(v.scale(bottom)));
        Point d = project(origin.add(u.scale(right)).add(v.scale(top)));
        if (a == null || b == null || c == null || d == null) return;
        quads.add(new Quad(a,b,c,d, (int) (alpha * 31) << 24 | tint, false));
        int edge = (int) (alpha * 132) << 24 | tint;
        line(a,b,edge);
        line(b,c,edge);
        line(c,d,edge);
        line(d,a,edge);
    }

    private void line(Point a, Point b, int color) {
        float dx = b.x - a.x, dy = b.y - a.y;
        float length = (float) Math.hypot(dx, dy);
        if (length < 1) return;
        float x = -0.18F * dy / length, y = 0.18F * dx / length;
        quads.add(new Quad(new Point(a.x-x,a.y-y,0), new Point(a.x+x,a.y+y,0),
                new Point(b.x+x,b.y+y,0), new Point(b.x-x,b.y-y,0), color, false));
    }

    void contact(Vec3 center, float width, float height) {
        Point mid = project(center);
        if (mid == null) return;
        float w = Math.clamp(mid.scale * width * .56F, 4, view.width() * .4F);
        float h = Math.clamp(mid.scale * height * .56F, 6, view.height() * .4F);
        if (mid.x < -w || mid.x > view.width()+w || mid.y < -h || mid.y > view.height()+h) return;
        int count = Math.clamp((int) (w+h), 14, 56);
        for (int i = 0; i < count; i++) {
            double angle = Math.PI * 2 * i / count;
            float x = mid.x + (float) Math.cos(angle) * w;
            float y = mid.y + (float) Math.sin(angle) * h;
            float r = 2.5F + .45F * (float) Math.sin(.16 * tick + angle);
            quads.add(new Quad(new Point(x-r,y-r,0), new Point(x-r,y+r,0),
                    new Point(x+r,y+r,0), new Point(x+r,y-r,0), 0xECFFEA32, true));
        }
    }

    void submit(GuiGraphicsExtractor g) {
        if (!quads.isEmpty()) g.submitGuiElementRenderState(new Batch(
                new ScreenRectangle(0, 0, view.width(), view.height()), List.copyOf(quads)));
    }
}
