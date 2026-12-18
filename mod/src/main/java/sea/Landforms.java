package sea;

import sea.MapClimate.LandBiome;

/**
 * Large landforms layered on the eroded map height: mountain ranges, valleys, plateaus,
 * canyons, dunes, wetlands, jungle pillars and underground rivers.
 *
 * Placement masks use map coordinates, so every preset shares one layout. Shapes whose size
 * matters to a player (dune wavelength, canyon width, pillar radius, tunnel width) use
 * world blocks. Relief-relative effects (ridges, valleys) scale with the local height above
 * sea level, so they follow the Mega and compact presets automatically.
 */
public final class Landforms {
    private Landforms() {}

    /** Sea level for flooded tunnels, ponds and canyon rivers; the aquifer fills to Y 62. */
    public static final float TUNNEL_FLOOR = 50, TUNNEL_CEILING = 76;

    static float apply(int x, int z, int mx, int mz, float h, boolean mega, int divisor) {
        if (h < 62.5f || TerrainMap.height(mx, mz) < 62.5f) return h;
        double out = core(x, z, mx, mz, h, mega, divisor);
        // Kharadun's geothermal valley and the flat pads of hot-spring pools come last.
        out = Geothermal.shapeField(mx, mz, out, mega, divisor);
        out = Geothermal.shapePools(x, z, mx, mz, out, mega, divisor);
        return (float) softCeiling(Math.max(out, Math.min(h, 56)), mega ? 940 : 292, mega ? 60 : 24);
    }
    /** Every landform except the geothermal terraces and pool pads. */
    static double core(int x, int z, int mx, int mz, float h, boolean mega, int divisor) {
        if (h < 62.5f) return h;
        float h0 = TerrainMap.height(mx, mz);
        if (h0 < 62.5f) return h;
        LandBiome biome = MapClimate.select(mx, mz, false, false);
        int region = TerrainMap.biome(mx, mz);
        double wet = MapClimate.wetness(mx, mz);
        // Vertical scale for fixed-size forms: compact maps are flatter, Mega maps taller.
        double vs = Math.sqrt(1.0 / divisor) * (mega ? 1.6 : 1);
        double out = h;
        out = mountains(mx, mz, h0, out);
        out = valleys(mx, mz, h0, out);
        out = highlands(mx, mz, out, mega, divisor);
        double arid = dryRelief(mx, mz, h0, region, wet);
        out = plateaus(x, z, mx, mz, h0, out, arid, vs);
        out = canyons(mx, mz, h0, out, arid, mega, divisor);
        out = dunes(x, z, mx, mz, h0, out, biome);
        out = wetlands(x, z, mx, mz, h0, out, biome, wet);
        out = pillars(x, z, h0, out, divisor);
        // Break up long contour steps in world blocks, even on compressed layouts.
        // Apply before flat water, spring and crater surfaces are fitted.
        if (out > 65) {
            double u=.8*x+.6*z, v=.8*z-.6*x;
            out += TerrainDetail.smooth(65,77,out)*(2.8*TerrainDetail.noise(u/21,v/21,1192)
                + .85*TerrainDetail.noise(u/7,v/7,1193));
        }
        out = oases(x, z, out, biome, divisor);
        out = volcanoes(mx, mz, out, mega, divisor);
        return out;
    }
    /** Approaches the ceiling asymptotically, so peaks never form a flat clipping plane. */
    private static double softCeiling(double v, double cap, double knee) {
        double start = cap - knee;
        return v <= start ? v : start + knee * (1 - Math.exp(-(v - start) / knee));
    }

    // ---------------------------------------------------------------- mountain ranges
    /** Long, oriented crest lines with spurs, saddles between them. */
    private static double mountains(int mx, int mz, float h0, double h) {
        double m = TerrainDetail.smooth(100, 150, h0);
        if (m <= 0 || h <= 70) return h;
        // Range orientation drifts across the map. A rotation by a varying angle would shear the
        // noise at large coordinates, so three fixed orientations are blended by the local angle.
        double theta = Math.PI * TerrainDetail.noise(mx / 5200., mz / 5200., 920);
        double wx = mx + 160 * TerrainDetail.noise(mx / 640., mz / 640., 921);
        double wz = mz + 160 * TerrainDetail.noise(mx / 640., mz / 640., 922);
        double crestNoise = 0, total = 0;
        for (int k = 0; k < 3; k++) {
            double angle = k * Math.PI / 3, c = Math.cos(angle), s = Math.sin(angle);
            double weight = Math.pow(Math.cos(theta - angle), 2);
            weight *= weight;
            double along = wx * c + wz * s, across = -wx * s + wz * c;
            crestNoise += weight * Math.abs(TerrainDetail.noise(along / 1500., across / 340., 923 + k));
            total += weight;
        }
        double crest = Math.pow(1 - crestNoise / total, 3);
        double spur = Math.pow(1 - Math.abs(TerrainDetail.noise(mx / 190., mz / 190., 924)), 2);
        double relief = h - 63;
        return h + relief * m * (.2 * crest + .09 * spur * crest - .1);
    }

