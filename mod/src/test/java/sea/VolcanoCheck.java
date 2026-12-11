package sea;

import java.util.*;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.*;
import sea.MapClimate.LandBiome;

/**
 * 0.9.3 checks: Pyre without river trenches and with lava flows, geyser pools and fumaroles,
 * Kharadun's geothermal valley and fertile lowlands, the Dunesea desert with dry washes,
 * green river banks, the confluence lake, and Mirewood's mire.
 */
public final class VolcanoCheck {
    public static void check(NoiseBasedChunkGenerator gen, RandomState rng, boolean mega, int divisor, LevelHeightAccessor bounds) {
        // Pyre: no water on the cone, cooled lava flows down it, obsidian where they reach the sea.
        int cone = 0, flows = 0, obsidian = 0;
        Landforms.Cone c = Landforms.PYRE;
        int r = (int) (c.radius() / divisor), cx = (int) (c.cx() / divisor), cz = (int) (c.cz() / divisor);
        for (int z = cz - r; z <= cz + r; z += 3) for (int x = cx - r; x <= cx + r; x += 3) {
            int mx = MapLayout.mapX(x, z, divisor), mz = MapLayout.mapZ(x, z, divisor);
            double[] k = Landforms.coneAt(mx, mz);
            if (k == null || k[0] < .3 || k[1] > .93) continue;
            float h = MapLayout.height(x, z, mega, divisor), base = MapLayout.baseHeight(x, z, mega, divisor);
            // Bays of the open sea may reach inside the cone's outline; rivers and trenches may not.
            if (TerrainMap.ocean(mx, mz) == 5 || (base >= 62.5f && h < 62.5f))
                throw new AssertionError("River water on the Pyre cone at " + x + "," + z + " h=" + h);
            if (base < 62.5f) continue;
            cone++;
            if (Landforms.lavaFlow(mx, mz) > .5) {
                flows++;
                for (int y = (int) h; y > h - 3; y--) {
                    BlockState b = RegionalSurface.material(x, y, z, 1, 0.0, mega, divisor);
                    if (b != null && b.is(Blocks.OBSIDIAN)) { obsidian++; break; }
                }
            }
        }
        if (flows < 20 || obsidian == 0) throw new AssertionError("Pyre lava flows missing: flows=" + flows + " obsidian=" + obsidian);

        // Vents: Pyre pools and rim fumaroles, Kharadun's pool cluster.
        int pyrePools = 0, dry = 0, fieldPools = 0, ok = 0;
        for (Geothermal.Vent v : Geothermal.vents(mega, divisor)) {
            int mx = MapLayout.mapX(v.x(), v.z(), divisor), mz = MapLayout.mapZ(v.x(), v.z(), divisor);
            if (!v.pool()) { dry++; continue; }
            if (TerrainMap.biome(mx, mz) == 19) fieldPools++; else pyrePools++;
            // The pad is flat at the vent's level, open to the sky, with water and heat in place.
            float h = MapLayout.height(v.x(), v.z(), mega, divisor);
            float rim = MapLayout.height(v.x() + (int) Math.ceil(v.radius() + 1), v.z(), mega, divisor);
            if (Math.abs(h - v.level()) > .01 || Math.abs(rim - v.level()) > .01)
                throw new AssertionError("Pool pad not level at " + v + ": h=" + h + " rim=" + rim);
            if (!RegionalSurface.material(v.x(), v.level(), v.z(), 1, 0.0, mega, divisor).is(Blocks.WATER)
                    || !RegionalSurface.material(v.x(), v.level() - 1, v.z(), 2, 0.0, mega, divisor).is(Blocks.WATER))
                throw new AssertionError("Pool not filled at " + v);
            BlockState heat = RegionalSurface.material(v.x(), v.level() - 3, v.z(), 4, 0.0, mega, divisor);
            if (!heat.is(v.kind() == Geothermal.Kind.CONTINUOUS ? Blocks.LAVA : Blocks.MAGMA_BLOCK))
                throw new AssertionError("No heat under vent " + v + ": " + heat);
            BlockState wall = RegionalSurface.material(v.x() + (int) Math.ceil(v.radius() + .5), v.level(), v.z(), 1, 0.0, mega, divisor);
            if (wall == null || wall.is(Blocks.WATER)) throw new AssertionError("Pool rim open at " + v);
            // Generator column: solid at the pad level, air above (vanilla caves may cut a few).
            var col = gen.getBaseColumn(v.x(), v.z(), bounds, rng);
            BlockState top = col.getBlock(v.level()), above = col.getBlock(v.level() + 1);
            if ((top == null || !top.isAir()) && above != null && above.isAir()) ok++;
        }
        if (pyrePools < 3 || pyrePools > 6 || dry < 6 || fieldPools < 10 || fieldPools > 20)
            throw new AssertionError("Vent counts: Pyre pools=" + pyrePools + " fumaroles=" + dry + " Kharadun pools=" + fieldPools);
        if (ok < (pyrePools + fieldPools) * .8) throw new AssertionError("Pool pads missing in the generator: " + ok);

        // Biomes and dry country, sampled over the map.
        Map<Integer, Map<LandBiome, Integer>> regions = new HashMap<>();
        int washes = 0, wetWash = 0, banks = 0;
        int step = 40 / divisor + 3, x0 = TerrainMap.X0 / divisor, z0 = TerrainMap.Z0 / divisor;
        for (int z = z0 + 300; z < -z0 - 300; z += step) for (int x = x0 + 300; x < x0 + TerrainMap.WIDTH * 16 / divisor - 300; x += step) {
            float base = MapLayout.baseHeight(x, z, mega, divisor);
            if (base < 62.5f || MapLayout.weight(x, z, divisor) < 1) continue;
            int mx = MapLayout.mapX(x, z, divisor), mz = MapLayout.mapZ(x, z, divisor);
            LandBiome b = MapLayout.landBiome(x, z, mega, divisor, base);
            regions.computeIfAbsent(TerrainMap.biome(mx, mz), k -> new EnumMap<>(LandBiome.class)).merge(b, 1, Integer::sum);
            if (TerrainMap.wadi(mx, mz) > .7) { washes++; if (MapLayout.height(x, z, mega, divisor) < 62.5f) wetWash++; }
            if (b == LandBiome.SAVANNA && MapLayout.riverbank(x, z, mega, divisor) && TerrainMap.biome(mx, mz) == 9) banks++;
        }
        double desert = share(regions.get(9), LandBiome.DESERT);
        double jungle = share(regions.get(9), LandBiome.JUNGLE, LandBiome.SPARSE_JUNGLE, LandBiome.BAMBOO_JUNGLE);
        double mire = share(regions.get(27), LandBiome.SWAMP, LandBiome.MANGROVE_SWAMP, LandBiome.SPARSE_JUNGLE, LandBiome.JUNGLE);
        double bare = share(regions.get(19), LandBiome.STONY_PEAKS, LandBiome.BADLANDS, LandBiome.STONY_SHORE);
        if (desert < .65 || jungle > 0) throw new AssertionError(String.format(Locale.ROOT, "Dunesea not desert: desert %.2f jungle %.2f", desert, jungle));
        if (mire < .5) throw new AssertionError("Mirewood not a mire: " + mire);
        if (bare > .7) throw new AssertionError("Kharadun lowlands still bare: " + bare);
        if (washes < 10 || wetWash > washes / 10) throw new AssertionError("Dry washes: " + washes + " flooded=" + wetWash);
        if (banks == 0) throw new AssertionError("No green banks along the desert rivers");
        if (!MapClimate.select((int) Geothermal.FIELD_MX, (int) Geothermal.FIELD_MZ, false, false).equals(LandBiome.STONY_PEAKS))
            throw new AssertionError("Geothermal valley lost its bare ground");

        // Where Sunward crosses Longreach the rivers open into a lake.
        int lx = (TerrainMap.X0 + 174 * 16 + 8) / divisor, lz = (TerrainMap.Z0 + 1140 * 16 + 8) / divisor;
        if (MapLayout.baseHeight(lx, lz, mega, divisor) > 58) throw new AssertionError("Confluence lake missing at " + lx + "," + lz);

        System.out.println(String.format(Locale.ROOT,
            "PASS: volcanoes and dry country divisor=%d mega=%b; cone samples %d dry, lava flows %d (obsidian %d); pools Pyre %d + Kharadun %d (%d level in generator), fumaroles %d; Dunesea desert %.0f%%; Mirewood mire %.0f%%; Kharadun bare %.0f%%; dry washes %d; desert banks %d",
            divisor, mega, cone, flows, obsidian, pyrePools, fieldPools, ok, dry, desert * 100, mire * 100, bare * 100, washes, banks));
    }

    private static double share(Map<LandBiome, Integer> counts, LandBiome... biomes) {
        if (counts == null) throw new AssertionError("Region not sampled");
        int total = counts.values().stream().mapToInt(Integer::intValue).sum(), n = 0;
        for (LandBiome b : biomes) n += counts.getOrDefault(b, 0);
        return n / (double) total;
    }
}
