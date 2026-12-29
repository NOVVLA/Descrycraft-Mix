package dev.descrycraft.descrycraft.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HudColorTest {
    @Test
    void acceptsHandEditedAndShortColoursAndNormalizesToRgb() {
        assertEquals(0x00BBFF, HudColor.parse("  #0bf ", -1));
        assertEquals(0x11AA33, HudColor.parse("1a3", -1));
        assertEquals(0xC0FFEE, HudColor.parse("C0fFeE", -1));
        assertEquals("#00BBFF", HudColor.format(0xFF00BBFF));
        for (int rgb = 0; rgb <= 0xFFFFFF; rgb += 0x010101) {
            assertEquals(rgb, HudColor.parse(HudColor.format(rgb), -1));
        }
    }

    @Test
    void partialOrMalformedColoursDoNotBecomeSettings() {
        for (String input : new String[]{null, "", "#", "#12", "##fff", "12A4", "#aabbc",
                "+ABCDE", "-12345", "＃fff", "９99", "00 G FF", "#12345678", "z00"}) {
            assertEquals(-1, HudColor.parse(input, -1), input);
        }
    }
}
