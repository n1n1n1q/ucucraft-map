package sea;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hot springs, geysers and fumaroles on the two volcanoes.
 *
 * Pyre (active) has a sulfur-crusted crater rim with dry gas vents, and a few geyser pools on
 * its lower flanks. Kharadun (dormant) has one geothermal valley: white calcite (sinter)
 * terraces, sulfur crust and a cluster of geyser pools.
 *
 * Each pool is a flat pad of ground; the surface rule fills the top two blocks of the pool
 * with water and lays magma (or lava) under the vent block. {@link VentFeature} then places
 * the vanilla potent sulfur block at the vent, which erupts as a geyser when water sits on it
 * and magma (periodic) or lava (continuous) lies below. Dry vents give off noxious gas.
 *
 * Site positions are in world blocks, since pool size matters to a player; zones are in map
 * coordinates, so every preset shares one layout.
 */
public final class Geothermal {
    private Geothermal() {}

    public enum Kind { PERIODIC, CONTINUOUS, DRY }

    /** A vent at world block (x, z). {@code radius} is the pool radius (0 for dry vents); {@code level} the pad's surface Y. */
    public record Vent(int x, int z, double radius, Kind kind, int level) {
        public boolean pool() { return kind != Kind.DRY; }
        /** Flat pad radius: wider than the pool by a 4-block density cell, so the surface is exactly level. */
        public double pad() { return radius + 7; }
    }

    // ---------------------------------------------------------------- Kharadun's geothermal valley
    /** Centre of Kharadun's geothermal valley in map coordinates: a broad, gentle basin on the south flank. */
    static final double FIELD_MX = 12636, FIELD_MZ = 1396;
    /** Field radius in map blocks (120 world blocks on the Third preset). */
    static final double FIELD_RADIUS = 360;
    private static final int KHARADUN = 19, PYRE = 22;

    /** 0..1 weight of the geothermal valley at map coordinates. */
    public static double field(int mx, int mz) {
        double dx = mx - FIELD_MX, dz = mz - FIELD_MZ, d = Math.hypot(dx, dz);
        if (d >= FIELD_RADIUS) return 0;
        // An irregular outline: lobes and bays around the basin.
        double ax = d < 1 ? 1 : dx / d, az = d < 1 ? 0 : dz / d;
        double edge = 1 - .16 * (1 + TerrainDetail.noise(ax * 1.8 + 4, az * 1.8 - 2, 1410))
            - .06 * (1 + TerrainDetail.noise(ax * 5 - 3, az * 5 + 1, 1411));
        return 1 - TerrainDetail.smooth(.6 * edge, edge, d / FIELD_RADIUS);
    }
    public static boolean inField(int mx, int mz) { return field(mx, mz) > .35; }
    /** Near either geothermal area (cheap bounding test in map coordinates). */
    static boolean near(int mx, int mz) {
        if (Math.abs(mx - FIELD_MX) < FIELD_RADIUS + 60 && Math.abs(mz - FIELD_MZ) < FIELD_RADIUS + 60) return true;
        double[] k = Landforms.coneAt(mx, mz);
        return k != null && k[1] < 1.1;
    }

    /**
     * Terraces the geothermal valley: relief is compressed toward the valley's own level and
     * stepped into low sinter terraces, so the pools can sit on flat benches.
     */
    static double shapeField(int mx, int mz, double h, boolean mega, int divisor) {
        double w = field(mx, mz);
        if (w <= 0) return h;
        double level = fieldLevel(mega, divisor);
        double target = level + (h - level) * .15;
        double q = target / 3, f = Math.floor(q);
        double terraced = (f + TerrainDetail.smooth(.7, .95, q - f)) * 3;
        return h + (terraced - h) * w;
    }
    private static final Map<Integer, Double> LEVELS = new ConcurrentHashMap<>();
    private static double fieldLevel(boolean mega, int divisor) {
        return LEVELS.computeIfAbsent((mega ? 8 : 0) | divisor, k -> {
            int[] c = world(FIELD_MX, FIELD_MZ, divisor);
            float base = MapLayout.baseHeight(c[0], c[1], mega, divisor);
            return Landforms.core(c[0], c[1], MapLayout.mapX(c[0], c[1], divisor), MapLayout.mapZ(c[0], c[1], divisor), base, mega, divisor);
        });
    }

