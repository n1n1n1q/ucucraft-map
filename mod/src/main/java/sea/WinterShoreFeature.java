package sea;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;

/**
 * Shore ice of the northern winter: the sea along winter coasts is frozen over and carries
 * snow, solid by the shore and breaking up into bare ice and open leads farther out
 * (REACH blocks at most). Runs once per chunk after vanilla's freezing.
 */
public record WinterShoreFeature() implements Feature {
    public static final MapCodec<WinterShoreFeature> CODEC = MapCodec.unit(WinterShoreFeature::new);
    @Override public MapCodec<? extends Feature> codec() { return CODEC; }
    static final int REACH = 26;
    private static final double[][] RAYS = new double[16][];
    static { for (int i = 0; i < 16; i++) { double a = i * Math.PI / 8; RAYS[i] = new double[]{Math.cos(a), Math.sin(a)}; } }

    @Override public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        if (!(generator.getBiomeSource() instanceof MapBiomes map)) return false;
        int d = map.divisor();
        boolean mega = map.mega();
        int x0 = origin.getX() & ~15, z0 = origin.getZ() & ~15;
        if (MapLayout.winter(x0 + 8, z0 + 8, d) <= 0 && MapLayout.winter(x0, z0, d) <= 0
                && MapLayout.winter(x0 + 15, z0 + 15, d) <= 0) return false;
        // Distance to land on a 4-block grid, interpolated per column.
        double[][] grid = new double[5][5];
        boolean any = false;
        for (int i = 0; i < 5; i++) for (int k = 0; k < 5; k++) {
            grid[i][k] = landDistance(x0 + i * 4, z0 + k * 4, mega, d);
            any |= grid[i][k] < REACH;
        }
        if (!any) return false;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean placed = false;
        for (int lx = 0; lx < 16; lx++) for (int lz = 0; lz < 16; lz++) {
            int x = x0 + lx, z = z0 + lz;
            double winter = MapLayout.winter(x, z, d);
            if (winter <= 0) continue;
            int i = Math.min(3, lx >> 2), k = Math.min(3, lz >> 2);
            double fx = (lx - i * 4) / 4.0, fz = (lz - k * 4) / 4.0;
            double dist = (grid[i][k] * (1 - fx) + grid[i + 1][k] * fx) * (1 - fz) + (grid[i][k + 1] * (1 - fx) + grid[i + 1][k + 1] * fx) * fz;
            if (dist >= REACH) continue;
            int y = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
            if (y < 60 || y > 62) continue;
            pos.set(x, y, z);
            BlockState top = level.getBlockState(pos);
            if (!top.is(Blocks.WATER) && !top.is(Blocks.ICE)) continue;
            double edge = dist + 5 * TerrainDetail.noise(x / 17.0, z / 17.0, TerrainDetail.SEED + 470);
            double ice = winter * (1 - TerrainDetail.smooth(REACH * .6, REACH, edge));
            double snow = winter * (1 - TerrainDetail.smooth(REACH * .25, REACH * .7, edge));
            double h = hash(x, z, 471);
            if (h < snow) {
                level.setBlock(pos, Blocks.SNOW_BLOCK.defaultBlockState(), 2);
                // a soft drift on the snow here and there
                double drift = hash(x, z, 472);
                if (drift < .35 && level.getBlockState(pos.move(0, 1, 0)).isAir())
                    level.setBlock(pos, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, drift < .1 ? 2 : 1), 2);
                placed = true;
            } else if (h < ice) {
                level.setBlock(pos, (hash(x, z, 473) < .25 ? Blocks.PACKED_ICE : Blocks.ICE).defaultBlockState(), 2);
                placed = true;
            }
        }
        return placed;
    }

    /** Blocks from open water to the nearest dry land, up to REACH (REACH when none). */
    static double landDistance(int x, int z, boolean mega, int d) {
        if (MapLayout.baseHeight(x, z, mega, d) >= 62.5f) return 0;
        for (int r = 2; r < REACH; r += 2)
            for (double[] ray : RAYS)
                if (MapLayout.baseHeight(x + (int) Math.round(ray[0] * r), z + (int) Math.round(ray[1] * r), mega, d) >= 62.5f) return r;
        return REACH;
    }

    static double hash(int x, int z, int salt) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ salt * 0x165667B19E3779F9L;
        h ^= h >>> 31; h *= 0x7FB5D329728EA185L; h ^= h >>> 27; h *= 0x81DADEF4BC2DD44DL; h ^= h >>> 33;
        return (h >>> 11) * 0x1.0p-53;
    }

    static void register() {
        net.minecraft.core.Registry.register(BuiltInRegistries.FEATURE_TYPE, Identifier.parse("sundered_sea:winter_shore"), CODEC);
    }
}
