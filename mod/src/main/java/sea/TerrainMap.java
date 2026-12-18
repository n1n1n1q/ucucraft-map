package sea;

import java.io.*;

/** Immutable chunk-resolution terrain, shared by density and biome samplers. */
public final class TerrainMap {
    public static final int WIDTH = 2560, HEIGHT = 1536, X0 = -16384, Z0 = -12288;
    private static final float[] heights = new float[WIDTH * HEIGHT];
    private static final byte[] biomes = new byte[WIDTH * HEIGHT];
    private static final byte[] oceans = new byte[WIDTH * HEIGHT];
    private static final float[][] profiles = new float[5][WIDTH * HEIGHT];
    private static final float[] erosion = new float[WIDTH * HEIGHT];
    private static final float[] drainage = new float[WIDTH * HEIGHT];
    private static float[] massifs;
    /** Heavily blurred land height: the broad shape of each massif, for highland shelves. */
    private static final float[] envelope = new float[WIDTH * HEIGHT];
    /** Blurred log drainage, for valley widths. */
    private static final float[] valleys = new float[WIDTH * HEIGHT];
    private static final ThreadLocal<ColumnCache> CACHE = ThreadLocal.withInitial(ColumnCache::new);
    private static final class ColumnCache {
        final long[] keys = new long[1024];
        final float[] values = new float[1024];
        final boolean[] present = new boolean[1024];
    }
    static {
        try (var in = new DataInputStream(TerrainMap.class.getResourceAsStream("/sea/terrain.bin"))) {
            if (in.readInt() != 0x53534542 || in.readInt() != WIDTH || in.readInt() != HEIGHT)
                throw new IOException("Invalid Sundered Sea terrain header");
            for (int i = 0; i < heights.length; i++) {
                heights[i] = Float.float16ToFloat(in.readShort());
                biomes[i] = in.readByte();
                oceans[i] = in.readByte();
                profiles[4][i] = in.readUnsignedByte()/255f;
                if (!Float.isFinite(heights[i]) || heights[i] < -63 || heights[i] > 310)
                    throw new IOException("Invalid height at " + i);
            }
            if (in.read() != -1) throw new IOException("Trailing terrain data");
            initializeProfiles();
        } catch (IOException | NullPointerException e) { throw new ExceptionInInitializerError(e); }
        try(var in=new DataInputStream(new BufferedInputStream(TerrainMap.class.getResourceAsStream("/sea/erosion.bin")))) {
            if(in.readInt()!=0x53534543||in.readInt()!=WIDTH||in.readInt()!=HEIGHT)throw new IOException("Invalid erosion header");
            for(int i=0;i<erosion.length;i++) {
                erosion[i]=in.readFloat();drainage[i]=in.readFloat();
                if(!Float.isFinite(erosion[i])||erosion[i]<-22||erosion[i]>8||!Float.isFinite(drainage[i])||drainage[i]<0)
                    throw new IOException("Invalid erosion data at "+i);
            }
            if(in.read()!=-1)throw new IOException("Trailing erosion data");
            for(int i=0;i<valleys.length;i++)valleys[i]=(float)Math.log1p(drainage[i]/32);
            blur(valleys,4);blur(valleys,4);
        } catch(IOException|NullPointerException e){throw new ExceptionInInitializerError(e);}
    }
    public static double weight(int x, int z) {
        double edge = Math.min(Math.min(x - (double) X0, X0 + WIDTH * 16.0 - 1 - x),
                               Math.min(z - (double) Z0, Z0 + HEIGHT * 16.0 - 1 - z));
        double t = Math.clamp(edge / 512.0, 0.0, 1.0);
        return t * t * (3 - 2 * t);
    }
    private static int index(int x, int z) {
        int ix = Math.clamp(Math.floorDiv(x - X0, 16), 0, WIDTH - 1);
        int iz = Math.clamp(Math.floorDiv(z - Z0, 16), 0, HEIGHT - 1);
        return iz * WIDTH + ix;
    }
    public static float baseHeight(int x, int z) { return sample(heights,x,z); }
    private static double cubic(double a,double b,double c,double d,double t) {
        return b+.5*t*(c-a+t*(2*a-5*b+4*c-d+t*(3*(b-c)+d-a)));
    }
    private static double cubicHeight(int x,int z) {
        double px=Math.clamp((x-(double)X0+.5)/16-.5,0,WIDTH-1);
        double pz=Math.clamp((z-(double)Z0+.5)/16-.5,0,HEIGHT-1);
        int ix=(int)px,iz=(int)pz;double tx=px-ix,tz=pz-iz;
        return cubic(cubicRow(ix,iz-1,tx),cubicRow(ix,iz,tx),
                     cubicRow(ix,iz+1,tx),cubicRow(ix,iz+2,tx),tz);
    }
    private static double cubicRow(int x,int z,double t) {
        int row=Math.clamp(z,0,HEIGHT-1)*WIDTH;
        return cubic(heights[row+Math.clamp(x-1,0,WIDTH-1)],heights[row+x],
                     heights[row+Math.min(x+1,WIDTH-1)],heights[row+Math.min(x+2,WIDTH-1)],t);
    }
    private static float sample(float[] field, int x, int z) {
        double px = Math.clamp((x - (double) X0 + .5) / 16 - .5, 0, WIDTH - 1);
        double pz = Math.clamp((z - (double) Z0 + .5) / 16 - .5, 0, HEIGHT - 1);
        int ix = (int) px, iz = (int) pz, jx = Math.min(ix + 1, WIDTH - 1), jz = Math.min(iz + 1, HEIGHT - 1);
        double tx = px - ix, tz = pz - iz;
        double a = field[iz * WIDTH + ix] * (1 - tx) + field[iz * WIDTH + jx] * tx;
        double b = field[jz * WIDTH + ix] * (1 - tx) + field[jz * WIDTH + jx] * tx;
        return (float) (a * (1 - tz) + b * tz);
    }
    public static float height(int x, int z) {
        ColumnCache cache = CACHE.get();
        long key = ((long)x << 32) ^ (z & 0xffffffffL);
        int slot = (int)((x*73428767L) ^ (z*912931L)) & 1023;
        if (cache.present[slot] && cache.keys[slot] == key) return cache.values[slot];
        float base=baseHeight(x,z),result=previousHeight(x,z);
        if(base>63&&weight(x,z)>0) {
            double mask=TerrainDetail.smooth(63,90,base)*(1-sample(profiles[4],x,z));
            double valley=TerrainDetail.smooth(32,800,drainage(x,z));
            // Suppress added ridges inside catchment corridors before incision.
            result=(float)(base+(result-base)*(1-.65*valley*mask)+sample(erosion,x,z)*mask);
            result=(float)Math.clamp(result,Math.max(63,base-42),Math.min(290,base+36));
        }
        cache.keys[slot]=key; cache.values[slot]=result; cache.present[slot]=true;
        return result;
    }
    public static float drainage(int x,int z){return sample(drainage,x,z);}
    public static float valley(int x,int z){return sample(valleys,x,z);}
    public static float erosionDelta(int x,int z){return sample(erosion,x,z);}
    /** Optional high-relief profile; standard height() and coastal geometry stay intact. */
    public static float megaHeight(int x,int z) {
        float normal=height(x,z);
        if(normal<=90||weight(x,z)==0)return normal;
        double massif=sample(massifs,x,z);
        double relief=TerrainDetail.smooth(100,170,normal)*massif;
        // Rotated, warped coordinates: grid-aligned value noise draws square ridge rings.
        double wx=x+140*TerrainDetail.noise(x/700.0,z/700.0,TerrainDetail.SEED+92);
        double wz=z+140*TerrainDetail.noise(x/700.0,z/700.0,TerrainDetail.SEED+93);
        double u=.83*wx+.56*wz, v=-.56*wx+.83*wz;
        double ridge=1-Math.abs(.7*TerrainDetail.noise(u/410.0,v/410.0,TerrainDetail.SEED+91)
            +.3*TerrainDetail.noise(v/170.0,u/170.0,TerrainDetail.SEED+94));
        // Most massifs are livable: rounder ridges, gentler flanks and broad shelves. About a
        // third stay alpine, with knife-edge crests for the views.
        double alpine=alpine(x,z);
        double crest=Math.pow(ridge,1.7)*.8+(Math.pow(ridge,3)-Math.pow(ridge,1.7)*.8)*alpine;
        double uplift=relief*((2.9+.8*alpine)*Math.max(0,normal-90)+115*crest);
        double foothills=25*massif*TerrainDetail.smooth(90,145,normal);
        double high=normal+uplift+foothills;
        if(alpine<1 && high>150){
            // Shelves: each rise of ~45 blocks keeps a broad, nearly flat bench.
            double step=44+10*TerrainDetail.noise(x/1100.0,z/1100.0,TerrainDetail.SEED+97);
            double k=Math.floor((high-130)/step), f=(high-130)/step-k;
            double shelf=130+step*(k+TerrainDetail.smooth(.22,1,f));
            high=Math.max(normal,high+(shelf-high)*(1-alpine)*.45*TerrainDetail.smooth(150,230,high));
        }
        // An asymptotic ceiling avoids a flat-topped clipping plane.
        if(high>850)high=850+70*(1-Math.exp(-(high-850)/70));
        return (float)high;
    }
    /** Broad Mega elevation of the surrounding massif: smooth over ~600 blocks. */
    public static float megaEnvelope(int x,int z) {
        float normal=sample(envelope,x,z);
        if(normal<=90)return normal;
        double massif=sample(massifs,x,z);
        double relief=TerrainDetail.smooth(100,170,normal)*massif;
        double alpine=alpine(x,z);
        return (float)(normal+relief*((2.9+.8*alpine)*(normal-90)+115*.15)+25*massif*TerrainDetail.smooth(90,145,normal));
    }
    /** 1 where Mega mountains stay sharp and alpine, 0 where they are softened; broad patches. */
    static double alpine(int x,int z) {
        return TerrainDetail.smooth(.12,.42,TerrainDetail.noise(x/3400.0,z/3400.0,TerrainDetail.SEED+95)
            +.25*TerrainDetail.noise(x/1300.0,z/1300.0,TerrainDetail.SEED+96));
    }
    /** v0.2 sampler retained for direct comparisons. */
    public static float previousHeight(int x,int z) {
        float base = baseHeight(x,z);
        float result = base;
        if (base > 63 && weight(x,z) > 0) {
            double dx = (baseHeight(x+16,z)-baseHeight(x-16,z))/32.0;
            double dz = (baseHeight(x,z+16)-baseHeight(x,z-16))/32.0;
            double protection=sample(profiles[4],x,z);
            double smoothing=TerrainDetail.smooth(63,90,base)*(1-protection);
            float rounded=(float)(base+Math.clamp(cubicHeight(x,z)-base,-4,4)*smoothing);
            result = TerrainDetail.shape(x,z,rounded,sample(profiles[0],x,z),sample(profiles[1],x,z),
                sample(profiles[2],x,z),sample(profiles[3],x,z),Math.hypot(dx,dz),protection);
            result=(float)Math.clamp(result,Math.max(63,base-30),Math.min(290,base+32));
        }
        return result;
    }
    private static void initializeProfiles() {
        for (int i=0;i<heights.length;i++) {
            int b=Byte.toUnsignedInt(biomes[i]);
            profiles[0][i]=switch(b) {
                case 0,3,16,18,24,27,28,30 -> .45f;
                case 2,5,7,13,14,19,20,22,26 -> 1.3f;
                default -> .85f;
            };
            profiles[1][i]=switch(b) {
                case 2,5,7,13,14,19,20,22,26 -> 1;
                case 6,11,15,21,29 -> .4f;
                default -> 0;
            };
            profiles[2][i]=b==9 ? 1:0;
            // Mesa terraces belong to the warm belt; the cool north keeps rolling uplands.
            profiles[3][i]=(b==8||b==12||b==21) ? (float)TerrainDetail.smooth(.42,.56,(double)(i/WIDTH)/HEIGHT) : 0;
        }
        // Separable triangular kernel, +/-48 blocks. Blend shape parameters,
        // not biome IDs, so adjacent terrain types do not form vertical walls.
        for (int p=0;p<4;p++) blur(profiles[p]);
        for (int i=0;i<heights.length;i++) envelope[i]=Math.max(63,heights[i]);
        blur(envelope,20);blur(envelope,20);
        massifs=profiles[1].clone();
        // Wider blending makes foothills instead of tall walls at biome borders.
        blur(massifs,12);blur(massifs,12);
    }
    private static void blur(float[] field) {
        blur(field,3);
    }
    private static void blur(float[] field,int radius) {
        float[] temp=new float[field.length];
        float divisor=(radius+1)*(radius+1);
        for(int z=0;z<HEIGHT;z++) for(int x=0;x<WIDTH;x++) {
            float sum=0;
            for(int d=-radius;d<=radius;d++) sum+=field[z*WIDTH+Math.clamp(x+d,0,WIDTH-1)]*(radius+1-Math.abs(d));
            temp[z*WIDTH+x]=sum/divisor;
        }
        for(int z=0;z<HEIGHT;z++) for(int x=0;x<WIDTH;x++) {
            float sum=0;
            for(int d=-radius;d<=radius;d++) sum+=temp[Math.clamp(z+d,0,HEIGHT-1)*WIDTH+x]*(radius+1-Math.abs(d));
            field[z*WIDTH+x]=sum/divisor;
        }
    }
    public static int biome(int x, int z) { return Byte.toUnsignedInt(biomes[index(x, z)]); }
    public static int ocean(int x, int z) { return Byte.toUnsignedInt(oceans[index(x, z)]); }
    /** Ocean class of a dry wash: a drainage line through dry country, with no water in it. */
    public static final int WADI = 6;
    /** 0..1 share of dry-wash floor around map (x, z), interpolated between cells. */
    public static float wadi(int x, int z) {
        double px = Math.clamp((x - (double) X0 + .5) / 16 - .5, 0, WIDTH - 1);
        double pz = Math.clamp((z - (double) Z0 + .5) / 16 - .5, 0, HEIGHT - 1);
        int ix = (int) px, iz = (int) pz, jx = Math.min(ix + 1, WIDTH - 1), jz = Math.min(iz + 1, HEIGHT - 1);
        double tx = px - ix, tz = pz - iz;
        double a = (oceans[iz * WIDTH + ix] == WADI ? 1 - tx : 0) + (oceans[iz * WIDTH + jx] == WADI ? tx : 0);
        double b = (oceans[jz * WIDTH + ix] == WADI ? 1 - tx : 0) + (oceans[jz * WIDTH + jx] == WADI ? tx : 0);
        return (float) (a * (1 - tz) + b * tz);
    }
}
