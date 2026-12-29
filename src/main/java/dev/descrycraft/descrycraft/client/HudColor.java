package dev.descrycraft.descrycraft.client;

import java.util.HexFormat;

/** Client theme colours. Accept only ASCII RGB shorthand and six-digit RGB, with an optional '#'. */
final class HudColor {
    private HudColor() {}

    static int parse(String text, int fallback) {
        if (text == null) return fallback;
        String hex = text.trim();
        int start = hex.startsWith("#") ? 1 : 0;
        int digits = hex.length() - start;
        if (digits != 3 && digits != 6) return fallback;
        int rgb = 0;
        for (int i = start; i < hex.length(); i++) {
            char c = hex.charAt(i);
            if (!HexFormat.isHexDigit(c)) return fallback;
            int digit = HexFormat.fromHexDigit(c);
            rgb = digits == 3 ? (rgb << 8) | digit * 17 : (rgb << 4) | digit;
        }
        return rgb;
    }

    static String format(int rgb) {
        return "#" + HexFormat.of().withUpperCase().toHexDigits(rgb, 6);
    }
}
