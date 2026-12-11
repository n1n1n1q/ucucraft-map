"""Builds the tree-candidates page from TreePreview's renders.

Usage: python3 tools/trees/build_page.py <render_dir> <out_dir>
"""
import json, shutil, sys, pathlib

src, out = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
if out.exists():
    shutil.rmtree(out)
(out / "img").mkdir(parents=True)
manifest = json.loads((src / "manifest.json").read_text())
for f in src.glob("*.png"):
    if not f.name.endswith("_sheet.png"):
        shutil.copy(f, out / "img" / f.name)

# Per species: names of variants A/B/C for tiers regular, big, huge.
NAMES = {
 "oak": [["Round crown", "Single dome", "Forked"],
         ["Broad oak", "Spreading field oak", "Upright oak with bee nest"],
         ["Ancient oak", "Spreading giant", "Cathedral oak"]],
 "birch": [["Slim birch", "Tall slim birch", "Leaning birch"],
           ["Tall birch", "Leaning tall birch", "Three-stem clump"],
           ["Weeping giant birch", "Upswept giant birch", "Twin-fork weeping birch"]],
 "spruce": [["Classic cone", "Narrow spire", "Ragged cone"],
            ["Drooping-tier spruce", "Narrow spire", "Ragged storm spruce"],
            ["Giant spruce", "Giant spire", "Ragged giant"]],
 "pine": [["Umbrella pine", "Flat-top pine", "Leaning pine"],
          ["Tall umbrella pine", "Wide flat-crown pine", "Leaning tall pine"],
          ["Ancient pine", "Ancient flat-crown pine", "Ancient leaning pine"]],
 "dark": [["Low dome", "Raised dome", "Leaning dome"],
          ["Spreading dark oak", "High-branched dark oak", "Leaning dark oak"],
          ["Buttressed giant", "High-branched giant", "Leaning giant"]],
 "pale": [["Twisted pale oak", "Raised pale oak", "Leaning pale oak"],
          ["Gnarled pale oak", "High-branched pale oak", "Leaning gnarled oak"],
          ["Hollow-hearted giant", "High-branched hollow giant", "Leaning hollow giant"]],
 "cherry": [["Weeping cherry", "Upswept cherry", "Leaning cherry"],
            ["Weeping cherry", "Upswept cherry", "Leaning cherry"],
            ["Ancient weeping cherry", "Ancient upswept cherry", "Ancient leaning cherry"]],
 "jungle": [["Cocoa jungle tree", "Cocoa jungle tree, other seed", "Cocoa jungle tree, third seed"],
            ["Buttressed emergent", "Low-crowned emergent", "Strangler with aerial roots"],
            ["Kapok giant", "Low-crowned kapok", "Kapok with aerial roots"]],
 "acacia": [["Flat umbrella", "Tiered umbrella", "Wide umbrella"],
            ["Flat umbrella", "Tiered umbrella", "Wide umbrella"],
            ["Great umbrella acacia", "Great tiered acacia", "Bottle tree (baobab-like)"]],
 "mangrove": [["Stilt-root mangrove", "Stilt-root mangrove, other seed", "Leaning mangrove"],
              ["Stilt-root mangrove", "Stilt-root mangrove, other seed", "Leaning mangrove"],
              ["Cathedral mangrove", "Cathedral mangrove, other seed", "Leaning cathedral mangrove"]],
 "poplar": [["Orange flame", "Red flame", "Yellow flame, wider"],
            ["Orange flame", "Red flame", "Yellow flame, wider"],
            ["Orange tower", "Red tower", "Yellow tower, wider"]],
 "swamp": [["Low swamp oak", "Low swamp oak, other seed", "Low swamp oak, third seed"],
           ["Spreading swamp oak", "Higher-branched swamp oak", "Vine-curtain swamp oak"],
           ["Cypress-kneed giant", "High-branched giant", "Vine-curtain giant"]],
 "windswept": [["Wind-bent spruce", "Wind-bent oak", "Wind-bent snag"],
               ["Wind-bent spruce", "Wind-bent oak", "Wind-bent snag"],
               ["Storm spruce", "Storm oak", "Storm snag"]],
 "mushroom": [["Red cap", "Brown flat cap", "Leaning red cap"],
              ["Red dome", "Brown parasol", "Leaning red dome"],
              ["Red giant", "Brown parasol giant", "Twin giants"]],
}

