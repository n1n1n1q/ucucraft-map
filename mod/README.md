# Sundered Sea generation mod — Java 26.4 / 26.3

This prototype makes **The Sundered Sea** available as a new world type. It uses
the existing 32,768 × 24,576-block continent heightmap and the project's 32 biome
regions as inputs to Minecraft's noise generator. Chunks generate as you explore;
the JAR is a generator, not a completed Minecraft save.

Version **0.6.0** adds half-size and quarter-size presets, softer compact island
coasts, proportionate mountain relief, and a resumable full-map generation tool.
The **26.4 build** uses the game's [native ice caves](https://www.minecraft.net/fi-fi/article/minecraft-java-edition-26-4) below authored winter regions,
including its own icicles, ice crystals and other biome features. The **26.3
build** instead frosts exposed cold-region caves with packed/blue ice; it cannot
supply 26.4's new blocks or mobs. See [size comparison](../dist/map-size-comparison.png).

Version **0.5.0** added regional surface materials to both the standard and Mega
Mountains presets. See the [material preview](../dist/regional-materials.png):
volcanic blackstone/basalt, lava over magma, coloured strata, calcite, glacier ice,
pale moss, swamp mud and crater patches. This samples the runtime material rules;
it is not an in-game screenshot.

Version **0.3.0** added offline thermal erosion, depression-aware catchment routing,
rainfall-weighted flow accumulation and valley incision to 0.2's warped ridges,
dunes, terraces and blended terrain profiles. See [the design comparison](TERRAIN_DESIGN.md),
[full layout preview](../dist/terrain-overview.png) and
[mountain close-up](../dist/terrain-mountains.png). These are height previews,
not screenshots of a populated Minecraft world.

New images: [v0.2 vs v0.3](../dist/terrain-erosion-comparison.png),
[valley close-up](../dist/terrain-valleys.png),
[drainage analysis](../dist/terrain-drainage.png). Cyan lines in the drainage
image show contributing-area analysis, not river water placed in the game.

## Status

- Compiled against official, unobfuscated Minecraft **26.3** and **26.4** JARs.
- Headless integration checks load the game's world-generation registries and
  this mod's world preset, compile the density functions, and sample caves and rock.
- A local 26.4 Fabric server successfully started the Quarter Mega world,
  generated its spawn area, and saved 128 pregenerated chunks across two runs,
  confirming checkpoint resume. Full-map pregeneration is in progress.
  Visual terrain quality, structure placement and multiplayer remain unverified.
- Keep the mod installed for this world's future chunk generation and loading.
  This is not a vanilla-compatible exported save.

## Install and create a test world

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) for your chosen **26.4** or **26.3** release
   (a compatible loader 0.19.5 or newer).
