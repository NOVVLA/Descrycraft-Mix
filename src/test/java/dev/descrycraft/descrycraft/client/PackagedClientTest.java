package dev.descrycraft.descrycraft.client;

import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.toml.TomlParser;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

/** The installed mod must match the tested classes, resources and effective Gradle version. */
class PackagedClientTest {
    private static final Path ARTIFACT = Path.of(System.getProperty("descrycraft.testJar"));
    private static final Pattern TEST_CLASS = Pattern.compile(".*/[^/]*?(?:Probe|Test)(?:\\$[^/]*)?\\.class");

    @Test
    void fileNameAndNeoForgeMetadataMatchThisBuild() throws IOException {
        String id = System.getProperty("descrycraft.testId");
        String name = System.getProperty("descrycraft.testName");
        String version = System.getProperty("descrycraft.testVersion");
        assertEquals(name + "-" + version + ".jar", ARTIFACT.getFileName().toString());
        try (var jar = new ZipFile(ARTIFACT.toFile())) {
            var raw = new String(read(jar, "META-INF/neoforge.mods.toml"), UTF_8);
            assertFalse(raw.contains("${"), "Unexpanded mod metadata");
            var metadata = new TomlParser().parse(raw);
            List<Config> mods = metadata.get("mods");
            assertEquals(1, mods.size());
            var mod = mods.getFirst();
            assertEquals(id, mod.<String>get("modId"));
            assertEquals(version, mod.<String>get("version"));
            assertEquals(name, mod.<String>get("displayName"));
            assertMatchesBuild(jar, mod.get("iconFile"));
            List<Config> dependencies = metadata.get("dependencies." + id);
            var game = dependencies.stream().filter(d -> "minecraft".equals(d.get("modId")))
                    .findFirst().orElseThrow();
            assertEquals(System.getProperty("descrycraft.testMinecraft"), game.<String>get("versionRange"));
        }
    }

    @Test
    void clientEntryPointsAndBothLocalesMatchTheTestedOutput() throws IOException {
        try (var jar = new ZipFile(ARTIFACT.toFile())) {
            for (String type : List.of("OptionsEntry", "AlbumShortcut", "DescrycraftConfigScreen", "CopperPlateScreen",
                    "CopperAlbumScreen", "CopperAlbumScreen$Thumbnail", "CopperCollageScreen",
                    "CopperCollageScreen$PanelButton", "CopperCollage", "CopperCollage$Panel",
                    "CopperCollage$Selection", "CopperCollage$Swap", "CopperFrame", "CopperDetailScreen",
                    "CopperPrintScreen", "CopperExportScreen", "CopperSheet", "CopperZoom", "PlateFiles")) {
                assertMatchesBuild(jar, "dev/descrycraft/descrycraft/client/" + type + ".class");
            }
            for (String locale : List.of("en_us", "zh_cn")) {
                assertMatchesBuild(jar, "assets/descrycraft/lang/" + locale + ".json");
            }
        }
    }

    @Test
    void productionJarHasNoDuplicateEntriesOrClientCheckClasses() throws IOException {
        try (var jar = new ZipFile(ARTIFACT.toFile())) {
            var seen = new HashSet<String>();
            for (var entries = jar.entries(); entries.hasMoreElements();) {
                String path = entries.nextElement().getName();
                assertTrue(seen.add(path), "Duplicate " + path);
                assertFalse(path.startsWith("org/junit/") || path.startsWith("tools/client-check/")
                        || TEST_CLASS.matcher(path).matches(), path);
            }
        }
    }

    private static void assertMatchesBuild(ZipFile jar, String path) throws IOException {
        try (var expected = PackagedClientTest.class.getResourceAsStream("/" + path)) {
            assertNotNull(expected, path);
            assertArrayEquals(expected.readAllBytes(), read(jar, path), path);
        }
    }

    private static byte[] read(ZipFile jar, String path) throws IOException {
        var entry = jar.getEntry(path);
        assertNotNull(entry, path);
        try (var stream = jar.getInputStream(entry)) {
            return stream.readAllBytes();
        }
    }
}
