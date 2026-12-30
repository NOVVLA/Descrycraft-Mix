package dev.descrycraft.descrycraft.client;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ConfigLayoutTest {
    @Test
    void controlsFitAndNeverOverlapAtDifferentGuiScales() {
        for (int w : new int[]{320, 321, 360, 427, 439, 440, 441, 480, 509, 512, 525, 640, 854, 1920}) {
            for (int h : new int[]{200, 208, 239, 240, 241, 256, 288, 331, 332, 360, 480, 1080}) {
                ConfigLayout layout = ConfigLayout.fit(w, h);
                Rectangle screen = new Rectangle(w, h);
                List<Rectangle> areas = new ArrayList<>();
                areas.add(new Rectangle(layout.left(), layout.top(), layout.width(), ConfigLayout.ROW));
                areas.add(new Rectangle(layout.pageX(), layout.pageY(), layout.pageWidth(), layout.pageHeight()));
                assertTrue(layout.pageWidth() >= 304);
                assertTrue(layout.pageHeight() >= 3 * ConfigLayout.ROW);
                for (int i = 0; i < ConfigLayout.TAB_COUNT; i++) {
                    areas.add(new Rectangle(layout.tabX(i), layout.tabY(i), layout.tabWidth(), ConfigLayout.ROW));
                }
                for (int i = 0; i < 3; i++) {
                    areas.add(new Rectangle(layout.actionX(i), layout.actionY(), layout.actionWidth(), ConfigLayout.ROW));
                }
                for (Rectangle area : areas) {
                    assertTrue(screen.contains(area), () -> screen + " clips " + area);
                    for (Rectangle other : areas) {
                        if (area != other) assertFalse(area.intersects(other), () -> area + " overlaps " + other);
                    }
                }
            }
        }
    }

    @Test
    void smallWindowsUseTwoRowsInsteadOfNarrowingThePage() {
        ConfigLayout small = ConfigLayout.fit(320, 240);
        assertTrue(small.compact());
        assertEquals(small.tabY(0), small.tabY(2));
        assertTrue(small.tabY(3) > small.tabY(2));
        assertEquals(small.width(), small.pageWidth());
        assertFalse(ConfigLayout.fit(480, 270).compact());
    }
}
