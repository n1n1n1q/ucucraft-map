package sea;

/**
 * Climate-driven land biome layout.
 *
 * Temperature follows latitude: the south edge of the map (positive Z) is hot and the
 * north edge is cold. Altitude cools the result. Moisture comes from broad noise plus a
 * bias from the authored region, so wet regions such as Blackmere stay wet in any band.
 * Authored rock, mesa and volcanic regions keep barren biomes that suit their palettes.
 *
 * Heat bands, north to south:
 *   below .12  polar          snowy plains, ice spikes, snowy taiga
 *   .12–.22   subarctic      snowy taiga, snowy plains, grove
 *   .22–.32   boreal         taiga, old-growth spruce and pine taiga
 *   .32–.42   cool temperate dappled (autumn) forest, old-growth pine taiga, meadow
 *   .42–.58   temperate      forest, birch, flower forest, plains, dark forest, swamp, cherry grove
 *   .58–.68   warm temperate plains, sunflower plains, forest, swamp, savanna
 *   .68–.80   subtropical    savanna, savanna plateau, desert, sparse jungle, mangrove swamp
 *   above .80 tropical       jungle, bamboo jungle, sparse jungle, desert, mangrove swamp
 */
public final class MapClimate {
    private MapClimate() {}

    /** Surface treatment applied by {@link RegionalSurface} to soft (grass, sand or mud) palettes. */
    public enum Surface { GRASS, DRY, GRAVELLY, PODZOL, SNOW, SAND, RED_SAND, MUD, MYCELIUM, STONE, SHORE }

    public enum LandBiome {
        SNOWY_PLAINS("snowy_plains",Surface.GRASS,null), ICE_SPIKES("ice_spikes",Surface.SNOW,SNOWY_PLAINS),
        SNOWY_TAIGA("snowy_taiga",Surface.GRASS,SNOWY_PLAINS), SNOWY_BEACH("snowy_beach",Surface.SAND,SNOWY_PLAINS),
        GROVE("grove",Surface.GRASS,SNOWY_TAIGA), SNOWY_SLOPES("snowy_slopes",Surface.SNOW,SNOWY_PLAINS),
        FROZEN_PEAKS("frozen_peaks",Surface.SNOW,SNOWY_SLOPES), JAGGED_PEAKS("jagged_peaks",Surface.SNOW,FROZEN_PEAKS),
        TAIGA("taiga",Surface.GRASS,null), OLD_GROWTH_SPRUCE_TAIGA("old_growth_spruce_taiga",Surface.PODZOL,TAIGA),
        OLD_GROWTH_PINE_TAIGA("old_growth_pine_taiga",Surface.PODZOL,TAIGA),
        FOREST("forest",Surface.GRASS,null), DAPPLED_FOREST("dappled_forest",Surface.GRASS,FOREST),
        BIRCH_FOREST("birch_forest",Surface.GRASS,FOREST),
        OLD_GROWTH_BIRCH_FOREST("old_growth_birch_forest",Surface.GRASS,BIRCH_FOREST),
        FLOWER_FOREST("flower_forest",Surface.GRASS,FOREST), DARK_FOREST("dark_forest",Surface.GRASS,FOREST),
        PALE_GARDEN("pale_garden",Surface.GRASS,DARK_FOREST),
        PLAINS("plains",Surface.GRASS,null), SUNFLOWER_PLAINS("sunflower_plains",Surface.GRASS,PLAINS),
        MEADOW("meadow",Surface.GRASS,PLAINS), CHERRY_GROVE("cherry_grove",Surface.GRASS,MEADOW),
        SWAMP("swamp",Surface.GRASS,null), MANGROVE_SWAMP("mangrove_swamp",Surface.MUD,SWAMP),
        WINDSWEPT_HILLS("windswept_hills",Surface.GRASS,null),
        WINDSWEPT_FOREST("windswept_forest",Surface.GRASS,WINDSWEPT_HILLS),
        WINDSWEPT_GRAVELLY_HILLS("windswept_gravelly_hills",Surface.GRAVELLY,WINDSWEPT_HILLS),
        STONY_PEAKS("stony_peaks",Surface.STONE,WINDSWEPT_HILLS),
        SAVANNA("savanna",Surface.DRY,null), SAVANNA_PLATEAU("savanna_plateau",Surface.DRY,SAVANNA),
        WINDSWEPT_SAVANNA("windswept_savanna",Surface.DRY,SAVANNA),
        DESERT("desert",Surface.SAND,null), BADLANDS("badlands",Surface.RED_SAND,DESERT),
        WOODED_BADLANDS("wooded_badlands",Surface.RED_SAND,BADLANDS),
        ERODED_BADLANDS("eroded_badlands",Surface.RED_SAND,BADLANDS),
        JUNGLE("jungle",Surface.GRASS,null), SPARSE_JUNGLE("sparse_jungle",Surface.GRASS,JUNGLE),
        BAMBOO_JUNGLE("bamboo_jungle",Surface.PODZOL,JUNGLE),
        BEACH("beach",Surface.SAND,null), STONY_SHORE("stony_shore",Surface.SHORE,BEACH),
        MUSHROOM_FIELDS("mushroom_fields",Surface.MYCELIUM,PLAINS);

