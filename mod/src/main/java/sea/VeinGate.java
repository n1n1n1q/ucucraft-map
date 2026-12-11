package sea;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;

/** Lets vanilla's large copper or iron veins form only where that metal is rich. */
public record VeinGate(String ore, MaterialRule rule, boolean mega, int divisor) implements MaterialRule {
    public static final MapCodec<VeinGate> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        Codec.STRING.fieldOf("ore").forGetter(VeinGate::ore),
        MaterialRule.CODEC.fieldOf("rule").forGetter(VeinGate::rule),
        Codec.BOOL.optionalFieldOf("mega", false).forGetter(VeinGate::mega),
        MapLayout.SCALE_CODEC.optionalFieldOf("divisor", 1).forGetter(VeinGate::divisor)
    ).apply(i, VeinGate::new));

    @Override public RuleEvaluator compile(MaterialRuleContext context) {
        RuleEvaluator inner = rule.compile(context);
        OreProvinces.Ore metal = OreProvinces.Ore.of(ore);
        // One answer per column: the evaluator walks each column top to bottom. The column
        // key and its answer share one long, so a shared evaluator never mixes them up.
        long[] cache = {Long.MIN_VALUE};
        return (x, y, z) -> {
            if (y > 64) return null;   // vanilla veins live below Y 50
            long key = ((long) x << 32) | ((z & 0x7fffffffL) << 1);
            long c = cache[0];
            boolean open;
            if ((c & ~1L) == key) open = (c & 1) != 0;
            else {
                open = OreProvinces.veins(metal, x, z, mega, divisor);
                cache[0] = key | (open ? 1 : 0);
            }
            return open ? inner.tryApply(x, y, z) : null;
        };
    }

    @Override public MapCodec<? extends MaterialRule> codec() { return CODEC; }
}
