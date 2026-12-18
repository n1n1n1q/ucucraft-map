#!/usr/bin/env python3
"""Build against an unobfuscated Java 26.3 or 26.4 game JAR."""
import argparse
import copy
import ast
import json
import os
import re
from pathlib import Path
import shutil
import struct
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[1]
# Map raster width in 16-block cells: 2048 authored columns plus a generated eastern extension.
WIDTH = 2560


PALM_BIOMES = ('beach', 'desert', 'plains', 'savanna', 'sparse_jungle', 'jungle', 'bamboo_jungle', 'mangrove_swamp')

def npy(archive, name, dtype):
    data = archive.read(name + '.npy')
    if data[:8] != b'\x93NUMPY\x01\x00':
        raise ValueError('Expected NPY v1: ' + name)
    length = struct.unpack_from('<H', data, 8)[0]
    header = ast.literal_eval(data[10:10 + length].decode('ascii').strip())
    if header != {'descr': dtype, 'fortran_order': False, 'shape': (1536, 2048)}:
        raise ValueError(f'Unexpected terrain schema: {name}: {header}')
    payload = data[10 + length:]
    if len(payload) != 1536 * 2048 * int(dtype[-1]):
        raise ValueError('Wrong array length: ' + name)
    return payload


def dump(base, name, value):
    path = base / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2) + '\n')


def quicksand_texture():
    """16x16 tileable PNG for sundered_sea:quicksand: dark wet sand with slow ripples."""
    import math, zlib
    def grain(x, y, salt):
        h = (x * 374761393 + y * 668265263 + salt * 2147483647) & 0xffffffff
        h = ((h ^ (h >> 13)) * 1274126177) & 0xffffffff
        return ((h ^ (h >> 16)) & 0xffff) / 65535
    tau, rows = 2 * math.pi, []
    for y in range(16):
        row = bytearray([0])
        for x in range(16):
            # Ripples periodic over the tile, bent by a slow wave so they read as flowing sand.
            phase = tau * (x + y) / 8 + 1.3 * math.sin(tau * y / 16) + .9 * math.sin(tau * (x - y) / 16)
            ripple = math.sin(phase)
            shade = 1 + .07 * ripple + .09 * (grain(x, y, 1) - .5)
            r, g, b = 166 * shade, 140 * shade, 95 * shade
            if ripple > .82 and grain(x, y, 2) > .45: r, g, b = 196, 174, 124     # glints on the crests
            if ripple < -.88 and grain(x, y, 3) > .55: r, g, b = 124, 99, 63      # water in the troughs
            if grain(x, y, 4) > .955: r, g, b = 112, 90, 58                       # dark grains
            row += bytes((max(0, min(255, round(v))) for v in (r, g, b))) + b'\xff'
        rows.append(bytes(row))
    def chunk(kind, data):
        return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data) & 0xffffffff)
    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', 16, 16, 8, 6, 0, 0, 0))
            + chunk(b'IDAT', zlib.compress(b''.join(rows), 9)) + chunk(b'IEND', b''))


def quicksand_resources(z, resources):
    """Block, item, loot table and tool tag for sundered_sea:quicksand (sea.Quicksand)."""
    dump(resources, 'assets/sundered_sea/blockstates/quicksand.json',
         {'variants': {'': [{'model': 'sundered_sea:block/quicksand', 'y': r} if r else {'model': 'sundered_sea:block/quicksand'}
                            for r in (0, 90, 180, 270)]}})
    dump(resources, 'assets/sundered_sea/models/block/quicksand.json',
         {'parent': 'minecraft:block/cube_all', 'textures': {'all': 'sundered_sea:block/quicksand'}})
    dump(resources, 'assets/sundered_sea/items/quicksand.json',
         {'model': {'type': 'minecraft:model', 'model': 'sundered_sea:block/quicksand'}})
    texture = resources / 'assets/sundered_sea/textures/block/quicksand.png'
    texture.parent.mkdir(parents=True, exist_ok=True)
    texture.write_bytes(quicksand_texture())
    # Silk touch keeps it; otherwise it dries out to sand. Built from the release's clay table
    # so the loot format matches the game version.
    table = json.loads(z.read('data/minecraft/loot_table/blocks/clay.json'))
    alternatives = table['pools'][0]['entries'][0]['children']
    assert [c['name'] for c in alternatives] == ['minecraft:clay', 'minecraft:clay_ball']
    alternatives[0]['name'] = 'sundered_sea:quicksand'
    alternatives[1]['name'] = 'minecraft:sand'
    alternatives[1]['modifier'] = [m for m in alternatives[1].get('modifier', []) if m['type'] != 'minecraft:set_count']
    table['random_sequence'] = 'sundered_sea:blocks/quicksand'
    dump(resources, 'data/sundered_sea/loot_table/blocks/quicksand.json', table)
    dump(resources, 'data/minecraft/tags/block/mineable/shovel.json', {'replace': False, 'values': ['sundered_sea:quicksand']})


