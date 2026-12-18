# UCUCraft repository map

The Sundered Sea map uses Fabric world generation. The thirteen first-party Paper gameplay and operations repos target Paper 26.4 build 61 (alpha) and Java 25. The map handoff describes Fabric servers on Minecraft 26.4. The BlockShips integration is a separate fork. Natural Resources enforces the growth design as a Paper plugin. Weather adds regional seasons and weather on top of its region data. Farming adds regional crops that grow with that weather. Auth handles registration and logins, with a mandatory Telegram link. These checkouts contain no integration that loads the Paper plugins on the documented map servers. Links below assume the repos are siblings under one workspace.

For a shorter overview with links that work on GitHub, see the organization's [navigation page](https://github.com/ucucraft/.github/blob/main/NAVIGATION.md).

Names, commands, permissions, prefixes, message channels and versions follow the [plugin conventions](CONVENTIONS.md). Every plugin README lists its own under Commands, Permissions, Placeholders and Messages.

For era prices, gear-based mob scaling, regional drops and enchanting-table trim combinations, see the [progression guide](PROGRESSION.md).

For proposed post-Iron trade gates, map-specific exports and shared reserve limits, see the [trade era design](TRADE_ERAS.md).

## Where to start

| Task | Owner and first read |
|---|---|
| Terrain, biomes, resources, trees, pregeneration or BlueMap | **ucucraft-map** · Use the [project handoff](PROJECT_HANDOFF.md) for builds, saves and deployment history. The top-level README also describes an older terrain-only exporter that replaces region files. |
| Country membership, diplomacy, chunk ownership, eras, paths or vaults | **ucucraft-countries** · [Country dialogs](../ucucraft-countries/datapack) for Charter Hall, [country docs](../ucucraft-countries/docs/README.md) for gameplay and configuration, [API package](../ucucraft-countries/src/main/java/com/ucucraft/countries/api) for read-only queries from other plugins. |
| Custom item IDs, recipes, armor, textures, resource pack or Shimmer | **ucucraft-items** · [Plugin packages](../ucucraft-items/src/main/java/net/ucucraft/items) and [item definitions](../ucucraft-items/src/main/resources/config.yml). This repo creates the lockpick. Skills implements the act of picking a lock. |
| Player classes, XP, class scrolls, smithing, runes or minigames | **ucucraft-skills** · [Architecture](../ucucraft-skills/docs/architecture.md) and [per-class guides](../ucucraft-skills/docs). |
| Regional mob appearances, difficulty, BetterMob swarms or reward drops | **ucucraft-mobs** · [Regional variants](../ucucraft-mobs/REGIONAL_VARIANTS.md) and [difficulty and reward tables](../ucucraft-mobs/src/main/resources/config.yml), then the [implementation](../ucucraft-mobs/src/main/java/net/ucucraft/mobs). BetterMob and BetterModel are required. See the [Git build and model installation guide](../ucucraft-mobs/README.md). |
| Scheduled events or Endstone Blight terrain conversion and restoration | **ucucraft-worldevents** · [Schedules and region settings](../ucucraft-worldevents/src/main/resources/config.yml), then the [Blight implementation and backups](../ucucraft-worldevents/src/main/java/net/ucucraft/worldevents/events/endstone). |
| Server-wide combat rules, PvP whitelist, item limits or invisible-player voice behavior | **ucucraft-utils** · [Modules](../ucucraft-utils/src/main/java/com/ucucraft/utils/modules). Standalone Paper plugin with an optional Simple Voice Chat integration. |
| Registration, logins, Telegram linking and approval, login modes or trusted IPs | **ucucraft-auth** · [Modes, setup and commands](../ucucraft-auth/README.md) and [test protocol](../ucucraft-auth/TEST_PROTOCOL.md). Standalone Paper plugin. Needs a Telegram bot of its own. |
| Support tickets, ticket types, the Telegram help desk bot or staff notifications | **ucucraft-tickets** · [Types, Telegram and commands](../ucucraft-tickets/README.md) and [types and routing](../ucucraft-tickets/src/main/resources/config.yml). Paper plugin; UcucraftAuth is optional and names the player behind a Telegram user. |
| Fishing: regional fish kinds, the tension bar, rods and bait, fish stocks, treasure, message-bottle coffers and the field journal | **ucucraft-fishing** · [Behavior and commands](../ucucraft-fishing/README.md), [design notes](../ucucraft-fishing/docs/DESIGN.md) and [fish kinds](../ucucraft-fishing/src/main/resources/fish.yml). Requires Items; Countries, Natural Resources and Weather are optional. |
| Loot chests that refill after being looted | **ucucraft-lootchests** · [Behavior and commands](../ucucraft-lootchests/README.md) and [loot tables](../ucucraft-lootchests/src/main/resources/tables.yml). Standalone Paper plugin. |
| Regional plant growth | **ucucraft-natural-resources** · [Rules, raster and status](../ucucraft-natural-resources/README.md) and [plant table](../ucucraft-natural-resources/src/main/resources/config.yml). The map owns the [growth design and resource geography](LIVING_RESOURCES_HANDOFF.md). Standalone Paper plugin. |
| Seasons, temperature, local rain and snow, fog, wind, weather buffs or weather events (eclipse, eruption, tsunami) | **ucucraft-weather** · [Behavior and commands](../ucucraft-weather/README.md), [test protocol](../ucucraft-weather/docs/TEST_PROTOCOL.md) and [climate tables](../ucucraft-weather/src/main/resources/climate.yml). Paper plugin with optional Natural Resources and PlaceholderAPI integrations. It registers its own fog and sky data pack at bootstrap and serves its own resource pack (port 8102) alongside the Items pack. |
| Regional crops, seeds, dishes and food buffs | **ucucraft-farming** · [Behavior and commands](../ucucraft-farming/README.md), [crop table](../ucucraft-farming/src/main/resources/config.yml) and [test protocol](../ucucraft-farming/TEST_PROTOCOL.md). Requires Items for every seed, harvest and dish. Weather and Natural Resources are optional. |
| Ship construction, kits, passenger seats and piloting | **BlockShips** · [UCUCraft fork](../BlockShips/README.md). Countries config owns the minimum era per asset. DefCoreLib is a required runtime dependency. |

