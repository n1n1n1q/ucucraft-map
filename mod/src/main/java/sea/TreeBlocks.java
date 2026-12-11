package sea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.Heightmap;
import sea.trees.TreeVoxels;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Turns the tree generator's block strings into block states and writes trees into the world. */
final class TreeBlocks {
    private TreeBlocks() {}

    private static final Map<String, BlockState> STATES = new ConcurrentHashMap<>();
    /** Releases without a block get a stand-in (26.3 has no poplar). */
    private static final Map<String, String> FALLBACK = Map.of(
        "poplar_wood", "birch_wood", "poplar_log", "birch_log",
        "orange_poplar_leaves", "birch_leaves", "red_poplar_leaves", "birch_leaves", "yellow_poplar_leaves", "birch_leaves",
        "creaking_heart", "pale_oak_log", "leaf_litter", "air", "pale_hanging_moss", "air");

    /** "oak_log[axis=x]" to a state; unknown properties are ignored. */
    static BlockState state(String spec) {
        return STATES.computeIfAbsent(spec, TreeBlocks::parse);
    }

    private static BlockState parse(String spec) {
        int open = spec.indexOf('[');
        String id = open < 0 ? spec : spec.substring(0, open);
        Identifier key = Identifier.parse("minecraft:" + id);
        while (!BuiltInRegistries.BLOCK.containsKey(key)) {
            String alt = FALLBACK.get(id);
            if (alt == null) return Blocks.AIR.defaultBlockState();
            id = alt;
            key = Identifier.parse("minecraft:" + id);
        }
        BlockState state = BuiltInRegistries.BLOCK.getValue(key).defaultBlockState();
        if (open >= 0) for (String kv : spec.substring(open + 1, spec.length() - 1).split(",")) {
            int eq = kv.indexOf('=');
            Property<?> p = state.getBlock().getStateDefinition().getProperty(kv.substring(0, eq).trim());
            if (p != null) state = set(state, p, kv.substring(eq + 1).trim());
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState set(BlockState s, Property<T> p, String v) {
        return p.getValue(v).map(x -> s.setValue(p, x)).orElse(s);
    }

    static BlockState with(BlockState s, String name, String value) {
        Property<?> p = s.getBlock().getStateDefinition().getProperty(name);
        return p == null ? s : set(s, p, value);
    }

    /** What a tree block may overwrite. */
    static boolean replaceable(BlockState existing, boolean wood, boolean underground) {
        if (existing.isAir() || existing.is(BlockTags.REPLACEABLE_BY_TREES) || existing.is(BlockTags.LEAVES)) return true;
        if (existing.is(Blocks.SNOW) || existing.is(Blocks.VINE)) return true;
        if (!wood) return false;
        if (existing.is(Blocks.WATER) || existing.is(BlockTags.LOGS)) return true;
        return underground && (earthy(existing) || existing.is(BlockTags.SAND) || existing.is(Blocks.GRAVEL)
            || existing.is(Blocks.CLAY) || existing.is(Blocks.MUD) || existing.is(BlockTags.SNOW));
    }

    /**
     * Leaves with the distance the game expects, so placed leaves neither decay nor
     * wait for a block update; anything farther than six from wood stays persistent.
     */
    static Map<Long, String> withLeafDistances(TreeVoxels t) {
        Map<Long, Integer> dist = new HashMap<>();
        ArrayDeque<Long> queue = new ArrayDeque<>();
        for (var e : t.blocks.entrySet()) {   // only logs keep leaves alive (not roots or mushroom stems)
            String b = e.getValue();
            String id = b.contains("[") ? b.substring(0, b.indexOf('[')) : b;
            if (id.endsWith("_log") || id.endsWith("_wood") || id.equals("creaking_heart")) { dist.put(e.getKey(), 0); queue.add(e.getKey()); }
        }
        int[][] n = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        while (!queue.isEmpty()) {
            long k = queue.poll();
            int d = dist.get(k);
            if (d >= 7) continue;
            int x = TreeVoxels.kx(k), y = TreeVoxels.ky(k), z = TreeVoxels.kz(k);
            for (int[] o : n) {
                long nk = TreeVoxels.key(x + o[0], y + o[1], z + o[2]);
                String b = t.blocks.get(nk);
                if (b == null || !b.contains("leaves") || dist.containsKey(nk)) continue;
                dist.put(nk, d + 1);
                queue.add(nk);
            }
        }
        Map<Long, String> out = new HashMap<>(t.blocks);
        for (var e : out.entrySet()) {
            String b = e.getValue();
            if (!b.contains("leaves") || b.contains("persistent=true")) continue;
            Integer d = dist.get(e.getKey());
            String base = b.contains("[") ? b.substring(0, b.indexOf('[')) : b;
            e.setValue(d == null || d > 6 ? base + "[persistent=true]" : base + "[distance=" + d + "]");
        }
        return out;
    }

    /** A random-looking ground cover state: litter segments, petals or a moss carpet. */
    static BlockState cover(String kind, RandomSource random) {
        BlockState s = state(kind);
        if (s.isAir()) return s;
        String[] facing = {"north", "east", "south", "west"};
        s = with(s, "facing", facing[random.nextInt(4)]);
        s = with(s, "segment_amount", String.valueOf(1 + random.nextInt(4)));
        s = with(s, "flower_amount", String.valueOf(1 + random.nextInt(4)));
        return s;
    }

    /** Places ground cover on the surface at (x,z) if there is open soil there. */
    static void placeCover(WorldGenLevel level, int x, int z, String kind, RandomSource random) {
        int y = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
        BlockPos pos = new BlockPos(x, y, z);
        BlockState below = level.getBlockState(pos.below());
        if (!level.getBlockState(pos).isAir()) return;
        if (!(earthy(below) || below.is(Blocks.MUD) || below.is(Blocks.MOSS_BLOCK))) return;
        BlockState c = cover(kind, random);
        if (!c.isAir()) level.setBlock(pos, c, 2);
    }

    /** Dirt in the broad sense. In 26.x the dirt tag holds only dirt, coarse and rooted dirt. */
    static boolean earthy(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM);
    }
    static boolean isSoil(BlockState s, boolean wet) {
        return earthy(s) || s.is(Blocks.MUD) || s.is(Blocks.MUDDY_MANGROVE_ROOTS) || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.PALE_MOSS_BLOCK)
            || s.is(Blocks.SNOW_BLOCK)
            || (wet && (s.is(Blocks.CLAY) || s.is(BlockTags.SAND) || s.is(Blocks.GRAVEL)));
    }

    static Block block(String id) { return state(id).getBlock(); }
}