GROUPS = [
 dict(id="forest", sp="oak", title="Forest & Flower Forest", biomes="forest, flower_forest",
      now="Vanilla oak and birch (5–7 blocks), fancy oak now and then.",
      freq=["Replaces vanilla oak; birch stays mixed in", "1 in 5 trees", "About 1 per 12 chunks; Flower Forest gets the bee-nest oak"]),
 dict(id="plains", sp="oak", title="Plains, Sunflower Plains & Meadow", biomes="plains, sunflower_plains, meadow",
      now="One lonely oak every 20 chunks or so.",
      freq=["Rare, as now", "Most lone trees become this", "About 1 per 40 chunks: a landmark oak on open grass"]),
 dict(id="birch", sp="birch", title="Birch Forest & Old Growth Birch", biomes="birch_forest, old_growth_birch_forest",
      now="Straight birches; old growth makes them taller.",
      freq=["Birch Forest", "Old Growth Birch's main tree", "About 1 per 8 chunks in Old Growth only"]),
 dict(id="dappled", sp="poplar", title="Dappled Forest", biomes="dappled_forest",
      now="26.4 poplars in orange, red and yellow, with leaf litter.",
      freq=["Replaces vanilla poplar, all three colours mixed", "1 in 4 trees", "About 1 per 10 chunks"]),
 dict(id="dark", sp="dark", title="Dark Forest", biomes="dark_forest",
      now="2×2 dark oaks, giant mushrooms.",
      freq=["Replaces vanilla dark oak", "1 in 3 trees", "About 1 per 6 chunks, vines hanging"]),
 dict(id="pale", sp="pale", title="Pale Garden", biomes="pale_garden",
      now="2×2 pale oaks with hanging moss, creaking hearts.",
      freq=["Replaces vanilla pale oak", "1 in 3 trees", "About 1 per 8 chunks, hollow enough to walk in"]),
 dict(id="cherry", sp="cherry", title="Cherry Grove", biomes="cherry_grove",
      now="Cherry trees with petals.",
      freq=["Replaces vanilla cherry", "1 in 4 trees", "About 1 per 10 chunks"]),
 dict(id="swamp", sp="swamp", title="Swamp", biomes="swamp",
      now="Short oaks with vines, standing in water.",
      freq=["Replaces swamp oak", "1 in 4 trees", "About 1 per 10 chunks, knees in the water"]),
 dict(id="mangrove", sp="mangrove", title="Mangrove Swamp", biomes="mangrove_swamp",
      now="Mangroves on stilt roots over mud.",
      freq=["Replaces vanilla mangrove", "1 in 4 trees", "About 1 per 8 chunks"]),
 dict(id="taiga", sp="spruce", title="Taiga & Old Growth Spruce Taiga", biomes="taiga, old_growth_spruce_taiga",
      now="Spruce; 2×2 mega spruce in old growth.",
      freq=["Replaces vanilla spruce", "Taiga 1 in 6; Old Growth 1 in 2", "Old Growth only, about 1 per 3 chunks: a stand of giants"]),
 dict(id="pine", sp="pine", title="Old Growth Pine Taiga", biomes="old_growth_pine_taiga",
      now="Mega pine with a short crown.",
      freq=["Young pines between the big ones", "Main canopy", "About 1 per 4 chunks"]),
 dict(id="snowy", sp="spruce", title="Snowy Taiga, Grove & Snowy Plains", biomes="snowy_taiga, grove, snowy_plains",
      now="Spruce under snow; rare spruce on snowy plains.",
      freq=["Replaces vanilla spruce", "Grove: 1 in 4", "Grove only, about 1 per 12 chunks"]),
 dict(id="windswept", sp="windswept", title="Windswept Hills & Forest", biomes="windswept_hills, windswept_forest, windswept_gravelly_hills",
      now="Upright spruce and oak, the same as anywhere else.",
      freq=["Replaces spruce and oak; wind bends the trees east", "Windswept Forest: 1 in 4", "On ridges, about 1 per 16 chunks"]),
 dict(id="savanna", sp="acacia", title="Savanna, Plateau & Windswept Savanna", biomes="savanna, savanna_plateau, windswept_savanna",
      now="Acacias and the odd oak.",
      freq=["Replaces vanilla acacia", "1 in 4 trees", "About 1 per 14 chunks; the bottle tree only in the hottest savanna"]),
 dict(id="badlands", sp="oak", title="Wooded Badlands", biomes="wooded_badlands",
      now="Small oaks on the plateau tops.",
      freq=["Replaces vanilla oak, sparse leaves", "1 in 5 trees", "About 1 per 20 chunks, half dead"]),
 dict(id="jungle", sp="jungle", title="Jungle, Sparse & Bamboo Jungle", biomes="jungle, sparse_jungle, bamboo_jungle",
      now="Jungle trees, 2×2 mega jungle, bushes.",
      freq=["Understorey trees", "Jungle: replaces mega jungle", "Jungle only, about 1 per 5 chunks above the canopy"]),
 dict(id="mushroom", sp="mushroom", title="Mushroom Fields", biomes="mushroom_fields",
      now="Huge red and brown mushrooms.",
      freq=["Replaces vanilla huge mushrooms", "1 in 3", "About 1 per 10 chunks"]),
]
TIERS = ["Regular, but better", "Bigger", "Huge"]

man = {(m["group"], m["tier"], m["variant"]): m for m in manifest}
data = []
for g in GROUPS:
    tiers = []
    for t in range(3):
        cards = []
        for v in range(3):
            m = man[(g["id"], t, v)]
            cards.append(dict(key=f'{g["id"]}-{t}{"abc"[v]}', file="img/" + m["file"], name=NAMES[g["sp"]][t][v],
                              h=m["height"], w=m["width"], n=m["blocks"]))
        tiers.append(dict(label=TIERS[t], freq=g["freq"][t], cards=cards))
    data.append(dict(id=g["id"], title=g["title"], biomes=g["biomes"], now=g["now"], tiers=tiers))

page = (pathlib.Path(__file__).parent / "page_template.html").read_text()
page = page.replace("/*DATA*/[]", json.dumps(data, ensure_ascii=False))
(out / "index.html").write_text(page)
print("wrote", out / "index.html", len(data), "groups")
