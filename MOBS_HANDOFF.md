# UCUCraft Mobs handoff • 13 December 2026

## Current state

**All 311 mobs are live as of 13 December 2026.** The plugin source is [ucucraft-mobs at b82d6f3](https://github.com/ucucraft/ucucraft-mobs/commit/b82d6f3ef6a50c0027ed7e43daf7c783362fd309) on `mob-redesign`.

The first release redesigned 160 mobs and added nine elementals, the Cask Hermit and 13 sea creatures. The Black Sails pool adds ten pirates. Pirate ships chase and board players' BlockShips vessels. See `REGIONAL_VARIANTS.md` for raids and `MOB_DESIGN.md` for authoring guidelines.

- 41 cave mobs, among them seven salamanders. 15 endermen. 32 ordinary mobs in other clothes.
- Every mob has a `spawn` clip and a pause while it plays. Every hunter has a `chase` clip. Crabs strike with hinged claws.
- 35 creatures with a body of their own: newts, tortoises, golems, sporelings, mimics, snapping plants, antlions, the Dune Borer, two wasps, two imps and the Cliff Harpy. The Horizon Ox and Breakwater Ox were removed. Existing ones revert to a husk and drowned respectively.
- 157 mobs have special moves (`Moves.java`). Banner carriers strengthen others nearby.
- Each mob gets its own size within the range of its land, and zombies, skeletons and golems come in several builds (`art/builds.py`). Mountain people are short and stocky, not tall, which differs from Oleh's first guess.
- Every regional creeper has its own fuse (`art/fuses.py`), some with flashes and rising light.
- Glowing mobs light the blocks around them, for each viewer only.
- Fixed for all mobs: legs froze while a mob aimed or attacked, and heads lagged behind the body at the start of a clip.

The `dist` and `build` paths below are local build output and are not in Git.

- [Field guide](dist/sea-mobs/field-guide.html) shows the real models, textures and clips. [Screenshots from the game](dist/sea-mobs/in-game.png).
- [Paper bundle](dist/sea-mobs/UCUCraft-Mobs-2.0.0-Paper.zip), [server content](dist/sea-mobs/sea-content.zip), [roster](dist/sea-mobs/BESTIARY.md), [spawn rules](dist/sea-mobs/REGIONAL_VARIANTS.md), [setup and authoring](dist/sea-mobs/README.md).
- The authoritative plugin checkout is `/Users/oleja/repos/ucucraft/ucucraft-mobs`. `build/mob-work/ucucraft-mobs` is an outdated staging copy. Ignore it.

## What Oleh wants

Regular Minecraft bodies painted in theme colors, smooth enough to pass for an official update, with bolder decoration where it helps. Creeper Overhaul sets the quality bar, for look only. Its assets are All Rights Reserved and none are used. Animations must work. More mobs are welcome, above all desert elementals and ocean life for people travelling on custom ships.

## Verified

- BetterModel's strict parser accepts all 183 models. Gradle build, Java tests and Python tests pass.
- On local Paper 26.4 build 61, `ucm test verify` reports 183 of 183.
- Every land mob and elemental was photographed in the real 26.4 client. Sea creatures were seen there too, some only partly because they are large.
- Natural sea encounters, steering around a boat, shark bites, elemental throws and death clips were observed in game. Two runs of 60 fights to the death left no stray models.
- A player without the pack gets no custom model when `model-pack.url` is set.
- The 278-mob build: strict parser, Gradle, Java and Python tests pass, and `ucm test check` finds 278 of 278 models. Spawns, chases, claw attacks, moving light, carried blocks and deaths were filmed in the real client. `dist/sea-mobs/new-mobs-demo.mp4` shows them.
- The 311-mob build passes the same checks, and `ucm test check` finds 311 of 311. Moves, fuses, golems and builds were filmed in the real client.
- Clothed mobs kept their look through a chunk unload and a restart. 120 mobs near one player cost about 0.6 ms per tick.
- A sloop raid on the rehearsal server with all plugins chased, fired and boarded without exceptions.
- A rehearsal on live's Paper build 64 with its Weather, Countries, Natural Resources, Items, Skills, Utils, WorldEvents and BlockShips jars had no exceptions. All 13 sandstorm species appeared during a Weather sandstorm and faded after it.
- Live validation reported zero problems. `ucm test check` found all 311 models. The separate `ucm test verify` run stopped when a player joined.
- The corrected public pack matches the live BetterModel build except for `pack.mcmeta`. All 311 mobs have item definitions and all 6,104 distinct BetterModel asset references resolve.

## Not verified

- Server cost of many creatures using special moves at once.
- Visual confirmation of the corrected client pack on live.
- Pirate raids with real people aboard. They were tested with a scripted player.
- Several players at once. Each model is made of display entities, and light blocks are sent to each player.
- The new mobs spawning in the real map's caves over a long session.
- Phantom-style petrel dives and serpent rams in a real storm.

## Traps

- BetterModel owns the death clip. `Bodies.death` must clear other clips first or the model stays behind as a statue.
- The model rides on the hidden mob. A sudden change of the mob's scale makes the model sink for a few frames. See `Bodies.grow`.
- A child bone with no key in a clip can start late. `core.py` adds the keys.
- `Model: ''` in the YAML must stay explicitly empty.
- Build the client ZIP from the **live server's** `plugins/BetterModel/build.zip` after startup. The rehearsal server uses obfuscated names and live uses readable ones. Mixing them causes pink and black models even when `ucm test check` passes. Use the metadata rewrite in `build/mob-work/pack.sh` for format `[104, 0]`. Compare all paths and file contents except `pack.mcmeta` with the live build. Publish under a fresh URL, set the matching SHA-1, run `ucm reload` and reconnect to test.

- Plugin spawns do not count toward Paper's mob cap. `variant-cap` (35 within 128 blocks) stops themed mobs from piling up on top of it.
- Paper applies `gamerule spawn_mobs` only after a restart. `paper-test/world` is saved with it off.

## Tools in `build/mob-work`

| Script | Use |
|---|---|
| `check.sh` | Draw, strict parse, compile and test. Set `ART_PYTHON` to a Python with numpy and Pillow. |
| `redeploy.sh`, `rejoin.sh` | Rebuild and start the local server in `paper-test`, then the offline test client |
| `stage.py`, `album.py`, `sea.py`, `burst.py`, `deaths.py`, `voyage.py` | Photograph and exercise mobs in game |
| `again.sh` | Redeploy to `paper-test`, wait and rejoin the client |
| `reel.py`, `cave.py` | Film short scenes and photograph mobs in a dark cave |
| `package.py` | Write `dist/sea-mobs` |

Backups from before the redesign are `pre-redesign-ucucraft-mobs.tgz` and `pre-redesign-dist.tgz`.

## Live deployment

Server access, the deployed file names, the backup and the rollback steps are in `MOBS_DEPLOY.local.md`, which stays on Oleh's machine because this repository is public.

Ask before every restart of the live server. Use a new pack filename and SHA-1 whenever models change, because clients cache the old one.
