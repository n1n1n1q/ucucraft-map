"""Build the Tectonic world's optional ground-cover datapack from the game's biome definitions."""
import json
import sys
import zipfile
from pathlib import Path


def build(game, target, giants=False):
    """giants: the world runs Sundered Sea 0.9.7 or later, whose giant trees every biome lists first
    and whose palms come next in the palm biomes."""
    with zipfile.ZipFile(game) as source, zipfile.ZipFile(target, 'w', zipfile.ZIP_DEFLATED) as pack:
        def emit(path, value):
            pack.writestr(path, json.dumps(value))

        def read(path):
            return json.loads(source.read(path))

        version = read('version.json')['pack_version']
        fmt = [version['data_major'], version['data_minor']]
        emit('pack.mcmeta', {'pack': {'description': 'Sundered Sea ground cover', 'min_format': fmt, 'max_format': fmt}})
        prefix = 'data/sundered_sea/worldgen/'
        wheat = read('data/minecraft/worldgen/feature/cactus.json')
        wheat['layers'] = [
            {'height': 1, 'provider': {'id': 'minecraft:farmland', 'properties': {'moisture': '0'}}},
            {'height': 1, 'provider': {'id': 'minecraft:wheat', 'properties': {'age': '7'}}}
        ]
        emit(prefix + 'feature/wheat_stand.json', wheat)
        patches = {'wheat_stand': ('sundered_sea:wheat_stand', 12, 16),
                   'meadow_grass': ('minecraft:tall_grass', 4, 22),
                   'forest_ferns': ('minecraft:large_fern', 5, 14),
                   'shrubs': ('minecraft:bush', 3, 10)}
        for name, (feature, rarity, attempts) in patches.items():
            offset = {'type': 'minecraft:trapezoid', 'min': -4, 'max': 4, 'plateau': 0}
            placement = [{'type': 'minecraft:rarity_filter', 'chance': rarity},
                         {'type': 'minecraft:in_square'}, {'type': 'minecraft:count', 'count': attempts},
                         {'type': 'minecraft:offset', 'x': offset, 'y': 0, 'z': offset},
                         {'type': 'minecraft:heightmap', 'heightmap': 'WORLD_SURFACE_WG'},
                         {'type': 'minecraft:biome'},
                         {'type': 'minecraft:block_predicate_filter', 'predicate': {
                             'type': 'minecraft:matching_block_tag', 'tag': 'minecraft:air'}}]
            if name in ('wheat_stand', 'shrubs'):
                placement.extend([{'type': 'minecraft:offset', 'x': 0, 'y': -1, 'z': 0},
                                  {'type': 'minecraft:block_predicate_filter', 'predicate': {
                                      'type': 'minecraft:matching_blocks', 'blocks': ['minecraft:grass_block','minecraft:dirt']}}])
            if name == 'shrubs':
                placement.append({'type': 'minecraft:offset', 'x': 0, 'y': 1, 'z': 0})
            emit(prefix + 'placed_feature/' + name + '.json', {'feature': feature, 'placement': placement})

        # CliffTree-style forest floors: extra fallen logs and mossy boulders.
        def ground_feature(name, feature, rarity, heightmap, sapling=None):
            placement = [{'type': 'minecraft:rarity_filter', 'chance': rarity}, {'type': 'minecraft:in_square'},
                         {'type': 'minecraft:heightmap', 'heightmap': heightmap}, {'type': 'minecraft:biome'}]
            if sapling:
                placement.append({'type': 'minecraft:block_predicate_filter', 'predicate': {
                    'type': 'minecraft:would_survive', 'state': sapling}})
            emit(prefix + 'placed_feature/' + name + '.json', {'feature': feature, 'placement': placement})
        for kind in ('oak', 'birch', 'spruce', 'jungle', 'poplar', 'super_birch'):
            sapling = 'minecraft:' + ('birch' if kind == 'super_birch' else 'oak' if kind == 'poplar' else kind) + '_sapling'
            ground_feature('fallen_' + kind, 'minecraft:fallen_' + kind + '_tree', 3, 'MOTION_BLOCKING_NO_LEAVES', sapling)
        ground_feature('mossy_boulder', 'minecraft:forest_rock', 5, 'MOTION_BLOCKING')

        grassland = ('plains', 'sunflower_plains', 'savanna', 'savanna_plateau')
        shrubland = ('plains', 'sunflower_plains', 'savanna', 'savanna_plateau', 'windswept_savanna', 'meadow', 'windswept_hills')
        woodland = ('forest', 'birch_forest', 'old_growth_birch_forest', 'dappled_forest', 'taiga')
        fallen = {'forest': 'oak', 'flower_forest': 'oak', 'dappled_forest': 'poplar', 'birch_forest': 'birch',
                  'old_growth_birch_forest': 'super_birch', 'taiga': 'spruce', 'snowy_taiga': 'spruce',
                  'old_growth_pine_taiga': 'spruce', 'old_growth_spruce_taiga': 'spruce',
                  'jungle': 'jungle', 'sparse_jungle': 'jungle', 'windswept_forest': 'spruce'}
        boulders = ('forest', 'dappled_forest', 'taiga', 'snowy_taiga', 'windswept_forest', 'birch_forest', 'windswept_hills')
        palms = ('beach', 'desert', 'plains', 'savanna', 'sparse_jungle', 'jungle', 'bamboo_jungle', 'mangrove_swamp')
        for biome in sorted(set(grassland + shrubland + woodland + tuple(fallen) + boulders + (palms if giants else ()))):
            path = 'data/minecraft/worldgen/biome/' + biome + '.json'
            try:
                definition = read(path)
            except KeyError:
                continue
            vegetal = definition['features'][9]
            if giants:
                vegetal.insert(0, 'sundered_sea:giant_trees')
                while len(definition['features']) < 11: definition['features'].append([])
                definition['features'][10].extend(['sundered_sea:monument_base', 'sundered_sea:winter_shore'])
                if biome in palms:
                    vegetal.insert(1, 'sundered_sea:palms')
            if biome in grassland:
                vegetal.extend(['sundered_sea:meadow_grass', 'sundered_sea:wheat_stand'])
            if biome in woodland:
                vegetal.append('sundered_sea:forest_ferns')
            if biome in shrubland:
                vegetal.append('sundered_sea:shrubs')
            if biome in fallen:
                vegetal.append('sundered_sea:fallen_' + fallen[biome])
            if biome in boulders and 'minecraft:forest_rock' not in definition['features'][2]:
                definition['features'][2].append('sundered_sea:mossy_boulder')
            emit(path, definition)

if __name__ == '__main__':
    build(Path(sys.argv[1]), Path(sys.argv[2]), '--giants' in sys.argv[3:])
