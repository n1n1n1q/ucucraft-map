#!/usr/bin/env python3
"""
The Sundered Sea - terrain-only world builder.

Turns world_data.npz (1 pixel = 1 chunk) into Minecraft Java Edition region files (.mca),
vanilla blocks only, no structures, no caves, no ores, no trees.

    python build_world.py --out MyWorld/region                 # whole world (32768 x 24576 blocks)
    python build_world.py --out MyWorld/region --area -2048 -2048 2048 2048   # only blocks x1 z1 x2 z2
    python build_world.py --out MyWorld/region --workers 8

Requires Python 3.9+, numpy, scipy, pillow.
Chunks are written in the Minecraft 1.21.4 format (DataVersion 4189); newer versions upgrade them on load.
"""
import argparse, io, math, os, struct, sys, time, zlib
from multiprocessing import Pool
import numpy as np
from scipy.ndimage import map_coordinates, spline_filter, gaussian_filter
from PIL import Image, ImageDraw, ImageFilter

DATA_VERSION = 4189
WORLD_X0, WORLD_Z0 = -16384, -12288        # block coords of pixel (0, 0)
MIN_Y, SECTIONS = -64, 24                  # sections -4 .. 19  (Y -64 .. 319)
SEA = 62                                   # top water block

# ----------------------------------------------------------------------------- blocks
BLOCKS = ["air", "bedrock", "deepslate", "stone", "dirt", "grass_block", "sand", "sandstone", "gravel", "clay",
          "water", "ice", "packed_ice", "blue_ice", "snow_block", "snow", "red_sand", "terracotta",
          "orange_terracotta", "red_terracotta", "yellow_terracotta", "white_terracotta", "brown_terracotta",
          "light_gray_terracotta", "calcite", "diorite", "granite", "tuff", "basalt", "smooth_basalt", "blackstone",
          "netherrack", "crimson_nylium", "soul_soil", "magma_block", "lava", "mycelium", "mud", "podzol",
          "coarse_dirt", "moss_block", "pale_moss_block", "mossy_cobblestone", "cobblestone", "end_stone", "obsidian",
          "sculk", "andesite", "rooted_dirt", "powder_snow", "gray_terracotta"]
C = {b: i for i, b in enumerate(BLOCKS)}

