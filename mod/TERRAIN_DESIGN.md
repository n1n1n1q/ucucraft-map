# Terrain techniques for the Sundered Sea layout

Reviewed 2026-12-08. The selection criterion is suitability for a fixed authored
archipelago with vanilla caves, rather than a general popularity ranking.

## References and choice

| Project | Useful approach | Decision for this project |
| --- | --- | --- |
| [TerraForged](https://github.com/TerraForged/TerraForged) and [ReTerraForged](https://github.com/racoonman2/ReTerraForged) | Terrain regions, mountain relief and the separation of landscape shaping from world generation. Original projects have MIT licenses. | Main conceptual reference for varying landforms within existing regions. Do not import their continent generator or cave controls. |
| [TerrainForged](https://github.com/foldedapples/TerrainForged) | Documents the TerraForged lineage's blended terrain types, erosion, river networks and slope decorators. Its advertised target is 1.21.11. | Useful comparison for the intended landscape. Its full erosion, drainage and decoration pipeline is not ported here. |
| [Terra](https://github.com/PolyhedralDev/Terra) | Composable noise samplers and terrain blending. Its API/core addons and platform implementations have different licenses. | Best reference for composing detail under an authored heightmap, rather than replacing the map. |
| [Tectonic](https://github.com/Apollounknowndev/tectonic) | Broad terrain shaping, mountain ranges and underground rivers. | Considered, but its underground changes are outside the requirement to retain the current vanilla cave pipeline. No code or resources imported. |

The concrete sampler references are Terra's
[domain warp, fractal and ridged samplers](https://terra.polydev.org/config/documentation/objects/NoiseSampler.html)
and [biome terrain-blending parameters](https://terra.polydev.org/config/documentation/configs/BIOME.html).
TerraForged's [license](https://github.com/TerraForged/TerraForged/blob/0.3.x/LICENSE)
and ReTerraForged's [license](https://github.com/racoonman2/ReTerraForged/blob/1.20.2/LICENSE)
were checked. This implementation uses original code for general mathematical
techniques; no upstream source, assets or executable dependencies were copied.
This is not a port of any of those mods, nor a claim that their published JARs
work with Minecraft 26.3.

## Applied in 0.2.0

1. **Separate layout from detail.** The existing heightmap determines continent
   locations, coastlines and broad mountain placement. Only inland detail
   coordinates are domain-warped. The heightmap itself is never warped.
2. **Terrain-specific profiles.** Mountain regions get ridged relief and narrow
   valley shaping; meadows and wetlands remain gentler. Dunesea receives warped
   dune waves. Badland regions receive smoothly eased terraces. Profile values
   blend through a separable triangular filter extending 48 blocks each way.
3. **Several scales of detail.** Broad hills, smaller surface undulations and
   mountain ridges use independent noise fields. Larger local slopes allow more
   fine detail. Cubic interpolation reduces the original 16-block sampling grid's
   angular inland surface, with a four-block limit on this adjustment.
4. **Protect geography.** Detail fades between Y 63 and 90 and is disabled below
   that. River/lake/caldera/lava masks suppress new relief. Final heights are
   constrained to the same side of sea level, at most 30 blocks lower or 32 higher
   than their authored baseline, and below Y 290.
5. **Keep the cave pipeline.** The existing density adapter reads the enhanced
   height. Vanilla cave graph, aquifers, structures and feature registries are
   unchanged from the 0.1.0 prototype. Altering terrain can still affect cave
   entrances and structure placement; the output is not seed-identical vanilla.
6. **Deterministic sampling.** Noise uses world coordinates and a fixed landscape
   seed. A bounded cache per thread stores column heights; there is no shared
   mutable RNG or generation-order dependency. The full map's terrain profiles
   are prepared once on load, requiring roughly 85 MiB for persistent map arrays
   before JVM overhead and temporary smoothing buffers.

## What is intentionally not claimed

The original 0.2 valley signal is a procedural approximation. Version 0.3 adds
the terrain-analysis network and thermal simulation below, but does not simulate
hydraulic droplets or place river water. Water-filled high rivers, lake levels, geological strata,
scree and snow decorators need separate integration. The latest vanilla features
remain subject to their normal biome/placement rules; this does not force every
feature to appear inside the authored map.

The terrain PNGs render the Java height sampler with elevation colours and slope shading.
They do not show blocks, cave openings, vegetation or structures. The checker
loads real 26.3 registries and samples the vanilla generator, but does not replace
a Fabric launch and a full generated-world inspection.

## Validation and reproduction

```sh
python3 tools/build_mod.py
python3 tools/check_mod.py
```

See `dist/terrain-validation.txt` for measured landmask and elevation results.
The test checks all 3,145,728 map-grid samples, 12,000 off-grid samples, repeatable
parallel access and noise continuity across positive and negative chunk boundaries.
The vanilla integration test separately checks preset loading, biome resolution,
base height, both cave and rock density samples, and terrain outside the map.

## Version 0.3: erosion and basin-aware shaping

This extends the erosion/drainage ideas documented by
[TerrainForged](https://github.com/foldedapples/TerrainForged) with original
implementations adapted to a fixed map. No upstream implementation is copied.

1. **Thermal material transport.** Twelve alternating sweeps move material between
   adjacent columns whose height difference exceeds a 7.5-block talus threshold
   over a 16-block cell. Each transfer removes and adds the same amount. Coast,
   river, lake, lava and caldera cells are fixed; donors may lose at most 12 blocks
   and receivers gain at most six. The bake verifies conservation within floating
   point error and a decrease in squared-height energy.
2. **Depression-aware catchments.** A priority-flood traversal begins at coast and
   map-edge outlets. It creates a filled analysis surface and an outlet-directed
   parent graph. Filling is only used to find spill paths; it does not fill the
   rendered landscape or drain the authored lakes. The graph must be acyclic and
   non-increasing toward its outlets on that analysis surface.
3. **Rainfall-weighted accumulation.** Forest/wetland cells contribute more than
   desert/volcanic cells. A reverse traversal accumulates contributing rainfall
   toward each outlet. These are relative weights, not a calibrated climate model.
   The summed outlet flow must match total input rainfall within numerical tolerance.
4. **Stream-power-inspired incision.** Local slope and logarithmic contributing
   area control a bounded cut. A blurred shoulder widens the valley around its
   central cut. Deep filled depressions and protected masks avoid incision. Removed
   material is treated as exported sediment; there is no downstream sediment
   deposition model for the incision stage.
5. **Integrate with runtime terrain.** Baked height deltas blend with the 0.2 terrain.
   Procedural ridge detail is attenuated in high-flow corridors so it interferes
   less with the valleys. The final envelope allows at most -42/+36 blocks relative
   to authored heights, stays below Y 290, and preserves the land/ocean side of sea
   level. Cubic detail, valley blending and constraints mean that the final surface
   is not guaranteed to be downhill along every analysis-network edge.

The bake operates over the entire map to avoid independent tile-edge erosion seams.
It writes `sea/erosion.bin` into the mod; generation workers only read/interpolate
the fields. The two float fields add 24 MiB of persistent array storage (about
102 MiB total map arrays, excluding JVM overhead and temporary buffers). The
offline tool is omitted from the distributed mod JAR. No cave-graph JSON changes
are needed for this update.

New outputs:

- `dist/terrain-erosion-comparison.png`: full-map 0.2 vs 0.3.
- `dist/terrain-valleys.png`: close-up selected where catchment incision is strong.
- `dist/terrain-drainage.png`: diagnostic flow network over the height preview.
- `dist/erosion-validation.txt`: conservation and drainage measurements.

The earlier 0.1/0.2 JARs remain available for comparison; do not put multiple
versions into the same installation's mods folder. Use a new test world.

## Regional materials (0.5)

A registered material-rule wrapper applies the authored region palette during
Minecraft's surface pass, before falling back to the release's original rule.
Selection uses the map region, not just the vanilla biome, so regions sharing a
biome retain different geology. The build exports the palette from the Python
builder and preserves lava/caldera masks separately from the erosion inputs.
Both world presets use this wrapper; Mega Mountains adjusts the snowline.

`regional-materials.png` samples this runtime material selector with block map
colours and slope shading. It shows material distribution, not decorated chunks.
Surface changes are limited to a 16-block veneer near the authored height;
underwater, deep-cave and boundary positions use vanilla rules. Lava surfaces
replace the top solid block and use magma underneath; this does not add the old
builder's river carving or perched lakes.

## Compact layouts, winter caves and pre-generation (0.6)

`MapLayout` is the common world-to-authored coordinate transform. Divisors 2 and 4
warp coordinates by at most 64 authored blocks per axis, filter heights over a
small footprint and scale above-sea relief by sqrt(1/divisor). Biomes, materials
and authored masks follow the same transformed location. Full-size geometry is
unchanged; rectangular map bounds use the unwarped transform.

Every size has standard and tall presets. Vanilla cave noise remains in world
coordinates, keeping tunnels navigable. Mega graphs lift the explicit noodle
Y cutoff from 321 to 1025; mountain-interior checks cover cave and rock samples
above Y 320. The 26.4 registry supplies native ice caves below selected authored
cold regions; their materials and feature lists remain vanilla. Other cold cave
surfaces can receive packed/blue ice. 26.3 has no native ice-cave biome.

The separate pre-generation runner uses local RCON and normal force-loaded
chunks. It waits until the batch is loaded, synchronously saves, releases its
own tickets, saves that cleanup, and only then advances a durable checkpoint.
It journals ticket ownership before adding tickets, so interruption is recoverable.
It never removes pre-existing force-load tickets or sends external messages.
