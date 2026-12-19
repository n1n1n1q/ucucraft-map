# Sundered Sea progression

## Opening a country

A new country starts in Stone. Use `/country era` to see its reserve caps and `/country era next` to see funded costs and activity. Each row below requires every listed category. Within a category, one fully funded regional option pays. Path discounts apply to materials. Existing countries keep their named era and claims.

An era unlocks **crafting**: until a country reaches it, its members can't craft or smith what it lists. Gear they loot, find or take from a fallen enemy works for anyone. Redstone parts are the exception: dust, torches, repeaters, comparators, pistons, observers, hoppers, droppers, dispensers, crafters, levers, lamps, note blocks, tripwire hooks, powered, detector and activator rails, and sculk sensors can't be placed or used before the Age of Mechanisms either. The list is `settings.gate.use-and-place` in `eras.yml`.

| Era | Unlocks crafting of | Earliest from the previous era | Work in the previous era |
|---|---|---:|---|
| Settlement | Bows, arrows, fishing rods, leads, bundles, barrels, smokers, campfires, looms, composters, leather horse armour, waterskins, summer and winter clothes, umbrellas | 30 active minutes | Building stone or gravel, cooked or farmed food, and six animals bred |
| Copper | Copper ingots, blocks, tools, armour and spears, copper lanterns, chests, bars and chains, lightning rods, spyglasses, brushes, the copper rod, weather vanes, thermometers | 60 active minutes and 1 hour | Six furnaces, a fuel shipment, and raw copper, fired brick, or glass |
| Foundry | Blast furnaces, stonecutters, smithing tables, grindstones, bells, the blacksmith hammer, storm glasses | 120 active minutes and 3 hours | Fuel and a batch of copper ingots, fired brick, or smooth stone |
| Iron | Iron and chainmail gear, shields, anvils, buckets, shears, flint and steel, cauldrons, iron bars, doors and chains, lanterns, saddles, harnesses, wolf armour, the iron rod, lockpicks, hobnail boots, ice skates, hand warmers | 240 active minutes and 6 hours | A construction shipment, raw iron, leather, or cooked cod, a fuel shipment, and 100 mob kills |
| Mechanisms | Redstone, rails and minecarts, crossbows, compasses, trapped chests | 360 active minutes and 12 hours | Redstone, copper blocks, or amethyst, a shipment of iron, leather, or cod, and 64 string |
| Golden | Gold gear, golden apples and carrots, glistering melon, clocks, brewing stands, powered rails, rose gold, the gilded rod | 480 active minutes and 24 hours | Iron, cod, or leather, raw gold, emeralds, or amethyst, 64 paper, and 100 fish caught |
| Letters | Books, book and quill, bookshelves, lecterns, enchanting tables, cartography tables, maps, name tags, bottles o' enchanting, almanacs, sea charts | 600 active minutes and 24 hours | 192 paper, lapis, amethyst, or gold, and leather or rabbit hide |
| Gunpowder | TNT and TNT minecarts, fireworks, fire charges (and breach charges) | 720 active minutes and 36 hours | 128 gunpowder, sand or gravel, and 25 creepers killed |
| Diamond | Diamond gear, obsidian, ender chests, eyes of ender, jukeboxes, the deep-sea rod, shimmer buckets | 900 active minutes and 48 hours | Gold, lapis, amethyst, or bone blocks, and 192 glass |
| Relics | Maces, heavy cores, wind charges, tridents, conduits, totems, enchanted golden apples, recovery compasses, trial keys, sculk sensors | 1,080 active minutes and 72 hours | Diamonds, emeralds, amethyst blocks, or gold blocks, and a sea or trial relic: prismarine, nautilus shells, echo shards, breeze rods, or a heart of the sea |
| Netherite | Netherite gear, beacons, elytra, end crystals, respawn anchors, lodestones, shulker boxes | 1,440 active minutes and 96 hours | 32 blaze rods and diamonds, emeralds, amethyst blocks, or gold blocks |

Hours count real time since the country entered the previous era.

The activity clock samples each minute. It credits the country once if at least one online member is outside spectator mode and has had input within the last minute. Multiple members can gather simultaneously. Their time does not stack. A fully funded and timed era advances automatically. The next era starts its own clock.

