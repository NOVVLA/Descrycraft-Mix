"""Boot a disposable 26.3 server twice and verify legacy settings migration."""

import gzip
import os
from pathlib import Path
import queue
import struct
import subprocess
import threading
import time


ROOT = Path(__file__).resolve().parents[1]
RUN = ROOT / "build/server-smoke"


def named_tag(kind, name, payload):
    name = name.encode("utf-8")
    return bytes([kind]) + struct.pack(">H", len(name)) + name + payload


def write_settings(path, enabled):
    data = named_tag(1, "DoorInteraction", bytes([enabled])) + b"\0"
    root = named_tag(10, "", named_tag(10, "data", data) + b"\0")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(gzip.compress(root))


def boot(commands):
    process = subprocess.Popen(
        [str(ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")), "runServer", "--no-daemon", "--console=plain",
         "-PdescrycraftSmokeTest=true"],
        cwd=ROOT, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace", bufsize=1,
    )
    output = queue.Queue()

    def read_output():
        for line in process.stdout:
            output.put(line)
        output.put(None)

    threading.Thread(target=read_output, daemon=True).start()
    deadline = time.monotonic() + 240
    started = False
    log = []
    try:
        while time.monotonic() < deadline:
            try:
                line = output.get(timeout=1)
            except queue.Empty:
                continue
            if line is None:
                break
            print(line, end="", flush=True)
            log.append(line)
            if not started and 'Done (' in line:
                started = True
                process.stdin.write("\n".join(commands + ["save-all flush", "stop"]) + "\n")
                process.stdin.flush()
        process.wait(timeout=20)
        assert process.returncode == 0, f"Server exited with {process.returncode}"
        assert started, "Server never completed startup"
        text = "".join(log)
        assert "Encountered an unexpected exception" not in text, "Server crashed during test"
        assert "Verified inventory bench" in text and "Verified goggle ground" in text, "Bench or goggles failed"
        assert "Verified Gaussian dependency" in text, "Gaussian splat checks did not complete"
        assert "Verified compute sessions" in text, "Compute module checks did not complete"
        assert "Verified FE compatibility" in text, "Power checks did not complete"
        assert "Verified Livens group" in text, "Livens checks did not complete"
        assert "Verified full sprint, 40 ticks" in text, "Charge checks did not complete"
        assert "Verified charge contact" in text, "Contact checks did not complete"
        assert "Verified brush breaking" in text, "Charge combat checks did not complete"
        assert "Verified scope orders" in text, "Dispatch checks did not complete"
        assert "Verified camera shutter" in text, "Camera checks did not complete"
        assert "Verified periscope height" in text, "Periscope checks did not complete"
        assert "Verified remote pilot terrain guard" in text, "Pilot terrain guard failed"
        assert "Verified jet throttle, wear, collision and broadcast range" in text, "Jet checks did not complete"
        assert "Verified stacked launch, sight, inventory, spacing and succession" in text, "Launch checks did not complete"
        assert "Verified impact, cover and smoke volume" in text, "Impact checks did not complete"
        assert "Verified smoke PvE" in text, "Smoke PvE checks did not complete"
        assert "Error loading recipe" not in text, "A recipe failed to load"
        assert "Couldn't parse data file" not in text, "A data resource failed to load"
        return text
    finally:
        if process.poll() is None:
            process.terminate()
            try:
                process.wait(timeout=15)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait()


def main():
    assert not RUN.exists(), f"Smoke test directory already exists: {RUN}"
    RUN.mkdir(parents=True)
    (RUN / "eula.txt").write_text("eula=true\n")
    (RUN / "server.properties").write_text(
        "online-mode=false\nserver-ip=127.0.0.1\nserver-port=0\nlevel-type=minecraft:flat\n"
        'generator-settings={"layers":[{"block":"minecraft:bedrock","height":1},'
        '{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block",'
        '"height":1}],"biome":"minecraft:plains"}\n'
        "generate-structures=false\nview-distance=2\nsimulation-distance=2\n"
    )
    legacy = RUN / "world/data/descrycraft_settings.dat"
    current = RUN / "world/dimensions/minecraft/overworld/data/descrycraft/settings.dat"
    write_settings(legacy, False)
    log = boot(["descrycraft doorinteract", "descrycraft doorinteract true"])
    assert "Verified drone inventory and module round trips" in log, "Drone inventory check did not run"
    assert "Migrated legacy drone settings" in log, "Legacy migration did not run"
    assert "disabled" in log, "Legacy false setting was lost"
    assert "enabled" in log, "The new setting was not changed"
    assert current.is_file(), "Migrated settings were not saved"
    assert legacy.is_file(), "Migration removed the legacy file"

    # A conflicting legacy value must not override the new-format save on restart.
    log = boot(["descrycraft doorinteract"])
    assert "Verified camera restart" in log, "Camera failed to resume after restart"
    assert "Migrated legacy drone settings" not in log, "Migration repeated after restart"
    assert "enabled" in log, "New-format setting did not survive restart"
    print("Verified dedicated-server startup, legacy migration and new-format persistence")


if __name__ == "__main__":
    main()
