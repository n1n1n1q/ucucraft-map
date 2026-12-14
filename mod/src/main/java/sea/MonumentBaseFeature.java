package sea;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.structures.OceanMonumentStructure;

/** Build a foundation under the actual monument footprint, one decorating chunk at a time. */
public record MonumentBaseFeature() implements Feature {
    public static final MapCodec<MonumentBaseFeature> CODEC = MapCodec.unit(MonumentBaseFeature::new);
    @Override public MapCodec<? extends Feature> codec() { return CODEC; }

    @Override public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        if (!(generator.getBiomeSource() instanceof MapBiomes) || !(level instanceof WorldGenRegion region)) return false;
        int cx = origin.getX() >> 4, cz = origin.getZ() >> 4;
        var structures = region.getLevel().structureManager().forWorldGenRegion(region);
        boolean changed = false;
        for (var start : structures.startsForStructure(cx, cz, s -> s instanceof OceanMonumentStructure))
            changed |= support(level, start.getBoundingBox(), cx, cz);
        return changed;
    }

    static boolean support(WorldGenLevel level, BoundingBox box, int cx, int cz) {
        var pos = new BlockPos.MutableBlockPos();
        boolean changed = false;
        for (int x = Math.max(cx*16, box.minX()); x <= Math.min(cx*16+15, box.maxX()); x++)
            for (int z = Math.max(cz*16, box.minZ()); z <= Math.min(cz*16+15, box.maxZ()); z++)
                for (int y = box.minY()-1; y >= level.getMinY(); y--) {
                    var block = level.getBlockState(pos.set(x,y,z));
                    if (!block.isAir() && !block.is(Blocks.WATER) && !block.is(Blocks.KELP)
                            && !block.is(Blocks.KELP_PLANT) && !block.is(Blocks.SEAGRASS)
                            && !block.is(Blocks.TALL_SEAGRASS)) break;
                    var rock = switch (box.minY()-y) {
                        case 1, 3 -> Blocks.PRISMARINE_BRICKS;
                        case 2 -> Blocks.DARK_PRISMARINE;
                        default -> Blocks.STONE;
                    };
                    changed |= level.setBlock(pos, rock.defaultBlockState(), 2);
                }
        return changed;
    }
}
