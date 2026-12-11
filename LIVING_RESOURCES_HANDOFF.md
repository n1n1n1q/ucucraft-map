# Living resources handoff: region-native growth

Written 2026-12-11 for the agent who will build this. Read `PROJECT_HANDOFF.md` first for the project, servers and build.

**Status (2026-12-11):** implemented as a Paper plugin in `ucucraft-natural-resources` (0.1.0, built and unit-tested, not yet tested in game or deployed). It reads a raster baked from the worldgen jar instead of calling the mod at runtime. See its README. The open points below were decided by the owner as follows:

1. Runtime: a **Paper plugin**, like the other UCUCraft plugins. It cannot load on the Fabric map servers; the world must be served by Paper after pregeneration.
2. Oak: configurable. Default as proposed (native to Westwood, kindred in boreal–temperate, blocked elsewhere); `plants.oak.foreign: kindred` makes it grow at kindred speed everywhere. The kindred speed (default 0.25) is configurable too.
3. Wheat, carrots and potatoes: as proposed; mention in release notes.
4. Mushrooms: ruled only near the surface; deeper than `surface-depth` (8) below the map surface they grow normally.
5. Kelp: belt rule only, no native region.

## The decision

The owner chose the **kindred climate** rule, to be built later **as a separate plugin**, not inside the worldgen mod:

| Where the plant is | Growth |
|---|---|
| In one of its home regions | Normal (vanilla speed, bone meal works) |
| Outside home, but in one of its home climate belts | A quarter speed: let 25% of growth ticks through; bone meal succeeds 25% as often |
| In a foreign climate belt | No growth: random ticks do nothing and bone meal fails |
| Outside the authored map (vanilla terrain at the edges), the Nether, the End | Vanilla, no restriction |

The owner did **not** choose "native only", "imported soil" or "home herds" (animals breeding only at home). Animals are out of scope unless asked.

Open points as they were put to the owner (decisions in the status note above):

1. **What "plugin" means.** The servers run Fabric (Loader 0.20.1, Fabric API 0.169.2+26.4) because the worldgen is a Fabric mod. A Paper or Bukkit plugin cannot run there without replacing the server and losing the generator. The practical form is a separate server-side Fabric mod (its own jar beside `sundered-sea-*.jar`), using Mixin, which Fabric Loader provides. Confirm that this is what they meant.
2. **Oak.** The proposal gives oak saplings only to Westwood. Oak is the starter wood everywhere; consider letting oak grow at kindred speed anywhere, or treating it as native in all temperate land.
3. **Wheat, carrots and potatoes** from villages and chests will be planted everywhere. Under this rule they only grow at full speed in Heartland or Lanternport; that is the intent (trade), but say so in release notes.
4. **Mushrooms** grow in the dark anywhere, underground included. Decide whether the rule applies below ground (suggestion: only above the regional surface, or exempt mushrooms).
5. **Kelp** grows in the sea, and the region raster over open water is not meaningful (see the lookup below). Suggestion: kelp follows only the belt rule, with no native region.

## Source of the proposal

- Page with both maps: https://claude.ai/artifact/6wB4oduqPcUTjMtEk1fDoZ (private to the owner).
- `dist/resource-living.png` is the living-resources map; `dist/resource-ores.png` is the ore map, which is already built into 0.9.4.
- `tools/overview/ResourceMap.java`, array `LIVING`, is the source table: each region has a category and a list of items. The tables below are derived from it. If the owner changes the proposal, change `LIVING` and these tables together.

## Climate belts

From `mod/src/main/java/sea/MapClimate.java`. Heat at a point is `MapClimate.heat(mx, mz, altitude)`, which is latitude heat with noise, cooled by altitude above 95. Belts by heat:

| Belt | Heat |
|---|---|
| polar | below .12 |
| subarctic | .12–.22 |
| boreal | .22–.32 |
| cool temperate | .32–.42 |
| temperate | .42–.58 |
| warm temperate | .58–.68 |
| subtropical | .68–.80 |
| tropical | .80 and above |

Several regions are scattered over many islands and span several belts. A plant's **home belts** are the contiguous span of belts that each cover at least 15% of a home region's land, joined over all its home regions. These spans were measured on the Third Mega preset (every 16 blocks, heat with altitude):