# ----------------------------------------------------------------------------- biome styles
# key: (top, sub, sub_depth, stone, minecraft biome, snowy, style)
STYLE = {
    "heartland": ("grass_block", "dirt", 3, "stone", "plains", False, "grass"),
    "westwood": ("grass_block", "dirt", 4, "stone", "forest", False, "grass"),
    "stormcrown": ("grass_block", "dirt", 2, "stone", "windswept_hills", False, "alpine"),
    "blackmere": ("grass_block", "mud", 4, "stone", "swamp", False, "fen"),
    "silverbirch": ("grass_block", "dirt", 3, "stone", "birch_forest", False, "grass"),
    "glacier": ("snow_block", "packed_ice", 12, "stone", "frozen_peaks", True, "glacier"),
    "snowpine": ("grass_block", "dirt", 3, "stone", "snowy_taiga", True, "grass"),
    "shiverfjord": ("grass_block", "dirt", 2, "stone", "taiga", False, "alpine"),
    "sunscar": ("red_sand", "terracotta", 2, "BANDS", "eroded_badlands", False, "mesa"),
    "dunesea": ("sand", "sand", 5, "sandstone", "desert", False, "sand"),
    "emberleaf": ("grass_block", "dirt", 3, "stone", "savanna", False, "grass"),
    "deepeye": ("tuff", "tuff", 3, "tuff", "windswept_gravelly_hills", False, "kimberlite"),
    "rustreach": ("red_terracotta", "granite", 3, "BANDS_IRON", "badlands", False, "mesa"),
    "marblehold": ("calcite", "diorite", 3, "calcite", "stony_peaks", False, "rock"),
    "beryl": ("stone", "granite", 2, "granite", "jagged_peaks", True, "alpine"),
    "verdigris": ("grass_block", "dirt", 2, "tuff", "windswept_forest", False, "ophiolite"),
    "wreckers": ("gravel", "tuff", 2, "tuff", "stony_shore", False, "rock"),
    "whisperdeep": ("grass_block", "dirt", 2, "deepslate", "dark_forest", False, "sculk"),
    "lanternport": ("grass_block", "dirt", 3, "stone", "plains", False, "grass"),
    "kharadun": ("blackstone", "blackstone", 3, "blackstone", "badlands", False, "nether"),
    "breezespire": ("tuff", "tuff", 3, "tuff", "windswept_hills", False, "rock"),
    "aurum": ("white_terracotta", "yellow_terracotta", 3, "BANDS_GOLD", "badlands", False, "mesa"),
    "pyre": ("blackstone", "basalt", 3, "basalt", "windswept_gravelly_hills", False, "volcanic"),
    "verdhollow": ("grass_block", "dirt", 4, "stone", "jungle", False, "jungle"),
    "coralmere": ("sand", "sand", 4, "sandstone", "beach", False, "sand"),
    "palehollow": ("grass_block", "dirt", 3, "stone", "pale_garden", False, "pale"),
    "geodehaven": ("smooth_basalt", "basalt", 3, "basalt", "windswept_hills", False, "rock"),
    "mirewood": ("mud", "mud", 4, "clay", "mangrove_swamp", False, "fen"),
    "mooshroom": ("mycelium", "dirt", 3, "stone", "mushroom_fields", False, "grass"),
    "starfall": ("coarse_dirt", "gravel", 2, "stone", "windswept_hills", False, "crater"),
    "floes": ("snow_block", "packed_ice", 6, "packed_ice", "ice_spikes", True, "glacier"),
    "skerry": ("stone", "gravel", 2, "stone", "stony_shore", False, "rock"),
}
BANDS = {"BANDS": ["orange_terracotta", "terracotta", "red_terracotta", "yellow_terracotta", "white_terracotta",
                   "brown_terracotta", "orange_terracotta", "light_gray_terracotta"],
         "BANDS_IRON": ["red_terracotta", "granite", "red_terracotta", "gray_terracotta", "brown_terracotta", "tuff"],
         "BANDS_GOLD": ["white_terracotta", "yellow_terracotta", "calcite", "orange_terracotta", "white_terracotta"]}
OCEAN = [("frozen_ocean", "deep_frozen_ocean"), ("cold_ocean", "deep_cold_ocean"), ("ocean", "deep_ocean"),
         ("lukewarm_ocean", "deep_lukewarm_ocean"), ("warm_ocean", "deep_lukewarm_ocean")]

# ----------------------------------------------------------------------------- NBT writing
def _s(x): b = x.encode(); return struct.pack(">H", len(b)) + b
def t_byte(n, v): return b"\x01" + _s(n) + struct.pack(">b", v)
def t_int(n, v): return b"\x03" + _s(n) + struct.pack(">i", v)
def t_long(n, v): return b"\x04" + _s(n) + struct.pack(">q", v)
def t_str(n, v): return b"\x08" + _s(n) + _s(v)
def t_comp(n, payload): return b"\x0a" + _s(n) + payload + b"\x00"
def t_larr(n, arr): return b"\x0c" + _s(n) + struct.pack(">i", len(arr)) + arr.astype(">i8").tobytes()
def t_list(n, tagid, items): return b"\x09" + _s(n) + struct.pack(">bi", tagid if items else 0, len(items)) + b"".join(items)

PAL_ENTRY = [b"\x08" + _s("Name") + _s("minecraft:" + b) + b"\x00" for b in BLOCKS]


def pack(idx, bits):
    per = 64 // bits
    n = len(idx)
    pad = (-n) % per
    a = np.concatenate([idx.astype(np.uint64), np.zeros(pad, np.uint64)]).reshape(-1, per)
    shifts = (np.arange(per, dtype=np.uint64) * np.uint64(bits))
    return np.bitwise_or.reduce(a << shifts, axis=1).view(np.int64)


