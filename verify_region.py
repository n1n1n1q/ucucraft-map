"""Independent check of generated .mca files using nbtlib: structure, palettes, packed data, heightmaps.
Also renders a top-down image of the region(s) from the decoded blocks."""
import sys, struct, zlib, io, glob, math, os
import numpy as np, nbtlib
from PIL import Image

COL = {"grass_block": (110, 160, 70), "dirt": (130, 95, 65), "sand": (220, 205, 150), "sandstone": (210, 195, 140),
       "gravel": (130, 125, 120), "clay": (160, 165, 175), "water": (50, 90, 190), "ice": (160, 190, 240),
       "packed_ice": (140, 175, 230), "blue_ice": (110, 160, 230), "snow_block": (245, 250, 250), "snow": (245, 250, 250),
       "stone": (125, 125, 125), "red_sand": (190, 105, 40), "terracotta": (150, 90, 65), "orange_terracotta": (160, 85, 40),
       "red_terracotta": (140, 60, 45), "yellow_terracotta": (185, 130, 35), "white_terracotta": (210, 180, 160),
       "brown_terracotta": (75, 50, 35), "light_gray_terracotta": (135, 105, 95), "gray_terracotta": (60, 45, 40),
       "calcite": (225, 225, 220), "diorite": (190, 190, 190), "granite": (150, 105, 85), "tuff": (110, 110, 100),
       "basalt": (80, 80, 85), "smooth_basalt": (70, 70, 75), "blackstone": (40, 35, 40), "netherrack": (110, 50, 50),
       "crimson_nylium": (140, 30, 30), "soul_soil": (75, 60, 50), "magma_block": (150, 60, 20), "lava": (230, 100, 20),
       "mycelium": (120, 100, 115), "mud": (60, 55, 60), "podzol": (95, 70, 30), "coarse_dirt": (115, 85, 60),
       "moss_block": (90, 115, 45), "pale_moss_block": (200, 205, 195), "mossy_cobblestone": (100, 115, 90),
       "cobblestone": (110, 110, 110), "end_stone": (220, 220, 160), "obsidian": (20, 15, 30), "sculk": (15, 50, 60),
       "deepslate": (70, 70, 72), "bedrock": (40, 40, 40)}


def chunks(path):
    with open(path, "rb") as f:
        buf = f.read()
    for i in range(1024):
        loc = struct.unpack_from(">I", buf, i * 4)[0]
        off, cnt = loc >> 8, loc & 0xFF
        if off == 0:
            continue
        ln, ct = struct.unpack_from(">ib", buf, off * 4096)
        assert ct == 2, "compression"
        assert ln + 4 <= cnt * 4096, "sector count too small"
        raw = zlib.decompress(buf[off * 4096 + 5: off * 4096 + 4 + ln])
        yield i, nbtlib.File.parse(io.BytesIO(raw))


def unpack(longs, bits, n):
    vals = np.array([int(v) & 0xFFFFFFFFFFFFFFFF for v in longs], dtype=np.uint64)
    per = 64 // bits
    out = np.zeros(len(vals) * per, np.int64)
    mask = np.uint64((1 << bits) - 1)
    for k in range(per):
        out[k::per] = ((vals >> np.uint64(k * bits)) & mask).astype(np.int64)
    return out[:n]


def check(path, render=None):
    img = np.zeros((512, 512, 3), np.uint8)
    hgt = np.zeros((512, 512), np.int32)
    rx, rz = map(int, os.path.basename(path).split(".")[1:3])
    n = 0
    for i, c in chunks(path):
        n += 1
        assert int(c["DataVersion"]) > 0 and str(c["Status"]) == "minecraft:full"
        cx, cz = int(c["xPos"]), int(c["zPos"])
        assert cx == rx * 32 + i % 32 and cz == rz * 32 + i // 32, "chunk position mismatch"
        secs = c["sections"]
        assert len(secs) == 24
        blocks = np.zeros((384, 16, 16), object)
        for s in secs:
            y = int(s["Y"]); bs = s["block_states"]; pal = [str(p["Name"]).split(":")[1] for p in bs["palette"]]
            if "data" in bs:
                bits = max(4, math.ceil(math.log2(len(pal))))
                assert len(bs["data"]) == math.ceil(4096 / (64 // bits)), "data length"
                idx = unpack(bs["data"], bits, 4096)
                assert idx.max() < len(pal)
                arr = np.array(pal, object)[idx].reshape(16, 16, 16)
            else:
                assert len(pal) == 1
                arr = np.full((16, 16, 16), pal[0], object)
            bio = s["biomes"]; bp = list(bio["palette"])
            if "data" in bio:
                bb = unpack(bio["data"], math.ceil(math.log2(len(bp))), 64); assert bb.max() < len(bp)
            blocks[(y + 4) * 16:(y + 5) * 16] = arr
        hm = unpack(c["Heightmaps"]["WORLD_SURFACE"], 9, 256).reshape(16, 16)
        # top non-air per column, compare with heightmap
        nonair = blocks != "air"
        topi = 383 - np.argmax(nonair[::-1], axis=0)
        assert np.all(topi + 1 == hm), f"heightmap mismatch in chunk {cx},{cz}"
        lx, lz = (i % 32) * 16, (i // 32) * 16
        hgt[lz:lz+16, lx:lx+16] = topi - 64
        for z in range(16):
            for x in range(16):
                b = blocks[topi[z, x], z, x]
                col = np.array(COL.get(b, (255, 0, 255)), float)
                shade = 0.75 + 0.25 * min(1, max(0, (topi[z, x] - 60) / 120))
                img[lz + z, lx + x] = np.clip(col * shade, 0, 255)
    return n, img, hgt


if __name__ == "__main__":
    files = sorted(glob.glob(os.path.join(sys.argv[1], "*.mca")))
    for f in files[:int(sys.argv[2]) if len(sys.argv) > 2 else 1]:
        n, img, _ = check(f)
        Image.fromarray(img).save(f + ".png")
        print(f, "chunks ok:", n)