| Region (index) | Land by belt (≥5%) | Home belt span |
|---|---|---|
| Heartland (0) | cool-temp 16%, temperate 83% | cool temperate – temperate |
| Westwood (1) | subarctic 8%, boreal 19%, cool-temp 34%, temperate 37% | boreal – temperate |
| Stormcrown (2) | boreal 8%, cool-temp 84%, temperate 6% | cool temperate |
| Blackmere (3) | cool-temp 22%, temperate 37%, warm-temp 29%, subtropical 7% | cool temperate – warm temperate |
| Silverbirch (4) | cool-temp 9%, temperate 67%, warm-temp 19% | temperate – warm temperate |
| Glacier (5) | polar 43%, subarctic 56% | polar – subarctic |
| Snowpine (6) | polar 33%, subarctic 21%, boreal 16%, cool-temp 8%, temperate 12%, warm-temp 7% | polar – boreal |
| Shiverfjord (7) | polar 26%, subarctic 55%, boreal 8%, cool-temp 8% | polar – subarctic |
| Sunscar (8) | temperate 7%, warm-temp 63%, subtropical 29% | warm temperate – subtropical |
| Dunesea (9) | warm-temp 28%, subtropical 45%, tropical 25% | warm temperate – tropical |
| Emberleaf (10) | temperate 19%, warm-temp 21%, subtropical 13%, tropical 44% | temperate – tropical |
| Deepeye (11) | polar 64%, subarctic 35% | polar – subarctic |
| Rustreach (12) | boreal 80%, cool-temp 16% | boreal – cool temperate |
| Marblehold (13) | subarctic 76%, boreal 22% | subarctic – boreal |
| Beryl (14) | cool-temp 29%, temperate 67% | cool temperate – temperate |
| Verdigris (15) | boreal 42%, cool-temp 54% | boreal – cool temperate |
| Wreckers (16) | temperate 74%, warm-temp 25% | temperate – warm temperate |
| Whisperdeep (17) | warm-temp 37%, subtropical 62% | warm temperate – subtropical |
| Lanternport (18) | subarctic 14%, boreal 36%, cool-temp 22%, temperate 19%, warm-temp 8% | boreal – temperate |
| Kharadun (19) | cool-temp 36%, temperate 46%, warm-temp 14% | cool temperate – temperate |
| Breezespire (20) | subarctic 10%, boreal 89% | boreal |
| Aurum (21) | temperate 10%, warm-temp 25%, subtropical 60% | warm temperate – subtropical |
| Pyre (22) | tropical 98% | tropical |
| Verdhollow (23) | subtropical 16%, tropical 83% | subtropical – tropical |
| Coralmere (24) | tropical 98% | tropical |
| Pale Hollow (25) | cool-temp 31%, temperate 68% | cool temperate – temperate |
| Geodehaven (26) | tropical 99% | tropical |
| Mirewood (27) | warm-temp 25%, subtropical 73% | warm temperate – subtropical |
| Mooshroom (28) | polar 88%, subarctic 11% | polar |
| Starfall (29) | tropical 100% | tropical |
| Floes (30) | polar 98% | polar |
| Skerry (31) | scattered across all belts | subarctic – warm temperate |

## What grows where (from the proposal)

Crops and growing plants:

| Plant | Home regions | Home belts |
|---|---|---|
| Wheat, potatoes | Heartland | cool temperate – temperate |
| Beetroot | Heartland, Kharadun | cool temperate – temperate |
| Carrots | Lanternport | boreal – temperate |
| Pumpkins | Westwood, Lanternport | boreal – temperate |
| Melons | Emberleaf, Verdhollow | temperate – tropical |
| Sugar cane | Blackmere | cool temperate – warm temperate |
| Cactus | Dunesea, Aurum | warm temperate – tropical |
| Cocoa | Verdhollow | subtropical – tropical |
| Bamboo | Verdhollow, Mirewood | warm temperate – tropical |
| Sweet berries | Snowpine | polar – boreal |
| Glow berries (cave vines) | Whisperdeep, Geodehaven | warm temperate – tropical |
| Torchflowers, pitcher plants | Starfall | tropical |
| Mushrooms | Mooshroom | polar (see open point 4) |
| Sunflowers (bone meal on grass) | Kharadun | cool temperate – temperate |
| Flowers for dyes (bone meal on grass) | Silverbirch | temperate – warm temperate |
| Kelp | Shiverfjord, Wreckers, Skerry | polar – warm temperate (see open point 5) |

Saplings:

| Sapling | Home regions | Home belts |
|---|---|---|
| Oak | Westwood | boreal – temperate (see open point 2) |
| Birch, cherry | Silverbirch | temperate – warm temperate |
| Spruce | Snowpine, Shiverfjord, Stormcrown, Beryl, Verdigris | polar – temperate |
| Jungle | Verdhollow | subtropical – tropical |
| Acacia | Emberleaf | temperate – tropical |
| Dark oak | Whisperdeep | warm temperate – subtropical |
| Mangrove propagule | Mirewood | warm temperate – subtropical |
| Pale oak | Pale Hollow | cool temperate – temperate |
| Azalea | Geodehaven | tropical |