        public final String id;
        public final Surface surface;
        /** Used when a game release lacks this biome. */
        public final LandBiome fallback;
        LandBiome(String id,Surface surface,LandBiome fallback){this.id="minecraft:"+id;this.surface=surface;this.fallback=fallback;}
        public boolean badlands(){return this==BADLANDS||this==WOODED_BADLANDS||this==ERODED_BADLANDS;}
        /** Biomes cold enough for vanilla snow cover at sea level. */
        public boolean snowy(){
            return surface==Surface.SNOW||this==SNOWY_PLAINS||this==SNOWY_TAIGA||this==GROVE||this==SNOWY_BEACH;
        }
    }

    // Authored region groups (indices into world_data_meta.json biome_keys).
    static boolean hard(int region){
        return switch(region){case 11,13,14,16,20,26 -> true; default -> false;};
    }
    static double rockiness(int mx,int mz){
        return TerrainDetail.noise(mx/1600.,mz/1600.,1300)+.45*TerrainDetail.noise(mx/450.,mz/450.,1301);
    }
    static boolean mesa(int region){return region==8||region==12||region==21;}
    static boolean volcanic(int region){return region==19||region==22;}
    static boolean glacial(int region){return region==5||region==30;}
    /** Whether the surface rule should lay this biome's ground instead of the authored palette top. */
    public static boolean follows(int region,LandBiome biome){
        if(region==19)return fertile(biome);
        return !volcanic(region) && !hard(region) && !(mesa(region) && biome.badlands())
            && !(glacial(region) && biome.snowy());
    }
    /** Kharadun is dormant: below its bare summit the old volcanic soil carries the climate's own ground. */
    static boolean fertile(LandBiome biome){
        return biome!=LandBiome.STONY_PEAKS && biome!=LandBiome.BADLANDS;
    }
    private static double wetBias(int region){
        return switch(region){
            case 3 -> .45;          // Blackmere fen
            case 27 -> .5;          // Mirewood
            case 23 -> .35;         // Verdhollow rainforest
            case 17 -> .3;          // Whisperdeep
            case 1 -> .12;          // Westwood
            case 9 -> -.6;          // Dunesea
            case 10 -> -.2;         // Emberleaf grassland
            case 0 -> -.2;          // Heartland meadows
            default -> 0;
        };
    }

    /** Moisture: broad noise plus the authored region's bias. */
    public static double wetness(int mx,int mz){
        return wetness(mx,mz,TerrainMap.biome(mx,mz));
    }
    /** Moisture for a known region; also used by the offline bake, which has no loaded map. */
    static double wetness(int mx,int mz,int region){
        return .75*TerrainDetail.noise(mx/1350.,mz/1350.,804)+.3*TerrainDetail.noise(mx/430.,mz/430.,808)
            +wetBias(region);
    }
    /** Latitude temperature, before altitude: 0 at the north edge, 1 at the south edge. */
    public static double warmth(int mx,int mz){
        double latitude = (mz-(double)TerrainMap.Z0)/(TerrainMap.HEIGHT*16)
            +.045*TerrainDetail.noise(mx/1760.,mz/1760.,803);
        return latitude + (.55 - latitude) * mushroomShelter(mx,mz);
    }
    // Rounded envelope around the entire Mooshroom archipelago, including its offshore
    // skerries. Pure map coordinates so the offline ocean bake and runtime agree.
    static double mushroomShelter(int mx,int mz){
        double dx=Math.max(0,Math.abs(mx-13952)-1300);
        double dz=Math.max(0,Math.abs(mz+9896)-850);
        if(dx>780 || dz>780)return 0;
        return 1-TerrainDetail.smooth(420,780,Math.hypot(dx,dz));
    }
    public static double heat(int mx,int mz,float altitude){
        return warmth(mx,mz)+.02*TerrainDetail.noise(mx/310.,mz/310.,807)-Math.max(0,altitude-95)/900.;
    }

