# Client menu check

Use JDK 25 and the Gradle wrapper in the repository root. The optional probe starts Minecraft,
uses the vanilla Options shortcut and the NeoForge config factory, switches GUI scale, exercises
keyboard navigation, checks rollback and persistence, and stops without entering a world.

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

Look for `CLIENT-CHECK PASSED` and a successful build. Screenshots and test preferences are
under `build/client-check/game/`. The test writes to its own generated options and client
configuration. The `run/` directory and the regular mod jar do not include the probe.