2. Download [Fabric API](https://modrinth.com/mod/fabric-api/versions?g=26.4)
   for your chosen **26.4** or **26.3** release. Fabric API supplies the registry initialization and mod-resource
   integration used by this mod.
3. Put the Fabric API JAR and `dist/sundered-sea-26.4-0.6.0.jar` in the Fabric
   installation's `mods` folder. On a default Mac installation, that is
   `~/Library/Application Support/minecraft/mods/`.
4. Launch the matching **Fabric** profile. Create a **new** world, select **The Sundered
   Sea** as the world type and keep **Generate Structures ON**. Do not select
   Superflat or use the old flat-ocean preset.
5. For the first test use Creative, commands enabled, seed `8675309`. To visit the
   Heartland, run `/tp @s 0 130 0`. The terrain near this point is around Y 111.
   Natural spawn is still chosen by Minecraft and is not forced to this location.

Use a new test world for 0.6.0. Its inland heights differ from earlier versions, so switching
an existing world can leave seams between old and newly generated chunks. Keep
only one Sundered Sea JAR in the installation's mods folder.

Fabric Loader and Fabric API are not bundled. Use only one Sundered Sea JAR,
matching your game version; a separate 26.3 compatibility build is available.

## What it preserves

- The map's large-scale continent outlines, elevation and named biome regions.
- The target release's cave density equations: cave entrances, cheese caves, spaghetti caves,
  noodles and pillars. Their terrain input changes, so the resulting caves are
  not identical to an ordinary world with the same seed.
- Vanilla aquifer, material, ore, vegetation and structure definitions. The mod
  uses the release's own registries instead of recreating individual features.
- Vanilla underground-biome selection, including the cave biomes found in the
  target release data. Cold regions additionally select native ice caves in 26.4. Nether and End generator settings are unchanged.
- A 512-block transition band around the map edges, followed by vanilla terrain.
  Biomes not represented by the authored palette can occur beyond the map.

Features remain subject to vanilla biome and placement requirements. This does
not guarantee every structure, mob or biome near spawn or within the authored map.

## Landscape differences in this prototype

The input is the chunk-resolution heightmap, refined inland with bounded cubic
interpolation and terrain-specific detail. Ocean and shoreline height samples
at or below Y 63 are unchanged. This
does **not** reproduce the old Python builder block for block. Regional topsoil,
subsoil and up to 16 blocks of exposed geology now come from its palette, with
deterministic material patches, terracotta/iron/gold bands, glacier ice and snow.
The authored lava mask places a one-block lava surface over magma; the caldera
mask changes Kharadun's surface to netherrack/crimson nylium. These masks retain
their original 16-block resolution. Volcanoes and mesas are exempt from generic
high-altitude snow. The Mega Mountains preset uses a higher snowline.

Minecraft still supplies vegetation, structures, ores and ordinary underwater
surfaces. Regional rules defer below the near-surface band, underwater and in the
map-edge transition. Exposed cave surfaces in cold regions can receive packed/blue
ice; native ice-cave biome surfaces defer to Minecraft. Deep geology and the cave density equations remain vanilla; the Mega presets
extend the noodle-cave height cutoff from Y 320 to the tall dimension ceiling. Custom
river carving, perched lake water, and additional ice/snow features are not
ported. The river/lake/caldera/lava masks still suppress added terrain detail;
only the lava mask places fluid in this surface pass. Terrain detail uses a fixed artwork seed to keep
the authored landscape reproducible; the Minecraft world seed still affects
caves and other vanilla generation. A thermal transport simulation relaxes steep
slopes; a contributing-area incision model cuts valleys. This is not a full
hydraulic droplet simulation or a water-flow simulation. The routing graph is
computed on a depression-filled analysis surface; final terrain details can
introduce local obstructions, so it is not yet a navigable river network.
Vanilla cave entrances can break the surface. The upper density fade is raised
to Y 296–312 to make room for the map's high peaks.

## Rebuild and check

Python 3.9+ and the installed game's Java **25 JDK** are required. No Python
packages, Gradle, or network downloads are required for this build route.

```sh
python3 tools/build_mod.py
python3 tools/check_mod.py
```

For a different game directory, pass `--minecraft "/path/to/minecraft"` to the
build command. The script finds the runtime's `javac`, or uses `javac` on PATH.
It reads the release's own data formats and refuses a game JAR other than 26.3.
The build now bakes erosion and drainage with up to 2 GiB Java heap available.
This work happens once during packaging, not each time a world is loaded. The
runtime loads the baked fields and interpolates them with the terrain sampler.

The build uses a compile-only declaration of Fabric's stable `ModInitializer`
interface. That declaration is **not** packaged in the mod; Fabric provides the
real interface at runtime. Minecraft classes and libraries are not bundled.
The checks also sample all 3,145,728 heightmap cells, verify unchanged land/ocean
classification, and check determinism at 12,000 off-grid positions. They generate
the two PNG previews and `dist/terrain-validation.txt` from the Java sampler.
Additional previews show the old/new terrain and drainage. The bake validates
material conservation, relief relaxation, acyclic downhill routing on the
analysis surface, and outlet accumulation; see `dist/erosion-validation.txt`.
The headless check simulates the registration window before vanilla bootstrap;
it does not test Fabric's loader or API mixins. Test helpers are not in the JAR.

Source: `mod/src/main/java/sea/`. Generated resources and temporary compiler
files: `mod/build/`. Output: `dist/sundered-sea-26.4-0.6.0.jar`.

## Regional material validation

The headless check evaluates decoded material rules with real Minecraft material
contexts for all sampled regions in both presets. It checks lava/magma placement
and delegation for water, deep caves and outside-map positions. It also writes
`dist/regional-materials.png` using approximate block map colours. Full decorated
chunks, flowing lava and the live RCON runner still need an in-game Fabric check. Existing generated
chunks retain their old materials.

## Map sizes

Smaller means smaller **width and length**, not just area. Each size has a
standard and a Mega Mountains preset.

| Size | Blocks | Authored chunks | Standard preset ID | Mega preset ID |
| --- | --- | --- | --- | --- |
| Full | 32,768 × 24,576 | 3,145,728 | `sundered_sea:sundered_sea` | `sundered_sea:mega_mountains` |
| Half | 16,384 × 12,288 | 786,432 | `sundered_sea:half` | `sundered_sea:half_mega` |
| Quarter | 8,192 × 6,144 | 196,608 | `sundered_sea:quarter` | `sundered_sea:quarter_mega` |

Compact presets share one coordinate transform for terrain, biomes and materials.
A small coast warp and local height filter soften thin island shapes; relief is
scaled by the square root of the horizontal ratio to avoid spikes. Sampled Mega
peaks are about Y 916 / 665 / 489, respectively; all retain the tall dimension.
Vanilla cave and feature sizes stay in world blocks, rather than shrinking.

## Generate the whole map before playing

Run [tools/pregenerate.py](../tools/pregenerate.py) against a **local running Fabric
dedicated server**. It asks Minecraft to generate and save the full authored
rectangle, including oceans, through its normal chunk pipeline. It runs to
completion in batches of 16 chunks; it does not load the whole map into RAM.
Chunk dependencies can generate a small margin outside the rectangle.

1. Put the matching Sundered Sea and Fabric API JARs in the server's `mods` folder.
2. For a new world, set `level-type=sundered_sea:quarter_mega` (or another ID from
   the table) in `server.properties` before first startup. Existing worlds retain
   their saved generator; changing this property does not rescale a saved map.
3. Set `enable-rcon=true`, a nonempty `rcon.password`, and `rcon.port=25575`.
   Keep RCON local. Start the server normally; the tool reads the password from
   the properties file, so it is not put on the command line.
4. From this repository, run:

   ```sh
   python3 tools/pregenerate.py --server "/path/to/fabric-server"
   ```

Use `--max-batches 4` for a short first run. Ctrl+C stops the process; repeat the
same command to resume. Run it without another pregenerator or players editing
force-load tickets. The runner reads the saved world's actual size, checks its
seed against the connected server, saves progress inside the world, and removes
only tickets it added. A failed save never advances the checkpoint. After
completion, stop the server normally; its world folder can be used in singleplayer
with the same mod/version installed.

A full map is millions of chunks and can take substantial time and disk space;
the quarter map uses 1/16 as many authored chunks. No full save has been generated
as part of this repository update. Preview the work count without connecting:

```sh
python3 tools/pregenerate.py --plan quarter
```

The runner requires Python 3.10+ on macOS/Linux. Its batch, save, recovery and
ticket-ownership behavior is covered by `python3 tools/test_pregenerate.py`.
The tests include both legacy level.dat generation settings and the separate
`data/minecraft/world_gen_settings.dat` format found in the live 26.4 save.
A live Fabric test also confirmed batch saving and checkpoint resume.

## Build the 26.4 edition

```sh
python3 tools/build_mod.py --game "/path/to/26.4.jar"
python3 tools/check_mod.py
```

Without `--game`, the builder uses the locally installed 26.3 JAR. Both builds
clone the selected release's own worldgen registries. Checks cover all six presets,
native ice-cave selection when present, and actual cave/solid density samples
inside mountains, including the Mega Mountains above Y 320.
