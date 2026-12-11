package sea;

import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import sea.MapClimate.LandBiome;

/** Checks the climate biome layout through the decoded biome source of a preset. */
public final class ClimateCheck {
    public static void check(NoiseBasedChunkGenerator generator, RandomState random, boolean mega, int divisor) {
        if (!(generator.getBiomeSource() instanceof MapBiomes source)) throw new AssertionError("Preset lacks map biomes");
        var table = source.climateHolders();
        for (var biome : LandBiome.values())
            if (!table[biome.ordinal()].is(net.minecraft.resources.Identifier.parse(biome.id)))
                throw new AssertionError("Climate biome resolved to a fallback: " + biome.id);
        var possible = generator.getBiomeSource().possibleBiomes();
        for (var holder : table)
            if (!possible.contains(holder)) throw new AssertionError("Biome missing from possible biomes: " + holder);
        var resolver = generator.getBiomeSource().createResolver(random.createClimateSampler(SamplerContext.EMPTY_UNCACHED));
        int bands = 8;
        double[] temperature = new double[bands];
        long[] samples = new long[bands], snowy = new long[bands];
        var seen = EnumSet.noneOf(LandBiome.class);
        double[] latitudeSum = new double[LandBiome.values().length];
        long[] latitudeCount = new long[LandBiome.values().length];
        int step = 48 / divisor, x0 = TerrainMap.X0 / divisor, z0 = TerrainMap.Z0 / divisor;
        int width = TerrainMap.WIDTH * 16 / divisor, depth = TerrainMap.HEIGHT * 16 / divisor;
        // Biomes resolve per 4-block quart, so sample quart corners.
        for (int z = (z0 + step / 2) & ~3; z < z0 + depth; z += step)
            for (int x = (x0 + step / 2) & ~3; x < x0 + width; x += step) {
                if (MapLayout.weight(x, z, divisor) < 1) continue;
                float base = MapLayout.baseHeight(x, z, mega, divisor);
                if (base < 62.5f) continue;
                float height = MapLayout.height(x, z, mega, divisor);
                LandBiome expected = MapLayout.landBiome(x, z, mega, divisor, base);
                Holder<Biome> actual = resolver.getNoiseBiome(x >> 2, ((int) height + 2) >> 2, z >> 2);
                if (actual != table[expected.ordinal()])
                    throw new AssertionError("Surface biome mismatch at " + x + "," + z + ": " + actual + " vs " + expected.id);
                seen.add(expected);
                double latitude = (z - z0) / (double) depth;
                int band = Math.min(bands - 1, (int) (latitude * bands));
                // Mushroom fields are climate-neutral. Clamp vanilla's outliers (snowy taiga
                // is rated -0.5, deserts 2.0) so the mean follows the frost-to-tropics order.
                // Mushroom fields and shores are not climate belts: they follow islands and coastlines.
                if (expected != LandBiome.MUSHROOM_FIELDS && expected != LandBiome.BEACH && expected != LandBiome.STONY_SHORE
                        && expected != LandBiome.SNOWY_BEACH) {
                    temperature[band] += Math.clamp(actual.value().getBaseTemperature(), 0f, 1f);
                    samples[band]++;
                    // Latitude snow: lowland only, since summits are snowy at any latitude.
                    int mx = MapLayout.mapX(x, z, divisor), mz = MapLayout.mapZ(x, z, divisor);
                    boolean lowland = TerrainMap.height(mx, mz) < 110;
                    if (expected.snowy() && lowland) snowy[band]++;
                    boolean summit = expected == LandBiome.FROZEN_PEAKS || expected == LandBiome.JAGGED_PEAKS;
                    if (expected.snowy() && !summit && latitude >= .5)
                        throw new AssertionError("Snowy biome in the warm half at " + x + "," + z + ": " + expected.id);
                }
                latitudeSum[expected.ordinal()] += latitude;
                latitudeCount[expected.ordinal()]++;
            }
        var missing = EnumSet.complementOf(seen);
        if (!missing.isEmpty()) throw new AssertionError("Unreachable climate biomes: " + missing);
        // Biome temperature must climb from the cold north edge to the hot south edge.
        var means = new StringBuilder();
        for (int i = 0; i < bands; i++) {
            double mean = temperature[i] / samples[i];
            means.append(String.format(Locale.ROOT, "%.2f ", mean));
            // Allow a small plateau where the tropics saturate.
            if (i > 0 && mean < temperature[i - 1] / samples[i - 1] - .03)
                throw new AssertionError("Biome temperature not increasing southward: " + means);
            if (i > 0 && snowy[i] * samples[i - 1] > snowy[i - 1] * samples[i])
                throw new AssertionError("Lowland snow cover grows southward in band " + i);
        }
        if (temperature[bands - 1] / samples[bands - 1] - temperature[0] / samples[0] < .7)
            throw new AssertionError("Weak north-south climate contrast: " + means);
        double taiga = mean(latitudeSum, latitudeCount, LandBiome.TAIGA, LandBiome.SNOWY_TAIGA);
        double dappled = mean(latitudeSum, latitudeCount, LandBiome.DAPPLED_FOREST);
        double forest = mean(latitudeSum, latitudeCount, LandBiome.FOREST, LandBiome.BIRCH_FOREST, LandBiome.FLOWER_FOREST);
        double jungle = mean(latitudeSum, latitudeCount, LandBiome.JUNGLE, LandBiome.BAMBOO_JUNGLE);
        double snow = mean(latitudeSum, latitudeCount, LandBiome.SNOWY_PLAINS, LandBiome.ICE_SPIKES);
        if (!(snow < taiga && taiga < dappled && dappled < forest && forest < jungle))
            throw new AssertionError(String.format(Locale.ROOT,
                "Climate belts out of order: snow %.2f taiga %.2f dappled %.2f forest %.2f jungle %.2f",
                snow, taiga, dappled, forest, jungle));
        System.out.println(String.format(Locale.ROOT,
            "PASS: climate biomes divisor=%d mega=%b; %d/%d reachable; band temperatures N→S %s; belts snow %.2f < taiga %.2f < dappled %.2f < forest %.2f < jungle %.2f",
            divisor, mega, seen.size(), LandBiome.values().length, means.toString().trim(), snow, taiga, dappled, forest, jungle));
    }

    private static double mean(double[] sum, long[] count, LandBiome... biomes) {
        double s = 0; long n = 0;
        for (var b : biomes) { s += sum[b.ordinal()]; n += count[b.ordinal()]; }
        if (n == 0) throw new AssertionError("No samples for " + Arrays.toString(biomes));
        return s / n;
    }
}
