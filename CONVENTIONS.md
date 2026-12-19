# UCUCraft plugin conventions

These rules apply to the thirteen first-party Paper plugins. The BlockShips fork is the exception at the end. When a plugin breaks a rule on purpose, its README says so under **Messages**.

## Names and versions

| Plugin | `name` in the descriptor | Gradle project and jar | Command | Permission root | Placeholder id | Prefix |
|---|---|---|---|---|---|---|
| Auth | `UcucraftAuth` | `ucucraft-auth` | `/auth`, `/login` (`/l`), `/register` (`/reg`) | `ucucraft.auth` | | `[Auth]` Telegram blue `#2aabee` |
| Countries | `Countries` | `ucucraft-countries` | `/country` (`/c`), `/path`, `/accept` | `ucucraft.countries` | `country` | `[Countries]` aqua, `[Eras]` gold, `[Paths]` light purple |
| Farming | `UcucraftFarming` | `ucucraft-farming` | `/farm` | `ucucraft.farming` | | `[Farm]` wheat `#d9a441` |
| Fishing | `UcucraftFishing` | `ucucraft-items` (`fishing/`) | `/fish` | `ucucraft.fishing` | | `[Fishing]` sea green `#3fb8a0` |
| Items | `UcucraftItems` | `ucucraft-items` | `/items` | `ucucraft.items` | | `[Items]` rose gold `#e8a598` |
| Loot chests | `UcucraftLootChests` | `ucucraft-lootchests` | `/lootchest` (`/lc`) | `ucucraft.lootchests` | | `[Loot]` yellow |
| Mobs | `UcucraftMobs` | `ucucraft-mobs` | `/mobs` | `ucucraft.mobs` | | `[Mobs]` red |
| Natural resources | `UcucraftNaturalResources` | `ucucraft-natural-resources` | `/growth` | `ucucraft.naturalresources` | | `[Growth]` green |
| Skills | `UcucraftSkills` | `ucucraft-skills` | `/skills` (`/sk`) | `ucucraft.skills` | | `[Skills]` blue |
| Tickets | `UcucraftTickets` | `ucucraft-tickets` | `/ticket` (`/tickets`) | `ucucraft.tickets` | | `[Tickets]` dark aqua |
| Utils | `UcucraftUtils` | `ucucraft-utils` | `/utils` | `ucucraft.utils` | | `[Server]` white |
| Weather | `UcucraftWeather` | `ucucraft-weather` | `/climate` | `ucucraft.weather` | `climate` | `[Weather]` sky blue `#8fd3ff` |
| World events (part of Weather) | `UcucraftWeather` | `ucucraft-weather` | `/worldevent` (`/wevent`) | `ucucraft.worldevents` | | `[Events]` dark purple |