For example, Foundry can reach Iron by depositing **384 stone bricks, 128 cooked cod and 128 charcoal**, with 100 mob kills, 240 active minutes and six hours in Foundry. A copper-rich settlement can substitute 32 copper blocks for the masonry, and a mining settlement can supply 48 raw iron in place of the fish. [Full payment table](../ucucraft-countries/src/main/resources/eras.yml) · [Ore province table](mod/src/main/java/sea/OreProvinces.java)

| Current era | Copper | Iron | Gold | Diamonds |
|---|---:|---:|---:|---:|
| Stone | 32 | 8 | 4 | 2 |
| Settlement | 64 | 16 | 8 | 4 |
| Copper | 128 | 32 | 16 | 8 |
| Foundry | 192 | 64 | 24 | 12 |
| Iron | 256 | 192 | 48 | 16 |
| Mechanisms | 320 | 256 | 64 | 24 |
| Golden | 384 | 384 | 128 | 32 |
| Letters | 448 | 448 | 192 | 48 |
| Gunpowder | 512 | 512 | 224 | 64 |
| Diamond | 576 | 576 | 256 | 96 |
| Relics | 768 | 768 | 384 | 160 |
| Netherite | Unlimited | Unlimited | Unlimited | Unlimited |

These caps cover new deposits into the shared country vault. A raw item, ore block, ingot, or gem counts as one unit, a storage block counts as nine, and nine nuggets count as one. Vaults already over cap can be withdrawn from. Personal inventories, ordinary chests and finished equipment are outside the reserve system.

The Age of Letters also has a local enchanting-table recipe. Place a book at the top center, a stone brick between two gems in the middle, and three stone bricks across the bottom. Each gem slot accepts lapis, gold ingot, or amethyst shard. Obtaining a book reveals the recipe. [Recipe](../ucucraft-countries/datapack/data/ucucraft/recipe/regional_enchanting_table.json)

The [post-Iron trade proposal](TRADE_ERAS.md) specifies foreign consignments, outpost limits and finite endgame reserves for a future preset.

## Ships on the current ladder

With the UCUCraft BlockShips fork and DefCoreLib installed, Iron unlocks the small cargo ship, Golden the large cargo ship, Diamond the wheel, and Netherite the balloon, airship and custom hull assembly. A custom hull can fly through block density or thrust, so it shares the airship tier. Passengers can travel with an eligible captain at any era. Ordinary boats remain available from Stone. Crafting, including claimed automated crafters, uses the country era. Launching a traded kit and taking the helm check the operator’s current country. The wheel at Diamond allows dock construction before launching a custom hull.

The ship rules use named eras under `blockships.eras` in Countries config. The late reward works independently of any future restriction on netherite armor. [Fork setup](../BlockShips/README.md) · [Ship policy](../ucucraft-countries/src/main/java/com/ucucraft/countries/era/BlockShipsGate.java)

## Encounters and regional finds

Natural hostile mobs and BetterMob encounters use the average score of players within 80 blocks when they spawn. A country contributes up to 40 points across its twelve eras. Equipped gear contributes up to 60, split evenly between the stronger held weapon and the average of four armor slots. Empty slots count as zero. Rose gold sits between iron and diamond. Playtime has zero weight in the default preset.

| Spawn score | Maximum health | Melee attack attribute | Movement speed |
|---|---:|---:|---:|
| Under 32 | ×1.00 | ×1.00 | ×1.00 |
| 32–59 | ×1.12 | ×1.06 | ×1.02 |
| 60–85 | ×1.28 | ×1.14 | ×1.04 |
| 86–100 | ×1.45 | ×1.22 | ×1.06 |

An Iron Age player in full iron with an iron sword scores about 51. A Diamond Age player in full diamond scores about 80. A fresh country with wooden gear and leather armor scores 12. The score stays on the mob after spawn.

On a player kill, a regional variant rolls at most one bonus find. At score 0 the chances are 12% for 1–3 local supplies, 3.5% for a trim template, and 0.8% for a profession scroll. Odds increase linearly to twice those rates at score 100. These are rates **per variant**. By default 18% of eligible natural spawns receive a variant. A spawner kill does not roll the regional table. Swarm kills use their own reward table and the same difficulty multiplier. [Mob settings](../ucucraft-mobs/src/main/resources/config.yml)

