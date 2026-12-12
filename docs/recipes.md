# Player-facing recipes and item reference

This page groups the gameplay-facing information that was previously embedded in the main README so the project README stays concise and developer-oriented.

## Navigation

- [README.md](../README.md)
- [README.zh-Hans.md](../README.zh-Hans.md)

## Recon drone overview

The drone is the reference implementation of the mod: a deployable, flyable camera with a 64-block leash, remote link, module support, and a dedicated recon loadout.

## Controls

- Right click a block — deploy the drone in front of that face
- Right click air / G — throw the drone
- Sneak + right click the drone — pack it back into the item
- Sneak + right click with a battery in hand — install or remove the battery
- V — link / unlink
- R — recall drone
- W A S D / Space / Shift — fly
- C — roller (tap = full roll, hold = continuous spin)
- With a recon gimbal, hold Left Alt to pan, release to center and scroll for 1×, 2×, 4× or 8×.

## Commands

- `/descrycraft doorinteract` — show whether pilot door interaction is enabled
- `/descrycraft doorinteract true` — allow pilots to open doors, trapdoors, and fence gates
- `/descrycraft doorinteract false` — disable pilot door interaction
- `/descrycraft dimension` — print recorded/current dimension and the recall guard status

## Modules

Use the arrows or mouse wheel to choose a drone in your inventory. Left-click a board to fit it and right-click to remove it. The bench uses the least worn matching board first. Hover over the remote’s module strip for details.

| Module | Requires | Effect |
| --- | --- | --- |
| High Explosive | Attack drone | 80 base damage within 3 blocks |
| Smoke | Attack drone | Dense smoke for 15 seconds without damage |
| Optical Gimbal | Recon drone | Free look, four zoom levels and improved reception |
| Recon Boost | Recon drone | Wider scan cone and longer range |
| Container Marker | Recon drone | Container markers |
| Alert Radar | Recon drone | Proximity warnings |
| Signal I | Either hull | Adds 32 blocks |
| Signal II | Signal I | Adds another 32 blocks |
| Speed | Either hull | At least 20% higher cruise speed |
| Follow | Either hull | Follows the owner |

Left click boards in the loadout screen to toggle them. Right click to remove them. Remove Signal II before Signal I.

## Batteries

| Item | Charge | Flight time |
| --- | --- | --- |
| Copper Battery | 25% | ~2.5 minutes |
| Graphite Electrode | — | Half of a graphite pack; recipe requires two |
| Graphite Battery | 100% | ~10 minutes |

Battery consumption is one charge unit per 120 ticks (6 seconds). The pack lives on the item stack, so deploying, throwing, being destroyed, and recalling all preserve the same charge.

## Crafting recipes

### Module workbench

```text
Module workbench                   Drone chassis
 I I I     I = iron ingot           . I .     I = iron ingot
 I R I     R = redstone             I R I     R = redstone block
 I I I     . = empty                . I .     . = empty
```

### Drone propeller and recon drone

```text
Drone propeller                    Recon drone
 . N .     N = iron nugget          P . P     P = drone propeller
 I = iron ingot                     . C .     C = drone chassis
 . I .                              P . P
```

### Separate airframes and optical gimbal

Both drone recipes use four propellers in the corners and a chassis in the center. The attack drone recipe adds a redstone block in the top middle slot. The optical gimbal uses a spyglass in the center, iron ingots above and below, and redstone dust on both sides.

Attack drones use airburst by default. The workbench accepts one replacement at a time. Turning it off or removing it restores airburst. In the crafting grid, place amethyst shards above and below the center and redstone dust on the left and right. Use obsidian in the center for High Explosive or white wool for Smoke.

Each retired loose attack or customization board can be crafted into one chassis.

### Recon, container, and radar boards

```text
Recon boost module                 Container marker module
 . A .     A = amethyst shard       . A .     A = amethyst shard
 G S G     G = glass                G C G     G = glowstone dust
 . A .     S = spyglass             . A .     C = chest
```

```text
Alert radar module
 . R .     R = redstone
 A S A     A = amethyst shard
 . R .     S = sculk sensor
```

### Signal and governor modules

```text
Signal module I                    Signal module II
 . C .     C = copper ingot         . G .     G = gold ingot
 R A R     R = redstone             R E R     R = redstone
 . I .     A = amethyst shard       . A .     E = ender pearl
           I = iron ingot                     A = amethyst shard
```

```text
Governor removal module
 . S .     S = sugar
 R G R     R = redstone
 . I .     G = gold ingot
           I = iron ingot
```

### Battery and graphite recipes

```text
Copper battery                     Graphite electrode
 G G G     G = gold ingot           . I .     I = iron block
 C R C     C = copper ingot         I D I     D = diamond
 C R C     R = redstone             . I .
```

```text
Graphite battery
 G G G     G = gold ingot
 E R E     E = graphite electrode
 C R C     R = redstone
           C = copper ingot
```

## Item effects summary

### Recon drone
- Deployable remote camera
- Works as a scout and remote observer
- Supports modules and battery loading
- Can maintain a link from a distance, with signal loss as range increases
- Can be recalled or destroyed

### Recon Boost Module
- Increases scan cone and range

### Container Marker Module
- Marks nearby containers such as chests, barrels, shulkers, hoppers, and ender chests
- Helps locate valuable storage while remote-piloting

### Alert Radar Module
- Warns of nearby threatening entities and players
- Uses owner-centered detection rather than drone-centered detection

### Signal Modules
- Extend the drone's leash beyond the base 64-block range
- Useful for scouting farther away without losing the link

### Batteries
- Required for the drone to be usable
- Charge is retained on the item stack across deploy and recall transitions

## Notes

This page is intentionally limited to player-facing and gameplay-facing information. For technical implementation details, asset generation, tuning values, and source layout, see the main project README and the docs/ directory.