- **Descriptor name.** `Ucucraft<Thing>`, except `Countries`, which other plugins look up by that name. The name is also the data folder and the namespace of every `NamespacedKey(plugin, …)`, so renaming a plugin strips the tags from items and entities already in a world. Change it only before launch.
- **Jar.** `ucucraft-<thing>-<version>.jar`, from `rootProject.name`. Do not override `archiveBaseName`.
- **Version.** `MAJOR.MINOR.PATCH`. Every first-party plugin is on `0.9.x` until the server launches, and all of them move to `1.0.0` together at launch. After that: MAJOR when a change breaks configs, saved data, commands, permissions or the API; MINOR for new features; PATCH for fixes. Consumers name the version they compile against, so bump them in the same change. The [workspace map](WORKSPACE_MAP.md#versions) lists the set that runs together.
- **Group and packages.** Gradle groups (`com.ucucraft`, `net.ucucraft`) and Java packages stay as they are. They are invisible to players and other plugins compile against them.

## Commands

- One main command per plugin, a plain lowercase word, with no `uc`, `u` or `ucucraft` prefix.
- At most one short alias. Check it against vanilla, WorldEdit and EssentialsX first: `/weather`, `/damage`, `/time`, `/we` and `/item` are taken.
- Admin subcommands live under the main command, never under a separate `<name>admin` command. Tab completion hides any subcommand the sender has no permission for.
- Every main command has `help` (the default with no arguments, unless the plugin has a more useful default view) and `reload` (admin).
- A second root command is allowed only as a shortcut for a frequent player action that also exists under the main command. Countries keeps `/path` (`/country path`) and `/accept` (`/country accept`). Auth keeps `/login` (`/auth login`) and `/register` (`/auth register`).
- Usage strings in the descriptor list the subcommands in the same order as `help`.

## Permissions

- `ucucraft.<plugin>.<node>`, with the plugin id from the table above.
- `ucucraft.<plugin>.use` covers what every player can do and defaults to `true`, if the plugin has player commands.
- `ucucraft.<plugin>.admin` defaults to `op` and has every admin node as a child. Specific admin nodes are `ucucraft.<plugin>.admin.<subcommand>`.
- Non-command permissions (bypasses, notifications) are `ucucraft.<plugin>.<feature>`, for example `ucucraft.utils.totem-limit.bypass` and `ucucraft.tickets.notify`.
- Every node is declared in the descriptor with a description, so LuckPerms can list it.

## Text

- Every string a player can see lives in `lang/en.yml` and `lang/uk.yml`. The config key `language` picks the file (`en` by default). A missing key falls back to the bundled English text.
- Text is MiniMessage. No `&` or `§` codes.
- The prefix is the `prefix` key in the language file: `<dark_gray>[</dark_gray><colour>Name</colour><dark_gray>]</dark_gray> `, with the colour from the table. No gradients. Chat messages carry the prefix; action bars, boss bars, titles and menu text do not.
- Colours inside messages:

| Use | Colour |
|---|---|
| Normal text | `gray` |
| Names, numbers and other values | `white`, or the plugin colour for headings |
| Success | `green` |
| Warning or something the player should notice | `yellow` |
| Error or refusal | `red` |

- Exception: admin diagnostics (debug output, self-tests, console logs) may be English only and live in code.
- A new language file is added for every plugin at once. Language files of a stock install update automatically: a missing key is added from the bundled copy and an edited value is kept.

## Where a message goes

| Channel | Use it for | Do not use it for |
|---|---|---|
| Chat (with prefix) | Command replies and errors, one-off notices a player may scroll back to (invites, intrusion alerts, rating changes), server-wide announcements | Anything that repeats every few seconds |
| Action bar (no prefix) | Short-lived state about what the player is doing right now: cooldowns, charge meters, countdowns, entering or leaving a zone, hints, the Weather season line, BlockShips ship status | The only notice of something important |
| Boss bar | An ongoing situation the player is inside: a pirate raid, a raid on country land | Information that has no end |
| Title | Rare moments: a season change, crossing into a country | Anything routine or repeated |
| Toast | Confirmation inside menus | Anything outside a menu |

A countdown that should make the player act (an incoming tsunami, a spreading blight) goes in the action bar, not a boss bar. Weather's season line shows it with its time left for every player inside it.

**Gameplay displays are exempt.** When the channel is the game itself rather than a notice, a plugin may use any of them: the Skills sequence-memory minigame shows its symbols as titles, debug HUDs (`/climate debug`, the Skills damage meter) use the action bar continuously while turned on. Such displays still mark the action bar as below.

### Sharing the action bar

Weather keeps the season line, `Season — weather`, in the action bar for every player who has it on (`/climate hud`). Other plugins' action bar messages win over it:

- Before a plugin sends an action bar, it sets the player metadata key `ucucraft-actionbar` to a `Long`: the time in epoch milliseconds until which its message should stay. Three seconds is the default. A continuous meter refreshes the value each time it sends.
- Weather skips the season line while any plugin's value is in the future, and resends it within a second after the last one expires.
- Each plugin has a small `ActionBars.send(plugin, player, component)` helper that does both. Metadata needs no compile dependency between plugins.

## Placeholders

- The PlaceholderAPI identifier is the main command without the slash: `%country_…%`, `%climate_…%`.
- Placeholders that feed colours (for example `%country_rating_color%`) return a legacy colour code, because TAB and most scoreboard plugins expect one.

## Docs

- Every README has these sections, in this order: **Commands**, **Permissions**, **Placeholders** (if any), **Messages** (prefix, channels used, exceptions to these rules).
- Every CLAUDE.md links here.
- When a command, permission, placeholder or descriptor name changes, update the README, the [workspace map](WORKSPACE_MAP.md) and every consumer in the same change.

## BlockShips

The BlockShips fork keeps its upstream name, commands, permissions, messages and version, so upstream updates still merge. Its only UCUCraft change here is that it marks the action bar (see above) before showing ship status.
