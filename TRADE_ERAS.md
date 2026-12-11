# The Sundered Sea after Iron

**Proposed balance preset.** The first voyage should be worth making as soon as a country can fit out a boat. A port can buy its way to every milestone, a solo explorer can sail for every consignment, and neither needs a profession. The installed eight-era ladder and its existing prices are described in the [progression guide](PROGRESSION.md).

Netherite armor is a pending server decision. The proposed milestones and the new ship gates work with diamond armor as the general ceiling. The current eight-era preset still lists netherite armor at Netherite.

## What each voyage buys

Keep Stone through Iron as configured, including the three active hours to Iron. Give ordinary enchanting and brewing to Golden, before the first required foreign shipment. Then alternate equipment upgrades with improvements to transport and settlement. A consignment is one sealed parcel from a public station, and an origin is the named map province printed on it. All quantities in a row are paid once by the country.

| Unlock | Pay from the preceding era | What opens |
|---|---|---|
| Golden | 12 books and one of 96 iron ingots, 160 cooked cod or 96 leather | Enchanting table, brewing, golden apples. Public stations begin taking export orders. |
| Navigation | 16 paper, 1 compass and 1 parcel from outside the capital province | First remote outpost. Couriers can store goods there between trips. |
| Diamond | 48 glass and 2 parcels from **two foreign provinces**. At least one must be metal or assay cargo. | Diamond tools, weapons and armor, obsidian and ender chests. |
| Exchange | 12 books, 16 redstone dust and 3 parcels from **three provinces**, at least two foreign, covering at least two cargo families | Second outpost and larger bonded storage. A country can run a mine and a coastal warehouse together. |
| Netherite | 16 blaze rods, 8 gold ingots and 3 parcels from **three foreign provinces**. Include one metal and one assay parcel. | Netherite tools, lodestones and advanced shipping. Plan around diamond as the highest generally available armor. |
| Maritime League | 1 nether star and 4 parcels from **four provinces**, at least three foreign. Include all three families. | Beacons, elytra and a third outpost. Finite stock limits still give carriers customers after the last unlock. |

The existing country path discount applies to all Golden costs. In subsequent rows it applies to bulk glass, paper and redstone, rounded up. Parcel counts, distinct origins, compass, books, blaze rods, gold and star are fixed. There is no additional playtime or daily shipment timer after Iron. A prepared trader can turn in several milestones during one market day. Each parcel is spent once.

## What each place can sell

The map generator assigns Rustreach iron and Verdigris copper at 3× base richness, Aurum gold at 3×, Marblehold lapis and Beryl emeralds at 3×, and Geodehaven geodes at 6×. Deepeye has diamond pipes and Starfall has the highest base diamond factor. Wreckers, Glacier and Coralmere have little copper and no base diamond or lapis. These are generator factors. Districts, elevation and plate boundaries affect the actual haul. [Ore table and modifiers](mod/src/main/java/sea/OreProvinces.java)

| Parcel family | Public stations and price for one sealed parcel |
|---|---|
| Provisions | Every configured province offers 32 cooked cod **or** 32 bread. Wreckers, Shiverfjord, Lanternport, Coralmere, Glacier and Floes also accept 48 dried kelp. A fishing port has a repeatable export from day one of trading. |
| Metal | Rustreach accepts 16 iron ingots, Verdigris 24 copper ingots, Aurum 8 gold ingots. Heartland accepts 16 iron ingots or 32 coal. |
| Assay | Marblehold accepts 24 lapis, Geodehaven 24 amethyst shards, Whisperdeep 24 redstone dust, Beryl 8 emeralds, and Deepeye or Starfall 2 diamonds. |

The station certifies **where the parcel was packed**. A captain can bring iron to Rustreach, pay it to the station, and leave with a Rustreach metal parcel. Ordinary mined items stay stackable. Regional ore abundance makes purchasing at the source cheaper in practice. Trims and profession scrolls are optional high-value freight. Neither random mob drops nor seasonal events appear on the critical path. The ten authored water passages give boat traffic approaches through continents, including Heartwater, Fjordrun and Eastreach Pass. For an eastern trading circuit, the bake places a Lanternport islet west of Eastreach and a Shiverfjord islet off its eastern coast. Eastreach Pass crosses the continent between their latitudes. Put public landings on the sheltered side after surveying the chosen world preset. [Island positions](mod/src/main/java/sea/TerrainBakeExtension.java) · [River layout](mod/src/main/java/sea/TerrainBakeRivers.java)

**Example from Wreckers.** Sell local provision parcels to an explorer in exchange for one Rustreach metal parcel and redeem it for Navigation. For Diamond, bring back a *new* Rustreach parcel and one Marblehold assay parcel, or buy both at the dock. For Exchange, Wreckers provisions, Rustreach metal and Marblehold assay cover the three provinces and two required foreign origins. Later the same country can add a Geodehaven supplier for Netherite, or sail there itself. A country in Rustreach can run the reverse business selling iron consignments. Its own metal counts toward Exchange or League, and it needs a foreign metal station for Netherite.

## What the limits actually constrain