    // ---------------------------------------------------------------- livable highlands
    /**
     * Mega mountains: broad tablelands, high meadows and saddles between the peaks. Where the
     * mask is on, ground above a bench altitude is compressed toward it, leaving wide shelves
     * to build on; a separate peak mask lets horns and summits keep rising through the shelf.
     */
    private static double highlands(int mx, int mz, double h, boolean mega, int divisor) {
        if (!mega) return h;
        double scale = Math.sqrt(1.0 / divisor);
        double rel = (h - 63) / scale;                       // relief in full-size Mega units
        if (rel < 75) return h;
        double area = TerrainDetail.smooth(-.45, -.05, TerrainDetail.noise(mx / 2600., mz / 2600., 1100)
            + .45 * TerrainDetail.noise(mx / 800., mz / 800., 1101));
        if (area <= 0) return h;
        // Bench altitude from the broad shape of the massif, so neighbouring shelves line up
        // and the shelf never drops below the ground around it.
        double env = TerrainMap.megaEnvelope(mx, mz) - 63;
        double bench = Math.max(100, env * (1.05 + .2 * TerrainDetail.noise(mx / 1400., mz / 1400., 1102)));
        // A second, lower shelf in places: terraces stepping up toward the main plateau.
        double step = TerrainDetail.smooth(.1, .4, TerrainDetail.noise(mx / 1100., mz / 1100., 1104));
        double over = rel - bench;
        if (over <= 0) {
            double low = Math.max(80, bench * .72);
            if (step <= 0 || rel < low) return h;
            double o = rel - low, top = bench - low;
            // Stretch of gentler ground below the plateau edge.
            double eased = low + top * Math.pow(o / top, 2.2);
            return h + (63 + eased * scale - h) * area * step * .8;
        }
        // Horns and summits survive above the shelf where the peak mask is high.
        double peak = TerrainDetail.smooth(.42, .75, 1 - Math.abs(TerrainDetail.noise(mx / 480., mz / 480., 1103)));
        double keep = .08 + .92 * peak;
        double knee = 18;
        double compressed = keep * over + (1 - keep) * knee * (1 - Math.exp(-over / knee));
        // Rolling ground on the shelf: hollows for tarns and gentle rises.
        compressed += (1 - peak) * 5 * TerrainDetail.noise(mx / 160., mz / 160., 1105);
        double flat = 63 + (bench + compressed) * scale;
        return h + (flat - h) * area;
    }

    // ---------------------------------------------------------------- valleys
    /** Broad U-shaped valleys along the baked drainage network in uplands. */
    private static double valleys(int mx, int mz, float h0, double h) {
        double upland = TerrainDetail.smooth(82, 125, h0);
        if (upland <= 0) return h;
        double v = TerrainDetail.smooth(1.1, 3.4, TerrainMap.valley(mx, mz));
        if (v <= 0) return h;
        return h - (h - 63) * .34 * Math.pow(v, .8) * upland;
    }

    /** Badlands, desert and savanna: where mesas, buttes and canyons belong. */
    public static boolean dryCountry(LandBiome b) {
        return b.badlands() || b == LandBiome.DESERT || b.surface == MapClimate.Surface.DRY;
    }

