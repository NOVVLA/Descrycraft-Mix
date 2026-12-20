"""Synthesize Jet Combat's four original mono effects. Requires NumPy and SoundFile."""

from pathlib import Path

import numpy as np
import soundfile as sf


RATE = 24_000
OUTPUT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/jetcombat/sounds/cannon"


def timebase(seconds):
    return np.arange(round(seconds * RATE)) / RATE


def chirp(time, start_hz, slope):
    return np.sin(2 * np.pi * (start_hz * time + 0.5 * slope * time**2))


def tone(time, start, hz, decay, slope=0):
    age = np.maximum(time - start, 0)
    envelope = np.minimum(age / 0.004, 1) * np.exp(-decay * age)
    return envelope * chirp(age, hz, slope)


def save(name, waveform):
    # Fade to zero at the end to avoid a click when the clip stops.
    fade = RATE // 100
    waveform[-fade:] *= np.linspace(1, 0, fade)
    waveform *= 0.76 / np.max(np.abs(waveform))
    sf.write(OUTPUT / f"{name}.ogg", waveform, RATE, format="OGG", subtype="VORBIS")


def main():
    OUTPUT.mkdir(parents=True, exist_ok=True)
    rng = np.random.default_rng(1032)

    t = timebase(0.24)
    grit = np.convolve(rng.normal(0, 1, len(t)), [0.35, 0.26, 0.18, 0.11, 0.06], mode="same")
    fire = (0.52 * chirp(t, 860, -2860) + 0.28 * chirp(t, 1480, -5100)) * np.exp(-20 * t)
    fire += 0.35 * chirp(t, 154, -460) * np.exp(-30 * t) + 0.4 * grit * np.exp(-55 * t)
    save("fire", fire * np.minimum(t / 0.002, 1))

    t = timebase(0.30)
    save("lock", 0.66 * tone(t, 0, 380, 17, -740) + 0.48 * tone(t, 0.105, 244, 16, -340)
         + 0.13 * tone(t, 0, 763, 23, -1420))

    t = timebase(0.23)
    save("ready", 0.44 * tone(t, 0, 550, 18) + 0.64 * tone(t, 0.065, 825, 21)
         + 0.14 * tone(t, 0.065, 1651, 39))

    t = timebase(0.13)
    save("hit", 0.52 * tone(t, 0, 1260, 46, -820) + 0.63 * tone(t, 0.012, 1675, 55, -1140))


if __name__ == "__main__":
    main()
