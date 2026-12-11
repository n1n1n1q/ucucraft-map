package sea;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.InclusiveRange;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;

/**
 * First step of every overworld ore placement: repeats the chunk's origin by the ore's
 * provincial richness (0 drops the feature, 2.4 places it twice and a third time 40% of the time).
 * The vanilla count, spread and height steps then run once per copy.
 */
public record OrePlacement(OreProvinces.Ore ore) implements PlacementModifier {
    public static final MapCodec<OrePlacement> CODEC = Codec.STRING
        .xmap(OreProvinces.Ore::of, o -> o.id).fieldOf("ore").xmap(OrePlacement::new, OrePlacement::ore);

    @Override public void modify(PlacementContext context, RandomSource random, BlockPos origin, Consumer<BlockPos> out) {
        double r = 1;
        if (context.generator().getBiomeSource() instanceof MapBiomes map)
            r = OreProvinces.richness(ore, origin.getX() + 8, origin.getZ() + 8, map.mega(), map.divisor());
        int n = (int) r;
        if (random.nextDouble() < r - n) n++;
        for (int i = 0; i < n; i++) out.accept(origin);
    }

    /** 26.4 asks for the horizontal reach; ore copies stay on their origin. Not part of 26.3. */
    public InclusiveRange<Integer> modifyXzDomain(InclusiveRange<Integer> domain) { return domain; }

    @Override public MapCodec<? extends PlacementModifier> codec() { return CODEC; }
}
