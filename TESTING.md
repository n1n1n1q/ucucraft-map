# Testing and known bugs

This file feeds the repo's GitHub issues. Each `###` entry under **Known bugs** becomes a Bug issue, and each one under **To test** a Testing issue. After adding entries, run `python3 scripts/sync_issues.py <path to this checkout>` from [ucucraft/.github](https://github.com/ucucraft/.github). It opens the missing issues and writes their numbers after the headings. When an issue is closed, remove its entry.

## Known bugs

### Mangrove swamp, eroded badlands and ice spikes never generate · #3

They have palette entries, but the current climate rules never select them, so they are unreachable in every preset.

- Add climate rules that reach them, or drop their palette entries.

### Rivers are not a navigable network · #4

The river routing runs on a depression-filled surface, and later terrain detail can block it, so rivers don't connect into a network a boat can follow end to end (see `mod/README.md`). The ten main routes in 0.9.7 meander and widen into lakes, but they are not checked for continuity.

- Check the ten main routes from source to sea in a 0.9.7 world and list where a boat gets stuck.

### Quicksand does nothing on the live Paper server

Paper can't load the mod's `sundered_sea:quicksand` block, so the 0.9.7 world on the server was pregenerated with `-Dsundered_sea.quicksand=minecraft:suspicious_sand`. The pits are plain suspicious sand there: solid, no sinking, no smothering, vanilla texture. Ocean ruins and desert pyramids also hold suspicious sand, but theirs carries a loot table and the pits' doesn't.

- Add a Paper-side quicksand: a carrier block players can sink into, the drag and smothering from `Quicksand.java`, its texture in a server resource pack, and a pass that turns the loot-less suspicious sand into the carrier.

## To test

### 0.9.7 map review in a fresh world · #5

**Kind:** Needs testing · **Environment:** fresh `third_mega` world on a scratch Fabric server with the 0.9.7 jar and the matching ground-cover pack

From [PROJECT_HANDOFF.md](PROJECT_HANDOFF.md):

- [ ] Sunward and Longreach near X −4530 Z 1990
- [ ] Heartwater and Meridian near X −565 Z −624
- [ ] Pyre near X 2632 Z 3229: crater floor and repair pass after all decoration
- [ ] A deep-water ocean monument with its prismarine cap and stone foundation
- [ ] Mushroom Island, Whisperdeep sculk fields, Coralmere, Geodehaven, Dunesea oases, mesa colours
- [ ] Rocky shore cliffs, dry-belt canyons and softened Mega shelves
- [ ] No seams where chunks meet

### Natural Resources raster from the 0.9.7 world · #6

**Kind:** Needs testing

- [ ] Rebake the raster with the 0.9.7 jar and `third_mega`, and compare each region's land share by belt with the handoff table
- [ ] `/growth` agrees with the biome the player sees at a few points in each region

### Tree catalogue and Paper switch · #7

**Kind:** Needs testing

- [ ] Republish the tree catalogue rebuilt for 0.9.6 (162 trees) and check palms and the new frequencies
- [ ] Pregenerate a world on Fabric, move it to Paper with the plugins, and confirm terrain past the authored rectangle (the sea band) is pregenerated too

### Quicksand on a Fabric client

**Kind:** Needs testing · **Environment:** survival world with the 0.9.7 jar and Fabric API on both sides

A headless check on a flat world passed: a pig dropped into a 3-deep pit sank to the bottom in 2.5 s, lost half a heart every half second once its eyes were under, and died after 3.5 s. A dropped item sank too. Nobody has played it yet.

- [ ] A player sinks and moves slowly, and holding jump climbs out of a 2–3 deep pit
- [ ] Smothering starts once the eyes go under, and the 1-deep rim never smothers
- [ ] A fall of more than 2.5 blocks lands on top with no damage, then sinks
- [ ] Sand falling onto it lands, mobs don't path into it, and a shovel gives sand (quicksand with Silk Touch)