    // ---------------------------------------------------------------- plateaus and buttes
    // Use a continuous climate field for relief. A biome boundary must never terminate
    // a canyon or cut straight through a butte when the vegetation changes.
    private static double dryRelief(int mx, int mz, float h0, int region, double wet) {
        if (MapClimate.volcanic(region) || MapClimate.hard(region) || region == 24) return 0;
        if (region == 9) return .6;
        double heat = MapClimate.heat(mx,mz,h0);
        return MapClimate.mesa(region) ? TerrainDetail.smooth(.49,.62,heat)
            : TerrainDetail.smooth(.58,.72,heat) * (1 - TerrainDetail.smooth(-.32,.15,wet)) * .8;
    }
    /** Two- and three-tier plateaus with occasional ramps, plus isolated buttes in dry country. */
    private static double plateaus(int x, int z, int mx, int mz, float h0, double h, double suit, double vs) {
        if (suit <= 0) return h;
        double inland = TerrainDetail.smooth(68, 82, h0);
        double area = TerrainDetail.smooth(-.05, .25, TerrainDetail.noise(mx / 1700., mz / 1700., 925) + .12 * suit);
        double p = suit * area * inland;
        double out = h;
        if (p > 0) {
            double step = (4 + 14 * vs) * (.75 + .5 * (.5 + .5 * TerrainDetail.noise(mx / 2200., mz / 2200., 927))), lift = 30 * vs;
            double raised = h + lift * p;
            // Cuestas in places: strata dip in one direction, so tops tilt and one face is steep.
            double cuesta = TerrainDetail.smooth(.15, .45, TerrainDetail.noise(mx / 3000., mz / 3000., 928));
            // A bounded offset avoids multiplying variations in dip by distance from spawn.
            double dip = cuesta * 34 * vs * TerrainDetail.noise((.8*x+.6*z)/500.,(.8*z-.6*x)/900.,929);
            double t = (raised + dip) / step, f = Math.floor(t), r = t - f;
            double terraced = (f + TerrainDetail.smooth(.58, .9, r)) * step - dip;
            // Some slopes stay as smooth ramps between tiers.
            double ramp = TerrainDetail.smooth(.35, .6, TerrainDetail.noise(mx / 260., mz / 260., 926));
            out = h + (terraced + (raised - terraced) * ramp - h) * Math.min(1, p * 1.4);
        }
        if (inland > 0) out += buttes(x, z, vs) * inland * TerrainDetail.smooth(0,.55,suit);
        return out;
    }
    /** Isolated buttes in five shapes: two-tier, long mesa, hoodoo spire, ragged, three-tier. */
    private static double buttes(int x, int z, double vs) {
        final int cell = 150;
        int cx = Math.floorDiv(x, cell), cz = Math.floorDiv(z, cell);
        double best = 0;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            long hsh = hash(cx + dx, cz + dz, 941);
            if (unit(hsh, 0) > .38) continue;
            double px = (cx + dx) * cell + 30 + unit(hsh, 1) * (cell - 60);
            double pz = (cz + dz) * cell + 30 + unit(hsh, 2) * (cell - 60);
            double radius = 14 + 22 * unit(hsh, 3), kind = unit(hsh, 5);
            double angle = Math.PI * unit(hsh, 6), c = Math.cos(angle), s = Math.sin(angle);
            double lx = (x - px) * c + (z - pz) * s, lz = -(x - px) * s + (z - pz) * c;
            double tall = (22 + 26 * unit(hsh, 4)) * vs, shape;
            if (kind < .3) {                         // two-tier: caprock on a wider base
                double d = Math.hypot(lx, lz) * (1 + .18 * TerrainDetail.noise(x / 11., z / 11., 942));
                if (d > radius + 4) continue;
                shape = .55 * (1 - TerrainDetail.smooth(radius - 3, radius, d))
                    + .45 * (1 - TerrainDetail.smooth(radius * .62 - 3, radius * .62, d));
            } else if (kind < .5) {                  // long flat-topped mesa
                double d = Math.hypot(lx / 2.6, lz) * (1 + .12 * TerrainDetail.noise(x / 13., z / 13., 943));
                if (d > radius * .75 + 4) continue;
                shape = 1 - TerrainDetail.smooth(radius * .75 - 2.5, radius * .75, d);
                tall *= .75;
            } else if (kind < .65) {                 // hoodoo: a narrow spire with a wider foot
                double r = 4 + 4 * unit(hsh, 7), d = Math.hypot(lx, lz) * (1 + .12 * TerrainDetail.noise(x / 4., z / 4., 944));
                if (d > r * 2.6) continue;
                shape = .75 * (1 - TerrainDetail.smooth(r - 1, r + .5, d)) + .25 * (1 - TerrainDetail.smooth(r, r * 2.6, d));
                tall *= 1.4;
            } else if (kind < .82) {                 // ragged, eroded outline
                double d = Math.hypot(lx, lz) * (1 + .4 * TerrainDetail.noise(x / 16., z / 16., 945));
                if (d > radius + 6) continue;
                shape = 1 - TerrainDetail.smooth(radius - 4, radius, d);
                tall *= .85;
            } else {                                 // three stepped tiers
                double d = Math.hypot(lx, lz) * (1 + .15 * TerrainDetail.noise(x / 11., z / 11., 946));
                if (d > radius + 4) continue;
                shape = .4 * (1 - TerrainDetail.smooth(radius - 3, radius, d))
                    + .3 * (1 - TerrainDetail.smooth(radius * .68 - 2.5, radius * .68, d))
                    + .3 * (1 - TerrainDetail.smooth(radius * .38 - 2, radius * .38, d));
                tall *= 1.15;
            }
            best = Math.max(best, tall * shape);
        }
        return best;
    }

    // ---------------------------------------------------------------- canyons
    private static double canyons(int mx, int mz, float h0, double h, double suit, boolean mega, int divisor) {
        if (suit <= 0 || h0 < 76) return h;
        double network = TerrainDetail.smooth(-.15, .1, TerrainDetail.noise(mx / 2600., mz / 2600., 950));
        if (network <= 0) return h;
        // Canyon styles drift along the network: stepped, slot, box and V-shaped gorge.
        double style = TerrainDetail.noise(mx / 2400., mz / 2400., 954);
        double slot = TerrainDetail.smooth(.25, .45, style), box = TerrainDetail.smooth(-.25, -.45, style);
        double vee = TerrainDetail.smooth(.2, .4, TerrainDetail.noise(mx / 1800., mz / 1800., 955)) * (1 - slot) * (1 - box);
        double width = (36 + 15 * TerrainDetail.noise(mx / 700., mz / 700., 951)) * (1 - .5 * slot + .55 * box);
        double d = lineDistance(mx, mz, 1150, 952, divisor);
        double t = d / width;
        if (t >= 2) return h;
        double fade = suit * network * TerrainDetail.smooth(76, 100, h0);
        double rim = (mega ? 34 : 21) / Math.sqrt(divisor);
        h += rim * fade * TerrainDetail.smooth(.45,1,t) * (1-TerrainDetail.smooth(1,2,t));
        if (t >= 1) return h;
        double stepped = 1 - .4 * TerrainDetail.smooth(.38, .46, t) - .35 * TerrainDetail.smooth(.7, .78, t)
            - .25 * TerrainDetail.smooth(.92, 1, t);
        double sheer = 1 - TerrainDetail.smooth(.82, 1, t);                 // slot and box: vertical walls
        double vshape = 1 - Math.pow(t, 1.4);
        double profile = stepped * (1 - slot - box - vee) + sheer * (slot + box) + vshape * vee;
        double depth = Math.min(h - 66, (68 + 24 * TerrainDetail.noise(mx / 900., mz / 900., 953)) * (mega ? 1.4 : 1)
            * (1 + .35 * slot - .2 * box));
        if (depth <= 0) return h;
        return h - depth * profile * fade;
    }

    // ---------------------------------------------------------------- dunes
    /** Asymmetric transverse dunes: gentle windward slopes, steep slip faces. */
    private static double dunes(int x, int z, int mx, int mz, float h0, double h, LandBiome biome) {
        if (biome != LandBiome.DESERT) return h;
        double mask = TerrainDetail.smooth(65, 72, h0);
        if (mask <= 0) return h;
        // Warp fixed wind axes locally so dunes do not fan out into needles at the map edge.
        double along = .94*x + .342*z + 48*TerrainDetail.noise(x/320.,z/320.,960);
        double across = -.342*x + .94*z + 48*TerrainDetail.noise(x/320.,z/320.,970);
        double amplitude = 11 * (.4 + .6 * TerrainDetail.smooth(-.4, .5, TerrainDetail.noise(x / 320., z / 320., 962)));
        // Dune fields of four kinds blend into each other across the desert.
        double a1 = TerrainDetail.noise(mx / 1500., mz / 1500., 964), a2 = TerrainDetail.noise(mx / 1500., mz / 1500., 965);
        double seif = TerrainDetail.smooth(.15, .35, a1), star = TerrainDetail.smooth(.15, .35, a2) * (1 - seif);
        double barchan = TerrainDetail.smooth(-.15, -.35, a1) * (1 - star);
        double transverse = Math.max(0, 1 - seif - star - barchan);
        double value = 0;
        if (transverse > 0) {                         // asymmetric ridges across the wind
            double u = along / 68. + .55 * TerrainDetail.noise(x / 160., z / 160., 961), f = u - Math.floor(u);
            double profile = f < .78 ? Math.pow(f / .78, 1.4) : Math.pow(1 - (f - .78) / .22, 1.6);
            value += transverse * amplitude * (profile - .4);
        }
        if (seif > 0) {                               // long linear ridges along the wind
            double u = across / 95. + .35 * TerrainDetail.noise(along / 260., across / 260., 966);
            double ridge = Math.pow(1 - Math.abs(Math.sin(Math.PI * u)), 2.2);
            value += seif * amplitude * 1.35 * (ridge - .3) * (.75 + .25 * TerrainDetail.noise(along / 120., across / 120., 967));
        }
        if (barchan > 0) value += barchan * amplitude * (barchans(along, across) - .15);
        if (star > 0) value += star * amplitude * 1.6 * (stars(x, z) - .2);
        double ripple = 1.6 * TerrainDetail.noise(x / 19., z / 19., 963);
        return h + mask * (value + ripple);
    }
    /** Crescent dunes on a jittered grid, horns pointing downwind. */
    private static double barchans(double along, double across) {
        final double cell = 85;
        int ca = (int) Math.floor(along / cell), cc = (int) Math.floor(across / cell);
        double best = 0;
        for (int da = -1; da <= 1; da++) for (int dc = -1; dc <= 1; dc++) {
            long hsh = hash(ca + da, cc + dc, 968);
            double pa = (ca + da + .2 + .6 * unit(hsh, 0)) * cell, pc = (cc + dc + .2 + .6 * unit(hsh, 1)) * cell;
            double r = 16 + 14 * unit(hsh, 2);
            double u = (along - pa) / r, v = (across - pc) / r;
            // Body: an ellipse; the downwind side is scooped out into a crescent.
            double body = 1 - (u * u * 1.6 + v * v);
            double scoop = 1 - ((u - .55) * (u - .55) * 2.2 + v * v * 1.3);
            double hgt = Math.max(0, body) - Math.max(0, scoop) * .9;
            best = Math.max(best, hgt * (.8 + .4 * unit(hsh, 3)));
        }
        return Math.clamp(best * 1.6, 0, 1.4);
    }
    /** Star dunes: tall pyramids with several radiating arms. */
    private static double stars(int x, int z) {
        final int cell = 150;
        int cx = Math.floorDiv(x, cell), cz = Math.floorDiv(z, cell);
        double best = 0;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            long hsh = hash(cx + dx, cz + dz, 969);
            double px = (cx + dx + .25 + .5 * unit(hsh, 0)) * cell, pz = (cz + dz + .25 + .5 * unit(hsh, 1)) * cell;
            double d = Math.hypot(x - px, z - pz), r = 55 + 25 * unit(hsh, 2);
            if (d > r) continue;
            double arms = 3 + (int) (3 * unit(hsh, 3)), turn = Math.atan2(z - pz, x - px) + d / 60.;
            double arm = Math.pow(.5 + .5 * Math.cos(arms * turn + 6 * unit(hsh, 4)), 3);
            double cone = Math.pow(1 - d / r, 1.6);
            best = Math.max(best, cone * (.55 + .45 * arm) * 1.5);
        }
        return best;
    }

    // ---------------------------------------------------------------- wetlands
    /** Flat lowlands near sea level, pocked with ponds that flood to sea level. */
    static double wetlandStrength(int mx, int mz, float h0, LandBiome biome, double wet) {
        double low = 1 - TerrainDetail.smooth(66, 75, h0);
        if (low <= 0) return 0;
        double kind = switch (biome) {
            case SWAMP, MANGROVE_SWAMP -> 1;
            case FOREST, DAPPLED_FOREST, BIRCH_FOREST, DARK_FOREST, TAIGA, OLD_GROWTH_SPRUCE_TAIGA,
                 OLD_GROWTH_PINE_TAIGA, JUNGLE, SPARSE_JUNGLE, BAMBOO_JUNGLE ->
                TerrainDetail.smooth(.08, .3, wet) * TerrainDetail.smooth(-.15, .2, TerrainDetail.noise(mx / 1300., mz / 1300., 970));
            default -> 0;
        };
        return low * kind;
    }
    private static double wetlands(int x, int z, int mx, int mz, float h0, double h, LandBiome biome, double wet) {
        double w = wetlandStrength(mx, mz, h0, biome, wet);
        if (w <= 0) return h;
        double flat = 63.6 + (h - 63.6) * .3;
        double out = h + (flat - h) * w;
        // Ponds 8–30 blocks across, flat-bottomed, wider than the 4-block density cells.
        double pond = .7 * TerrainDetail.noise(x / 42., z / 42., 971) + .3 * TerrainDetail.noise(x / 17., z / 17., 972);
        // Sloughs: long winding pools in places, like abandoned river bends.
        double slough = TerrainDetail.smooth(.1, .35, TerrainDetail.noise(mx / 1500., mz / 1500., 973));
        if (slough > 0) {
            double band = Math.abs(TerrainDetail.noise(x / 90. + .3 * TerrainDetail.noise(x / 40., z / 40., 975), z / 90., 974));
            pond = pond * (1 - slough) + slough * (.32 - band * 2.2);
        }
        return out - 7 * TerrainDetail.smooth(.1, .24, pond) * w;
    }

    // ---------------------------------------------------------------- jungle pillars
    /** Sheer stone towers, 40–110 blocks tall, in clustered pillar fields within jungles. */
    private static double pillars(int x, int z, float h0, double h, int divisor) {
        if (h0 < 66 || h0 > 175) return h;
        final int cell = 52;
        int cx = Math.floorDiv(x, cell), cz = Math.floorDiv(z, cell);
        double out = h;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            long hsh = hash(cx + dx, cz + dz, 980);
            if (unit(hsh, 0) > .5) continue;
            double px = (cx + dx) * cell + 10 + unit(hsh, 1) * (cell - 20);
            double pz = (cz + dz) * cell + 10 + unit(hsh, 2) * (cell - 20);
            double radius = 6.5 + 5 * unit(hsh, 3);
            double d = Math.hypot(x - px, z - pz);
            double r = radius * (1 + .15 * TerrainDetail.noise(x / 6., z / 6., 981));
            if (d > r * 2.4) continue;
            int pmx = MapLayout.mapX((int) px, (int) pz, divisor), pmz = MapLayout.mapZ((int) px, (int) pz, divisor);
            var b = MapClimate.select(pmx, pmz, false, false);
            double field = switch (b) { case JUNGLE, BAMBOO_JUNGLE -> 1; case SPARSE_JUNGLE -> .45; default -> 0.; };
            if (field <= 0) continue;
            field *= TerrainDetail.smooth(-.25, .1, TerrainDetail.noise(pmx / 900., pmz / 900., 982));
            if (unit(hsh, 5) > field) continue;
            double tall = 40 + 70 * Math.pow(unit(hsh, 4), 1.5), kind = unit(hsh, 6);
            double top = tall + 2.5 * TerrainDetail.noise(x / 5., z / 5., 983), lift;
            if (kind < .4) {                        // single tower
                double cap = 1 - TerrainDetail.smooth(r - 1.5, r + .5, d);
                double skirt = 1 - TerrainDetail.smooth(r, r * 1.9, d);
                lift = top * cap + tall * .08 * skirt;
            } else if (kind < .65) {                // cluster of 3–4 thinner spires on a shared plinth
                lift = tall * .18 * (1 - TerrainDetail.smooth(r * .9, r * 1.8, d));
                int n = 3 + (int) (2 * unit(hsh, 7));
                for (int k = 0; k < n; k++) {
                    double ang = 2 * Math.PI * (k + unit(hsh, 8)) / n, off = r * (.55 + .3 * unit(hsh, 9 + k));
                    double sx = px + off * Math.cos(ang), sz = pz + off * Math.sin(ang), sr = Math.max(3.6, r * (.45 + .1 * unit(hsh, 13 + k)));
                    double sd = Math.hypot(x - sx, z - sz);
                    double sh = top * (.55 + .45 * unit(hsh, 17 + k));
                    lift = Math.max(lift, sh * (1 - TerrainDetail.smooth(sr - 1, sr + .5, sd)));
                }
            } else if (kind < .82) {                // fin: a narrow blade of rock
                double ang = Math.PI * unit(hsh, 7), c = Math.cos(ang), s = Math.sin(ang);
                double lx = (x - px) * c + (z - pz) * s, lz = -(x - px) * s + (z - pz) * c;
                double e = Math.hypot(lx / 2.3, lz / .65);
                lift = top * .85 * (1 - TerrainDetail.smooth(r - 1.5, r + .5, e)) + tall * .06 * (1 - TerrainDetail.smooth(r, r * 1.8, e));
            } else {                                // stepped tower: a broad lower tier with a ledge
                lift = top * .45 * (1 - TerrainDetail.smooth(r * 1.45 - 1.5, r * 1.45 + .5, d))
                    + top * .55 * (1 - TerrainDetail.smooth(r * .8 - 1.5, r * .8 + .5, d));
            }
            out = Math.max(out, h + lift);
        }
        return out;
    }

    // ---------------------------------------------------------------- oases
    /** Normalized distance to the nearest desert oasis pool (below 1 inside the pool), else 99. */
    static double oasisDistance(int x, int z, int divisor) {
        final int cell = 280;
        int cx = Math.floorDiv(x, cell), cz = Math.floorDiv(z, cell);
        double best = 99;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            long hsh = hash(cx + dx, cz + dz, 1010);
            if (unit(hsh, 0) > .6) continue;
            double px = (cx + dx) * cell + 80 + unit(hsh, 1) * (cell - 160);
            double pz = (cz + dz) * cell + 80 + unit(hsh, 2) * (cell - 160);
            double radius = 13 + 9 * unit(hsh, 3);
            double d = Math.hypot(x - px, z - pz);
            if (d > radius * 3.2) continue;
            int pmx = MapLayout.mapX((int) px, (int) pz, divisor), pmz = MapLayout.mapZ((int) px, (int) pz, divisor);
            float ph = TerrainMap.height(pmx, pmz);
            if (ph < 65.5 || ph > 140 || MapClimate.select(pmx, pmz, false, false) != LandBiome.DESERT) continue;
            best = Math.min(best, d * (1 + .14 * TerrainDetail.noise(x / 9., z / 9., 1011)) / radius);
        }
        return best;
    }
    /** A sheltered hollow between the dunes with a spring-fed pool that floods to sea level. */
    private static double oases(int x, int z, double h, LandBiome biome, int divisor) {
        // The site is chosen in desert; the hollow spans whatever ground lies around it.
        if (biome.snowy() || h > 140) return h;
        double t = oasisDistance(x, z, divisor);
        if (t >= 3.2) return h;
        double floor = 64.6 + .8 * TerrainDetail.noise(x / 13., z / 13., 1012);
        double basin = 1 - TerrainDetail.smooth(1.5, 3.2, t);
        double out = h + (floor - h) * basin;
        return out - 6.5 * (1 - TerrainDetail.smooth(.6, 1, t));
    }

    // ---------------------------------------------------------------- volcanoes
    /**
     * Stratovolcanoes rebuilt as clean cones: concave flanks, radial gullies, a rimmed summit
     * crater holding a flat lava lake. Centres and sizes are in map blocks.
     */
    record Cone(double cx, double cz, double radius, double relief, double megaRelief, double crater) {}
    static final Cone PYRE = new Cone(TerrainMap.X0 + 1517 * 16 + 8, TerrainMap.Z0 + 1373 * 16 + 8, 1450, 118, 360, .1);
    private static final Cone[] CONES = { PYRE };
    /** {weight, normalized radius, crater-normalized radius} on the nearest cone, or null. */
    public static double[] coneAt(int mx, int mz) {
        for (Cone c : CONES) {
            double[] k = cone(mx, mz, c);
            if (k != null) return k;
        }
        return null;
    }
    /**
     * Cooled lava flows down the cone, 0..1. They follow the old drainage lines, which used to
     * hold sea-level river trenches: lava runs where water would.
     */
    public static double lavaFlow(int mx, int mz) {
        double[] k = coneAt(mx, mz);
        if (k == null || k[0] <= .3 || k[2] < 1.25) return 0;
        double v = Math.log1p(TerrainMap.drainage(mx, mz) / 32.0);
        // Flows thin out downslope as they spread, and stop at the shore.
        return TerrainDetail.smooth(.55, 1.05, v) * (1 - TerrainDetail.smooth(.97, 1.08, k[1]))
            * TerrainDetail.smooth(1.25, 1.6, k[2]);
    }
    /** {weight, normalized radius u, crater-normalized radius} of the nearest cone, or null. */
    private static double[] cone(int mx, int mz, Cone c) {
        double dx = mx - c.cx, dz = mz - c.cz, d = Math.hypot(dx, dz);
        if (d > c.radius * 1.25) return null;
        double ax = d < 1 ? 1 : dx / d, az = d < 1 ? 0 : dz / d;
        // An irregular outline: the radius varies smoothly with direction.
        double outline = c.radius * (1 + .14 * TerrainDetail.noise(ax * 1.6 + 7, az * 1.6 - 3, 1020)
            + .05 * TerrainDetail.noise(ax * 5 + 2, az * 5 + 9, 1021));
        double u = d / outline;
        return new double[]{1 - TerrainDetail.smooth(.78, 1.08, u), u, u / c.crater};
    }
    private static double volcanoes(int mx, int mz, double h, boolean mega, int divisor) {
        for (Cone c : CONES) {
            double[] k = cone(mx, mz, c);
            if (k == null || k[0] <= 0) continue;
            double u = k[1], uc = k[2], rc = c.crater;
            double relief = (mega ? c.megaRelief : c.relief) * Math.sqrt(1.0 / divisor);
            // Concave flanks rising to the crater rim.
            double flank = Math.pow(Math.clamp((1 - u) / (1 - rc), 0, 1), 1.75);
            double rim = 66 + relief;
            double target = 66 + relief * flank;
            if (uc < 1) {
                // Inner wall and a flat crater floor; the floor holds the lava lake.
                double depth = Math.max(10, .2 * relief);
                target = rim - depth * (1 - TerrainDetail.smooth(.55, 1, uc));
            } else {
                double dx = mx - c.cx, dz = mz - c.cz, d = Math.max(1, Math.hypot(dx, dz));
                double ax = dx / d, az = dz / d;
                // Radial gullies that wander slightly downslope, deepest on the middle flanks.
                double g = TerrainDetail.noise(ax * 4.2 + .7 * u, az * 4.2 - .7 * u, 1022)
                    + .25 * TerrainDetail.noise(ax * 11 + 1.5 * u, az * 11 - 1.5 * u, 1023);
                double gully = Math.pow(1 - TerrainDetail.smooth(0, .55, Math.abs(g)), 1.5);
                double mid = TerrainDetail.smooth(rc, rc + .12, u) * (1 - TerrainDetail.smooth(.6, .95, u));
                double rough = TerrainDetail.noise(mx / 90., mz / 90., 1024) + .5 * TerrainDetail.noise(mx / 31., mz / 31., 1025);
                target += relief * (-.075 * gully * mid + .02 * rough * (1 - u));
                // A rim that is a little higher on one side, as eroded rims are.
                target += relief * .05 * (1 - TerrainDetail.smooth(1, 1.6, uc)) * TerrainDetail.noise(ax * 2, az * 2, 1026);
                // Lava flows stand a little proud of the flank, with a convex tongue.
                target += 2.4 * Math.sqrt(lavaFlow(mx, mz));
            }
            h = h + (target - h) * k[0];
        }
        return h;
    }
    /** Shared boundary for the density and post-carving passes. */
    static boolean underCrater(int x, int z, int divisor) {
        // Includes the warped map offset and the irregular outer rim.
        if (Math.abs(x*divisor-PYRE.cx) > 340 || Math.abs(z*divisor-PYRE.cz) > 340) return false;
        double[] k = coneAt(MapLayout.mapX(x,z,divisor), MapLayout.mapZ(x,z,divisor));
        return k != null && k[2] <= 1.4;
    }
    /** True inside a summit crater lava lake (map coordinates). */
    static boolean craterLava(int mx, int mz) {
        for (Cone c : CONES) {
            double[] k = cone(mx, mz, c);
            if (k != null && k[2] < .48) return true;
        }
        return false;
    }
    /** True on a rebuilt cone, where the authored lava corridors no longer fit the slopes. */
    public static boolean onCone(int mx, int mz) {
        for (Cone c : CONES) {
            double[] k = cone(mx, mz, c);
            if (k != null && k[0] > .3) return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- underground rivers
    /**
     * Normalized distance from an underground river's centre line (below 1 inside the tunnel),
     * or a large value where there is none. Tunnels run at sea level under hills and mountains
     * and open into gorges and surface channels where the land drops.
     */
    static double tunnel(int mx, int mz, float h, int divisor) {
        if (h < 66 || onCone(mx, mz) || Geothermal.field(mx, mz) > 0) return 99;
        float h0 = TerrainMap.height(mx, mz);
        if (h0 < 66) return 99;
        double hills = (TerrainMap.height(mx + 180, mz) + TerrainMap.height(mx - 180, mz)
            + TerrainMap.height(mx, mz + 180) + TerrainMap.height(mx, mz - 180) + 2 * h0) / 6;
        double karst = TerrainDetail.smooth(86, 108, hills);
        if (karst <= .25) return 99;
        double d = lineDistance(mx, mz, 1500, 990, divisor);
        // At least 5 blocks either side, wider than a 4-block density cell, so corners see it.
        double width = 7 + 2 * TerrainDetail.noise(mx / 420., mz / 420., 991);
        return d / width;
    }
    /** Density override for a sea-level river tunnel; positive outside the tunnel. */
    public static float tunnelDensity(double t, int y) {
        if (t >= 1) return Float.MAX_VALUE;
        double floor = TUNNEL_FLOOR + 7 * t * t, ceiling = TUNNEL_CEILING - 12 * t * t;
        return (float) (-Math.min(y - floor, ceiling - y) / 4);
    }

    // ---------------------------------------------------------------- helpers
    /** Distance in world blocks to the zero line of a warped noise field. */
    private static double lineDistance(int mx, int mz, double scale, long salt, int divisor) {
        double n = lineNoise(mx, mz, scale, salt);
        double gx = lineNoise(mx + divisor, mz, scale, salt) - n;
        double gz = lineNoise(mx, mz + divisor, scale, salt) - n;
        return Math.abs(n) / Math.max(1e-6, Math.hypot(gx, gz));
    }
    private static double lineNoise(double mx, double mz, double scale, long salt) {
        double wx = mx + .3 * scale * TerrainDetail.noise(mx / (scale * .45), mz / (scale * .45), salt + 1);
        double wz = mz + .3 * scale * TerrainDetail.noise(mx / (scale * .45), mz / (scale * .45), salt + 2);
        return TerrainDetail.noise(wx / scale, wz / scale, salt) + .3 * TerrainDetail.noise(wx / (scale * .37), wz / (scale * .37), salt + 3);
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
