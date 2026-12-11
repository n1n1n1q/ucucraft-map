package sea;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import sea.trees.TreeGroups;
import sea.trees.TreeSpecies;
import sea.trees.TreeVoxels;

import java.util.Map;

/**
 * Regular and big trees. It stands in for the vanilla tree features of the wooded biomes
 * (their placed features keep vanilla's counts and filters and point here), picks the
 * biome's group, a size and a variant, and grows the tree at the given spot.
 */
public record TreeFeature() implements Feature {
    public static final MapCodec<TreeFeature> CODEC = MapCodec.unit(TreeFeature::new);
    @Override public MapCodec<? extends Feature> codec() { return CODEC; }

    @Override public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        // Quart coordinates; tools/build_mod.py renames this call for 26.3 (getNoiseBiome).
        // The map's surface biome where there is one (never a cave biome below the trees);
        // over water, for swamp and mangrove trees, the chunk's biome a little above the spot.
        String id = generator.getBiomeSource() instanceof MapBiomes map ? map.landBiomeAt(origin.getX(), origin.getZ()) : null;
        if (id == null) {
            var biome = level.getChunk(origin).getBiome(origin.getX() >> 2, (origin.getY() >> 2) + 2, origin.getZ() >> 2).unwrapKey();
            if (biome.isEmpty()) return false;
            id = biome.get().identifier().getPath();
        }
        TreeGroups.Group group = TreeGroups.of(id);
        if (group == null) return false;
        BlockState ground = level.getBlockState(origin.below());
        BlockState here = level.getBlockState(origin);
        boolean inWater = here.is(Blocks.WATER);
        if (inWater && !group.wet()) return false;
        if (!TreeBlocks.isSoil(ground, group.wet())) return false;

        TreeSpecies.Species species = group.mix() != null && random.nextDouble() < group.mixShare() ? group.mix() : group.species();
        int tier = random.nextDouble() < group.big() ? 1 : 0;
        // Big trees need a proper stand of their biome, not a sliver of it.
        if (tier == 1 && generator.getBiomeSource() instanceof MapBiomes map
                && !GiantTreeFeature.roomy(map, group.id(), origin.getX(), origin.getZ(), 24, 48, 3)) tier = 0;
        int variant = random.nextInt(3);
        TreeVoxels t = TreeSpecies.grow(species, tier, variant, random.nextLong(), false);
        if (!roomForTrunk(level, origin, t)) return false;
        if (group.id().equals("pale") && random.nextInt(8) == 0) heart(t);
        write(level, origin, t, random);
        return true;
    }

    /** The trunk's first blocks must be free, and no other trunk may stand right beside it. */
    static boolean roomForTrunk(WorldGenLevel level, BlockPos origin, TreeVoxels t) {
        for (int y = 0; y <= 5; y++) {
            String b = t.get(0, y, 0);
            if (b == null || TreeVoxels.rank(b) != 3) continue;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                BlockState s = level.getBlockState(origin.offset(dx, y, dz));
                if (s.is(BlockTags.LOGS) || (dx == 0 && dz == 0 && !s.isAir() && !s.is(BlockTags.REPLACEABLE_BY_TREES)
                        && !s.is(Blocks.WATER) && !s.is(BlockTags.LEAVES))) return false;
            }
        }
        return true;
    }

    /** A creaking heart in a pale oak trunk, as vanilla's pale gardens have. */
    static void heart(TreeVoxels t) {
        for (int y = 3; y >= 1; y--) {
            String b = t.get(0, y, 0);
            if (b != null && b.startsWith("pale_oak_log") && t.get(0, y + 1, 0) != null && t.get(0, y - 1, 0) != null) {
                t.blocks.put(TreeVoxels.key(0, y, 0), "creaking_heart[axis=y,natural=true,creaking_heart_state=dormant]");
                return;
            }
        }
    }

    /**
     * Writes a tree with its trunk base at origin, keeping inside the chunks this feature may
     * touch (the one being decorated and its neighbours).
     */
    static void write(WorldGenLevel level, BlockPos origin, TreeVoxels t, RandomSource random) {
        int cx = origin.getX() >> 4, cz = origin.getZ() >> 4;
        int minX = (cx - 1) << 4, maxX = ((cx + 1) << 4) + 15, minZ = (cz - 1) << 4, maxZ = ((cz + 1) << 4) + 15;
        Map<Long, String> blocks = TreeBlocks.withLeafDistances(t);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (var e : blocks.entrySet()) {
            String spec = e.getValue();
            if (spec.startsWith("snow")) continue;
            int x = origin.getX() + TreeVoxels.kx(e.getKey()), y = origin.getY() + TreeVoxels.ky(e.getKey()), z = origin.getZ() + TreeVoxels.kz(e.getKey());
            if (x < minX || x > maxX || z < minZ || z > maxZ) continue;
            pos.set(x, y, z);
            BlockState existing = level.getBlockState(pos);
            boolean wood = TreeVoxels.rank(spec) == 3;
            if (!TreeBlocks.replaceable(existing, wood, TreeVoxels.ky(e.getKey()) < 0)) continue;
            BlockState s = TreeBlocks.state(spec);
            if (s.isAir()) continue;
            if (existing.is(Blocks.WATER) && s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED))
                s = s.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true);
            level.setBlock(pos, s, 2);
        }
        // Ground under the trunk stays connected where the ground dips.
        for (var e : t.blocks.entrySet()) {
            if (TreeVoxels.ky(e.getKey()) != 0 || TreeVoxels.rank(e.getValue()) != 3) continue;
            int x = origin.getX() + TreeVoxels.kx(e.getKey()), z = origin.getZ() + TreeVoxels.kz(e.getKey());
            if (x < minX || x > maxX || z < minZ || z > maxZ) continue;
            BlockState s = TreeBlocks.state(e.getValue().replaceAll("axis=[xz]", "axis=y"));
            for (int y = origin.getY() - 1; y > origin.getY() - 8; y--) {
                pos.set(x, y, z);
                BlockState b = level.getBlockState(pos);
                if (!(b.isAir() || b.is(Blocks.WATER) || b.is(BlockTags.REPLACEABLE_BY_TREES))) break;
                level.setBlock(pos, s, 2);
            }
        }
        for (var e : t.ground.entrySet()) {
            int x = origin.getX() + TreeVoxels.kx(e.getKey()), z = origin.getZ() + TreeVoxels.kz(e.getKey());
            if (x < minX || x > maxX || z < minZ || z > maxZ) continue;
            TreeBlocks.placeCover(level, x, z, e.getValue(), random);
        }
    }

    static void register() {
        net.minecraft.core.Registry.register(BuiltInRegistries.FEATURE_TYPE, Identifier.parse("sundered_sea:trees"), CODEC);
    }
}
