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
    /**
     * Beyond the authored map: SEA_BAND world blocks of open sea at the edge's own water
     * temperature, then SEA_BLEND blocks over which the sea gives way to ordinary terrain,
     * so a world border at the map edge looks out over water to far continents.
     */
    public static final int SEA_BAND = 768, SEA_BLEND = 384, SEA_SHELF = 192;
    /** World blocks beyond the map rectangle (rounded at the corners); 0 inside. */
    public static double outside(int x,int z,int divisor) {
        double mx=x*(double)divisor, mz=z*(double)divisor;
        double dx=Math.max(0,Math.max(TerrainMap.X0-mx, mx-(TerrainMap.X0+TerrainMap.WIDTH*16.0-1)));
        double dz=Math.max(0,Math.max(TerrainMap.Z0-mz, mz-(TerrainMap.Z0+TerrainMap.HEIGHT*16.0-1)));
        return Math.hypot(dx,dz)/divisor;
    }
    public static double weight(int x,int z,int divisor) {
        double d=outside(x,z,divisor);
        return d<=SEA_BAND ? 1 : 1-TerrainDetail.smooth(SEA_BAND,SEA_BAND+SEA_BLEND,d);
    }
    /** Ocean temperature class (0 frozen .. 4 warm) for the sea beyond the map: the nearest edge's. */
    public static int edgeSea(int x,int z,int divisor) {
        int mx=mapX(x,z,divisor),mz=mapZ(x,z,divisor);
        int c=TerrainMap.ocean(mx,mz);
        if(c<=4)return c;
        double w=MapClimate.warmth(Math.clamp(mx,TerrainMap.X0,TerrainMap.X0+TerrainMap.WIDTH*16-1),
                                   Math.clamp(mz,TerrainMap.Z0,TerrainMap.Z0+TerrainMap.HEIGHT*16-1));
        return w<.18?0:w<.36?1:w<.6?2:w<.8?3:4;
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
        float h=outside(x,z,divisor)>0 ? base : Landforms.apply(x,z,mx,mz,base,mega,divisor);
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
        if(divisor==1)return offshore(x,z,1,h);
        // A small footprint softens narrow, jagged islets without flattening continents.
        int r=divisor*4;
        h=(4*h+sample(mx-r,mz,mega)+sample(mx+r,mz,mega)+sample(mx,mz-r,mega)+sample(mx,mz+r,mega))/8;
        // Compress relief with horizontal scale; avoid needle-like compact mountains.
        return offshore(x,z,divisor,h>63 ? 63+(h-63)*(float)Math.sqrt(1.0/divisor) : h);
    }
    /** Past the map edge the ground falls to a deep, gently rolling sea floor. */
    private static float offshore(int x,int z,int divisor,float h) {
        double d=outside(x,z,divisor);
        if(d<=0)return h;
        float floor=(float)(34+3*TerrainDetail.noise(x/97.0,z/97.0,TerrainDetail.SEED+215));
        return h+(floor-h)*(float)TerrainDetail.smooth(0,SEA_SHELF,d);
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
    private static final ThreadLocal<long[]> SHORE_CACHE=ThreadLocal.withInitial(()->new long[2048]);
    private static final double[][] SHORE_RAYS=new double[16][];
    static { for(int i=0;i<16;i++){double a=i*Math.PI/8;SHORE_RAYS[i]=new double[]{Math.cos(a),Math.sin(a)};} }
    /**
     * Rough distance in world blocks to open sea (not rivers) from low land, up to 24; 99 when
     * farther or on high ground. Used to fade beach sand into the ground behind it.
     */
    public static int shoreDistance(int x,int z,boolean mega,int divisor) {
        // Worked out per 2x2 cell; callers dither, so the steps do not show.
        int cx=x>>1, cz=z>>1;
        long[] cache=SHORE_CACHE.get();
        long key=((long)cx<<32)^(cz&0xffffffffL);
        int salt=(mega?8:0)|divisor;
        int slot=(int)(((cx*73428767L)^(cz*912931L)^salt)&1023)*2;
        if(cache[slot]==key && (cache[slot+1]>>>8)==salt+1)return (int)(cache[slot+1]&255);
        int px0=cx*2, pz0=cz*2, best=99;
        if(baseHeight(px0,pz0,mega,divisor)<76) {
            // Quick test on two rings before the full scan.
            boolean near=false;
            for(int i=0;i<16 && !near;i+=2) for(int r:new int[]{12,24})
                if(sea(px0+(int)Math.round(SHORE_RAYS[i][0]*r),pz0+(int)Math.round(SHORE_RAYS[i][1]*r),mega,divisor)){near=true;break;}
            if(near)
                outer: for(int r=3;r<=24;r+=3) for(double[] d:SHORE_RAYS)
                    if(sea(px0+(int)Math.round(d[0]*r),pz0+(int)Math.round(d[1]*r),mega,divisor)){best=r;break outer;}
        }
        cache[slot]=key; cache[slot+1]=((long)(salt+1)<<8)|best;
        return best;
    }
    private static boolean sea(int x,int z,boolean mega,int divisor) {
        return baseHeight(x,z,mega,divisor)<62.5f && TerrainMap.ocean(mapX(x,z,divisor),mapZ(x,z,divisor))!=5;
    }
    /** 0..1: how fully the northern winter holds here, with a ragged edge around warmth 0.2. */
    public static double winter(int x,int z,int divisor) {
        double w=MapClimate.warmth(mapX(x,z,divisor),mapZ(x,z,divisor))+.02*TerrainDetail.noise(x/90.0,z/90.0,TerrainDetail.SEED+460);
        return 1-TerrainDetail.smooth(.235,.265,w);
    }
    public static boolean cold(int x,int z,int divisor) {
        return MapClimate.warmth(mapX(x,z,divisor),mapZ(x,z,divisor))<.21;
    }
}