def prepare(game, resources):
    with zipfile.ZipFile(ROOT / 'world_data.npz') as z:
        heights, biomes, oceans = npy(z, 'S', '<f2'), npy(z, 'biome', '<i2'), npy(z, 'cls', '|i1')
        rivers, lakes = npy(z, 'river', '<f2'), npy(z, 'lake_level', '<i2')
        calderas, lava = npy(z, 'caldera', '|b1'), npy(z, 'lava', '|b1')
    terrain = resources / 'sea/terrain.bin'
    terrain.parent.mkdir(parents=True, exist_ok=True)
    # The raster is widened eastward; TerrainBake generates the extension's columns.
    with terrain.open('wb') as f:
        f.write(struct.pack('>iii', 0x53534542, WIDTH, 1536))
        payload = bytearray(WIDTH * 1536 * 5)
        for i in range(2048 * 1536):
            biome = struct.unpack_from('<h', biomes, i * 2)[0]
            ocean = oceans[i]
            if not 0 <= biome < 32 or not 0 <= ocean < 5:
                raise ValueError(f'Invalid biome index at {i}')
            protected = (struct.unpack_from('<e', rivers, i * 2)[0] > 0 or
                         struct.unpack_from('<h', lakes, i * 2)[0] >= 0 or calderas[i] or lava[i])
            j = (i // 2048) * WIDTH + i % 2048
            payload[j * 5:j * 5 + 5] = bytes((heights[i * 2 + 1], heights[i * 2], biome, ocean, 255 if protected else 0))
        f.write(payload)

    # Keep appearance masks separate from the terrain/erosion binary format.
    with (resources / 'sea/appearance.bin').open('wb') as f:
        f.write(struct.pack('>iii', 0x53534544, WIDTH, 1536))
        masks = bytearray(WIDTH * 1536)
        for i in range(2048 * 1536):
            masks[(i // 2048) * WIDTH + i % 2048] = (1 if calderas[i] else 0) | (2 if lava[i] else 0)
        f.write(masks)

    # Clone the release's own graph. Retain cave noises, aquifers, structures,
    # ore/material rules and feature registries from the installed game.
    prefix = 'data/minecraft/worldgen/density_function/overworld/'
    with zipfile.ZipFile(game) as z:
        version = json.loads(z.read('version.json'))
        if version['id'] not in ('26.3','26.4'):
            raise ValueError('Supported game releases: 26.3 and 26.4')
        definitions = {n[len(prefix):-5]: json.loads(z.read(n)) for n in z.namelist()
                       if n.startswith(prefix) and n.endswith('.json')}
        def remap(obj):
            if isinstance(obj, str) and obj.startswith('minecraft:overworld/') and obj[20:] in definitions:
                return 'sundered_sea:' + obj[10:]
            if isinstance(obj, list): return [remap(x) for x in obj]
            if isinstance(obj, dict): return {k: remap(v) for k, v in obj.items()}
            return obj
        for key, value in definitions.items():
            value = remap(value)
            if key in ('sloped_cheese', 'depth', 'preliminary_surface_level'):
                value = {'type': 'sundered_sea:map', 'mode': {
                    'sloped_cheese': 'terrain', 'depth': 'depth', 'preliminary_surface_level': 'height'
                }[key], 'fallback': 'minecraft:overworld/' + key}
            # Allow the map's 260-block volcano while keeping the vanilla top fade.
            if key == 'final_density':
                def raise_ceiling(v):
                    if isinstance(v, dict):
                        if v.get('type') == 'minecraft:gradient' and v.get('from_coordinate') == 240 and v.get('to_coordinate') == 256:
                            v.update(from_coordinate=296, to_coordinate=312)
                        for child in v.values(): raise_ceiling(child)
                    elif isinstance(v, list):
                        for child in v: raise_ceiling(child)
                raise_ceiling(value)
                # Seal Pyre below the crater after applying both cave fields, before structures.
                value['left'] = {'type': 'minecraft:max', 'left': value['left'],
                                 'right': {'type': 'sundered_sea:map', 'mode': 'crater_floor', 'fallback': -1.0}}
            dump(resources, f'data/sundered_sea/worldgen/density_function/overworld/{key}.json', value)
        settings = remap(json.loads(z.read('data/minecraft/worldgen/noise_settings/overworld.json')))
        settings['aquifers']['surface_level'] = {
            'type': 'sundered_sea:map', 'mode': 'coastal_aquifer',
            'fallback': 'minecraft:overworld/preliminary_surface_level'}
        # Large copper and iron veins form only in rich provinces (OreProvinces.VEIN_THRESHOLD).
        assert settings['material_rule'] == 'minecraft:overworld'
        materials = json.loads(z.read('data/minecraft/worldgen/material_rule/overworld.json'))
        gates = {'minecraft:overworld/copper_ore_vein': 'copper', 'minecraft:overworld/iron_ore_vein': 'iron'}
        assert all(g in materials['sequence'] for g in gates)
        materials['sequence'] = [{'type':'sundered_sea:vein_gate','ore':gates[r],'rule':r} if isinstance(r,str) and r in gates else r
                                 for r in materials['sequence']]
        settings['material_rule'] = {'type':'sundered_sea:regional','fallback':materials}
        # Ore provinces: every overworld ore feature first repeats by the local richness.
        provinces = {'coal': ['ore_coal_upper','ore_coal_lower'],
                     'iron': ['ore_iron_upper','ore_iron_middle','ore_iron_small'],
                     'copper': ['ore_copper','ore_copper_large'],
                     'gold': ['ore_gold','ore_gold_lower','ore_gold_extra'],
                     'redstone': ['ore_redstone','ore_redstone_lower'],
                     'lapis': ['ore_lapis','ore_lapis_buried'],
                     'diamond': ['ore_diamond','ore_diamond_medium','ore_diamond_large','ore_diamond_buried'],
                     'emerald': ['ore_emerald'],
                     'amethyst': ['amethyst_geode']}
        available = set(z.namelist())
        for ore, names in provinces.items():
            # 26.4's ice caves carry their own copies of the ores.
            names = names + [n for n in ('ice_cave_' + m for m in names)
                             if f'data/minecraft/worldgen/placed_feature/{n}.json' in available]
            for name in names:
                placed = json.loads(z.read(f'data/minecraft/worldgen/placed_feature/{name}.json'))
                placed['placement'] = [{'type':'sundered_sea:ore_province','ore':ore}] + placed['placement']
                dump(resources, f'data/minecraft/worldgen/placed_feature/{name}.json', placed)
        dump(resources, 'data/sundered_sea/worldgen/noise_settings/overworld.json', settings)
        # Read the existing project's palette without importing its numpy dependencies.
        tree = ast.parse((ROOT / 'build_world.py').read_text())
        style = next(ast.literal_eval(n.value) for n in tree.body if isinstance(n, ast.Assign)
                     and any(isinstance(t, ast.Name) and t.id == 'STYLE' for t in n.targets))
        keys = json.loads((ROOT / 'world_data_meta.json').read_text())['biome_keys']
        bands = next(ast.literal_eval(n.value) for n in tree.body if isinstance(n, ast.Assign)
                     and any(isinstance(t, ast.Name) and t.id == 'BANDS' for t in n.targets))
        rows = []
        for key in keys:
            top, sub, depth, rock, biome, snowy, appearance = style[key]
            rows.append('\t'.join([key, top, sub, str(depth),
                                   ','.join(bands.get(rock, [rock])), str(snowy).lower(), appearance]))
        (resources / 'sea/palette.tsv').write_text('\n'.join(rows) + '\n')
        # Climate land biomes come from MapClimate.LandBiome; keep those this release has.
        climate_ids = re.findall(r'[A-Z_]+\("([a-z_]+)",Surface\.', (ROOT / 'mod/src/main/java/sea/MapClimate.java').read_text())
        available = {n.rsplit('/', 1)[-1][:-5] for n in z.namelist()
                     if n.startswith('data/minecraft/worldgen/biome/') and n.endswith('.json')}
        if len(climate_ids) < 30: raise ValueError('Could not read the climate biome list')
        land = ['minecraft:' + b for b in climate_ids if b in available]
        ocean = ['frozen_ocean','deep_frozen_ocean','cold_ocean','deep_cold_ocean','ocean','deep_ocean',
                 'lukewarm_ocean','deep_lukewarm_ocean','warm_ocean','deep_lukewarm_ocean','river','frozen_river']
        cave_biomes = [n.rsplit('/', 1)[-1][:-5] for n in z.namelist()
                       if n.startswith('data/minecraft/worldgen/biome/') and n.endswith('.json')
                       and ('caves' in n or n.endswith('/deep_dark.json'))]
        preset = json.loads(z.read('data/minecraft/worldgen/world_preset/normal.json'))
        generator = preset['dimensions']['minecraft:overworld']['generator']
        generator['biome_source'] = {'type':'sundered_sea:map','delegate':generator['biome_source'],
                                    'land':land,'oceans':['minecraft:' + n for n in ocean],
                                    'underground':['minecraft:' + n for n in cave_biomes]}
        generator['settings'] = 'sundered_sea:overworld'
        dump(resources, 'data/sundered_sea/worldgen/world_preset/sundered_sea.json', preset)
        def mega_graph(obj):
            if isinstance(obj,str) and obj.startswith('sundered_sea:overworld/'):
                return obj.replace('sundered_sea:overworld/','sundered_sea:mega/overworld/',1)
            if isinstance(obj,list): return [mega_graph(v) for v in obj]
            if isinstance(obj,dict):
                result={k:mega_graph(v) for k,v in obj.items()}
                if result.get('type') in ('sundered_sea:map','sundered_sea:regional','sundered_sea:vein_gate'): result['mega']=True
                if result.get('type')=='minecraft:gradient' and result.get('from_coordinate')==296 and result.get('to_coordinate')==312:
                    result.update(from_coordinate=960,to_coordinate=1008)
                # Lift vanilla noodle caves' explicit build-height cutoff.
                if result.get('type')=='minecraft:range_choice' and result.get('input')=='minecraft:y' and result.get('max_exclusive')==321:
                    result['max_exclusive']=1025.0
                return result
            return obj
        for path in (resources / 'data/sundered_sea/worldgen/density_function/overworld').rglob('*.json'):
            relative=path.relative_to(resources / 'data/sundered_sea/worldgen/density_function')
            dump(resources,'data/sundered_sea/worldgen/density_function/mega/'+str(relative),mega_graph(json.loads(path.read_text())))
        mega_settings=mega_graph(settings)
        mega_settings['noise']['height']=1088
        dump(resources,'data/sundered_sea/worldgen/noise_settings/mega.json',mega_settings)
        dimension=json.loads(z.read('data/minecraft/dimension_type/overworld.json'))
        dimension.update(height=1088,logical_height=1088)
        dimension['attributes']['minecraft:visual/cloud_height']=384
        dump(resources,'data/sundered_sea/dimension_type/tall_overworld.json',dimension)
        mega_preset=copy.deepcopy(preset)
        overworld=mega_preset['dimensions']['minecraft:overworld']
        overworld['type']='sundered_sea:tall_overworld'
        overworld['generator']['settings']='sundered_sea:mega'
        overworld['generator']['biome_source']['mega']=True
        dump(resources,'data/sundered_sea/worldgen/world_preset/mega_mountains.json',mega_preset)
        preset_ids=['sundered_sea','mega_mountains']
        labels={'sundered_sea':'The Sundered Sea','mega_mountains':'The Sundered Sea — Mega Mountains'}
        for divisor, size in [(2,'half'),(3,'third'),(4,'quarter')]:
            for tall, source_settings, source_preset, source_prefix in [
                    (False,settings,preset,'overworld/'),(True,mega_settings,mega_preset,'mega/overworld/')]:
                name=size+('_mega' if tall else '')
                target_prefix=name+'/overworld/'
                def compact(obj):
                    if isinstance(obj,str) and obj.startswith('sundered_sea:'+source_prefix):
                        return obj.replace('sundered_sea:'+source_prefix,'sundered_sea:'+target_prefix,1)
                    if isinstance(obj,list):return [compact(v) for v in obj]
                    if isinstance(obj,dict):
                        result={k:compact(v) for k,v in obj.items()}
                        if result.get('type') in ('sundered_sea:map','sundered_sea:regional','sundered_sea:vein_gate'):
                            result['divisor']=divisor
                        return result
                    return obj
                source_dir=resources / ('data/sundered_sea/worldgen/density_function/'+source_prefix)
                for path in source_dir.rglob('*.json'):
                    dump(resources,'data/sundered_sea/worldgen/density_function/'+target_prefix+
                         str(path.relative_to(source_dir)),compact(json.loads(path.read_text())))
                dump(resources,'data/sundered_sea/worldgen/noise_settings/'+name+'.json',compact(source_settings))
                small=copy.deepcopy(source_preset)
                gen=small['dimensions']['minecraft:overworld']['generator']
                gen['settings']='sundered_sea:'+name
                gen['biome_source']['divisor']=divisor
                dump(resources,'data/sundered_sea/worldgen/world_preset/'+name+'.json',small)
                preset_ids.append(name)
                labels[name]='The Sundered Sea — '+size.title()+(' — Mega Mountains' if tall else '')
        # Geysers and fumaroles: one vent feature per chunk, added to the two biomes the
        # volcanoes use (Pyre is badlands or stony peaks, Kharadun's valley stony peaks).
        dump(resources, 'data/sundered_sea/worldgen/feature/volcanic_vents.json', {'type': 'sundered_sea:volcanic_vents'})
        dump(resources, 'data/sundered_sea/worldgen/placed_feature/volcanic_vents.json',
             {'feature': 'sundered_sea:volcanic_vents', 'placement': []})
        jar_names = set(z.namelist())
        biome_defs = {}
        def biome_def(biome):
            if biome not in biome_defs:
                biome_defs[biome] = json.loads(z.read(f'data/minecraft/worldgen/biome/{biome}.json'))
            return biome_defs[biome]
        for biome in ('badlands', 'stony_peaks'):
            biome_def(biome)['features'][2].append('sundered_sea:volcanic_vents')
        # Trees: the vanilla tree features of the wooded biomes keep their counts and
        # filters but grow this mod's trees (sea.TreeFeature picks the kind by biome).
        dump(resources, 'data/sundered_sea/worldgen/feature/trees.json', {'type': 'sundered_sea:trees'})
        replaced = re.search(r'REPLACED = \{(.*?)\};', (ROOT / 'mod/src/main/java/sea/trees/TreeGroups.java').read_text(), re.S)
        for name in re.findall(r'"([a-z_]+)"', replaced.group(1)):
            path = f'data/minecraft/worldgen/placed_feature/{name}.json'
            if path not in jar_names: continue
            placed = json.loads(z.read(path))
            placed['feature'] = 'sundered_sea:trees'
            dump(resources, path, placed)
        dump(resources, 'data/sundered_sea/worldgen/feature/monument_base.json', {'type': 'sundered_sea:monument_base'})
        dump(resources, 'data/sundered_sea/worldgen/placed_feature/monument_base.json',
             {'feature': 'sundered_sea:monument_base', 'placement': []})
        # Shore ice of the northern winter runs last, after vanilla's freezing.
        dump(resources, 'data/sundered_sea/worldgen/feature/winter_shore.json', {'type': 'sundered_sea:winter_shore'})
        dump(resources, 'data/sundered_sea/worldgen/placed_feature/winter_shore.json',
             {'feature': 'sundered_sea:winter_shore', 'placement': []})
        # Giant trees are built in slices, so every overworld chunk must run their feature:
        # it goes first in vegetal decoration (step 9) of every overworld biome.
        dump(resources, 'data/sundered_sea/worldgen/feature/giant_trees.json', {'type': 'sundered_sea:giant_trees'})
        dump(resources, 'data/sundered_sea/worldgen/placed_feature/giant_trees.json',
             {'feature': 'sundered_sea:giant_trees', 'placement': []})
        overworld_biomes = {b.split(':')[1] for b in land} | set(ocean) | set(cave_biomes)
        for biome in sorted(overworld_biomes):
            if f'data/minecraft/worldgen/biome/{biome}.json' not in jar_names: continue
            features = biome_def(biome)['features']
            features[9].insert(0, 'sundered_sea:giant_trees')
            while len(features) < 11: features.append([])
            features[10].extend(['sundered_sea:monument_base', 'sundered_sea:winter_shore'])
        # Palms: a few tries per chunk in the biomes that can hold them; sea.PalmFeature keeps
        # those by an oasis, on a warm beach or on warm island ground. Right after the giants.
        dump(resources, 'data/sundered_sea/worldgen/feature/palms.json', {'type': 'sundered_sea:palms'})
        dump(resources, 'data/sundered_sea/worldgen/placed_feature/palms.json',
             {'feature': 'sundered_sea:palms', 'placement': [
                 {'type': 'minecraft:count', 'count': 4}, {'type': 'minecraft:in_square'},
                 {'type': 'minecraft:heightmap', 'heightmap': 'WORLD_SURFACE_WG'}, {'type': 'minecraft:biome'}]})
        for biome in PALM_BIOMES:
            if f'data/minecraft/worldgen/biome/{biome}.json' in jar_names:
                biome_def(biome)['features'][9].insert(1, 'sundered_sea:palms')
        # No villages, overworld ruined portals or woodland mansions: their biome tags are
        # emptied, so the structure sets find nowhere to start. The Nether keeps its portals.
        removed = ('village_', 'ruined_portal_desert', 'ruined_portal_jungle', 'ruined_portal_mountain',
                   'ruined_portal_ocean', 'ruined_portal_standard', 'ruined_portal_swamp', 'woodland_mansion')
        prefix = 'data/minecraft/tags/worldgen/biome/has_structure/'
        for name in sorted(n for n in jar_names if n.startswith(prefix) and n[len(prefix):].startswith(removed)):
            dump(resources, name, {'replace': True, 'values': []})
        # Ocean monuments: about a third as many (spacing 56 chunks instead of 32).
        monuments = json.loads(z.read('data/minecraft/worldgen/structure_set/ocean_monuments.json'))
        monuments['placement'].update(spacing=56, separation=14)
        dump(resources, 'data/minecraft/worldgen/structure_set/ocean_monuments.json', monuments)
        for biome, definition in biome_defs.items():
            dump(resources, f'data/minecraft/worldgen/biome/{biome}.json', definition)
        quicksand_resources(z, resources)
        dump(resources, 'data/minecraft/tags/worldgen/world_preset/normal.json',
             {'replace':False,'values':['sundered_sea:'+name for name in preset_ids]})
        dump(resources, 'pack.mcmeta', {'pack':{'description':'The Sundered Sea for Java '+version['id'],
              'min_format':[version['pack_version']['data_major'],0],
              'max_format':[version['pack_version']['data_major'],version['pack_version']['data_minor']]}})
    dump(resources, 'assets/sundered_sea/lang/en_us.json',
         {**{'generator.sundered_sea.'+key:value for key,value in labels.items()}, 'block.sundered_sea.quicksand':'Quicksand'})
    dump(resources, 'assets/sundered_sea/lang/uk_ua.json', {'block.sundered_sea.quicksand':'Сипучий пісок'})
    dump(resources, 'fabric.mod.json', {'schemaVersion':1,'id':'sundered_sea','version':'0.9.7',
         'name':'The Sundered Sea','description':'Authored continents, compact maps and native Minecraft caves.',
         'environment':'*','entrypoints':{'main':['sea.SunderedSea']},
         'depends':{'fabricloader':'>=0.19.5','fabric-api':'*','minecraft':version['id'],'java':'>=25'}})
    return version['id']



def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--minecraft', type=Path, default=Path.home() / 'Library/Application Support/minecraft')
    parser.add_argument('--game',type=Path,help='Explicit game JAR (26.3 or 26.4)')
    parser.add_argument('--build-name',choices=['build','build-26.3','build-26.4'],default='build')
    args = parser.parse_args()
    game = args.game or args.minecraft / 'versions/26.3/26.3.jar'
    candidates = list((args.minecraft / 'runtime').rglob('bin/javac'))
    javac = candidates[0] if candidates else Path(shutil.which('javac') or '')
    if not game.is_file() or not javac.is_file():
        parser.error('Install and launch Java 26.3; a Java 25 compiler is required.')
    build = ROOT / 'mod' / args.build_name
    if build.exists(): shutil.rmtree(build)
    resources, classes = build / 'resources', build / 'classes'
    classes.mkdir(parents=True)
    game_version=prepare(game, resources)
    # The single stable Fabric interface is a compile-only shim, never packaged.
    # All Minecraft types are compiled against the actual installed 26.3 jar.
    shim = build / 'compile-only/net/fabricmc/api/ModInitializer.java'
    shim.parent.mkdir(parents=True)
    shim.write_text('package net.fabricmc.api; public interface ModInitializer { void onInitialize(); }\n')
    libraries = sorted((args.minecraft / 'libraries').rglob('*.jar'))
    classpath = os.pathsep.join(str(p) for p in [game, *libraries])
    sources = list((ROOT / 'mod/src/main/java').rglob('*.java'))
    if game_version == '26.3':
        # Names that changed in 26.4; compile equivalent 26.3 adapters.
        renames = {'MapBiomes.java': ('NoiseBiomeResolver', 'BiomeResolver'),
                   'TreeFeature.java': ('.getChunk(origin).getBiome(', '.getChunk(origin).getNoiseBiome(')}
        (build / 'source-compat/sea').mkdir(parents=True)
        for name, (new_name, old_name) in renames.items():
            original = ROOT / 'mod/src/main/java/sea' / name
            compat = build / 'source-compat/sea' / name
            text = original.read_text()
            if new_name not in text: raise ValueError(f'{name}: nothing to adapt for 26.3')
            compat.write_text(text.replace(new_name, old_name))
            sources = [compat if p == original else p for p in sources]
    subprocess.run([str(javac),'--release','25','-cp',classpath,'-d',str(classes),str(shim),*map(str,sources)],check=True)
    subprocess.run([str(javac.with_name('java')), '-Xmx2G', '-cp', os.pathsep.join([str(classes),classpath]),
                    'sea.TerrainBake', str(resources / 'sea/terrain.bin'), str(resources / 'sea/erosion.bin')],check=True)
    output = ROOT / f'dist/sundered-sea-{game_version}-0.9.7.jar'
    output.parent.mkdir(exist_ok=True)
    with zipfile.ZipFile(output,'w',zipfile.ZIP_DEFLATED) as z:
        for base in [resources,classes]:
            for path in sorted(base.rglob('*')):
                if path.is_file() and not path.relative_to(base).as_posix().startswith(('net/fabricmc/','sea/TerrainBake')):
                    z.write(path,path.relative_to(base).as_posix())
    shutil.copyfile(resources / 'sea/erosion-validation.txt',output.parent / 'erosion-validation.txt')
    (build / 'classpath.txt').write_text(os.pathsep.join([str(classes),str(resources),classpath]))
    (build / 'java.txt').write_text(str(javac.with_name('java')))
    print('Built',output)


if __name__ == '__main__': main()
