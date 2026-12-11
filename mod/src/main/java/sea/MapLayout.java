package sea;

import com.mojang.serialization.Codec;

/** World-space layout shared by terrain, biomes, materials and pregeneration bounds. */
public final class MapLayout {
    public static final Codec<Integer> SCALE_CODEC = Codec.INT.validate(v ->
        v == 1 || v == 2 || v == 3 || v == 4 ? com.mojang.serialization.DataResult.success(v) :
        com.mojang.serialization.DataResult.error(() -> "Map divisor must be 1, 2, 3 or 4"));
    private MapLayout() {}
    public static int mapX(int x,int z,int divisor) {
        if(divisor==1)return x;
        return x*divisor+(int)Math.round(64*TerrainDetail.noise(x*divisor/420.0,z*divisor/420.0,TerrainDetail.SEED+211));
    }
    public static int mapZ(int x,int z,int divisor) {
        if(divisor==1)return z;
        return z*divisor+(int)Math.round(64*TerrainDetail.noise(x*divisor/420.0,z*divisor/420.0,TerrainDetail.SEED+212));
    }
    public static double weight(int x,int z,int divisor) {
        // Keep the map bounds rectangular, regardless of coastal warping.
        return TerrainMap.weight(x*divisor,z*divisor);
    }
    private static final class Column {
        final long[] keys=new long[2048]; final int[] salts=new int[2048];
        final float[] heights=new float[2048]; final double[] tunnels=new double[2048];
    }
    private static final ThreadLocal<Column> COLUMNS=ThreadLocal.withInitial(Column::new);
    private static int slot(int x,int z,int salt){return (int)(((x*73428767L)^(z*912931L)^(salt*0x9E3779B1L))&2047);}
    /** Final surface height, including landforms (plateaus, canyons, dunes, ponds, pillars). */
    public static float height(int x,int z,boolean mega,int divisor) {
        Column c=COLUMNS.get();
        int salt=(mega?8:0)|divisor, i=slot(x,z,salt);
        long key=((long)x<<32)^(z&0xffffffffL);
        if(c.keys[i]==key && c.salts[i]==salt)return c.heights[i];
        float base=baseHeight(x,z,mega,divisor);
        int mx=mapX(x,z,divisor),mz=mapZ(x,z,divisor);
        float h=Landforms.apply(x,z,mx,mz,base,mega,divisor);
        c.keys[i]=key;c.salts[i]=salt;c.heights[i]=h;c.tunnels[i]=Landforms.tunnel(mx,mz,h,divisor);
        return h;
    }
    /** Normalized distance from an underground river axis; below 1 inside the tunnel. */
    public static double tunnel(int x,int z,boolean mega,int divisor) {
        height(x,z,mega,divisor);
        return COLUMNS.get().tunnels[slot(x,z,(mega?8:0)|divisor)];
    }
    /** Eroded map height before landforms; decides coastlines and open water. */
    public static float baseHeight(int x,int z,boolean mega,int divisor) {
        int mx=mapX(x,z,divisor),mz=mapZ(x,z,divisor);
        float h=sample(mx,mz,mega);
        if(divisor==1)return h;
        // A small footprint softens narrow, jagged islets without flattening continents.
        int r=divisor*4;
        h=(4*h+sample(mx-r,mz,mega)+sample(mx+r,mz,mega)+sample(mx,mz-r,mega)+sample(mx,mz+r,mega))/8;
        // Compress relief with horizontal scale; avoid needle-like compact mountains.
        return h>63 ? 63+(h-63)*(float)Math.sqrt(1.0/divisor) : h;
    }
    private static float sample(int x,int z,boolean mega) {
        return mega?TerrainMap.megaHeight(x,z):TerrainMap.height(x,z);
    }
    /** Land biome at world coordinates; shared by the biome source and the surface rule. */
    public static MapClimate.LandBiome landBiome(int x,int z,boolean mega,int divisor) {
        return landBiome(x,z,mega,divisor,baseHeight(x,z,mega,divisor));
    }
    private static final MapClimate.LandBiome[] BIOMES=MapClimate.LandBiome.values();
    /** Per-thread column cache: biome and surface queries repeat for every Y in a column. */
    private static final ThreadLocal<long[]> BIOME_CACHE=ThreadLocal.withInitial(()->new long[2048]);
    public static MapClimate.LandBiome landBiome(int x,int z,boolean mega,int divisor,float height) {
        long[] cache=BIOME_CACHE.get();
        long key=((long)x<<32)^(z&0xffffffffL);
        int salt=(mega?8:0)|divisor;
        int slot=(int)(((x*73428767L)^(z*912931L)^salt)&1023)*2;
        if(cache[slot]==key && (cache[slot+1]>>>8)==salt+1)return BIOMES[(int)(cache[slot+1]&63)];
        boolean[] bank={false};
        var biome=computeLandBiome(x,z,mega,divisor,height,bank);
        cache[slot]=key; cache[slot+1]=((long)(salt+1)<<8)|biome.ordinal()|(bank[0]?64:0);
        return biome;
    }
    /** Low land within ~14 blocks of river water (the green strip along rivers in dry country). */
    public static boolean riverbank(int x,int z,boolean mega,int divisor) {
        landBiome(x,z,mega,divisor);
        long[] cache=BIOME_CACHE.get();
        int salt=(mega?8:0)|divisor;
        int slot=(int)(((x*73428767L)^(z*912931L)^salt)&1023)*2;
        return (cache[slot+1]&64)!=0;
    }
    private static MapClimate.LandBiome computeLandBiome(int x,int z,boolean mega,int divisor,float height,boolean[] bank) {
        int mx=mapX(x,z,divisor),mz=mapZ(x,z,divisor);
        boolean coast=false, river=false;
        // Beaches: low land within a few blocks of open water (rivers excluded), in world blocks.
        // River banks: low land near river water, for the green strip through dry country.
        if(height<74) for(int[] d:SHORE_PROBES) {
            int px=x+d[0],pz=z+d[1];
            if(baseHeight(px,pz,mega,divisor)>=62.5f)continue;
            boolean isRiver=TerrainMap.ocean(mapX(px,pz,divisor),mapZ(px,pz,divisor))==5;
            if(isRiver)river=true;
            else if(height<70){coast=true;break;}
        }
        bank[0]=river && !coast;
        return MapClimate.select(mx,mz,coast,height>=66.5f,bank[0]);
    }
    // Wide, beta-style beaches: low land up to ~15 blocks from open water.
    private static final int[][] SHORE_PROBES={{8,0},{-8,0},{0,8},{0,-8},{15,0},{-15,0},{0,15},{0,-15},
        {11,11},{-11,-11},{11,-11},{-11,11}};
    public static boolean cold(int x,int z,int divisor) {
        return MapClimate.warmth(mapX(x,z,divisor),mapZ(x,z,divisor))<.21;
    }
}
