package sea;

import java.util.Locale;

/**
 * Ore provinces: which ores each region holds, and how richly.
 *
 * Every vanilla overworld ore feature is scaled by a richness factor (0 = absent, 1 = vanilla,
 * up to 6 for geodes). Richness is the region's entry in {@link #TABLE}, varied by:
 * - districts: broad noise, so parts of one region are richer than others (x0.55..1.45);
 * - sutures: belts where plates collide add gold, copper and redstone across regions;
 * - altitude: gold, emerald and redstone grow richer toward the summits;
 * - kimberlite pipes: diamond-bearing pipes in Deepeye;
 * - the open sea floor: only common ores.
 * Large copper and iron veins appear only where copper or iron is rich.
 */
public final class OreProvinces {
    public enum Ore { COAL, IRON, COPPER, GOLD, REDSTONE, LAPIS, DIAMOND, EMERALD, AMETHYST;
        public final String id = name().toLowerCase(Locale.ROOT);
        public static Ore of(String id) { return valueOf(id.toUpperCase(Locale.ROOT)); }
    }

    /** Region index as in world_data_meta.json; the last row is the open sea floor. */
    static final int OCEAN = 32;
    static final int DEEPEYE = 11;

    //                                  coal iron copp gold reds lapi diam emer amet
    static final double[][] TABLE = {
        /*  0 heartland   */ {2.0, 1.0,  .6,   0,   0,   0,   0,   0,  .3},
        /*  1 westwood    */ {1.5, 1.0,  .6,   0,   0,  .2,   0,   0,  .3},
        /*  2 stormcrown  */ { .5, 1.6, 1.0, 1.2, 1.0,   0,   0, 1.5,  .3},
        /*  3 blackmere   */ {1.6, 1.3,  .3,   0,   0,   0,   0,   0,  .2},
        /*  4 silverbirch */ {1.0, 1.0, 1.0,  .3,   0,  .4,   0,   0,  .3},
        /*  5 glacier     */ { .3,  .6,  .2,   0,   0,   0,   0,  .5,  .2},
        /*  6 snowpine    */ { .8, 1.6,  .5,  .3,  .5,   0,   0,  .5,  .3},
        /*  7 shiverfjord */ { .6, 1.2,  .6,  .4,   0,   0,   0, 1.0,  .3},
        /*  8 sunscar     */ { .2,  .6, 2.4,  .6, 1.8,   0,   0,   0,  .3},
        /*  9 dunesea     */ { .3,  .5,  .8,  .3,   0, 1.0,   0,   0,  .2},
        /* 10 emberleaf   */ {1.0, 1.0,  .6,  .3,  .3,   0,   0,   0,  .3},
        /* 11 deepeye     */ { .3,  .6,  .3,  .2,  .3,   0,  .6,   0, 1.0},
        /* 12 rustreach   */ { .5, 3.0,  .5,  .3,   0,   0,   0,   0,  .3},
        /* 13 marblehold  */ { .3,  .6,  .3,  .2,  .5, 3.0,   0,  .5, 1.0},
        /* 14 beryl       */ { .3, 1.0,  .6, 1.0,  .5,   0,   0, 3.0,  .3},
        /* 15 verdigris   */ { .3, 1.0, 3.0,  .6,  .3,   0,   0,   0,  .3},
        /* 16 wreckers    */ { .6,  .6,  .6,   0,   0,   0,   0,   0,  .2},
        /* 17 whisperdeep */ { .3,  .6,  .3,  .6, 2.0,  .8,  .8,   0, 1.0},
        /* 18 lanternport */ {1.6, 1.0, 1.0,   0,   0,   0,   0,   0,  .3},
        /* 19 kharadun    */ { .2, 1.0, 1.5, 1.6, 1.2,   0,   0,  .6,  .3},
        /* 20 breezespire */ { .4,  .6, 1.6,   0,  .6,   0,   0,  .4,  .3},
        /* 21 aurum       */ { .2,  .5,  .6, 3.0,  .3,   0,   0,   0,  .3},
        /* 22 pyre        */ {   0,  .5,  .6, 1.0, 1.0,   0,  .3,   0,  .3},
        /* 23 verdhollow  */ { .4,  .6, 1.0, 1.0,   0,  .5,   0,  .4,  .3},
        /* 24 coralmere   */ { .2,  .3,  .2,   0,   0,   0,   0,   0,  .1},
        /* 25 palehollow  */ { .6,  .7,  .3,   0, 1.2, 1.2,   0,   0,  .5},
        /* 26 geodehaven  */ { .3,  .7,  .6,  .5,  .3,  .3,  .4,   0, 6.0},
        /* 27 mirewood    */ {1.0, 1.2,  .2,   0,   0,   0,   0,   0,  .1},
        /* 28 mooshroom   */ { .4,  .4,  .2,   0,   0,   0,   0,   0,  .1},
        /* 29 starfall    */ { .2, 2.6,  .3,  .6,  .3,   0, 2.0,   0,  .5},
        /* 30 floes       */ { .2,  .3,  .1,   0,   0,   0,   0,   0,  .1},
        /* 31 skerry      */ { .7,  .8,  .6,   0,   0,   0,   0,   0,  .2},
        /* 32 open sea    */ { .5,  .5,  .5,   0,   0,   0,   0,   0,  .2},
    };