Use the current Stone through Foundry limits. From Iron onward use the following ceilings on shared assets. The figures are country totals. For claims, add the member allowance shown to the base, then apply the existing path bonus. Count up to eight members for that allowance in the proposed late preset. Each outpost occupies ordinary claim capacity and can contain at most four edge-connected chunks in one foreign province. Its initial chunk can be detached from the capital. All other additions must adjoin the capital settlement or that outpost.

| Current era | Claim base + per member | Outposts | Bonded parcels | Copper / iron / gold / diamond | Lapis / redstone / emerald / amethyst | Netherite ingot equivalents |
|---|---:|---:|---:|---|---|---:|
| Iron | 12 + 2 | 0 | 0 | 256 / 192 / 48 / 16 | 64 / 64 / 16 / 64 | 0 |
| Golden | 16 + 3 | 0 | 2 | 384 / 384 / 128 / 32 | 128 / 128 / 32 / 128 | 1 |
| Navigation | 18 + 3 | 1 | 3 | 448 / 448 / 160 / 48 | 160 / 192 / 48 / 160 | 2 |
| Diamond | 20 + 3 | 1 | 4 | 512 / 512 / 256 / 96 | 256 / 256 / 64 / 256 | 4 |
| Exchange | 22 + 3 | 2 | 5 | 640 / 640 / 320 / 112 | 320 / 384 / 96 / 320 | 8 |
| Netherite | 24 + 4 | 2 | 6 | 768 / 768 / 384 / 128 | 384 / 512 / 128 / 384 | 16 |
| Maritime League | 28 + 4 | 3 | 8 | 1024 / 1024 / 512 / 192 | 512 / 768 / 192 / 512 | 32 |

- **Reserves.** Count new deposits across the entire country, including all outposts. Use the existing copper, iron, gold and diamond equivalents. For added families count dust, gems and shards at one, mineral storage blocks at nine, and amethyst blocks at four shards. For netherite count an ingot as four scrap units, a block as 36, and scrap or ancient debris as one. Count ore blocks at one base drop for their family. Use integer units throughout. A loose stack that only partly fits deposits that many whole items and reports what stayed in hand. Count the contents of filled bundles and shulkers against the same family limits. Accept the container whole only if every family fits. A country can still mine, sell, carry and store private goods at its cap. The reserve controls what can be banked for common use.
- **Bonded storage.** Each parcel occupies one slot. All public station stock, private cargo and ordinary vault items are separate from this count. A country can bank duplicate origins for resale, but a given origin supplies at most one parcel to a milestone requiring distinct provinces. Chartered members can withdraw unused parcels intact. Route sealed cargo through the bonded ledger. Reject ordinary vault deposits containing parcels, including packed bundles and shulkers, so material-based upgrade payments cannot consume the underlying item or bypass the bonded limit. Completed payments free slots immediately. A solo Navigation country with three slots can reserve two for Diamond and keep one parcel for sale.
- **Territory and access.** Keep public stations and their landing points accessible, with a small protected dock and no claim fees. Permit parcels to be traded hand to hand or through a player shop. Outposts provide protected storage, with travel between them by ordinary game mechanics. If membership drops or an upgraded save already exceeds a limit, retain claims and goods, permit withdrawals and unclaims, and block only additions to the overfull category.
- **Capital identity.** Record the founding claim's province as the country's home for trade. If founded offshore, let the leader register at any public station once. Keep the registered home through moves, leadership changes and outpost creation. Every turn-in compares the parcel's origin to that home. A merchant may carry cargo for any number of customers.
- **Status and payment.** In the country dialog show the next gate, actual parcel origins, missing families, station prices and map coordinates. Preview the precise parcels to spend, let a steward select among eligible combinations, then debit the confirmed set and loose goods together. An incomplete turn-in or simultaneous second click spends nothing. Each station issues a durable serial identifying its world, province and family. Countries records issued, banked and spent serials durably with the stock and era change. A copied item or replay after restart can redeem the original serial once. Before issue, verify materials and delivery space in one transaction. Let the player recover a paid parcel by serial after disconnect.
- **Pacing and migration.** As first playtest targets, allow 1–2 hours after Iron for Golden and the first import, 2–4 more for Diamond, and one expedition or market session for each subsequent trade gate. Record elapsed active time, repeat trips and origin shortages by founding province. Move or add a dock ahead of raising a quota when a region consistently lacks access. Retain existing countries' named eras and gear access, grandfather already unlocked beacons and elytra for existing Netherite countries, and map mob era scores by stable ID so inserting trade milestones does not make existing fights easier overnight.

## Implementation boundary

Countries would own stations, serials, claims, limits, payment and the datapack dialog. Export a surveyed station list for the actual imported map with world identity, province ID and coordinates. Use a station interaction for sealing. Shared vanilla biome names cannot establish a parcel's province. Keep the current preset selectable until the candidate world has a working dock in every listed trade province and two independent foreign options for each specialist cargo family. The handoff identifies the playable climate build and the later ore-generation candidate separately. Pre-existing chunks retain their generated ores. [Map deployment history](PROJECT_HANDOFF.md)
