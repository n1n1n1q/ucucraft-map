"""Builds the 3D tree catalogue page from TreeExport's output.

Usage: python3 tools/trees/build_catalogue.py <export_dir> <out_dir>
"""
import json, shutil, sys, pathlib

src, out = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
if out.exists():
    shutil.rmtree(out)
(out / "data").mkdir(parents=True)
shutil.copytree(src / "img", out / "img")
manifest = {m["id"]: m for m in json.loads((src / "manifest.json").read_text())}

# Regular and big trees by species (sea.trees.TreeSpecies); giants by group (sea.trees.GiantTrees).
SPECIES = {
 "oak": [["Round crown", "Single dome", "Forked oak"], ["Broad oak", "Spreading field oak", "Upright oak with bee nest"]],
 "birch": [["Slim birch", "Tall slim birch", "Leaning birch"], ["Tall birch", "Leaning tall birch", "Three-stem clump"]],
 "spruce": [["Classic cone", "Narrow spire", "Ragged cone"], ["Drooping-tier spruce", "Narrow spire", "Ragged storm spruce"]],
 "pine": [["Umbrella pine", "Flat-top pine", "Leaning pine"], ["Tall umbrella pine", "Wide flat-crown pine", "Leaning tall pine"]],
 "dark": [["Low dome", "Raised dome", "Leaning dome"], ["Spreading dark oak", "High-branched dark oak", "Leaning dark oak"]],
 "pale": [["Twisted pale oak", "Raised pale oak", "Leaning pale oak"], ["Gnarled pale oak", "High-branched pale oak", "Leaning gnarled oak"]],
 "cherry": [["Weeping cherry", "Upswept cherry", "Leaning cherry"], ["Big weeping cherry", "Big upswept cherry", "Big leaning cherry"]],
 "jungle": [["Cocoa jungle tree", "Cocoa jungle tree, second form", "Cocoa jungle tree, third form"],
            ["Buttressed emergent", "Low-crowned emergent", "Strangler with aerial roots"]],
 "acacia": [["Flat umbrella", "Tiered umbrella", "Wide umbrella"], ["Big flat umbrella", "Big tiered umbrella", "Big wide umbrella"]],
 "mangrove": [["Stilt-root mangrove", "Stilt-root mangrove, second form", "Leaning mangrove"],
              ["Big stilt-root mangrove", "Big stilt-root mangrove, second form", "Big leaning mangrove"]],
 "poplar": [["Orange flame", "Red flame", "Yellow flame"], ["Tall orange flame", "Tall red flame", "Tall yellow flame"]],
 "swamp": [["Low swamp oak", "Low swamp oak, second form", "Low swamp oak, third form"],
           ["Spreading swamp oak", "Higher-branched swamp oak", "Vine-curtain swamp oak"]],
 "windswept": [["Wind-bent spruce", "Wind-bent oak", "Wind-bent snag"], ["Big wind-bent spruce", "Big wind-bent oak", "Big wind-bent snag"]],
 "mushroom": [["Red cap", "Brown flat cap", "Leaning red cap"], ["Red dome", "Brown parasol", "Leaning red dome"]],
 "palm": [["Arching palm", "Leaning palm", "Twin palm"], ["Tall arching palm", "Tall leaning palm", "Tall twin palm"]],
 "dry": [["Dry oak", "Dry dome", "Dry forked oak"], ["Broad dry oak", "Spreading dry oak", "Upright dry oak"]],
}
GIANTS = {
 "forest": ["Elder oak", "Council oak", "Twin elder"], "plains": ["Landmark oak", "Layered oak", "Dead hollow oak"],
 "birch": ["Silver spire", "Fountain birch", "Four-stem grove"], "dappled": ["Orange poplar tower", "Red poplar tower", "Yellow poplar tower"],
 "dark": ["Ancient dark oak", "Banyan dark oak", "Hollow broken oak"], "pale": ["Pale colossus", "Leaning pale giant", "Dead mossy pale oak"],
 "cherry": ["Great blossom", "Weeping giant cherry", "Twin cherry"], "swamp": ["Bald cypress", "Drooping cypress", "Drowned snag"],
 "mangrove": ["Cathedral mangrove", "Walking mangrove", "Leaning giant mangrove"], "taiga": ["Titan spruce", "Sequoia", "Spruce snag"],
 "pine": ["Umbrella giant pine", "Half-dead pine", "Wind-leaning pine"], "snowy": ["Frost spire", "Glacier spruce", "Frozen snag"],
 "windswept": ["Storm spruce", "Storm oak", "Storm snag"], "savanna": ["Great umbrella acacia", "Baobab", "Wanderer acacia"],
 "badlands": ["Ironwood", "Bleached dead oak", "Half-dead oak"], "jungle": ["Kapok", "Strangler fig", "Twin kapok"],
 "palm": ["Towering palm", "Towering leaning palm", "Towering twin palm"],
 "mushroom": ["Mushroom cluster", "Brown parasol giant", "Red tower with shelf caps"],
}
# Frequencies follow sea.trees.TreeGroups.
GROUPS = [
 ("forest", "oak", "Forest", "Forest & Flower Forest", "forest, flower forest", "oak and birch, 5 to 7 blocks, with a fancy oak now and then.",
  ["Replace vanilla oak; birch mixed in", "1 in 8 trees, in large forests", "About 1 per 24 chunks; only in a wide stand of its biome"]),
 ("plains", "oak", "Plains", "Plains, Sunflower Plains & Meadow", "plains, sunflower plains, meadow", "a lone oak every 20 chunks or so.",
  ["Rare, as before", "1 in 3 lone trees (Meadow 1 in 4)", "About 1 per 80 chunks; only in a wide stand of its biome"]),
 ("birch", "birch", "Birch", "Birch Forest & Old Growth Birch", "birch forest, old growth birch forest", "straight birches; old growth makes them taller.",
  ["Birch Forest", "1 in 7; Old Growth 1 in 3", "Old Growth only, about 1 per 16 chunks; only in a wide stand of its biome"]),
 ("dappled", "poplar", "Dappled", "Dappled Forest", "dappled forest", "poplars in orange, red and yellow, with leaf litter.",
  ["Replace vanilla poplar", "1 in 7 trees", "About 1 per 20 chunks; only in a wide stand of its biome"]),
 ("dark", "dark", "Dark Forest", "Dark Forest", "dark forest", "2×2 dark oaks and huge mushrooms.",
  ["Replace vanilla dark oak; a few mushrooms", "1 in 5 trees", "About 1 per 16 chunks; only in a wide stand of its biome"]),
 ("pale", "pale", "Pale Garden", "Pale Garden", "pale garden", "2×2 pale oaks with hanging moss and creaking hearts.",
  ["Replace vanilla pale oak; some hold a creaking heart", "1 in 5 trees", "About 1 per 16 chunks; only in a wide stand of its biome"]),
 ("cherry", "cherry", "Cherry", "Cherry Grove", "cherry grove", "cherry trees with petals.",
  ["Replace vanilla cherry", "1 in 7 trees", "About 1 per 20 chunks; only in a wide stand of its biome"]),
 ("swamp", "swamp", "Swamp", "Swamp", "swamp", "short oaks with vines, standing in water.",
  ["Replace swamp oak, also in shallow water", "1 in 7 trees", "About 1 per 20 chunks; only in a wide stand of its biome"]),
 ("mangrove", "mangrove", "Mangrove", "Mangrove Swamp", "mangrove swamp", "mangroves on stilt roots over mud.",
  ["Replace vanilla mangrove", "1 in 7 trees", "About 1 per 16 chunks; only in a wide stand of its biome"]),
 ("taiga", "spruce", "Taiga", "Taiga & Old Growth Spruce Taiga", "taiga, old growth spruce taiga", "spruce; 2×2 mega spruce in old growth.",
  ["Replace vanilla spruce", "Taiga 1 in 10; Old Growth 3 in 10", "Old Growth only, about 1 per 10 chunks; only in a wide stand of its biome"]),
 ("pine", "pine", "Pine", "Old Growth Pine Taiga", "old growth pine taiga", "mega pines with a short crown.",
  ["Young pines, some spruce", "1 in 3 trees", "About 1 per 12 chunks; only in a wide stand of its biome"]),
 ("snowy", "spruce", "Snowy", "Snowy Taiga, Grove & Snowy Plains", "snowy taiga, grove, snowy plains", "spruce under snow.",
  ["Replace vanilla spruce", "1 in 11; Grove 1 in 7", "Grove only, about 1 per 24 chunks; only in a wide stand of its biome"]),
 ("windswept", "windswept", "Windswept", "Windswept Hills & Forest", "windswept hills, windswept forest, windswept gravelly hills", "upright spruce and oak.",
  ["Replace spruce and oak; the wind bends them", "1 in 11; Windswept Forest 1 in 7", "About 1 per 32 chunks, not on gravel; only in a wide stand of its biome"]),
 ("savanna", "acacia", "Savanna", "Savanna, Plateau & Windswept Savanna", "savanna, savanna plateau, windswept savanna", "acacias and the odd oak.",
  ["Replace vanilla acacia", "1 in 7 trees", "About 1 per 28 chunks; only in a wide stand of its biome"]),
 ("badlands", "dry", "Badlands", "Wooded Badlands", "wooded badlands", "small oaks on the plateau tops.",
  ["Replace vanilla oak, sparse leaves", "1 in 8 trees", "About 1 per 40 chunks; only in a wide stand of its biome"]),
 ("jungle", "jungle", "Jungle", "Jungle, Sparse & Bamboo Jungle", "jungle, sparse jungle, bamboo jungle", "jungle trees, 2×2 mega jungle and bushes.",
  ["Understorey trees", "1 in 6 trees", "Jungle only, about 1 per 12 chunks; only in a wide stand of its biome"]),
 ("palm", "palm", "Palms", "Palms: Warm Beaches, Islands & Oases", "warm beaches, warm island ground, desert oases", "no trees on beaches; none in the desert.",
  ["Groves along warm shores and around oases", "3 in 10 palms", "1 in 10 palms tower over the rest"]),
 ("mushroom", "mushroom", "Mushroom", "Mushroom Fields", "mushroom fields", "huge red and brown mushrooms.",
  ["Replace vanilla huge mushrooms", "1 in 5", "About 1 per 20 chunks; only in a wide stand of its biome"]),
]

data = []
for gid, sp, short, title, biomes, now, freq in GROUPS:
    tiers = []
    for t in range(3):
        trees = []
        for v in range(3):
            tid = f"{gid}-{t}{'abc'[v]}"
            m = manifest[tid]
            name = GIANTS[gid][v] if t == 2 else SPECIES[sp][t][v]
            trees.append(dict(id=tid, name=name, h=m["height"], w=m["width"], n=m["blocks"]))
        tiers.append(dict(freq=freq[t], trees=trees))
    data.append(dict(id=gid, short=short, title=title, biomes=biomes, now=now, tiers=tiers))
    bundle = {t["id"]: json.loads((src / "data" / (t["id"] + ".json")).read_text()) for tier in tiers for t in tier["trees"]}
    (out / "data" / (gid + ".json")).write_text(json.dumps(bundle, separators=(",", ":")))

page = (pathlib.Path(__file__).parent / "catalogue_template.html").read_text()
assert "/*DATA*/[]" in page
page = page.replace("/*DATA*/[]", json.dumps(data, ensure_ascii=False))
(out / "index.html").write_text(page)
print("wrote", out / "index.html", len(data), "groups,", sum(len(t["trees"]) for g in data for t in g["tiers"]), "trees")
