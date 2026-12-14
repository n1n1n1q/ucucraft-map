package sea;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;

/**
 * Places the potent sulfur vent of every {@link Geothermal} site in the chunk being decorated.
 *
 * Potent sulfur has a block entity, so it is placed here rather than by the surface rule.
 * Under water with magma below it erupts periodically; with lava below it steams
 * continuously; dry, it releases noxious gas. Sulfur spikes grow on the crust around vents.
 */
public record VentFeature() implements Feature {
    public static final MapCodec<VentFeature> CODEC = MapCodec.unit(VentFeature::new);
    @Override public MapCodec<? extends Feature> codec() { return CODEC; }

    @Override public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        if (!(generator.getBiomeSource() instanceof MapBiomes map)) return false;
        int x0 = origin.getX() & ~15, z0 = origin.getZ() & ~15;
        int mx = MapLayout.mapX(x0 + 8, z0 + 8, map.divisor()), mz = MapLayout.mapZ(x0 + 8, z0 + 8, map.divisor());
        // Cheap rejection: the feature runs in every badlands and stony peaks chunk.
        if (!Geothermal.near(mx, mz) && !Geothermal.near(mx + 48, mz + 48) && !Geothermal.near(mx - 48, mz - 48)) return false;
        boolean placed = false;
        // Biome carvers run after final density. Repair only their voids in the protected
        // crater, before placing vents, without touching the lake or the surrounding caves.
        if (Math.abs(mx-Landforms.PYRE.cx()) < 340 && Math.abs(mz-Landforms.PYRE.cz()) < 340) {
            var chunk = level.getChunk(origin);
            var pos = new BlockPos.MutableBlockPos();
            for (int x=x0; x<x0+16; x++) for (int z=z0; z<z0+16; z++) {
                if (!Landforms.underCrater(x,z,map.divisor())) continue;
                int floor = (int)MapLayout.height(x,z,map.mega(),map.divisor());
                for (int y=level.getMinY(); y<floor; y++) {
                    var state = chunk.getBlockState(pos.set(x,y,z));
                    if (state.isAir() || state.is(Blocks.WATER) || (state.is(Blocks.LAVA) && y<floor-3))
                        placed |= level.setBlock(pos, Blocks.BASALT.defaultBlockState(), 2);
                }
            }
        }
        for (Geothermal.Vent v : Geothermal.vents(map.mega(), map.divisor())) {
            if (v.x() < x0 || v.x() > x0 + 15 || v.z() < z0 || v.z() > z0 + 15) continue;
            placed |= vent(level, v, random);
        }
        return placed;
    }

    private static boolean vent(WorldGenLevel level, Geothermal.Vent v, RandomSource random) {
        // Top solid block (water does not count for the ocean-floor heightmap).
        int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, v.x(), v.z()) - 1;
        BlockPos pos = new BlockPos(v.x(), top, v.z());
        BlockState above = level.getBlockState(pos.above());
        String state;
        if (v.pool()) {
            if (!above.is(Blocks.WATER)) return false;
            // The surface rule laid magma (periodic) or lava (continuous) under the vent.
            BlockState below = level.getBlockState(pos.below());
            if (v.kind() == Geothermal.Kind.CONTINUOUS && !below.is(Blocks.LAVA))
                level.setBlock(pos.below(), Blocks.LAVA.defaultBlockState(), 2);
            if (v.kind() == Geothermal.Kind.PERIODIC && !below.is(Blocks.MAGMA_BLOCK))
                level.setBlock(pos.below(), Blocks.MAGMA_BLOCK.defaultBlockState(), 2);
            state = v.kind() == Geothermal.Kind.CONTINUOUS ? "continuous" : "dormant";
        } else {
            if (!above.isAir()) return false;
            state = "dry";
        }
        level.setBlock(pos, potentSulfur(state), 2);
        if (!v.pool()) spikes(level, v, random);
        return true;
    }

    /** A few short sulfur spikes standing on the sulfur crust around a dry vent. */
    private static void spikes(WorldGenLevel level, Geothermal.Vent v, RandomSource random) {
        BlockState sulfur = block("sulfur");
        for (int i = 0; i < 6; i++) {
            int x = v.x() + random.nextInt(7) - 3, z = v.z() + random.nextInt(7) - 3;
            if ((x == v.x() && z == v.z()) || (x >> 4) != (v.x() >> 4) || (z >> 4) != (v.z() >> 4)) continue;
            int y = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
            BlockPos base = new BlockPos(x, y, z);
            if (!level.getBlockState(base.below()).is(sulfur.getBlock()) || !level.getBlockState(base).isAir()
                    || !level.getBlockState(base.above()).isAir()) continue;
            boolean tall = random.nextInt(3) == 0;
            if (tall) {
                level.setBlock(base, spike("frustum"), 2);
                level.setBlock(base.above(), spike("tip"), 2);
            } else level.setBlock(base, spike("tip"), 2);
        }
    }

    private static BlockState potentSulfur(String state) {
        return with(block("potent_sulfur"), "potent_sulfur_state", state);
    }
    private static BlockState spike(String thickness) {
        return with(with(block("sulfur_spike"), "vertical_direction", "up"), "thickness", thickness);
    }
    private static BlockState block(String name) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.parse("minecraft:" + name)).defaultBlockState();
    }
    private static BlockState with(BlockState state, String name, String value) {
        Property<?> property = state.getBlock().getStateDefinition().getProperty(name);
        if (property == null) throw new IllegalStateException("No property " + name + " on " + state);
        return set(state, property, value);
    }
    private static <T extends Comparable<T>> BlockState set(BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(v -> state.setValue(property, v))
            .orElseThrow(() -> new IllegalStateException("No value " + value + " for " + property));
    }

    static void register() {
        net.minecraft.core.Registry.register(BuiltInRegistries.FEATURE_TYPE, Identifier.parse("sundered_sea:volcanic_vents"), CODEC);
    }
}