Exempt: nether wart, chorus, and anything in the Nether or the End.

The proposal also names products that do not grow (apples from Westwood's oaks, eyeblossoms, lily pads, calcite, ice, sulfur, coral). They need loot-table or trade work rather than a growth rule, and are not part of this decision.

Within a region, parts could differ further, for example sugar cane only on river banks (`MapLayout.riverbank`) or cocoa only in Verdhollow's wettest valleys (`MapClimate.wetness`). These are optional ideas, not part of the decision.

## Looking up region and belt at a block

The plugin can call the worldgen mod's classes directly when both jars are on the server (package `sea`, all public):

```java
// The overworld's generator tells the preset in use.
if (level.getChunkSource().getGenerator().getBiomeSource() instanceof sea.MapBiomes map) {
    boolean mega = map.mega(); int div = map.divisor();          // the deployed world is third_mega: mega=true, div=3
    if (sea.MapLayout.weight(x, z, div) < 1) { /* vanilla terrain at the edge: no rule */ }
    int mx = sea.MapLayout.mapX(x, z, div), mz = sea.MapLayout.mapZ(x, z, div);
    int region = sea.TerrainMap.biome(mx, mz);                 // index into world_data_meta.json biome_keys (0..31)
    double heat = sea.MapClimate.heat(mx, mz, sea.TerrainMap.height(mx, mz));
}
```

Caveats:

- `TerrainMap.biome` over open water is not a meaningful land region. Check land with `MapLayout.baseHeight(x, z, mega, div) >= 62.5f`.
- `MapClimate.heat` takes the authored full-scale height (`TerrainMap.height`), not the block's Y. The biome layout uses the same convention, so a crop's belt matches the biome the player sees. A greenhouse on a high roof does not change it.
- Map coordinates are the world position times the divisor plus a warp, so `MapLayout.mapX/mapZ` must be used; do not divide by hand.
- Cache per chunk or per column (for example a small map keyed by chunk position); random ticks are frequent.
- A cleaner coupling would be a small public API in the worldgen mod (for example `sea.RegionLookup.region(ServerLevel, BlockPos)` and `belt(...)`), so the plugin does not depend on internal classes. It does not exist yet; add it to the mod if the owner agrees.

## Where to hook (26.4 class names, Mojang mappings)

These block classes exist in the 26.4 jar (checked): `CropBlock` (also covers beetroot, carrots, potatoes), `StemBlock` (melon and pumpkin), `SaplingBlock`, `MangrovePropaguleBlock`, `AzaleaBlock`, `CocoaBlock`, `SugarCaneBlock`, `CactusBlock`, `BambooStalkBlock`, `BambooSaplingBlock`, `SweetBerryBushBlock`, `CaveVinesBlock`, `PitcherCropBlock`, `TorchflowerCropBlock`, `MushroomBlock`, `GrowingPlantHeadBlock` and `KelpBlock`, and the interface `BonemealableBlock`. Check each method's exact name and signature with `javap` before writing mixins; only the class names were checked.

- Random-tick growth: cancel or thin the growth in each class's `randomTick` (or the method it calls to advance, such as the sapling's tree growth).
- Bone meal: `BonemealableBlock.isBonemealSuccess` and `performBonemeal` in each class. Flower and sunflower spreading from bone meal on grass is in the grass block's bone meal path.
- The worldgen mod compiles without Fabric API or Gradle (`tools/build_mod.py`: javac against the game jar plus a one-file `ModInitializer` stub). Mixins also need the sponge-mixin jar on the compile classpath; Fabric Loader ships it (look under `build/climate-server/.fabric/` or `libraries/`).

## Testing

- Headless: reuse the pattern in `mod/src/test/java/sea/OreCheck.java` and `tools/check_mod.py` for lookups (region and belt at known points, for example Heartland centre at Third Mega X 312, Z −299 is region 0, temperate).
- Live: copy only the server runtime (not a world) to a scratch folder, as done for the 0.9.3 geyser and 0.9.4 ore tests. Use its own ports and RCON password and a fresh world. Plant crops with `/setblock`, force-load the chunks, raise `randomTickSpeed`, and count growth stages after a fixed time in a native, a kindred and a foreign spot. Never test on the running servers.

## Rules from the project

- Do not deploy to, restart or switch the running servers or BlueMap without the owner's approval.
- Server directories hold credentials in `server.properties`; never copy them into shared material.
- Do not commit unless asked; the repository has no commits yet.
