package sea;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.*;

/** Map inputs for vanilla terrain and caves, plus the solid floor beneath Pyre. */
public record MapDensity(String mode, DensityFunction fallback, boolean mega, int divisor) implements DensityFunction {
    public static final MapCodec<MapDensity> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        Codec.STRING.fieldOf("mode").forGetter(MapDensity::mode),
        DensityFunction.CODEC.fieldOf("fallback").forGetter(MapDensity::fallback),
        Codec.BOOL.optionalFieldOf("mega",false).forGetter(MapDensity::mega),
        MapLayout.SCALE_CODEC.optionalFieldOf("divisor",1).forGetter(MapDensity::divisor)
    ).apply(i, MapDensity::new));
    public MapDensity {
        if (!mode.equals("terrain") && !mode.equals("height") && !mode.equals("depth") && !mode.equals("coastal_aquifer") && !mode.equals("crater_floor"))
            throw new IllegalArgumentException("Unknown map density mode: " + mode);
    }
    @Override public DensitySampler compileSampler(CompileContext context) {
        DensitySampler original = fallback.compileSampler(context);
        return new DensitySampler() {
            @Override public float sampleValue(SamplerContext c, int x, int y, int z) {
                if (mode.equals("crater_floor")) {
                    // Outside Pyre this mode is the identity for max on squeezed density.
                    return Landforms.underCrater(x,z,divisor) && y <= MapLayout.height(x,z,mega,divisor) ? .1f : -1;
                }
                double weight = MapLayout.weight(x, z, divisor);
                if (weight == 0) return original.sampleValue(c, x, y, z);
                float h = MapLayout.height(x,z,mega,divisor);
                float value = switch (mode) {
                    case "height" -> h;
                    // The aquifer probes eight blocks above its supplied surface
                    // estimate. Let shallow marine cells see the global sea fluid.
                    case "coastal_aquifer" -> {
                        float level = h - (float)(8 * TerrainDetail.smooth(48,56,h) * (1 - TerrainDetail.smooth(64,72,h)));
                        // Around underground rivers, report a sea-level surface so the aquifer
                        // floods the tunnels (and nearby low caves) to Y 62.
                        yield MapLayout.tunnel(x,z,mega,divisor) < 4.5 ? Math.min(level, 52f) : level;
                    }
                    case "depth" -> (h - y) / 128f;
                    default -> {
                        float terrain = (h + .5f - y) / 16f;
                        if (y > Landforms.TUNNEL_FLOOR - 4 && y < Landforms.TUNNEL_CEILING + 4) {
                            double t = MapLayout.tunnel(x,z,mega,divisor);
                            if (t < 1) terrain = Math.min(terrain, Landforms.tunnelDensity(t, y));
                        }
                        yield terrain;
                    }
                };
                return weight == 1 ? value : (float)(value * weight + original.sampleValue(c, x, y, z) * (1-weight));
            }
            @Override public void sampleVolume(SamplerContext c, DensityBuffer b, DensityVolume v) {
                DensitySampler.sampleVolumeNaive(c, b, v, this);
            }
        };
    }
    @Override public DensityFunction rewriteChildren(DfRewriteRule rule) {
        return new MapDensity(mode, rule.rewrite(fallback),mega,divisor);
    }
    @Override public Interval range() { return Interval.INFINITE; }
    @Override public int domainAxes() {
        return (mode.equals("height") || mode.equals("coastal_aquifer")) ? AXIS_X | AXIS_Z | fallback.domainAxes() : ALL_AXES;
    }
    @Override public MapCodec<? extends DensityFunction> codec() { return CODEC; }
}
