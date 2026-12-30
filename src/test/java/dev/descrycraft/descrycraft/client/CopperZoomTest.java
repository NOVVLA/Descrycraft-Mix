package dev.descrycraft.descrycraft.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CopperZoomTest {
    @Test
    void fitShowsEveryPixelAndCentersTheLetterbox() {
        var view = new CopperZoom(1248, 548);
        view.resize(312, 160);
        view.fit();
        view.pan(1000, -1000);
        assertEquals(100, view.percent());
        assertFalse(view.canZoomOut());
        assertEquals(new CopperZoom.Crop(0, 11, 312, 137, 0, 1, 0, 1), view.crop());
        assertFalse(view.crop().contains(100, 10));
        assertTrue(view.crop().contains(0, 11));
        assertFalse(view.crop().contains(312, 120));
        view.resize(624, 137);
        assertEquals(new CopperZoom.Crop(156, 0, 312, 137, 0, 1, 0, 1), view.crop());
    }

    @Test
    void changingScaleKeepsTheSameImagePixelUnderTheCursor() {
        var view = new CopperZoom(384, 240);
        view.resize(320, 200);
        var before = view.crop();
        view.zoom(1, 80, 175);
        var after = view.crop();
        assertEquals(300, view.percent());
        assertEquals(before.u0() + 0.25 * (before.u1() - before.u0()),
                after.u0() + 0.25 * (after.u1() - after.u0()), 1e-6);
        assertEquals(before.v0() + 0.875 * (before.v1() - before.v0()),
                after.v0() + 0.875 * (after.v1() - after.v0()), 1e-6);
        view.zoom(-1, 80, 175);
        assertEquals(before, view.crop());
        view.pan(-32, 20);
        var panned = view.crop();
        view.resize(640, 400);
        assertEquals(panned.u0(), view.crop().u0());
        assertEquals(panned.v1(), view.crop().v1());
        assertEquals(before.u0() - 0.05, panned.u0(), 1e-6);
        assertEquals(before.v0() + 0.05, panned.v0(), 1e-6);
    }

    @Test
    void evenExtremeDragsKeepAllShapesWithinTheImageAndTheAvailableArea() {
        int[][] shapes = {{384, 240}, {832, 288}, {1248, 548}, {832, 548}, {1232, 673}, {1232, 548}};
        int[][] windows = {{288, 160}, {611, 401}, {600, 1200}, {2560, 1080}, {1, 1}};
        for (var source : shapes) {
            var view = new CopperZoom(source[0], source[1]);
            for (var size : windows) {
                view.resize(size[0], size[1]);
                view.fit();
                for (int i = 0; i < 10; i++) {
                    view.zoom(1);
                    view.pan(-1e6, -1e6);
                    var a = view.crop();
                    assertEquals(0, a.u0(), 1e-6);
                    assertEquals(0, a.v0(), 1e-6);
                    view.pan(1e6, 1e6);
                    var b = view.crop();
                    assertEquals(1, b.u1(), 1e-6);
                    assertEquals(1, b.v1(), 1e-6);
                    assertTrue(b.u0() >= 0 && b.u0() < b.u1() && b.v0() >= 0 && b.v0() < b.v1());
                    assertTrue(b.x() >= 0 && b.width() > 0 && b.x() + b.width() <= size[0]);
                    assertTrue(b.y() >= 0 && b.height() > 0 && b.y() + b.height() <= size[1]);
                }
                assertFalse(view.canZoomIn());
                assertEquals(800, view.percent());
            }
        }
    }
}