    // ---------------------------------------------------------------- sites
    private static final Map<Integer, Vent[]> SITES = new ConcurrentHashMap<>();
    /** Every vent of the map for this preset. */
    public static Vent[] vents(boolean mega, int divisor) {
        int key = (mega ? 8 : 0) | divisor;
        Vent[] v = SITES.get(key);
        if (v == null) { v = build(mega, divisor); SITES.putIfAbsent(key, v); v = SITES.get(key); }
        return v;
    }
    private static Vent[] build(boolean mega, int divisor) {
        List<Vent> out = new ArrayList<>();
        Landforms.Cone c = Landforms.PYRE;
        // Pyre: geyser pools on gentle benches of the lower flanks, clear of the lava flows.
        int pools = 0;
        for (int k = 0; k < 6; k++) {
            long hsh = hash(k, 0, 1401);
            for (int attempt = 0; attempt < 10; attempt++) {
                double angle = 2 * Math.PI * (k + .5 * unit(hsh, attempt)) / 6;
                double u = .7 + .1 * unit(hsh, 20 + attempt);
                double[] m = conePoint(c, angle, u);
                if (!clearOfFlows((int) m[0], (int) m[1], divisor)) continue;
                int[] w = world(m[0], m[1], divisor);
                if (MapLayout.baseHeight(w[0], w[1], mega, divisor) < 66) continue;
                Kind kind = pools == 0 ? Kind.CONTINUOUS : Kind.PERIODIC;
                out.add(pad(w[0], w[1], 2.6 + 1.8 * unit(hsh, 40), kind, mega, divisor));
                pools++;
                break;
            }
        }
        // Pyre: dry fumaroles on the crater rim (noxious gas; kept to the rim, away from paths).
        for (int k = 0; k < 8; k++) {
            long hsh = hash(k, 1, 1402);
            double angle = 2 * Math.PI * (k + .6 * unit(hsh, 0)) / 8;
            double[] m = conePoint(c, angle, c.crater() * (1.12 + .22 * unit(hsh, 1)));
            int[] w = world(m[0], m[1], divisor);
            out.add(new Vent(w[0], w[1], 0, Kind.DRY, 0));
        }
        // Kharadun: a cluster of geyser pools in the geothermal valley, on a 30-block grid.
        int[] centre = world(FIELD_MX, FIELD_MZ, divisor);
        // Pools fill the flat core of the valley, about half its radius.
        double reach = Math.min(FIELD_RADIUS / divisor * .55, 105);
        final int cell = 24;
        List<double[]> candidates = new ArrayList<>();
        int span = (int) Math.ceil(reach / cell) + 1;
        int ccx = Math.floorDiv(centre[0], cell), ccz = Math.floorDiv(centre[1], cell);
        // About fifteen pools whatever the preset: smaller valleys fill more of their cells.
        double chance = Math.clamp(18 / (Math.PI * reach * reach / (cell * cell)), .45, .95);
        for (int dz = -span; dz <= span; dz++) for (int dx = -span; dx <= span; dx++) {
            long hsh = hash(ccx + dx, ccz + dz, 1403);
            if (unit(hsh, 0) > chance) continue;
            double px = (ccx + dx) * cell + 6 + 12 * unit(hsh, 1), pz = (ccz + dz) * cell + 6 + 12 * unit(hsh, 2);
            double d = Math.hypot(px - centre[0], pz - centre[1]);
            if (d > reach) continue;
            candidates.add(new double[]{d, px, pz, unit(hsh, 3), unit(hsh, 4)});
        }
        candidates.sort(Comparator.comparingDouble(a -> a[0]));
        int field = 0;
        for (double[] cand : candidates) {
            if (field >= 18) break;
            int x = (int) Math.floor(cand[1]), z = (int) Math.floor(cand[2]);
            int mx = MapLayout.mapX(x, z, divisor), mz = MapLayout.mapZ(x, z, divisor);
            // Only on the flat valley floor, not on the rising edges of the basin.
            if (TerrainMap.biome(mx, mz) != KHARADUN || field(mx, mz) < .85 || MapLayout.baseHeight(x, z, mega, divisor) < 66) continue;
            out.add(pad(x, z, 2.5 + 2.2 * cand[3], cand[4] < .12 ? Kind.CONTINUOUS : Kind.PERIODIC, mega, divisor));
            field++;
        }
        return out.toArray(Vent[]::new);
    }
    /** A pool whose pad sits at the rounded ground level at its centre. */
    private static Vent pad(int x, int z, double radius, Kind kind, boolean mega, int divisor) {
        float base = MapLayout.baseHeight(x, z, mega, divisor);
        int mx = MapLayout.mapX(x, z, divisor), mz = MapLayout.mapZ(x, z, divisor);
        double h = shapeField(mx, mz, Landforms.core(x, z, mx, mz, base, mega, divisor), mega, divisor);
        return new Vent(x, z, radius, kind, (int) Math.round(h));
    }
    private static boolean clearOfFlows(int mx, int mz, int divisor) {
        int r = 60 * divisor;
        for (int dz = -r; dz <= r; dz += r) for (int dx = -r; dx <= r; dx += r)
            if (Landforms.lavaFlow(mx + dx, mz + dz) > .02) return false;
        return true;
    }
    /** Map point on the cone at normalized radius {@code u} along {@code angle}. */
    private static double[] conePoint(Landforms.Cone c, double angle, double u) {
        double ax = Math.cos(angle), az = Math.sin(angle), d = u * c.radius();
        for (int i = 0; i < 4; i++) {
            double[] k = Landforms.coneAt((int) (c.cx() + ax * d), (int) (c.cz() + az * d));
            if (k == null || k[1] <= 0) break;
            d *= u / k[1];
        }
        return new double[]{c.cx() + ax * d, c.cz() + az * d};
    }
    /** World block whose (warped) map position is (mx, mz). */
    static int[] world(double mx, double mz, int divisor) {
        double x = mx / divisor, z = mz / divisor;
        for (int i = 0; i < 4; i++) {
            x -= (MapLayout.mapX((int) Math.round(x), (int) Math.round(z), divisor) - mx) / divisor;
            z -= (MapLayout.mapZ((int) Math.round(x), (int) Math.round(z), divisor) - mz) / divisor;
        }
        return new int[]{(int) Math.round(x), (int) Math.round(z)};
    }