    /** Large veins need at least this richness of their metal. */
    static final double VEIN_THRESHOLD = 1.4;

    private OreProvinces() {}

    /** Richness at world coordinates for a preset; 1 (vanilla) outside the authored map. */
    public static double richness(Ore ore, int x, int z, boolean mega, int divisor) {
        double w = MapLayout.weight(x, z, divisor);
        if (w <= 0) return 1;
        int mx = MapLayout.mapX(x, z, divisor), mz = MapLayout.mapZ(x, z, divisor);
        double r = richnessMap(ore, mx, mz, MapLayout.baseHeight(x, z, mega, divisor) >= 62.5f);
        return w >= 1 ? r : 1 + (r - 1) * w;
    }

    /** Richness at map coordinates; {@code land} says whether the point is above the sea. */
    public static double richnessMap(Ore ore, int mx, int mz, boolean land) {
        int region = land ? TerrainMap.biome(mx, mz) : OCEAN;
        if (region > OCEAN) region = OCEAN;
        double r = TABLE[region][ore.ordinal()];
        if (land) {
            // Only the belt's core carries ore, so its faint edges do not spread traces everywhere.
            double s = TerrainDetail.smooth(.3, .8, suture(mx, mz));
            switch (ore) {
                case GOLD -> r += 1.2 * s;
                case COPPER -> r += 1.0 * s;
                case REDSTONE -> r += .7 * s;
                default -> {}
            }
            if (ore == Ore.GOLD || ore == Ore.EMERALD || ore == Ore.REDSTONE)
                r *= 1 + .8 * TerrainDetail.smooth(120, 260, TerrainMap.height(mx, mz));
            if (ore == Ore.DIAMOND && region == DEEPEYE) r += 5 * pipe(mx, mz);
        }
        // Districts: the same region is richer in some parts than others.
        r *= 1 + .45 * TerrainDetail.noise(mx / 450.0, mz / 450.0, 5100 + ore.ordinal());
        return Math.clamp(r, 0, 6);
    }

    /** The region's base richness from {@link #TABLE}, before districts, belts and altitude. */
    public static double richnessTable(int region, Ore ore) { return TABLE[Math.clamp(region, 0, OCEAN)][ore.ordinal()]; }

    /** Convergent plate belt strength 0..1 at map coordinates. */
    public static double suture(int mx, int mz) {
        return PlateTerrain.suture((mx - TerrainMap.X0) / 16.0, (mz - TerrainMap.Z0) / 16.0);
    }

    /** Kimberlite pipe strength 0..1 (diamond pipes; Deepeye only uses it). */
    public static double pipe(int mx, int mz) {
        return TerrainDetail.smooth(.42, .6, TerrainDetail.noise(mx / 260.0, mz / 260.0, 5150));
    }

    /** Whether a large vein of this metal may form here (world coordinates). */
    public static boolean veins(Ore ore, int x, int z, boolean mega, int divisor) {
        return richness(ore, x, z, mega, divisor) >= VEIN_THRESHOLD;
    }
}
