# Client menu check

Run `./gradlew build` first. The normal test task checks the assembled JAR against the
current Gradle version, Minecraft range, mod metadata, icon, client entry points and both
language files. It rejects duplicate entries and leaked client probe or test classes.
Use `./gradlew test --tests '*PackagedClientTest'` to run only those packaging checks.
The task reads the JAR selected by Gradle even if older versions are still in `build/libs/`.
It needs no Minecraft window.

Use JDK 25 and the Gradle wrapper in the repository root. The optional probe loads the built
mod JAR alongside an isolated folder of test classes. It starts Minecraft,
uses the vanilla Options shortcut and the NeoForge config factory, switches GUI scale, exercises
keyboard navigation, and checks rollback and persistence. It then opens the copper plate viewer
with a synthetic landscape, checks its texture lifetime, compares two exported PNGs with
the displayed pixels, and reopens them through the local album using the keyboard and
mouse wheel. On a fresh profile, it checks the empty album and the saved collage gallery
before creating any prints. Opening either should leave the folder absent.
It adds five synthetic landscapes so even a new album has two sheets. It
opens the album from settings, closes a pending read, and covers a loading grid with a
temporary NeoForge screen layer. It reloads the resource packs while viewing thumbnails,
checks Home and End and then compares a selected
print with the matching original. The collage check fills all six slots, checks that the
next page blocks a seventh pick, clears the selection, then picks three prints across two
pages and closes a preview while it loads. It cycles through four borders on one texture,
selects the large panel, resizes to 320×240 and swaps it with a smaller panel using
Tab and Enter. It checks the new pick numbers, retained frame and swap history after
returning to the picker. It exercises Undo and Redo by mouse and with the platform
edit modifier plus Z, Y and Shift+Z. It verifies that a partial selection and an
active export prevent replay, and that making a new swap discards a redo.
It saves the reordered print, cancels a selection, swaps back with the
mouse and saves two more styles. The test checks editing locks, all three PNGs
pixel by pixel, and retention of earlier files and the originals. It reopens the saved
collage through My collages, compares every pixel, changes GUI scale, turns pages and
returns to the original print. It then builds layouts with two through six prints.
At both 320×240 and 640×480 it clicks every distinct pair of panels, compares the
whole preview against a fresh composition, and verifies that Undo restores each
pixel. Adding another photo must invalidate the previous redo history. The ten
screenshots use the pattern `layout-<count>-<width>.png`.
For a single print and a saved collage it opens Zoom,
checks wheel, drag and keyboard controls, and makes sure that leaving the detail view
does not release the underlying texture. Finally it checks that Escape
returns to the original draft. It also opens Mods from the title screen, searches for
Descrycraft, uses NeoForge's Config button and checks the return path. By default it
stops before entering any world.

```sh
./gradlew -PdescrycraftClientCheck runClient
```

For a Linux machine with Mesa and SDL3 offscreen support, the following variant uses only
the client jar's core resources and mod assets. Missing external sounds, language fonts and
window icons are expected in this mode. It does not check a full resource installation.

```sh
LIBGL_ALWAYS_SOFTWARE=1 EGL_PLATFORM=surfaceless SDL_VIDEO_DRIVER=offscreen \
  ALSOFT_DRIVERS=null ./gradlew -PdescrycraftClientCheck=embedded runClient
```

For the in-game item check, add `-PdescrycraftCheckWorld` to either command. This creates
a new peaceful singleplayer flat world in `build/client-check/game/saves/`. The test uses
the pause menu, Options, Controls and Key Binds to assign F24 to Open local album on the
isolated profile. It checks that menu input is ignored, sends two clicks through the
client key mapping, opens one album empty-handed, and restores the previous binding.
It then gives the test player a copper camera with the synthetic exposure, uses the held item, saves the print,
opens its album and verifies that the item is unchanged upon returning to the game. It
also uses the local cow model in two poses to detect an unintended fallback silhouette,
then develops a 64-layer sample twice and compares every pixel. No animals are added to
the level. The result is saved in `build/client-check/layer-check.png`. The log reports
allocated bytes for one render when the JVM supports this counter. This is a diagnostic,
not a frame rate measurement. The client disconnects to the title screen. No existing
world is opened, published to LAN or deleted.

Look for `CLIENT-CHECK PASSED` and a successful build. Closing the game early fails the check.
Screenshots and test preferences are under `build/client-check/game/`. Prints are in its
`screenshots/descrycraft/` directory. The test writes to its own generated options and client
configuration. The `run/` directory and the regular mod jar do not include the probe.

## Offline delivery check

If you have a complete development delivery ZIP, use Python 3.11 or newer to
check its contents without extracting them or starting the game. From the
repository root, supply the SHA-256 of the ZIP obtained independently and the
paths of any separate downloads you want to compare.

```sh
python3 tools/client-check/verify_delivery.py Descrycraft-1.1.11-dev-delivery.zip \
  --sha256 EXPECTED_DELIVERY_SHA256 \
  --jar Descrycraft-1.1.11-dev.jar \
  --source Descrycraft-1.1.11-dev-source.zip \
  --patch Descrycraft-1.1.11-dev.patch
```

Omit any of the last three flags if you only have the complete ZIP. Without
`--sha256`, the check covers internal consistency only. A matching manifest
alone cannot establish where a download came from. The checker compares the
source ZIP's commit with the check log and Git bundle header, inspects the
base patch version, and compares NeoForge metadata and language resources to
the source. It does not apply patches, import Git objects or compile the JAR.
To test the checker with temporary fixtures, run
`python3 -B tools/client-check/test_verify_delivery.py`.