Glacier has sparse copper, so its variants can drop raw copper. Wreckers and Heartland have no base lapis deposits, so their variants can carry lapis. Wreckers divers also carry the Salvager template for Looting, while Heartland variants carry Spire for Sharpness. These local finds support enchanting and trade. Vault alternatives provide a predictable progression route even when a rare drop never appears. For the mob pools and all regional finds, see the [field guide](../ucucraft-mobs/REGIONAL_VARIANTS.md). Matching uses the map region and species with a biome fallback.

## Building a sword with trims

As a Runesmith, sneak and right-click an enchanting table with an empty main hand. Click gear in your inventory to select the **left** input, then click a template for the **right** input. Hover over the center result to see the enchantment and cost. Click it to apply. The original gear stays in its inventory slot, and closing a preview spends nothing.

Each application consumes one template and costs two XP levels per resulting enchantment level. A Spire template adds one level of Sharpness. A Wild template adds one level of Fire Aspect. From a plain sword, three Spires and two Wilds produce **Sharpness III + Fire Aspect II** for **18 XP levels** across five applications. Starting from ordinary Sharpness I saves one Spire. Two Spires and two Wilds then cost 16 XP levels. Each compatible ordinary enchantment can reach I, including on books. Eye grants Smite, which conflicts with Sharpness. The table rejects incompatible patterns, capped levels and insufficient XP before charging.

The Runesmith is the enchanter profession. Only Runesmiths can use this table mode or take a two-input anvil result, including book combining and material repairs. Everyone can rename with a single input and enchant at the regular lapis table. The default trim ceiling is III or the enchantment's vanilla maximum, whichever is lower. Mending, Silk Touch and Infinity remain specialist carvings. Ordinary lapis enchanting, Runesmith carving, and cosmetic armor trims still work. The table reads the [same rune files](../ucucraft-skills/src/main/resources/runes) as carving. To change an existing pattern, edit its enchantment there and reload Skills. To introduce a new reward source, assign that pattern to a habitat in the [mob catalogue](../ucucraft-mobs/src/main/resources/variants.yml). For a new enchanting pattern, add an ID → enchantment entry under Skills `enchanting.table-patterns` and put `custom-pattern: <id>` on the habitat in Mobs `variants.yml`. Reload both plugins. The loot is a glinting paper template with the string tag `ucucraftskills:trim_pattern`. An ordinary piece of renamed paper cannot substitute. Salvager grants Looting this way and stacks with Sharpness and Fire Aspect. Fishing treasure is the only source of the Angler (Lure) and Mariner (Luck of the Sea) patterns; see the [fishing guide](../ucucraft-items/fishing/README.md). Every enchantment except the curses has a template, and carving takes an enchantment no higher than its vanilla maximum. See [which template grants what and where it drops](../ucucraft-skills/docs/enchantment-sources.md). These custom paper patterns affect enchanting. Decorative armor patterns use Minecraft’s separate trim system.

## Returning during an event

Login chat lists each running world event, its remaining time when timed, and the location of an active Blight. A nearby swarm also reports how many of its mobs are still alive in loaded chunks. Idle and expired events send no line.

## Installing on an existing world

Use Paper 26.4 and Java 25. The current plugin build targets Paper build 61 (alpha). Replace all seven plugin jars and install the 26.4 Countries datapack and Items resource pack. Mobs requires Git builds of BetterMob and BetterModel plus the [server content and client pack](../ucucraft-mobs/README.md). Utils uses the optional Simple Voice Chat API 2.6.27.

Countries automatically recognizes and upgrades untouched copies of every earlier stock era preset, including the eight-era ladder. Custom era files are preserved. To adopt the new ladder from a custom layout, set `settings.legacy-era-order` to the IDs in the **old** numeric order before first loading numeric-only saves with the new preset. New saves include stable era IDs. On an existing Mobs installation, set `difficulty.metrics.era.scale` to 11 for the twelve-era ladder. The optional Countries Titles adapter requires the separate Titles checkout at build time.
