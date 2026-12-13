# UCUCraft Mobs handoff • 13 December 2026

## Current state

**The redesign has been live since 13 December 2026, 12:53 UTC.** The plugin source is on the `mob-redesign` branch of ucucraft-mobs.

All 160 earlier mobs keep their IDs, pools and traits but have new opaque bodies, textures and animations. There are 23 new mobs: nine elementals, the Cask Hermit and 13 sea creatures. The total on live is 183.

**Pirates are built and tested locally but not live.** The Black Sails pool adds ten mobs (193 in total), and pirate ships with cannons chase, shell and board players' BlockShips vessels. The plan of a raid is in `REGIONAL_VARIANTS.md` in the plugin checkout, and the requirements for a new mob are in `MOB_DESIGN.md`.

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

- A rehearsal on live's Paper build 64 with its Weather, Countries, Natural Resources, Items, Skills, Utils, WorldEvents and BlockShips jars had no exceptions. All 13 sandstorm species appeared during a Weather sandstorm and faded after it.
- On live after the restart: `bmob validate` 0 problems, `ucm test check` and `ucm test verify` 183 of 183, no errors in the log, and the served client pack matches the published file.

## Not verified

- Nobody has looked at the mobs with a real client on the live server yet.
- Pirate raids with real people aboard. They were tested with a scripted player.
- Several players at once. Each model is made of display entities.
- Phantom-style petrel dives and serpent rams in a real storm.

## Traps

- BetterModel owns the death clip. `Bodies.death` must clear other clips first or the model stays behind as a statue.
- `Model: ''` in the YAML must stay explicitly empty.
- BetterModel's generated pack declares formats up to 97. Minecraft 26.4 needs `min_format` and `max_format` of `[104, 0]`. `build/mob-work/pack.sh` shows the rewrite.

- Plugin spawns do not count toward Paper's mob cap. `variant-cap` (35 within 128 blocks) stops themed mobs from piling up on top of it.
- Paper applies `gamerule spawn_mobs` only after a restart. `paper-test/world` is saved with it off.

## Tools in `build/mob-work`

| Script | Use |
|---|---|
| `check.sh` | Draw, strict parse, compile and test. Set `ART_PYTHON` to a Python with numpy and Pillow. |
| `redeploy.sh`, `rejoin.sh` | Rebuild and start the local server in `paper-test`, then the offline test client |
| `stage.py`, `album.py`, `sea.py`, `burst.py`, `deaths.py`, `voyage.py` | Photograph and exercise mobs in game |
| `package.py` | Write `dist/sea-mobs` |

Backups from before the redesign are `pre-redesign-ucucraft-mobs.tgz` and `pre-redesign-dist.tgz`.

## Live deployment

Server access, the deployed file names, the backup and the rollback steps are in `MOBS_DEPLOY.local.md`, which stays on Oleh's machine because this repository is public.

Ask before every restart of the live server. Use a new pack filename and SHA-1 whenever models change, because clients cache the old one.