## Cross-repo contracts

Read the row for the behavior being changed. The first column runs from the consumer to the owner of the contract. PDC is Bukkit's Persistent Data Container, used here to store string tags on items.

| Consumer → owner | What must agree |
|---|---|
| BlockShips → Countries | The UCUCraft fork calls the [ShipEraAccess service](../ucucraft-countries/src/main/java/com/ucucraft/countries/api/ShipEraAccess.java) at launch, assembly and the helm. Countries gates manual and automated recipes by BlockShips recipe ID. The fleet tiers are under `blockships.eras` in [Countries config](../ucucraft-countries/src/main/resources/config.yml). |
| Skills → Countries | Opt-in thief lockpicking checks for members of the owning country in the target chunk via [CountriesHook](../ucucraft-skills/src/main/java/com/ucucraft/skills/thief/CountriesHook.java). |
| Mobs → Countries | Local difficulty uses nearby players’ country eras alongside held weapons and worn armor. The [era lookup](../ucucraft-mobs/src/main/java/net/ucucraft/mobs/hook/CountriesHook.java) returns an unknown index when unavailable. |
| WorldEvents → Countries | [CountriesClaims](../ucucraft-worldevents/src/main/java/net/ucucraft/worldevents/events/endstone/region/CountriesClaims.java) groups claimed chunks by world. Countries is optional for the scheduler, but [BlightService](../ucucraft-worldevents/src/main/java/net/ucucraft/worldevents/events/endstone/BlightService.java) checks for the claim provider before starting Blight. The event defaults to disabled. |
| WorldEvents → Items | Blight selects and places native ore blocks from its per-event budgets. Items supplies their models, Silk Touch samples and display tags through [EnderstoneOres](../ucucraft-items/src/main/java/net/ucucraft/items/api/EnderstoneOres.java). WorldEvents builds against the sibling Items repo. |
| Skills → Items | Items creates the `lockpick` and `blacksmith_hammer` with the string tag `ucucraftitems:item_id`. Skills reads the tag for theft and anvil reforging. Its Gradle build includes the sibling Items repo for the [BlacksmithAccess API](../ucucraft-items/src/main/java/net/ucucraft/items/api/BlacksmithAccess.java). |
| Items → Skills | The hammer recipe checks the BlacksmithAccess service registered by Skills. Without a provider the hammer cannot be crafted. See the [forge guide](../ucucraft-skills/docs/blacksmith.md). |
| Mobs → Weather and Natural Resources | WeatherApi.eventsAt supplies active local events. Weather marks eclipse reinforcements with `ucucraftweather:eclipse_mob`. ClimateMap supplies the authored region. Both services are optional. |
| Tickets → Auth | Tickets' bot looks up who a Telegram user is through [AuthApi](../ucucraft-auth/src/main/java/net/ucucraft/auth/api/AuthApi.java) (`accountsOf`, `telegramOf`), only from [AuthIdentity](../ucucraft-tickets/src/main/java/com/ucucraft/tickets/identity/AuthIdentity.java) and only when Auth is enabled. Both plugins long-poll Telegram, and a bot's updates can be read by one program only, so each needs its own bot token. |
| Farming → Items, Weather and Natural Resources | Every seed, harvest, dish and crop stage model is an Items item, looked up through ItemsApi. Weather supplies temperature, rain, fog and storms through WeatherApi, and Natural Resources supplies regions and belts through ClimateMap. Crop `regions` use the same region keys as Natural Resources. Farming's `ConfigTest` cross-checks its item IDs against the sibling Items config. |
| Mobs → Items | Equipped rose gold is recognized through the Items item ID and scored between iron and diamond. |
| Natural Resources → Map | The plugin bundles a raster baked from the worldgen jar (`MapLayout`, `TerrainMap`, `MapClimate`). Region indices follow `biome_keys` in [world_data_meta.json](world_data_meta.json), and belts follow the heat bands in `MapClimate`. Rebake with [bake.sh](../ucucraft-natural-resources/tools/bake.sh) when a worldgen release moves either. The committed raster is 0.9.7 third_mega. |
| Weather → Dynmap and WorldEvents | Optional Dynmap marker sets show current events, wind and cyclones, and weather samples. Weather finds the plugin named `UcucraftWorldEvents` and reads, by reflection, each running `WorldEvent`'s `id()`, `mapBounds()` corners, `displayName()` and `endsAt()`: the map draws Blight runs and the season line shows them with their time left. Builds without a method fall back to status only. |
| Every plugin → Weather | The action bar is shared. A plugin that sends one sets the player metadata `ucucraft-actionbar` to an epoch-millisecond expiry (each repo's `ActionBars` helper, BlockShips included), and Weather's season line waits until every value has passed. See [Sharing the action bar](CONVENTIONS.md#sharing-the-action-bar). |
| Weather → Natural Resources | Weather reads region keys, belts and surface height through the [ClimateMap service](../ucucraft-natural-resources/src/main/java/net/ucucraft/naturalresources/api/ClimateMap.java). Region overrides in Weather's `climate.yml` and `events.yml` use the same region keys; its `ConfigFilesTest` lists them. Both plugins thin plant growth and their factors multiply. |
| Fishing → Items | Items owns every fish, rod and bait ID, name, model, durability and recipe. Fishing builds stacks through the [CustomItems service](../ucucraft-items/src/main/java/net/ucucraft/items/api/CustomItems.java) and keys rod stats, bait effects and fish kinds by item ID in `gear.yml` and `fish.yml`. Items draws a placeholder icon for any item with a `placeholder` entry. Fishing's `ConfigFilesTest` checks every ID against the Items config. |
| Fishing → Countries | A rod's `era` in Fishing `gear.yml` is an era ID; the cast checks it with `CountriesAPI.eraIndexOf` against the caster's country. Coffer marks avoid claimed chunks. |
| Fishing → Natural Resources and Weather | ClimateMap supplies region, belt and sea-floor height for catch tables, open-sea detection and coffer placement. WeatherApi supplies season, local conditions and events. Fish filters use the same region, belt, season, condition and event keys; `ConfigFilesTest` checks region keys against `world_data_meta.json`. Both services are optional. |
| Fishing → Skills | Treasure makes paper tagged `ucucraftskills:trim_pattern` (`angler`, `mariner` and the other water patterns) and `ucucraftskills:scroll_class`. Every paper pattern must exist in Skills `enchanting.table-patterns`; [sources table](../ucucraft-skills/docs/enchantment-sources.md). |
| Mobs → Skills | Regional finds and swarm rewards create paper tagged `ucucraftskills:scroll_class` with a class ID such as `warrior` or `hunter`. Skills reads it in [ScrollItem](../ucucraft-skills/src/main/java/com/ucucraft/skills/item/ScrollItem.java). Regional finds, pool `item-drops` (`"template:<pattern>"`), swarms and pirate coffers drop Runesmith templates: vanilla smithing templates, or paper tagged `ucucraftskills:trim_pattern` for Skills table patterns. Check the Mobs reward config when changing class IDs or rune materials. |

Countries also declares optional PlaceholderAPI, dynmap and Titles integrations. Its dynmap hook exposes gameplay claims. The BlueMap viewer documented in the map repo displays generated terrain. No shared claim overlay is wired between them here.

## Map work

- **Change generation** in the [Java generator](mod/src/main/java/sea). Start with `MapLayout` for terrain shape, `MapClimate` and `MapBiomes` for climate and biomes, `OreProvinces` for mineral geography, or `trees/` for species. [build_mod.py](tools/build_mod.py) packages the generator and emits its Fabric metadata. [check_mod.py](tools/check_mod.py) runs the game-code checks.
- **Find a playable save or candidate** in the [handoff](PROJECT_HANDOFF.md). The December 11 checkout builds generator 0.9.6. The handoff distinguishes the playable 0.9.2 Climate world from later candidates. These are historical deployment notes.
- **Region-native plant growth** is enforced by the Natural Resources plugin from the [living resources handoff](LIVING_RESOURCES_HANDOFF.md). [ResourceMap.java](tools/overview/ResourceMap.java) owns the preview table. Keep it, the handoff tables and the plugin config in step. When a worldgen change moves regions, terrain or climate, rebake the plugin raster with its `tools/bake.sh`.

## Plugin build context

Each first-party Paper plugin has its own Gradle wrapper. The BlockShips fork uses Make and system Gradle. From the owning checkout use `sh gradlew build`. Look in `src/main/resources` for defaults and the plugin descriptor. Mobs, WorldEvents and Weather use `paper-plugin.yml`. The other ten use `plugin.yml`.

- Skills, Mobs, and WorldEvents compile against the sibling Countries 0.9.0 build. A standalone checkout can supply the matching `libs/ucucraft-countries-0.9.0.jar`.
- Tickets compiles against the sibling Auth build for `AuthApi`, or `libs/ucucraft-auth-0.9.0.jar` in a standalone checkout.
- Fishing compiles against the sibling Items, Countries, Natural Resources and Weather builds, or the matching jars under its `libs/` in a standalone checkout.
- Weather compiles against the sibling Natural Resources build for `ClimateMap`, or `libs/ucucraft-natural-resources-0.9.0.jar` in a standalone checkout. Mobs does the same for Weather (`libs/ucucraft-weather-0.9.0.jar`).
- Each build writes one jar, `build/libs/ucucraft-<thing>-<version>.jar`.
- [Countries Gradle settings](../ucucraft-countries/settings.gradle.kts) include the sibling build `../ucucraft-titles` when present. Builds from this workspace omit the optional location-title adapter.

When a dependency, data key or runtime target changes, update the relevant row here along with the producer or consumer.

## Versions

The set that runs together. Every first-party plugin stays on `0.9.x` until launch, and all of them move to `1.0.0` together (see [CONVENTIONS.md](CONVENTIONS.md#names-and-versions)).

| Plugin | Descriptor name | Version | Jar | Command |
|---|---|---|---|---|
| Auth | `UcucraftAuth` | 0.9.0 | `ucucraft-auth-0.9.0.jar` | `/auth`, `/login`, `/register` |
| Countries | `Countries` | 0.9.0 | `ucucraft-countries-0.9.0.jar` | `/country`, `/path`, `/accept` |
| Fishing | `UcucraftFishing` | 0.9.0 | `ucucraft-fishing-0.9.0.jar` | `/fish` |
| Items | `UcucraftItems` | 0.9.0 | `ucucraft-items-0.9.0.jar` | `/items` |
| Farming | `UcucraftFarming` | 0.9.0 | `ucucraft-farming-0.9.0.jar` | `/farm` |
| Loot chests | `UcucraftLootChests` | 0.9.0 | `ucucraft-lootchests-0.9.0.jar` | `/lootchest` |
| Mobs | `UcucraftMobs` | 0.9.0 | `ucucraft-mobs-0.9.0.jar` | `/mobs` |
| Natural resources | `UcucraftNaturalResources` | 0.9.0 | `ucucraft-natural-resources-0.9.0.jar` | `/growth` |
| Skills | `UcucraftSkills` | 0.9.0 | `ucucraft-skills-0.9.0.jar` | `/skills` |
| Tickets | `UcucraftTickets` | 0.9.0 | `ucucraft-tickets-0.9.0.jar` | `/ticket` |
| Utils | `UcucraftUtils` | 0.9.0 | `ucucraft-utils-0.9.0.jar` | `/utils` |
| Weather | `UcucraftWeather` | 0.9.0 | `ucucraft-weather-0.9.0.jar` | `/climate` |
| World events | `UcucraftWorldEvents` | 0.9.0 | `ucucraft-worldevents-0.9.0.jar` | `/worldevent` |
| BlockShips (fork) | upstream | 0.0.19-ucucraft.1 | upstream naming | upstream |

Runtime: Paper 26.4 build 61, Java 25. BlockShips needs the DefCoreLib plugin.