    /**
     * Picks the land biome at map coordinates. The altitude classes use the authored
     * full-scale height, so every preset (compact or Mega) shares one biome layout.
     * {@code coast} marks low land next to the sea; {@code cliff} marks a steeper coast.
     */
    public static LandBiome select(int mx,int mz,boolean coast,boolean cliff){
        return select(mx,mz,coast,cliff,false);
    }
    /**
     * As {@link #select(int,int,boolean,boolean)}; {@code riverbank} marks low land beside river
     * water. A river crossing dry country gets a green strip along its banks, like the Nile.
     */
    public static LandBiome select(int mx,int mz,boolean coast,boolean cliff,boolean riverbank){
        LandBiome b=climate(mx,mz,coast,cliff);
        if(riverbank && !coast && (b==LandBiome.DESERT || b.badlands()) && !volcanic(TerrainMap.biome(mx,mz)))
            return LandBiome.SAVANNA;
        return b;
    }
    private static LandBiome climate(int mx,int mz,boolean coast,boolean cliff){
        int region=TerrainMap.biome(mx,mz);
        float h=TerrainMap.height(mx,mz);
        double heat=heat(mx,mz,h);
        double wet=wetness(mx,mz);
        double patch=TerrainDetail.noise(mx/640.,mz/640.,809)*.75+TerrainDetail.noise(mx/230.,mz/230.,811)*.25;
        double variant=TerrainDetail.noise(mx/900.,mz/900.,810);
        double rough=0;
        if(h>105){
            double dx=TerrainMap.height(mx+48,mz)-TerrainMap.height(mx-48,mz);
            double dz=TerrainMap.height(mx,mz+48)-TerrainMap.height(mx,mz-48);
            rough=Math.hypot(dx,dz)/96;
        }
        boolean rugged=rough>.3;

        if(region==28)return LandBiome.MUSHROOM_FIELDS;
        if(region==24)return LandBiome.BEACH;
        if(region==17 && !coast)return LandBiome.DARK_FOREST;
        // Keep a continuous dune field across the ridges. Only real river banks go green.
        if(region==9 && !coast)return LandBiome.DESERT;
        if(coast){
            // The northern winter reaches the waterline: snowy beaches, rocky or not.
            if(warmth(mx,mz)<.25 && !volcanic(region))return LandBiome.SNOWY_BEACH;
            if(cliff||hard(region)||mesa(region)||volcanic(region))return LandBiome.STONY_SHORE;
            // Rocky stretches break up the beaches: long sections of stony shore, more of them on
            // rugged and cold coasts, a few on every continent.
            double rocky=rockiness(mx,mz)
                +(rough>.2?.3:0)+(heat<.35?.15:0);
            if(rocky>.28)return LandBiome.STONY_SHORE;
            if(heat<.22)return LandBiome.SNOWY_BEACH;
            if(heat>.7 && wet>.2)return LandBiome.MANGROVE_SWAMP;
            return LandBiome.BEACH;
        }
        // Kharadun's geothermal valley: bare sinter and sulfur ground.
        if(region==19 && Geothermal.inField(mx,mz))return LandBiome.STONY_PEAKS;
        // Volcanic ground stays bare and free of snow: warm stony slopes, hot ash in the south.
        // Pyre is active and bare to the shore; dormant Kharadun is bare only above its tree line.
        if(region==19 && (h>155 || rugged))return LandBiome.STONY_PEAKS;
        if(region==22)return heat>.68 ? LandBiome.BADLANDS : LandBiome.STONY_PEAKS;
        // Summits above the tree line.
        // Ice and snow only where it is really cold, or on the very highest summits of the cool
        // belt; elsewhere bare rock on the crags and alpine meadow on the broad tops.
        if(h>188 || (h>165 && rough>.45)){
            if(heat<.3 || (heat<.42 && h>250))return rough>.35 ? LandBiome.JAGGED_PEAKS : LandBiome.FROZEN_PEAKS;
            if(mesa(region) && heat>.58)return LandBiome.ERODED_BADLANDS;
            return rough>.25 ? LandBiome.STONY_PEAKS : LandBiome.MEADOW;
        }
        if(region==25)return LandBiome.PALE_GARDEN;
        if(region==30 && heat<.22)return LandBiome.ICE_SPIKES;
        // Mirewood is a warm mire: swamp and mangrove lowland, wet forest on the rises.
        if(region==27 && heat>=.42){
            if(h<72)return heat>.7 && patch>-.2 ? LandBiome.MANGROVE_SWAMP : LandBiome.SWAMP;
            if(heat>.68)return patch>.25 ? LandBiome.JUNGLE : LandBiome.SPARSE_JUNGLE;
            return LandBiome.DARK_FOREST;
        }

        if(mesa(region)){
            if(heat>=.58){
                if(patch<-.24 && h<135)return LandBiome.DESERT;
                if(rugged || h>135 || patch>.35)return LandBiome.ERODED_BADLANDS;
                return h>100 && wet>-.25 ? LandBiome.WOODED_BADLANDS : LandBiome.BADLANDS;
            }
            // Cooler mesas: banded rock under the local climate's ground, bare where rugged.
            if(rugged && heat>=.22)return LandBiome.WINDSWEPT_GRAVELLY_HILLS;
        }
        if(hard(region))return barren(heat,wet,h);
        if(glacial(region) && heat<.22)
            return h>150 ? LandBiome.SNOWY_SLOPES : wet>.3 && patch>0 ? LandBiome.ICE_SPIKES : LandBiome.SNOWY_PLAINS;

        boolean high=h>150, upland=h>112, gentle=!rugged;
        if(heat<.12){
            if(high)return LandBiome.SNOWY_SLOPES;
            if(wet>.3 && patch>.15)return LandBiome.ICE_SPIKES;
            if(upland && wet>.1)return LandBiome.GROVE;
            return wet>.25 ? LandBiome.SNOWY_TAIGA : LandBiome.SNOWY_PLAINS;
        }
        if(heat<.22){
            if(high)return wet>.1 && gentle ? LandBiome.GROVE : LandBiome.SNOWY_SLOPES;
            if(upland)return wet>-.15 ? LandBiome.GROVE : LandBiome.SNOWY_PLAINS;
            // Open snowy plains on the drier half of the subarctic lowlands.
            return wet>.05 && patch>-.35 ? LandBiome.SNOWY_TAIGA : LandBiome.SNOWY_PLAINS;
        }
        if(heat<.32){
            if(high)return wet>0 && gentle ? LandBiome.GROVE : LandBiome.SNOWY_SLOPES;
            if(upland && rugged)return wet>-.2 ? LandBiome.WINDSWEPT_FOREST : LandBiome.WINDSWEPT_GRAVELLY_HILLS;
            if(wet>.3)return LandBiome.OLD_GROWTH_SPRUCE_TAIGA;
            if(wet>.05 && patch>.2)return LandBiome.OLD_GROWTH_PINE_TAIGA;
            return LandBiome.TAIGA;
        }
        if(heat<.42){
            // The autumn belt: Dappled Forest between the taiga and the deciduous forests.
            // Where only the altitude makes it cool, windswept biomes would take vanilla snow at
            // modest in-game heights; mountain taiga, meadow and bare rock stay snow-free there.
            boolean temperate=warmth(mx,mz)>.42;
            if(high)return rugged ? (temperate ? LandBiome.STONY_PEAKS : LandBiome.WINDSWEPT_HILLS)
                : wet>-.1 ? (temperate ? LandBiome.TAIGA : LandBiome.WINDSWEPT_FOREST) : LandBiome.MEADOW;
            if(upland && rugged)return wet>-.2 ? (temperate ? LandBiome.TAIGA : LandBiome.WINDSWEPT_FOREST)
                : (temperate ? LandBiome.MEADOW : LandBiome.WINDSWEPT_HILLS);
            if(wet>.38 && heat<.37 && patch<-.1)return LandBiome.OLD_GROWTH_PINE_TAIGA;
            if(wet<-.35)return upland ? LandBiome.MEADOW : LandBiome.PLAINS;
            return LandBiome.DAPPLED_FOREST;
        }
        if(heat<.58){
            if(high||upland){
                // Windswept biomes take vanilla snow on high ground; on the warmer half of the
                // belt rugged uplands are wooded or open instead, so no stray white patches.
                if(rugged && heat<.47)return wet>.05 ? LandBiome.WINDSWEPT_FOREST : wet<-.3 ? LandBiome.WINDSWEPT_GRAVELLY_HILLS : LandBiome.WINDSWEPT_HILLS;
                if(rugged)return wet>.05 ? LandBiome.FOREST : LandBiome.MEADOW;
                if(patch>.28 && heat>.45)return LandBiome.CHERRY_GROVE;
                if(wet<.15 || high)return LandBiome.MEADOW;
            }
            if(wet>.32 && h<72)return LandBiome.SWAMP;
            if(wet>.45)return LandBiome.DARK_FOREST;
            if(wet<-.12)return patch>.3 ? LandBiome.SUNFLOWER_PLAINS : LandBiome.PLAINS;
            if(region==4 || variant>.3)return patch>.25 ? LandBiome.OLD_GROWTH_BIRCH_FOREST : LandBiome.BIRCH_FOREST;
            if(patch<-.3)return LandBiome.FLOWER_FOREST;
            return LandBiome.FOREST;
        }
        if(heat<.68){
            if(high)return rugged ? LandBiome.WINDSWEPT_HILLS : wet<-.1 ? LandBiome.SAVANNA_PLATEAU : LandBiome.MEADOW;
            if(wet>.3 && h<72)return LandBiome.SWAMP;
            if(wet>.48)return LandBiome.DARK_FOREST;
            if(wet>.12)return patch<-.3 ? LandBiome.FLOWER_FOREST : LandBiome.FOREST;
            if(wet<-.3)return upland ? LandBiome.SAVANNA_PLATEAU : LandBiome.SAVANNA;
            return patch>.28 ? LandBiome.SUNFLOWER_PLAINS : LandBiome.PLAINS;
        }
        if(heat<.8){
            if(high||(upland && rugged))return wet>.35 ? LandBiome.SPARSE_JUNGLE : LandBiome.WINDSWEPT_SAVANNA;
            if(wet>.3 && h<68)return LandBiome.MANGROVE_SWAMP;
            if(wet>.48)return LandBiome.JUNGLE;
            if(wet>.22)return LandBiome.SPARSE_JUNGLE;
            if(wet<-.32)return LandBiome.DESERT;
            return upland ? LandBiome.SAVANNA_PLATEAU : LandBiome.SAVANNA;
        }
        if(high)return wet>0 ? LandBiome.JUNGLE : LandBiome.WINDSWEPT_SAVANNA;
        if(wet>.2 && h<68)return LandBiome.MANGROVE_SWAMP;
        if(wet>.02)return patch>.3 ? LandBiome.BAMBOO_JUNGLE : LandBiome.JUNGLE;
        if(wet>-.2)return LandBiome.SPARSE_JUNGLE;
        if(wet<-.4)return LandBiome.DESERT;
        return upland ? LandBiome.SAVANNA_PLATEAU : LandBiome.SAVANNA;
    }

    /** Biomes for bare-rock regions, whose palettes do not grow grass. */
    private static LandBiome barren(double heat,double wet,float h){
        if(heat<.22)return h>140 ? LandBiome.SNOWY_SLOPES : LandBiome.SNOWY_PLAINS;
        if(heat<.32)return h>150 ? LandBiome.SNOWY_SLOPES : LandBiome.WINDSWEPT_GRAVELLY_HILLS;
        if(heat<.62)return wet<-.1 || h<80 ? LandBiome.WINDSWEPT_GRAVELLY_HILLS : LandBiome.WINDSWEPT_HILLS;
        return LandBiome.STONY_PEAKS;
    }
}