    // ---------------------------------------------------------------- queries
    /** The vent whose pool or pad covers world (x, z), or null. Cheap away from the volcanoes. */
    public static Vent at(int x, int z, int mx, int mz, boolean mega, int divisor) {
        if (!near(mx, mz)) return null;
        Vent best = null; double bestT = 1;
        for (Vent v : vents(mega, divisor)) {
            double reach = v.pool() ? v.pad() + 5 : 6;
            double dx = x - v.x(), dz = z - v.z();
            if (Math.abs(dx) > reach || Math.abs(dz) > reach) continue;
            double t = Math.hypot(dx, dz) / reach;
            if (t < bestT) { bestT = t; best = v; }
        }
        return best;
    }
    /** Lifts or lowers the ground to each pool's flat pad (after all other landforms). */
    static double shapePools(int x, int z, int mx, int mz, double h, boolean mega, int divisor) {
        Vent v = at(x, z, mx, mz, mega, divisor);
        if (v == null || !v.pool()) return h;
        double d = Math.hypot(x - v.x(), z - v.z());
        double w = 1 - TerrainDetail.smooth(v.pad(), v.pad() + 5, d);
        return h + (v.level() - h) * w;
    }

    private static long hash(long x, long z, long salt) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ salt * 0x165667B19E3779F9L;
        h ^= h >>> 31; h *= 0xBF58476D1CE4E5B9L; h ^= h >>> 29;
        return h;
    }
    private static double unit(long hash, int index) {
        long h = hash + index * 0x9E3779B97F4A7C15L;
        h ^= h >>> 33; h *= 0xFF51AFD7ED558CCDL; h ^= h >>> 33; h *= 0xC4CEB9FE1A85EC53L; h ^= h >>> 33;
        return (h >>> 11) * 0x1.0p-53;
    }
}