def block_states(codes_flat):
    lo, hi = codes_flat.min(), codes_flat.max()
    if lo == hi:
        return t_comp("block_states", t_list("palette", 10, [PAL_ENTRY[lo]]))
    pal, inv = np.unique(codes_flat, return_inverse=True)
    bits = max(4, int(math.ceil(math.log2(len(pal)))))
    return t_comp("block_states", t_list("palette", 10, [PAL_ENTRY[p] for p in pal]) + t_larr("data", pack(inv, bits)))


def biomes_tag(names16):
    # names16: 16 biome names for a 4x4 grid (z, x); same for all 4 y levels of the section
    pal = sorted(set(names16))
    if len(pal) == 1:
        return t_comp("biomes", t_list("palette", 8, [_s("minecraft:" + pal[0])]))
    ix = np.array([pal.index(b) for b in names16] * 4)
    bits = int(math.ceil(math.log2(len(pal))))
    return t_comp("biomes", t_list("palette", 8, [_s("minecraft:" + p) for p in pal]) + t_larr("data", pack(ix, bits)))


def heightmap(vals):  # 256 values, index z*16+x, value = top+1-MIN_Y
    return pack(np.asarray(vals, np.int64), 9)

# ----------------------------------------------------------------------------- data + noise
D = None
def load(path):
    global D, BK, KS, NPX, NPZ
    import json
    z = np.load(path)
    D = {k: z[k] for k in z.files}
    BK = json.load(open(os.path.join(os.path.dirname(path), "world_data_meta.json")))["biome_keys"]
    D["Sf"] = spline_filter(D["S"].astype(np.float64), order=3)
    from scipy.ndimage import distance_transform_edt
    D["dland"] = distance_transform_edt(~D["land"]).astype(np.float32)   # chunks from nearest land
    D["riverf"] = D["river"].astype(np.float32)
    NPZ, NPX = D["S"].shape
    KS = [STYLE.get(k, STYLE["skerry"]) for k in BK]

def tile_noise(seed, size, sigma):
    r = np.random.default_rng(seed).standard_normal((size, size)).astype(np.float32)
    r = gaussian_filter(r, sigma, mode="wrap"); return r / r.std()
N1 = tile_noise(1, 1024, 3); N2 = tile_noise(2, 640, 12); N3 = tile_noise(3, 768, 1.2); N4 = tile_noise(4, 896, 24)
def tn(tex, X, Z):
    s = tex.shape[0]; return tex[np.mod(Z, s), np.mod(X, s)]

