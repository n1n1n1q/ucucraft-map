package sea;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.feature.Feature;
import sea.trees.GiantTrees;
import sea.trees.TreeGroups;
import sea.trees.TreeVoxels;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Giant trees, too large for one chunk's decoration: they are placed in slices. Giants
 * stand on a grid of 32-block cells, at most one per cell, chosen from the seed and the
 * map's biome there. Every chunk builds, from a cached copy of each giant whose reach
 * covers it, only the blocks inside itself, so a giant grows whole across its chunks no
 * matter which is decorated first. The feature runs once per chunk in every overworld
 * biome, before the ordinary trees, which then grow around the giants.
 */
public record GiantTreeFeature() implements Feature {
    public static final MapCodec<GiantTreeFeature> CODEC = MapCodec.unit(GiantTreeFeature::new);
    @Override public MapCodec<? extends Feature> codec() { return CODEC; }

    static final int CELL = 32, JITTER = 8, REACH = 56;

    /**
     * A giant's anchor and its blocks, bucketed by chunk. Each block is one int:
     * x and z within the chunk (4 bits each), height above the anchor + 2048 (12 bits),
     * palette index (12 bits).
     */
    record Giant(int x, int y, int z, Map<Long, int[]> byChunk, List<String> palette, Map<Long, String> cover) {}
    private static final Giant NONE = new Giant(0, 0, 0, Map.of(), List.of(), Map.of());
    /** Which cells hold a giant (cheap to keep many of), and the few giants built lately. */
    private static final Map<Long, Boolean> DECIDED = new ConcurrentHashMap<>();
    private static final Map<Long, Giant> BUILT = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>(64, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Long, Giant> e) { return size() > 48; }
    });

    @Override public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        if (!(generator.getBiomeSource() instanceof MapBiomes map)) return false;
        if (!(level instanceof WorldGenRegion region)) return false;
        int x0 = origin.getX() & ~15, z0 = origin.getZ() & ~15;
        long seed = level.getSeed();
        boolean placed = false;
        for (int gx = Math.floorDiv(x0 - REACH, CELL); gx <= Math.floorDiv(x0 + 15 + REACH, CELL); gx++)
            for (int gz = Math.floorDiv(z0 - REACH, CELL); gz <= Math.floorDiv(z0 + 15 + REACH, CELL); gz++) {
                Giant g = giant(region, generator, map, seed, gx, gz);
                if (g == NONE) continue;
                int[] slice = g.byChunk.get(chunkKey(x0 >> 4, z0 >> 4));
                if (slice == null) continue;
                placed |= build(level, g, slice, x0, z0, random);
            }
        return placed;
    }

    static long chunkKey(int cx, int cz) { return ((long) cx << 32) | (cz & 0xFFFFFFFFL); }

    static long hash(long seed, int gx, int gz, int salt) {
        long h = seed ^ gx * 0x9E3779B97F4A7C15L ^ gz * 0xC2B2AE3D27D4EB4FL ^ salt * 0x165667B19E3779F9L;
        h ^= h >>> 31; h *= 0x7FB5D329728EA185L; h ^= h >>> 27; h *= 0x81DADEF4BC2DD44DL; h ^= h >>> 33;
        return h;
    }
    static double unit(long h) { return (h >>> 11) * 0x1.0p-53; }

    /** The giant of a grid cell, or NONE; computed once per cell and cached. */
    static Giant giant(WorldGenRegion region, ChunkGenerator generator, MapBiomes map, long seed, int gx, int gz) {
        long key = chunkKey(gx, gz) ^ seed * 31 ^ (map.divisor() * 2L + (map.mega() ? 1 : 0)) * 0x9e3779b97f4a7c15L;
        if (Boolean.FALSE.equals(DECIDED.get(key))) return NONE;
        Giant cached = BUILT.get(key);
        if (cached != null) return cached;
        Giant g = compute(region, generator, map, seed, gx, gz);
        if (DECIDED.size() > 200_000) DECIDED.clear();
        DECIDED.put(key, g != NONE);
        if (g != NONE) BUILT.put(key, g);
        return g;
    }

    static Giant compute(WorldGenRegion region, ChunkGenerator generator, MapBiomes map, long seed, int gx, int gz) {
        int x = gx * CELL + CELL / 2 + (int) ((unit(hash(seed, gx, gz, 1)) * 2 - 1) * JITTER);
        int z = gz * CELL + CELL / 2 + (int) ((unit(hash(seed, gx, gz, 2)) * 2 - 1) * JITTER);
        String biome = map.landBiomeAt(x, z);
        if (biome == null) return NONE;
        TreeGroups.Group group = TreeGroups.of(biome);
        if (group == null || group.giants() <= 0) return NONE;
        double chance = Math.min(1, group.giants() * (CELL / 16.0) * (CELL / 16.0));
        if (unit(hash(seed, gx, gz, 3)) >= chance) return NONE;
        if (!roomy(map, group.id(), x, z, 72, 160, 2)) return NONE;   // giants only in a wide stand of their biome
        RandomState rs = region.getLevel().getChunkSource().randomState();
        int top = generator.getFirstOccupiedHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, region, rs);
        int floor = generator.getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, region, rs);
        if (top - floor > (group.wet() ? 3 : 0)) return NONE;          // in water
        int lo = floor, hi = floor;
        for (int[] o : new int[][]{{6, 0}, {-6, 0}, {0, 6}, {0, -6}}) {
            int h = generator.getFirstOccupiedHeight(x + o[0], z + o[1], Heightmap.Types.OCEAN_FLOOR_WG, region, rs);
            lo = Math.min(lo, h); hi = Math.max(hi, h);
        }
        if (hi - lo > 6) return NONE;                                    // on a cliff or a steep slope
        int variant = (int) (unit(hash(seed, gx, gz, 4)) * 3);
        TreeVoxels t = GiantTrees.grow(group.id(), variant, hash(seed, gx, gz, 5), false);
        int y = floor + 1;
        Map<Long, it.unimi.dsi.fastutil.ints.IntArrayList> lists = new HashMap<>();
        List<String> palette = new ArrayList<>();
        Map<String, Integer> index = new HashMap<>();
        for (var e : t.blocks.entrySet()) {
            String spec = e.getValue();
            if (spec.startsWith("snow")) continue;
            int bx = x + TreeVoxels.kx(e.getKey()), dy = TreeVoxels.ky(e.getKey()), bz = z + TreeVoxels.kz(e.getKey());
            int p = index.computeIfAbsent(spec, s -> { palette.add(s); return palette.size() - 1; });
            lists.computeIfAbsent(chunkKey(bx >> 4, bz >> 4), k -> new it.unimi.dsi.fastutil.ints.IntArrayList())
                .add((bx & 15) | (bz & 15) << 4 | (dy + 2048) << 8 | p << 20);
        }
        Map<Long, String> cover = new HashMap<>();
        for (var e : t.ground.entrySet()) {
            int bx = x + TreeVoxels.kx(e.getKey()), bz = z + TreeVoxels.kz(e.getKey());
            cover.put(((long) bx << 32) | (bz & 0xFFFFFFFFL), e.getValue());
            lists.computeIfAbsent(chunkKey(bx >> 4, bz >> 4), k -> new it.unimi.dsi.fastutil.ints.IntArrayList());
        }
        Map<Long, int[]> byChunk = new HashMap<>();
        lists.forEach((k, v) -> byChunk.put(k, v.toIntArray()));
        return new Giant(x, y, z, byChunk, palette, cover);
    }

    /**
     * Whether the biome group around (x,z) is large: rings of 12 samples at radii r1 and r2,
     * all on forest-capable land and at most {@code misses} of them in another group.
     */
    static boolean roomy(MapBiomes map, String group, int x, int z, int r1, int r2, int misses) {
        if (!forestGround(map,x,z)) return false;
        int bad = 0;
        for (int ring = 0; ring < 2; ring++) {
            int r = ring == 0 ? r1 : r2;
            for (int i = 0; i < 12; i++) {
                double a = (i + ring * .5) * Math.PI / 6;
                int px = x + (int) Math.round(Math.cos(a) * r), pz = z + (int) Math.round(Math.sin(a) * r);
                String b = map.landBiomeAt(px,pz);
                if (b == null || !forestGround(map,px,pz)) return false;
                TreeGroups.Group g = TreeGroups.of(b);
                if ((g == null || !g.id().equals(group)) && ++bad > misses) return false;
            }
        }
        return true;
    }

    private static boolean forestGround(MapBiomes map, int x, int z) {
        int d = map.divisor();
        int r = TerrainMap.biome(MapLayout.mapX(x,z,d),MapLayout.mapZ(x,z,d));
        return !MapClimate.hard(r) && r != 17 && r != 24 && r != 31 && r != 22;
    }

    static boolean build(WorldGenLevel level, Giant g, int[] slice, int x0, int z0, RandomSource random) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int packed : slice) {
            int dy = ((packed >>> 8) & 0xFFF) - 2048;
            long[] b = {x0 + (packed & 15), g.y + dy, z0 + ((packed >>> 4) & 15), packed >>> 20, dy};
            String spec = g.palette.get((int) b[3]);
            pos.set((int) b[0], (int) b[1], (int) b[2]);
            BlockState existing = level.getBlockState(pos);
            boolean wood = TreeVoxels.rank(spec) == 3;
            if (!TreeBlocks.replaceable(existing, wood, b[4] < 0)) continue;
            BlockState s = TreeBlocks.state(spec);
            if (s.isAir()) continue;
            level.setBlock(pos, s, 2);
            // A trunk or root foot reaches down to the ground where the ground dips.
            if (wood && b[4] <= 0) {
                BlockState column = TreeBlocks.state(spec.replaceAll("axis=[xz]", "axis=y"));
                for (int y = (int) b[1] - 1; y > b[1] - 10; y--) {
                    pos.set((int) b[0], y, (int) b[2]);
                    BlockState under = level.getBlockState(pos);
                    if (!(under.isAir() || under.is(Blocks.WATER) || under.is(net.minecraft.tags.BlockTags.REPLACEABLE_BY_TREES))) break;
                    level.setBlock(pos, column, 2);
                }
            }
        }
        for (var e : g.cover.entrySet()) {
            int x = (int) (e.getKey() >> 32), z = (int) (long) e.getKey().intValue();
            if (x >> 4 != x0 >> 4 || z >> 4 != z0 >> 4) continue;
            TreeBlocks.placeCover(level, x, z, e.getValue(), random);
        }
        return slice.length > 0;
    }

    static void register() {
        net.minecraft.core.Registry.register(BuiltInRegistries.FEATURE_TYPE, Identifier.parse("sundered_sea:giant_trees"), CODEC);
    }
}
