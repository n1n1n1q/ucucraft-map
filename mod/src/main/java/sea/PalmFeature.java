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
import sea.trees.TreeSpecies;
import sea.trees.TreeVoxels;

/**
 * Palms: around desert oases, along warm beaches and on the low ground of warm islands.
 * The placed feature tries a few spots per chunk in the biomes that can hold them; this
 * decides from the place itself (oasis, shore, warmth) whether a palm grows there.
 */
public record PalmFeature() implements Feature {
    public static final MapCodec<PalmFeature> CODEC = MapCodec.unit(PalmFeature::new);
    @Override public MapCodec<? extends Feature> codec() { return CODEC; }

    @Override public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        if (!(generator.getBiomeSource() instanceof MapBiomes map)) return false;
        int x = origin.getX(), z = origin.getZ(), d = map.divisor();
        if (origin.getY() < 63 || origin.getY() > 82) return false;
        BlockState here = level.getBlockState(origin), ground = level.getBlockState(origin.below());
        if (!here.isAir() && !here.is(BlockTags.REPLACEABLE_BY_TREES)) return false;
        if (!(ground.is(BlockTags.SAND) || ground.is(Blocks.GRASS_BLOCK) || ground.is(Blocks.COARSE_DIRT) || ground.is(Blocks.DIRT))) return false;
        String biome = map.landBiomeAt(x, z);
        if (biome == null) return false;
        double warmth = MapClimate.warmth(MapLayout.mapX(x, z, d), MapLayout.mapZ(x, z, d));

        double chance;
        if (biome.equals("desert")) {
            double oasis = Landforms.oasisDistance(x, z, d);
            chance = oasis < 1.6 ? .7 : oasis < 2.6 ? .35 : 0;
        } else {
            if (warmth < .6) return false;
            boolean beach = biome.equals("beach");
            boolean islandGround = switch (biome) {
                case "plains", "savanna", "sparse_jungle", "jungle", "bamboo_jungle", "mangrove_swamp" -> true;
                default -> false;
            };
            if (!beach && !islandGround) return false;
            int shore = MapLayout.shoreDistance(x, z, map.mega(), d);
            if (shore > 21) return false;
            chance = (beach ? .45 : .22) * TerrainDetail.smooth(.6, .72, warmth) * (shore < 12 ? 1 : .5);
            // groves, not an even sprinkle
            chance *= .35 + 1.3 * TerrainDetail.smooth(-.3, .4, TerrainDetail.noise(x / 70.0, z / 70.0, TerrainDetail.SEED + 450));
        }
        if (random.nextDouble() >= chance) return false;

        int tier = biome.equals("beach") ? 0 : random.nextDouble() < .3 ? 1 : random.nextDouble() < .1 ? 2 : 0;
        TreeVoxels t = TreeSpecies.grow(TreeSpecies.Species.PALM, tier, random.nextInt(3), random.nextLong(), false);
        if (!TreeFeature.roomForTrunk(level, origin, t)) return false;
        TreeFeature.write(level, origin, t, random);
        return true;
    }

    static void register() {
        net.minecraft.core.Registry.register(BuiltInRegistries.FEATURE_TYPE, Identifier.parse("sundered_sea:palms"), CODEC);
    }
}