# ----------------------------------------------------------------------------- one region
def build_region(args):
    rx, rz, outdir, trim = args
    x0, z0 = rx * 512, rz * 512
    X = np.arange(x0, x0 + 512)[None, :].repeat(512, 0)
    Z = np.arange(z0, z0 + 512)[:, None].repeat(512, 1)
    px = (X - WORLD_X0 + 0.5) / 16.0 - 0.5
    pz = (Z - WORLD_Z0 + 0.5) / 16.0 - 0.5
    if px.max() < -1 or pz.max() < -1 or px.min() > NPX or pz.min() > NPZ:
        return None
    pxc = np.clip(px, 0, NPX - 1); pzc = np.clip(pz, 0, NPZ - 1)
    S = map_coordinates(D["Sf"], [pzc, pxc], order=3, prefilter=False, mode="nearest")
    n1, n2, n3, n4 = tn(N1, X, Z), tn(N2, X, Z), tn(N3, X, Z), tn(N4, X, Z)
    # categorical maps sampled with jitter so borders are organic, not chunk squares
    jx = np.clip(np.rint(pxc + 0.55 * n4), 0, NPX - 1).astype(int)
    jz = np.clip(np.rint(pzc + 0.55 * tn(N4, X + 300, Z + 700)), 0, NPZ - 1).astype(int)
    bio = D["biome"][jz, jx]; cls = D["cls"][jz, jx]
    landpx = D["land"][jz, jx]; dsea = D["dsea"][jz, jx]; cal = D["caldera"][jz, jx]
    lakel = D["lake_level"][np.clip(np.rint(pzc), 0, NPZ - 1).astype(int), np.clip(np.rint(pxc), 0, NPX - 1).astype(int)]

    land = S >= 62.5
    hiland = np.clip((S - 90) / 60, 0, 1)
    detail = np.where(land, 1.3 * n2 + 2.0 * n4 + 0.25 * n1 + hiland * 3.0 * (np.abs(n2) - 0.8), 0.6 * n2 + 0.3 * n1)
    top = np.floor(S + detail).astype(np.int32)
    top = np.where(land, np.maximum(top, 63), np.minimum(top, 61))

    # rivers and lava drawn as lines between pixel centres
    p0x, p0z = int(np.floor(px.min())) - 2, int(np.floor(pz.min())) - 2
    p1x, p1z = int(np.ceil(px.max())) + 3, int(np.ceil(pz.max())) + 3
    riv = Image.new("L", (512, 512), 0); rd = ImageDraw.Draw(riv)
    lav = Image.new("L", (512, 512), 0); ldr = ImageDraw.Draw(lav)
    sx0, sz0 = max(p0x, 0), max(p0z, 0); sx1, sz1 = min(p1x, NPX), min(p1z, NPZ)
    def bpos(i, j): return ((j + 0.5) * 16 + WORLD_X0 - x0, (i + 0.5) * 16 + WORLD_Z0 - z0)
    rv = D["riverf"]
    for i, j in zip(*np.nonzero(rv[sz0:sz1, sx0:sx1] > 0)):
        i += sz0; j += sx0
        s = float(rv[i, j]); w = int(2 + 7 * s)
        a = bpos(i, j); b = bpos(i + int(D["rdy"][i, j]), j + int(D["rdx"][i, j]))
        rd.line([a, b], fill=int(80 + 175 * s), width=w)
    lv = D["lava"]
    for i, j in zip(*np.nonzero(lv[sz0:sz1, sx0:sx1])):
        i += sz0; j += sx0
        a = bpos(i, j); ldr.ellipse([a[0] - 3, a[1] - 3, a[0] + 3, a[1] + 3], fill=255)
        for di, dj in ((0, 1), (1, 0), (1, 1), (1, -1)):
            if 0 <= i + di < NPZ and 0 <= j + dj < NPX and lv[i + di, j + dj]:
                ldr.line([a, bpos(i + di, j + dj)], fill=255, width=4)
    riv = np.asarray(riv) > 0; lav = np.asarray(lav) > 0

    # ---- per-column specification
    top_c = np.zeros((512, 512), np.uint8); sub_c = np.zeros_like(top_c); stone_c = np.zeros_like(top_c)
    sub_d = np.zeros((512, 512), np.int32); snowy = np.zeros((512, 512), bool); band = np.zeros((512, 512), np.int8)
    for bi in np.unique(bio):
        m = bio == bi
        t, s_, sd, st, _, sn, style = KS[bi]
        top_c[m] = C[t]; sub_c[m] = C[s_]; sub_d[m] = sd; snowy[m] = sn
        if st.startswith("BANDS"):
            band[m] = list(BANDS).index(st) + 1; stone_c[m] = C["terracotta"]
        else:
            stone_c[m] = C[st]
        # style variations by noise
        if style == "nether":
            mm = m & (n3 > 0.6); top_c[mm] = C["netherrack"]
            mm = m & (n2 > 0.9); top_c[mm] = C["basalt"]
            mm = m & (n3 < -1.2); top_c[mm] = C["soul_soil"]
            mm = m & cal; top_c[mm] = np.where(n3[mm] > -0.3, C["crimson_nylium"], C["netherrack"]); stone_c[mm] = C["netherrack"]
        elif style == "volcanic":
            top_c[m & (n3 > 0.7)] = C["basalt"]; top_c[m & (n2 > 1.2)] = C["tuff"]; top_c[m & (n3 < -1.6)] = C["moss_block"]
        elif style == "kimberlite":
            top_c[m & (n3 > 0.5)] = C["coarse_dirt"]; top_c[m & (n2 < -0.8)] = C["cobblestone"]
        elif style == "fen":
            top_c[m & (n3 > 0.4)] = C["mud"]; top_c[m & (n2 > 1.0)] = C["moss_block"]
        elif style == "pale":
            top_c[m & (n3 > 0.3)] = C["pale_moss_block"]
        elif style == "jungle":
            top_c[m & (n3 > 0.8)] = C["podzol"]; top_c[m & (n3 < -1.0)] = C["coarse_dirt"]
        elif style == "sculk":
            top_c[m & (n3 > 0.7)] = C["moss_block"]; top_c[m & (n2 > 1.3)] = C["sculk"]
        elif style == "ophiolite":
            top_c[m & (n3 > 0.6)] = C["mossy_cobblestone"]; top_c[m & (n2 > 1.0)] = C["moss_block"]
        elif style == "crater":
            top_c[m & (n3 > 0.9)] = C["end_stone"]; top_c[m & (n2 > 0.8)] = C["gravel"]; top_c[m & (n3 < -1.3)] = C["obsidian"]
        elif style == "glacier":
            top_c[m & (n3 > 1.0)] = C["blue_ice"]; top_c[m & (n2 > 0.6)] = C["packed_ice"]
        elif style == "alpine":
            pass
        elif style == "mesa":
            pass

    # slope: steep land shows bare stone
    gz, gx = np.gradient(S)
    slope = np.hypot(gx, gz)
    steep = land & (slope + 0.25 * n3 > 1.15)
    rocky = np.isin(stone_c, [C["stone"], C["granite"], C["calcite"], C["tuff"], C["basalt"], C["blackstone"]])
    top_c[steep & rocky] = stone_c[steep & rocky]; sub_d[steep] = 1
    # alpine/high ground: stone then snow
    hi = land & (top > 150 + 6 * n2)
    top_c[hi & ~band.astype(bool)] = np.where(n3[hi & ~band.astype(bool)] > -0.3, C["stone"], C["gravel"])
    snowline = np.where(snowy, 95, 175)
    snowcap = land & (top > snowline + 5 * n2) & (top_c != C["lava"])
    # beaches
    beach = land & (top <= 65) & (dsea <= 2) & ~np.isin(bio, [BK.index(k) for k in ("glacier", "floes") if k in BK])
    volc = np.isin(bio, [BK.index(k) for k in ("kharadun", "pyre") if k in BK])
    top_c[beach & ~volc] = np.where(cls[beach & ~volc] <= 1, C["gravel"], C["sand"])
    sub_c[beach & ~volc] = C["sand"]
    top_c[beach & volc] = C["blackstone"]
    # sea floor
    sea = ~land
    floor = np.where(cls <= 1, C["gravel"], C["sand"])
    floor = np.where((top < 38) & (n3 > 0.2), C["gravel"], floor)
    floor = np.where((cls >= 2) & (top < 52) & (n2 > 1.1), C["clay"], floor)
    top_c[sea] = floor[sea]; sub_c[sea] = np.where(cls[sea] >= 3, C["sand"], C["gravel"]); sub_d[sea] = 3
    stone_c[sea & ~volc] = C["stone"]
    # water levels: sea, lakes, rivers
    wtop = np.where(sea, SEA, -999)
    lk = (lakel > -900) & land
    top = np.where(lk, np.minimum(top, lakel - 1), top)
    wtop = np.where(lk, lakel, wtop)
    top_c[lk] = np.where(n3[lk] > 0.5, C["clay"], C["gravel"]); sub_c[lk] = C["dirt"]
    rmask = riv & land & ~lk
    rdepth = 2 + (np.asarray(Image.fromarray(np.uint8(rmask) * 255).filter(ImageFilter.MinFilter(3))) > 0)
    top = np.where(rmask, top - rdepth, top)
    wtop = np.where(rmask, top + rdepth - 1, wtop)
    top_c[rmask] = np.where(n3[rmask] > 0, C["gravel"], C["sand"])
    # lava channels and caldera lake
    lm = lav & land
    top_c[lm] = C["lava"]; sub_c[lm] = C["magma_block"]
    snowcap &= ~lm & (wtop < top)
    sea_ice = sea & (cls == 0) & (n4 + 0.4 * n2 > -0.3)
    dsl = np.rint(4 + 3 * n1).astype(np.int32)  # deepslate boundary around Y 0..8

    # ---- fill sections and encode chunks
    chunks = {}
    sections_bytes = [[[] for _ in range(32)] for _ in range(32)]
    hm_mb = np.maximum(top, np.where(wtop > -900, wtop, -999))
    for sy in range(SECTIONS):
        Y = (MIN_Y + sy * 16 + np.arange(16))[:, None, None]
        if Y.min() > hm_mb.max() + 1 and Y.min() > SEA:
            codes = None
        else:
            T = top[None]
            codes = np.zeros((16, 512, 512), np.uint8)
            solid = Y <= T
            deep = Y <= (T - sub_d[None])
            codes = np.where(solid, sub_c[None], codes)
            st = np.broadcast_to(stone_c[None], codes.shape)
            if band.any():
                bidx = (Y + np.rint(2 * n2[None]).astype(int)) // 3
                for k, name in enumerate(BANDS):
                    pal = np.array([C[b] for b in BANDS[name]], np.uint8)
                    bc = pal[np.mod(bidx, len(pal))]
                    st = np.where(band[None] == k + 1, bc, st)
            codes = np.where(deep, st, codes)
            codes = np.where(deep & (Y < dsl[None]), C["deepslate"], codes)
            codes = np.where((Y == T) & solid, top_c[None], codes)
            codes = np.where(snowcap[None] & (Y == T), C["snow_block"], codes)
            water = (~solid) & (Y <= wtop[None])
            codes = np.where(water, C["water"], codes)
            codes = np.where(water & (Y == SEA) & sea_ice[None], C["ice"], codes)
            snowl = snowy[None] & (Y == T + 1) & (wtop[None] < Y) & ~lm[None]
            codes = np.where(snowl, C["snow"], codes)
            if Y.min() <= -60:
                rnd = np.random.default_rng(abs((rx + 100) * 7919 + (rz + 100) * 104729 + sy)).random(codes.shape)
                bed = (Y == -64) | ((Y == -63) & (rnd < 0.6)) | ((Y == -62) & (rnd < 0.3)) | ((Y == -61) & (rnd < 0.1))
                codes = np.where(bed, C["bedrock"], codes)
            codes = codes.astype(np.uint8)
        for cz in range(32):
            for cx in range(32):
                if codes is None:
                    bs = t_comp("block_states", t_list("palette", 10, [PAL_ENTRY[0]]))
                else:
                    bs = block_states(codes[:, cz * 16:cz * 16 + 16, cx * 16:cx * 16 + 16].reshape(-1))
                sections_bytes[cz][cx].append((sy - 4, bs))

    # biomes per 4x4 column cell (whole column uses one biome)
    bnames = np.empty((128, 128), dtype=object)
    cb = bio[2::4, 2::4]; cc = cls[2::4, 2::4]; ct = top[2::4, 2::4]; cl = land[2::4, 2::4]; ccal = cal[2::4, 2::4]
    for i in range(128):
        for j in range(128):
            if cl[i, j]:
                k = BK[cb[i, j]]; nm = KS[cb[i, j]][4]
                if ct[i, j] > 160 and k in ("stormcrown", "snowpine", "shiverfjord", "beryl"):
                    nm = "frozen_peaks" if k != "stormcrown" else "jagged_peaks"
                if ccal[i, j]:
                    nm = "crimson_forest"
                bnames[i, j] = nm
            else:
                a, b = OCEAN[int(cc[i, j])]
                bnames[i, j] = b if ct[i, j] < 38 else a

    t_now = int(time.time())
    out = {}
    for cz in range(32):
        for cx in range(32):
            gx0, gz0 = (x0 >> 4) + cx, (z0 >> 4) + cz
            if trim > 0:
                pi, pj = gz0 - (WORLD_Z0 >> 4), gx0 - (WORLD_X0 >> 4)
                if 0 <= pi < NPZ and 0 <= pj < NPX and D["dland"][pi, pj] > trim:
                    continue
            bl = [bnames[cz * 4 + a, cx * 4 + b] for a in range(4) for b in range(4)]
            btag = biomes_tag(bl)
            secs = []
            for (y, bs) in sections_bytes[cz][cx]:
                secs.append(t_byte("Y", y) + bs + btag + b"\x00")
            tt = top[cz * 16:cz * 16 + 16, cx * 16:cx * 16 + 16]
            ww = wtop[cz * 16:cz * 16 + 16, cx * 16:cx * 16 + 16]
            sn = snowcap[cz * 16:cz * 16 + 16, cx * 16:cx * 16 + 16]
            sl = (snowy & ~lm & (wtop < top))[cz * 16:cz * 16 + 16, cx * 16:cx * 16 + 16]
            mb = (np.maximum(tt, ww) + 1 - MIN_Y).reshape(-1)
            ws = (np.maximum(np.where(sl, tt + 1, tt), ww) + 1 - MIN_Y).reshape(-1)
            of = (tt + 1 - MIN_Y).reshape(-1)
            hms = t_comp("Heightmaps", t_larr("MOTION_BLOCKING", heightmap(mb)) + t_larr("MOTION_BLOCKING_NO_LEAVES", heightmap(mb))
                         + t_larr("OCEAN_FLOOR", heightmap(of)) + t_larr("WORLD_SURFACE", heightmap(ws)))
            body = (t_int("DataVersion", DATA_VERSION) + t_int("xPos", gx0) + t_int("yPos", -4) + t_int("zPos", gz0)
                    + t_str("Status", "minecraft:full") + t_long("LastUpdate", 0) + t_long("InhabitedTime", 0)
                    + t_byte("isLightOn", 0)
                    + t_list("sections", 10, secs) + t_list("block_entities", 10, []) + hms
                    + t_list("fluid_ticks", 10, []) + t_list("block_ticks", 10, [])
                    + t_list("PostProcessing", 9, [b"\x00" + struct.pack(">i", 0)] * 24)
                    + t_comp("structures", t_comp("References", b"") + t_comp("starts", b"")))
            nbt = b"\x0a" + _s("") + body + b"\x00"
            out[cz * 32 + cx] = zlib.compress(nbt, 4)

    # region file
    if not out:
        return None
    path = os.path.join(outdir, f"r.{rx}.{rz}.mca")
    header = bytearray(8192); data = bytearray(); sector = 2
    for i in range(1024):
        if i not in out:
            continue
        blob = struct.pack(">ib", len(out[i]) + 1, 2) + out[i]
        n = (len(blob) + 4095) // 4096
        blob += b"\x00" * (n * 4096 - len(blob))
        struct.pack_into(">I", header, i * 4, (sector << 8) | n)
        struct.pack_into(">I", header, 4096 + i * 4, t_now)
        data += blob; sector += n
    with open(path, "wb") as f:
        f.write(header); f.write(data)
    return path


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--data", default=os.path.join(os.path.dirname(os.path.abspath(__file__)), "world_data.npz"))
    ap.add_argument("--out", required=True)
    ap.add_argument("--area", nargs=4, type=int, metavar=("X1", "Z1", "X2", "Z2"))
    ap.add_argument("--workers", type=int, default=max(1, (os.cpu_count() or 2) - 1))
    ap.add_argument("--trim-ocean", type=float, default=0, metavar="CHUNKS",
                    help="skip ocean chunks farther than this many chunks from land (the flat ocean filler covers them)")
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    load(a.data)
    x1, z1, x2, z2 = a.area if a.area else (WORLD_X0, WORLD_Z0, WORLD_X0 + NPX * 16 - 1, WORLD_Z0 + NPZ * 16 - 1)
    jobs = [(rx, rz, a.out, a.trim_ocean) for rz in range(z1 >> 9, (z2 >> 9) + 1) for rx in range(x1 >> 9, (x2 >> 9) + 1)]
    print(f"{len(jobs)} regions -> {a.out}  ({a.workers} workers)", flush=True)
    t0 = time.time(); done = 0
    with Pool(a.workers, initializer=load, initargs=(a.data,)) as pool:
        for p in pool.imap_unordered(build_region, jobs):
            done += 1
            if done % 4 == 0 or done == len(jobs):
                el = time.time() - t0
                print(f"  {done}/{len(jobs)} regions  {el/60:.1f} min elapsed, ~{el/done*(len(jobs)-done)/60:.1f} min left", flush=True)
    print("done")


if __name__ == "__main__":
    main()
