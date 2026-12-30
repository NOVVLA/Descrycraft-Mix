package dev.descrycraft.descrycraft.client;

import com.google.common.primitives.ImmutableIntArray;
import dev.descrycraft.descrycraft.camera.Photograph;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import static dev.descrycraft.descrycraft.client.ClientMenuProbe.require;

/** Draw a synthetic, fully layered copper still. No actors are spawned in the world. */
final class CopperPrintProbe {
    private CopperPrintProbe() {}

    static void run(Minecraft mc) throws IOException {
        int[] paper = CopperPlateProbe.landscape().toArray();
        Arrays.setAll(paper, i -> paper[i] | (4096 << 8));
        var image = ImmutableIntArray.copyOf(paper);
        var layers = IntStream.range(0, 64).mapToObj(i -> sample(i, 35)).toList();
        var sheet = new Photograph(0, List.of(), image, layers);
        int[] blank = render(new Photograph(0, List.of(), image, List.of()));
        int[] single = render(new Photograph(0, List.of(), image, layers.subList(0, 1)));
        require(!Arrays.equals(blank, single), "The copper model was not drawn");
        int[] turned = render(new Photograph(0, List.of(), image, List.of(sample(0, 90))));
        require(!Arrays.equals(turned, single), "Cow rendered as the same fallback oval in both poses");
        var bean = ManagementFactory.getThreadMXBean();
        long start = allocated(bean);
        int[] full = render(sheet);
        long bytes = allocated(bean) - start;
        require(!Arrays.equals(single, full), "Only one layer was drawn");
        System.out.println("CLIENT-CHECK 64-layer print, pixel checksum " + Arrays.hashCode(full)
                + ", allocated bytes " + (bytes > 0 ? bytes : "unavailable"));
        try (var repeat = PhotoPrint.develop(sheet, true)) {
            require(Arrays.equals(full, repeat.getPixels().getPixels()), "Repeated exposures changed the print");
            repeat.getPixels().writeToFile(mc.gameDirectory.toPath().resolve("../layer-check.png"));
        }
    }

    private static Photograph.Subject sample(int i, float pose) {
        // Fixed placements within the picture, independent of the test player or world.
        var centre = new Vec3((i % 8 - 3.5) * 1.35, (i / 8 - 3.5) * 0.8, 8);
        return new Photograph.Subject(Identifier.withDefaultNamespace("cow"), "", centre,
                Direction.NORTH, pose, 0, 0.9F, 1.4F, false, 0, "", 0.7F);
    }

    private static long allocated(java.lang.management.ThreadMXBean bean) {
        return bean instanceof com.sun.management.ThreadMXBean extended && extended.isThreadAllocatedMemoryEnabled()
                ? extended.getCurrentThreadAllocatedBytes() : 0;
    }

    private static int[] render(Photograph exposure) {
        try (var texture = PhotoPrint.develop(exposure, true)) {
            return texture.getPixels().getPixels();
        }
    }
}
