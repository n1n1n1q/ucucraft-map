# Sundered Sea project handoff

Snapshot from 2026-12-10, Europe/Kyiv. The project builds an authored Minecraft Java world with Fabric world generation, vanilla caves and features, regional surface materials, and a local BlueMap viewer.

## Which world to open

| World | Local game address | BlueMap | Save under build/ | Installed terrain |
|---|---|---|---|---|
| Original Quarter Mega | 127.0.0.1:25575 | [Original map](http://127.0.0.1:8100/#quarter_mega:0:100:0:1500:0:0:0:0:flat) | playable-server/Sundered-Sea-Quarter-Mega | 0.6.0 |
| Tectonic Quarter Mega | 127.0.0.1:25576 | [Updated map](http://127.0.0.1:8100/#overworld:0:100:0:1500:0:0:0:0:flat) | tectonic-server/Sundered-Sea-Tectonic | 0.8.0 plus the ground-cover datapack |
| Climate Third Mega (0.9.2) | 127.0.0.1:25577 | [0.9.2 map](http://127.0.0.1:8101/#overworld:1365:100:0:3300:0:0:0:0:flat) | climate-server/Sundered-Sea-Climate-092 | 0.9.2 (third_mega) plus the ground-cover datapack |
| Climate 0.9.3 candidate (pregeneration server, not for play) | 127.0.0.1:25578 | [0.9.3 map](http://127.0.0.1:8101/#climate_093:1365:100:0:3300:0:0:0:0:flat) | climate-093-server/Sundered-Sea-Climate-093 | 0.9.3 (third_mega) plus the ground-cover datapack |
| Climate 0.9.1 (previous, not served) | — | [0.9.1 map](http://127.0.0.1:8101/#climate_091:1024:100:0:2500:0:0:0:0:flat) | climate-server/Sundered-Sea-Climate-091 | 0.9.1, Quarter Mega (jar kept as climate-server/sundered-sea-26.4-0.9.1.jar.backup) |
| Climate 0.9.0 (previous, not served) | — | [0.9.0 map](http://127.0.0.1:8101/#climate_090:1024:100:0:2500:0:0:0:0:flat) | climate-server/Sundered-Sea-Climate | 0.9.0 (jar kept as climate-server/sundered-sea-26.4-0.9.0.jar.backup) |

All three use Minecraft 26.4, Fabric Loader 0.20.1, seed 8675309, and the quarter_mega preset. The Climate world is a fresh save; its rectangle is 10,240 × 6,144 blocks (X −4096 through 6143) because 0.9.0 extends the map east. Its own BlueMap instance (build/bluemap-climate, port 8101) leaves the original viewer untouched. The older worlds' authored rectangle is 8,192 × 6,144 blocks (X −4096 through 4095, Z −3072 through 3071). Vanilla terrain takes over at the outer transition. Both worlds completed all 196,608 chunks. The original BlueMap render completed. At the last check around 17:10, BlueMap was still processing Tectonic regions. Check its debug log for current status.

The Tectonic server granted n1n1n1 allowlist and operator access. The original server maintains separate access lists. The game ports above are for clients on this Mac. The viewer runs BlueMap CLI 5.30 on loopback port 8100 and watches both saves. Its map ID overworld means Tectonic. Dynmap had no listed Fabric build for this game release when checked.

## Terrain history and open issue

- **0.6.0** is the original playable baseline with regional terrain, erosion, compact sizes and optional Mega relief.
- **0.7.0** introduced plate spreading and collision belts, deep rifts, lowland rivers following drainage to the sea, and varying seafloor materials. Warm shallow seas use vanilla coral features. A particular reef colony was never verified. Example Quarter Mega X/Z locations are −2966/2438 for a warm shelf, −1478/−354 for a rift and −338/−502 for a river.
- **Climate** runs hot in the south (positive Z, map bottom) to cold in the north. Elevation cools mountains. Regional rock palettes and climate biome selection are separate.
- **0.8.0** graded the shore on both sides, added moss, rooted dirt and coarse dirt patches, and paired the mod with a world-specific datapack for grass clumps, forest ferns and occasional harvestable wheat in plains and savannas. The Tectonic save began under 0.7.0. Existing chunks retain their original generation. Full pregeneration finished after the 0.8.0 update.
- **0.8.1** fixes the dry beach below sea level. At X 1432, Z −408 the saved surface was Y 58, with adjacent water at Y 62. Minecraft's aquifer samples eight blocks above its supplied surface estimate. The fix adjusts that estimate near the waterline. The game generator then returned source water at Y 62 at the reported site and nine other sampled columns. The headless worldgen checks passed, including a coastal regression test. [Reported beach](http://127.0.0.1:8100/#overworld:1432:62:-408:0:0:1.57:0:0:free)
- **Pending decision:** 0.8.1 is built in dist and has not been deployed to either server. Replacing a jar does not repair saved chunks. The proposed rollout is to generate a separate corrected world, verify the reported beach, then switch the Tectonic server and BlueMap while retaining the current save. The owner has not approved that switch. Player builds would need migration to appear in the fresh copy. The example file issue.png was zero bytes, so the diagnosis used the supplied coordinates and saved-world data.

## 0.9.0 climate biomes, landforms and eastern extension (deployed to the Climate world)

- `mod/src/main/java/sea/MapClimate.java` now selects 41 land biomes from latitude heat (south hot, north cold), altitude cooling, moisture noise, slope and coast. Authored regions bias moisture or keep identities (Pale Hollow, Mooshroom, Whisperdeep, Floes). Mesas are badlands only in the hot belt; Kharadun is stony peaks and Pyre is badlands.
- Dappled Forest is the cool-temperate belt (heat .32–.42) between taiga and deciduous forest, and also covers temperate foothills cooled by altitude.
- `RegionalSurface` lays the ground of the chosen biome (sand, podzol, mud, snow, coarse dirt) on grass/sand/mud palettes; rock and volcanic palettes keep their tops.
- Biomes resolve by ID, so saves made before 0.9 still decode. Their new chunks would use the new layout and leave seams, so use a fresh world.
- `ClimateCheck` (run by check_mod.py) verifies all 41 biomes are reachable in all six presets, north-to-south temperature order, and belt order.
- Overview: `dist/biome-overview.png` (sources in tools/overview). The ground-cover pack now also covers sunflower plains, savanna plateau, old-growth birch and Dappled Forest.
- **Landforms** (`Landforms.java`, inspired by the Tectonic mod's features, applied on top of the eroded height in `MapLayout.height`; `MapLayout.baseHeight` keeps coastlines and open water unchanged):
  - Mountain ranges: long oriented crests with spurs on uplands above Y≈100 (three fixed orientations blended, so no shearing at large coordinates).
  - Valleys: broad U-shaped troughs along the baked drainage network (`TerrainMap.valley`).
  - Plateaus: two/three-tier terraces with ramps in mesas, savanna, meadow and desert; isolated two-tier buttes in dry country. Volcano cones are excluded.
  - Canyons: stepped-wall networks in badlands, mesas and dry savanna/desert uplands.
  - Dunes: asymmetric sawtooth dunes with slip faces and ripples in deserts.
  - Wetlands: swamp, mangrove and wet forest lowlands flattened toward sea level with flooded ponds.
  - Jungle pillars: tall rock columns on a 52-block grid in jungles.
  - Underground rivers: flooded karst tunnels (Y 50 floor, water to Y 62, air above) under hills, with the coastal aquifer level lowered along them.
- **Eastern extension** (`TerrainBakeExtension.java`, build-time only): the raster grows from 2048 to 2560 cells. New land is the Eastreach continent (snow-capped spine, wetland west coast, Aurum mesa upland in the dry southeast) plus polar islands, mid-sea islets, a jungle island (Verdhollow), a volcanic island (Pyre) and an atoll.
- `LandformCheck` (run by check_mod.py) finds flooded tunnels, ponds, pillars and canyons in real generator columns for every preset. Previews: `dist/landforms-preview.png`.
- **0.9.1** (user feedback on the volcano and on large uniform block patches):
  - Volcanoes (`Landforms.volcanoes`): Pyre and the Eastreach volcanic isle are rebuilt as clean cones (concave flanks, soft radial gullies, rimmed summit crater with a flat lava lake). The Mega layer had single-cell needles there. Authored lava corridors on the cones are dropped; elsewhere lava is only placed on gentle ground, and on slopes a corridor becomes a cooled magma/blackstone flow.
  - Surface texture (`RegionalSurface.Mixes`): every surface is a base block with small accent clusters that gather in loose drifts, instead of 36–83-block patches. Stone mixes andesite, cobblestone, tuff, cobbled deepslate, deepslate and gravel (mossy cobblestone and moss where wet); forests add podzol, coarse/rooted dirt and moss; plains and hills add coarse dirt, moss, gravel and stone; volcanic rock mixes basalt, blackstone, smooth basalt, tuff and rare magma. Moderately steep soil lets rock break through.
  - CliffTree ideas: terracotta bands on savanna cliffs; bare rock on cliff faces; sediment sorted by water depth (sand shallows grading to gravel, clay in the deeps; gravel bars and sand in rivers); wider beta-style beaches; desert oases (pool flooded to sea level, mud bank, ring of green); extra fallen logs, mossy boulders and shrubs and more wheat stands via the ground-cover datapack. Dry ground down to Y 56 keeps the regional surface, so vanilla badlands rules no longer paint orange bands along volcanic shores.
  - Previews: `dist/surface-texture-preview.png`; checks now also cover oasis water and the crater lava lake.
- `tools/pregenerate.py` now covers the wider map: 245,760 chunks for Quarter Mega (3,932,160 at full size).

## 0.9.2 rivers, highlands, variety and the Third preset (deployed to the Climate world, current)

- **Terracotta in the cold north** (reported at X −3128, Z −1171 in the 0.9.1 world): Rustreach is a mesa region, so plateau tiers and terracotta strata were applied in cold taiga too. Mesa strata, buttes, mesa canyons and full-strength plateaus now need dry country (`Landforms.dryCountry`: badlands, desert or a dry surface). Elsewhere mesa regions show granite or stone, and the baked mesa terracing fades out toward the north.
- **One active volcano.** Pyre keeps its crater lava lake. The Eastreach volcanic isle (Cinder Isle) is now Palm Reach, a jungle island. Kharadun is dormant: its lava corridors are cooled flows.
- **Great rivers** (`TerrainBakeRivers.java`, build-time): ten sea-to-sea channels, about 10–11 blocks of water at the centre (bed near Y 52) and 6–7 cells wide, so ships can cross the continents. Routes follow the cheapest low ground (Dijkstra) and avoid hugging the coast. Northway, Stormgate, Fjordrun, Heartwater, Meridian, Ashfall, Sunward, Longreach, Isthmus and Eastreach Pass.
- **Liveable Mega highlands** (`Landforms.highlands`, Mega only): in part of each high massif the ground between peaks is pulled to a shelf set by a 600-block envelope (`TerrainMap.megaEnvelope`), with a lower terrace and only scattered peaks above, so there are wide tablelands to build on. Mega ridge noise is rotated and warped, which removed square ridge rings.
- **More landform patterns:**
  - Buttes come in five shapes: two-tier, long mesa, hoodoo spire, ragged and three-tier.
  - Pillars come in four: tower, spire cluster, fin and stepped tower.
  - Canyon styles are stepped, slot, box and V-gorge.
  - Dune fields are transverse, seif, barchan and star, mixed at about a 1,500-block scale.
  - Plateaus have cuestas (tilted tiers) and variable step heights.
  - Wetlands have long sloughs.
  - The sheet `dist/landforms-preview.png` is built from `tools/overview/Variety.java`. `dist/mega-highlands-preview.png` shows the highlands before and after.
- **Stony shores** sprinkled along continental coasts (`MapClimate`: broad and local noise, more on rough or cold coasts).
- **Third preset** (`third`, `third_mega`): divisor 3, 13,664 × 8,192 blocks and 437,248 chunks (`tools/pregenerate.py --plan third`). Checks run it in both heights.
- Check changes: the lava check uses the Pyre crater lake. Landform sites in `LandformCheck` are chosen by their real constraints (flat canyon floors, pillar height band), and a tunnel roof may be crossed by vanilla caves.

## 0.9.3 volcanoes, geysers and dry country (built, NOT deployed)

Jars: `dist/sundered-sea-26.4-0.9.3.jar` and `dist/sundered-sea-26.3-0.9.3.jar`. Both pass `tools/check_mod.py` (38 checks, including the new `VolcanoCheck`). No server, save or BlueMap map was changed. The changes move terrain, rivers and biomes, so they need a **fresh world**; dropping the jar into the 0.9.2 save would leave seams. Switching the Climate server or BlueMap needs the owner's approval.

- **Pyre**: the cone had 1,590 river columns, some cut 166 blocks deep (`Landforms.apply` returned early below sea level). Rivers and tidal channels are now baked out of both volcanoes (`TerrainBake` `noRiver`), and the old drainage lines are cooled lava flows (`Landforms.lavaFlow`): magma and blackstone high up, basalt on the flanks, obsidian with a little crying obsidian where they reach the sea. Black gravel, blackstone and basalt beaches; dark seabed around the island.
- **Geysers** (`Geothermal.java`, `VentFeature.java`, feature `sundered_sea:volcanic_vents` attached to the badlands and stony peaks biomes). They use vanilla 26.x `potent_sulfur`: water above with magma below erupts periodically, water above lava erupts continuously, and dry vents emit noxious gas (nausea within about 3 blocks). Surface rules cannot create block entities, so the vent block is a feature; pads, pools, sinter rims and heat blocks come from `RegionalSurface`.
  - Pyre: 5–6 pools on its lower flanks (one continuous), 8 dry fumaroles with sulfur spikes on the crater rim, and a solfatara crust (tuff, sulfur, calcite, cinnabar) around the crater.
  - Kharadun: a hot-spring valley centred on map X 12636, Z 1396 (Third Mega about X 4180, Z 465) with 10–18 terraced pools, calcite sinter and sulfur crust.
  - Verified in a throwaway local server on Third Mega: vents carry their block entity, the continuous pool reports `continuous`, periodic pools erupt (two of four within two minutes), rim vents are `dry`.
- **Dunesea** is about 80% desert (was 39%); savanna only on its wetter fringe, plateau or windswept savanna on uplands, no jungle.
- **Dry washes**: small drainage channels in dry country (Sunscar, Dunesea, Aurum, hot dry belts) are no longer flooded rivers. They are shallow beds of sand, gravel and coarse dirt (ocean class `TerrainMap.WADI` = 6), wet only near the sea. Great rivers in the desert keep a green bank of savanna, grass, mud and sugar cane (`MapLayout.riverbank`).
- **Confluence lakes** (`TerrainBakeRivers.lake`): where great rivers cross, there is an irregular lake instead of an X: Sunward × Longreach, Northway × Stormgate and Heartwater × Meridian.
- **Mirewood** is swamp, mangrove, sparse jungle and dark forest (about 70–85% mire, was 41% savanna).
- **Kharadun** lowlands follow the climate (plains, Dappled Forest, sunflower plains); stony peaks stay above the tree line and in the geothermal valley.
- Overview: `dist/biome-overview.png` now compares 0.9.2 with 0.9.3 (`tools/overview/Overview.java map <out>` renders just the map panel, used for the "before" image).
- Rollout: the owner approved a side-by-side candidate. `build/climate-093-server` (ports 25578, RCON 25588, its own RCON password) pregenerates `Sundered-Sea-Climate-093` with the 0.9.3 jar and the ground-cover datapack. Progress is in `build/climate-093-server/pregeneration.log`. BlueMap map `climate_093` (`build/bluemap-climate/config/maps/climate_093.conf`) renders it; the climate BlueMap was restarted to load it, and its previous console log is `build/bluemap-climate/console-092.log`. The Climate server on 25577 still runs 0.9.2. **Switching it to 0.9.3 still needs the owner's approval.** To switch, stop both servers, move the 093 world into climate-server, set its level-name, swap the jar in climate-server/mods (keep the 0.9.2 jar as a backup), and point `climate_093.conf` at the moved world.

## 0.9.4 ore provinces (built, NOT deployed)

Jars: `dist/sundered-sea-26.4-0.9.4.jar` and `dist/sundered-sea-26.3-0.9.4.jar`; both pass `tools/check_mod.py` (46 checks, adding `OreCheck`). It includes everything in 0.9.3. Ores generate with chunks, so the 0.9.3 candidate world would need regenerating to get them.

- `OreProvinces.java` holds a richness per region and ore (coal, iron, copper, gold, redstone, lapis, diamond, emerald, amethyst geodes): 0 removes the ore, 1 is vanilla, up to 6. It is varied by district noise (±45%), plate collision belts (`PlateTerrain.suture`: gold, copper, redstone), altitude (gold, emerald, redstone), and Deepeye's kimberlite pipes (diamonds). Outside the authored map richness is 1.
- `OrePlacement` (`sundered_sea:ore_province`) is prepended to every overworld ore placed feature, overridden in `data/minecraft/worldgen/placed_feature/` (20 features, plus 16 `ice_cave_ore_*` copies in 26.4). It repeats the chunk origin by the richness.
- `VeinGate` (`sundered_sea:vein_gate`) wraps vanilla's copper and iron vein material rules; large veins form only where that metal is at least 1.4×.
- Verified in a throwaway server (0.9.3 vanilla against 0.9.4, same seed): Deepeye pipe diamonds 69 → 440 and lapis 61 → 0; Heartland gold 96 → 0; Verdigris copper 900 → 2,227; Aurum gold 177 → 400; Heartland raw-iron vein blocks over 256 chunks 34 → 0, Rustreach 9 → 6. Generator base columns do not run the material rule, so veins cannot be checked headlessly.
- Maps: `dist/resource-ores.png` and `dist/resource-living.png` from `tools/overview/ResourceMap.java` (Third Mega coordinates). The living-resources map (native crops, woods and animals per region) is a proposal, not in the game. The page in `dist/resource-page/` combines both.

## 0.9.5 trees (built; candidate world pregenerating, NOT deployed)

Jars: `dist/sundered-sea-26.4-0.9.5.jar` and `dist/sundered-sea-26.3-0.9.5.jar` (both pass `tools/check_mod.py`). Includes 0.9.3 and the 0.9.4 ore provinces.

- Tree shapes are pure Java in `mod/src/main/java/sea/trees/`: `TreeSpecies` (regular and big), `GiantTrees` (huge: a walker hierarchy of trunk, boughs, branches and twigs with curvature, gravity bands and dome-cap leaves; technique studied from Tan's Huge Trees, own code and designs), `TreeGroups` (biome to group, big share, giants per chunk), `TreeVoxels`.
- `sea.TreeFeature` (`sundered_sea:trees`): the 26 vanilla tree placed features listed in `TreeGroups.REPLACED` keep their placement but point here. `sea.GiantTreeFeature` (`sundered_sea:giant_trees`): one anchor per 32-block cell from the seed and `MapBiomes.landBiomeAt`, built chunk by chunk from a cached copy; it is first in vegetal decoration (step 9) of every overworld biome. Works only with the `sundered_sea:map` biome source.
- Leaves get their real distance to logs (persistent past 6), so they do not decay.
- The ground-cover datapack must be built with `--giants` for 0.9.5 worlds (`tools/build_groundcover.py <jar> <zip> --giants`); without it its biome files drop the giants. Built without the flag it still suits 0.8.0 to 0.9.4.
- 26.3 adapter: `tools/build_mod.py` renames `getBiome` to `getNoiseBiome` in `TreeFeature` (and the resolver in `MapBiomes`).
- Catalogue: `tools/trees/TreeExport.java` + `tools/trees/build_catalogue.py` build `dist/tree-catalogue/` (3D viewer, 153 trees), published as a private artifact.
- Rollout: the owner approved a 0.9.5 candidate. `build/climate-095-server` (port 25579, RCON 25589, its own RCON password, seed 8675309, third_mega) pregenerates `Sundered-Sea-Climate-095` with the 0.9.5 jar and the `--giants` ground-cover pack. Progress: `build/climate-095-server/pregeneration.log`. BlueMap map `climate_095` (`build/bluemap-climate/config/maps/climate_095.conf`); the climate BlueMap was restarted to load it (previous log `console-093.log`). The Climate server on 25577 still runs 0.9.2. **Switching it needs the owner's approval.**

## 0.9.7 W2027 map review (local candidate)

**Generate a fresh world.** The new river routes, coastal heights and biomes will create seams if mixed with older chunks. Keep the existing world, generator, ground cover and resource raster together. No deployed save was replaced for this review.

- Mushroom Island stays at its original coordinates. A temperate zone covers the islands and nearby sea, and mycelium takes priority over the snowline. Powder snow lies only on mountains: thin winding drifts (`Mixes.powder`) on gentle ground in snowy slopes, groves and frozen or jagged peaks, and on snow caps above the snowline in any biome. Snowy lowlands have none. About 4–8% of mountain snow, against roughly 11% of all winter ground above Y 100 before.
- Whisperdeep has sculk fields with moss and deepslate. Coralmere stays sandy. Geodehaven loses the random surface amethyst while underground geodes remain. Big trees require dry land on both sampling rings and avoid bare-rock islands. Beach palms use their smallest size.
- The ten main river routes meander, keep their deep beds and widen into irregular lakes at crossings. A buffer keeps tidal channels from cutting thin strips along their banks. Dunesea stays desert across ridges with green riverbanks and oases. The mesa palette shifts toward ochre and orange.
- Rocky shores rise into cliffs. The dry belt has wider and deeper canyons with raised rims. Local relief breaks up long contours, and Mega mountain shelves are softer.
- Pyre remains the active volcano. Its crater has a solid density floor and a repair pass after biome carving. Kharadun has eroded andesite highlands with a geothermal valley. Its spring pools remain.
- Ocean monuments get a prismarine cap over a stone foundation reaching the seabed. The feature uses actual structure bounds and writes only inside the decorating chunk.
- **Quicksand** (`sea.Quicksand`, `sundered_sea:quicksand`) is a registered block with its own texture (drawn by `quicksand_texture` in `tools/build_mod.py`). It behaves like powder snow without the cold: entities sink in and move at about half speed, holding jump struggles slowly upward, a long fall lands without damage, and anything sunk past its eyes takes suffocation damage. Falling blocks land on it and mobs path around it. It breaks with a shovel, drops sand, or itself with Silk Touch. `RegionalSurface.quicksand` places pits one to three blocks deep around the banks of desert oases, in dry washes, on low savanna river banks and in swamp and mangrove lowland just above the water. On third_mega this covers about 0.3% of desert, 0.7% of savanna and 3.5–4.3% of swamp columns. **Because it is a new block, clients need this jar and Fabric API installed.** BlueMap needs the jar in its resource packs to draw the texture.

Build with `tools/build_mod.py` and check with `tools/check_mod.py` for 26.3 or 26.4. For optional ground cover, build the matching zip with `tools/build_groundcover.py <game.jar> <output.zip> --giants`. It carries the monument and winter features in biome overrides. Regenerate the Natural Resources raster with the same generator and preset when creating a new Paper world. The 0.9.7 resource build staged for this review uses `third_mega`.

`WinterMapCheck` covers island materials, coastal temperatures, powder frequency, quicksand placement, tree exclusions, cliffs and crater columns on the eight presets. The monument test uses synthetic water and an existing pillar at a chunk boundary. In a fresh `third_mega` world, inspect Sunward and Longreach near X −4530 Z 1990, Heartwater and Meridian near X −565 Z −624, and Pyre near X 2632 Z 3229. Check a deep-water monument and Pyre after all decoration passes in game.

## 0.9.7 on the live Paper server (deployed 2026-12-18)

The live server is Paper 26.4 on EC2 (`ec2-user@51.20.79.143`, key `ucucraft-countries/minecraft.pem`, systemd unit `minecraft`, directory `/opt/minecraft/server`, console in tmux session `mc`). Paper cannot run the Fabric generator, so the world is pregenerated locally and its overworld terrain copied in:

- `build/deploy-097-server` (Fabric 26.4, loader 0.20.1, Fabric API 0.169.4+26.4, loopback port 25580, RCON 25590) generated `Sundered-Sea-097` with `third_mega`, seed 8675309 and the `--giants` ground-cover pack: 437,248 chunks, 522 regions, 4.5 GB. Set `pause-when-empty-seconds=-1`, or 26.x stops ticking an empty server after a minute and pregeneration stalls.
- Its start script passes `-Dsundered_sea.quicksand=minecraft:suspicious_sand`: Paper cannot load `sundered_sea:quicksand`, so pits are stored as suspicious sand without a loot table (4,300 chunks hold some). A Paper-side quicksand (sinking mechanic plus its own texture through the server resource pack) is still to be written; it should convert these markers.
- On the server only the overworld `region`, `entities` and `poi` were replaced. `level.dat` settings, the `sundered-sea-paper.zip` datapack (tall overworld, open sea past the edge), the Nether, the End and all plugin data were kept. The world spawn and the overworld players moved to 16 90 80; inventories were kept. Natural Resources 0.9.0 got the 0.9.7 raster (only that jar entry changed) and logs `third_mega (worldgen 0.9.7)`.
- Backup of everything replaced: `/opt/minecraft/backups/world-pre-097-20261218T154807Z` (old region/entities/poi, level.dat, players, the previous plugin jar). Restoring means stopping the unit and moving those back.
- Dynmap was purged and fully re-rendered. The BlueMap plugin is not installed on the server; only its old data folder remains.

## 0.9.6 map review fixes (candidate world pregenerating on 25579, NOT on the live server)

Jars: `dist/sundered-sea-26.4-0.9.6.jar` and `dist/sundered-sea-26.3-0.9.6.jar` (both pass `tools/check_mod.py`). The ground-cover pack built with `--giants` now also lists palms and the winter shore ice, so it needs 0.9.6.

- Trees: big-tree shares are about 60% of 0.9.5 and giants half as frequent. Giants (`GiantTreeFeature.roomy`, rings at 56 and 112 blocks) and big trees (24 and 48) grow only inside a wide stand of their own biome group. Giant crowns carry leaf sleeves along the outer branches, so from above they read as a canopy, not a star of bare boughs.
- Regular trees: in 26.x the `dirt` block tag holds only dirt, coarse dirt and rooted dirt, so tree soil checks that relied on it rejected grass and podzol (most regular trees in 0.9.5 and the first 0.9.6 world never grew). `TreeBlocks.earthy` lists grass, podzol and mycelium by name. `TreeFeature` now takes the map's surface biome (`MapBiomes.landBiomeAt`) instead of the chunk's biome at the spot.
- Palms (`TreeSpecies.Species.PALM`, `sea.PalmFeature`, `sundered_sea:palms`): around desert oases, on warm beaches and on warm island ground near the sea; second in vegetal decoration of the biomes in `PALM_BIOMES` (`tools/build_mod.py`).
- Structures: no villages, no overworld ruined portals, no woodland mansions (their `has_structure/*` biome tags are emptied; the Nether keeps its ruined portals). Ocean monuments use spacing 56 / separation 14 chunks instead of 32 / 5, about a third as many.
- Snow (`Mixes.snowCover`): broad powder-snow patches (about 10% of snowy plains, 20% of snowy mountains) and, on mountains (Y 100 and up, peaks, slopes, groves), packed ice and ice sheets plus packed-ice streaks down steep faces.
- Past the map edge: `MapLayout.SEA_BAND` (768 blocks) of open sea at the edge's ocean temperature over a deep floor, then `SEA_BLEND` (384) into vanilla terrain, so a world border at the edge looks over water to far land.
- Climate: frozen and jagged peaks only where heat < 0.3 (or above authored height 250 in the cool belt); other summits are stony peaks or meadow. That removes the snow plateau at 1448,-274. More open snowy plains in the cold lowlands.
- Northern winter (`MapLayout.winter`, warmth below about 0.25, where the snowy biomes are): a snow-block pack on all ground down to the waterline (sheer cliffs keep some rock); winter coasts are snowy beaches; `sea.WinterShoreFeature` (`sundered_sea:winter_shore`, last in step 10) lays snow-covered shore ice out to 26 blocks from land, breaking into bare ice and open water.
- Surfaces: ground and rock mixes vary by region (`Mixes.variety`: none in about a third of the land, sparse or rich elsewhere); beaches fade into the ground behind over about 10 blocks (`MapLayout.shoreDistance`); vent sulfur thins out over several blocks; Pyre's rim sulfur fades more slowly.
- Starfall (region 29, the ring island in the south-west) takes its climate's green ground, with crater rock only on the steep inner walls and in ejecta patches.
- Mega mountains: about a third (`TerrainMap.alpine`) stay sharp; the rest get rounder crests, gentler flanks and broad shelves every ~45 blocks.
- Rollout (owner asked, 2026-12-11): the 0.9.5 candidate server was stopped; its world is kept as `build/climate-095-server/Sundered-Sea-Climate-095-backup-0.9.5` (old logs renamed `*-0.9.5.log`). The same server dir, port 25579 and world name now run 0.9.6 with the `--giants` pack (regenerated once more after the tree soil fix; the first 0.9.6 world, which nobody played, was deleted); `tools/pregenerate.py` fills the authored rectangle (the sea band past the edge is not pregenerated). BlueMap map id stays `climate_095` (renamed "Sundered Sea 0.9.6 — candidate"); its old tiles were cleared and it re-renders (previous log `console-095.log`).
- Catalogue rebuilt in `dist/tree-catalogue/` (162 trees, palms added, new frequencies); not yet republished.

## Living resources (decided, not started)

The owner chose region-native growth with the kindred-climate rule (full speed at home, a quarter speed in the same climate belt, none elsewhere), to be built later as a separate plugin. Everything the next agent needs is in `LIVING_RESOURCES_HANDOFF.md`.

## Biomes and ideas still open

The new autumn biome is Dappled Forest. It is absent from the authored interior. A proposed placement is the cool-temperate foothills between deciduous forests and taiga. Other gaps include cherry groves, meadows, flower forests, sunflower plains, old-growth birch and pine/spruce taiga, snowy plains, snowy slopes, snowy beaches, grove, bamboo and sparse jungle, savanna plateau, windswept savanna and wooded badlands. Mangrove swamp, eroded badlands and ice spikes have palette entries but are unreachable through the current climate rules. Ocean temperatures, rivers and underground biomes have their own selection paths.

Ideas discussed for future work include wind-bent spruce families, fallen trunks, exposed roots, driftwood, gravel bars on inside bends, eroded outer banks, clustered coral heads, and visible rock bands crossing rift walls. Custom tree/object placement and the proposed Dappled Forest belt are still design ideas. An asset can start as a sketch with a height in blocks, a structure NBT file, a schematic or a reference link. No custom tree asset has been supplied. The suggested first prototype was one northern river bend.

## File structure

Paths are relative to this repository. Generated files and repeated region tiles are grouped below.

```text
README.md                        Original flat-world builder instructions
world_data.npz                   Authored raster fields
world_data_meta.json             Biome keys in palette order
build_world.py                   Offline region writer and regional style definitions
verify_region.py, verify_all.py   Independent checks for offline region output
pyproject.toml, src/              Python project metadata and package
mod/
  README.md, TERRAIN_DESIGN.md    Mod build notes and terrain design
  src/main/java/sea/
    SunderedSea.java             Fabric registration
    PlateTerrain.java            Plate boundaries and elevation changes
    TerrainBake.java             Offline drainage, erosion, river beds and shore grading
    TerrainMap.java              Baked data loading, interpolation and Mega relief
    TerrainDetail.java           Noise and local terrain shaping
    MapLayout.java               Scaling, warping, climate and cold-region rules
    MapDensity.java              Terrain density and coastal aquifer correction
    MapBiomes.java               Surface, ocean and cave biome selection
    RegionalSurface.java         Land and underwater block palettes
    Landforms.java               Ranges, valleys, plateaus, canyons, volcano cones, lava flows
    TerrainBakeRivers.java       Great rivers and confluence lakes (build time)
    MapClimate.java              Climate biome selection
    Geothermal.java              Geyser pools, fumaroles and the Kharadun hot-spring valley
    VentFeature.java             Places potent_sulfur vents (sundered_sea:volcanic_vents)
    OreProvinces.java            Ore richness per region, belt, district and pipe
    OrePlacement.java, VeinGate.java  Apply ore provinces to features and large veins
  src/test/java/sea/             Registry, terrain, layout and material checks
  build/, build-26.3/, build-26.4/  Generated classes, resources and build metadata
tools/
  build_mod.py                   Produces versioned jars and registry resources
  build_groundcover.py           Builds the 26.4 ground-cover datapack
  check_mod.py                   Runs game-code integration and terrain checks
  pregenerate.py                 Resumable chunk generation over local RCON
  test_pregenerate.py            Checkpoint and force-load ownership tests
dist/                            Release jars, datapack zip, heightmaps, previews, reports
build/
  sundered_sea/                  Legacy offline region output and maps
  playable-server/               Original world, installed mods, launcher and logs
  tectonic-server/               Updated world, installed mods, launcher and logs
    Sundered-Sea-Tectonic/
      datapacks/                 Installed ground-cover zip
      dimensions/minecraft/overworld/region/   Saved Overworld chunks
      sundered-pregen.json       Resumable generation checkpoint
  climate-server/                0.9.0 world (fresh), installed mods, launcher and logs
  bluemap-climate/               Separate BlueMap for the 0.9.0 world (port 8101)
  bluemap/
    start-map.sh, bluemap.jar    Local viewer and renderer
    config/maps/                 Overworld and Quarter Mega save mappings
    data/logs/debug.log          Rendering progress
    web/maps/                    Generated viewer tiles
```

## Operating notes

Run commands from the repository root. The build uses the installed Minecraft client jar and Java 25 compiler. Building regenerates the selected mod build directory. Release jars go to dist. The build and check commands do not install them on the server.

```sh
.venv/bin/python tools/build_mod.py --game "$HOME/Library/Application Support/minecraft/versions/26.4/26.4.jar" --build-name build-26.4
.venv/bin/python tools/check_mod.py --build-name build-26.4
.venv/bin/python -m unittest discover -s tools -p test_pregenerate.py
```

Each server has its own start-server.sh. BlueMap has build/bluemap/start-map.sh. Check for existing instances before starting another. For progress, read build/tectonic-server/pregeneration.log and build/bluemap/data/logs/debug.log. The first records saved chunks. The second records rendered tiles and whether work is queued.

For a new or interrupted Tectonic pregeneration, use the following command with the intended server running. The worker checks the world fingerprint, seed and checkpoint lock. New checkpoints use 16 × 16 chunks per batch (768 batches for Quarter Mega). Older checkpoints retain their original order. A measured 30-second window yielded 17 batches, about 145 chunks per second. BlueMap processes saved regions independently.

```sh
.venv/bin/python tools/pregenerate.py --server build/tectonic-server --timeout 600
```

Server directories contain local credentials in server.properties. Share this handoff, source and intended release artifacts separately from private server configuration.
