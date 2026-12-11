package sea;

/** Original implementation of terrain-graph techniques; no upstream mod code. */
public final class TerrainDetail {
    public static final long SEED = 0x53554E4445524544L;
    private TerrainDetail() {}

    public static double smooth(double a, double b, double value) {
        double t = Math.clamp((value - a) / (b - a), 0, 1);
        return t * t * (3 - 2 * t);
    }
    private static double lattice(long x, long z, long salt) {
        long h = (x * 0x632BE59BD9B4E019L) ^ (z * 0x9E3779B97F4A7C15L) ^ salt;
        h ^= h >>> 30; h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 27; h *= 0x94D049BB133111EBL; h ^= h >>> 31;
        return (h >>> 11) * 0x1.0p-52 - 1;
    }
    private static double fade(double t) { return t*t*t*(t*(t*6-15)+10); }
    private static double lerp(double a, double b, double t) { return a + (b-a)*t; }
    public static double noise(double x, double z, long salt) {
        long ix = (long)Math.floor(x), iz = (long)Math.floor(z);
        double tx = fade(x-ix), tz = fade(z-iz);
        return lerp(lerp(lattice(ix,iz,salt),lattice(ix+1,iz,salt),tx),
                    lerp(lattice(ix,iz+1,salt),lattice(ix+1,iz+1,salt),tx),tz);
    }
    private static double fbm(double x, double z, long salt) {
        double value = 0, amplitude = 1, total = 0;
        for (int i=0; i<4; i++) {
            value += amplitude * noise(x,z,salt+i*7919L); total += amplitude;
            x *= 2.03; z *= 2.03; amplitude *= .48;
        }
        return value / total;
    }

    /** Detail coordinates warp, never the authored landmask or base elevations. */
    public static float shape(int x, int z, float base, double rough, double mountain,
                              double dunes, double mesa, double slope, double protectedWater) {
        if (base <= 63) return base;
        double coast = smooth(63, 90, base);
        double wx = x + 80 * fbm(x/540.0,z/540.0,SEED+1);
        double wz = z + 80 * fbm(x/540.0,z/540.0,SEED+2);
        double hills = fbm(wx/190.0,wz/190.0,SEED+3);
        double fine = fbm(wx/43.0,wz/43.0,SEED+4);
        double ridge = 1-Math.abs(noise(wx/290.0,wz/290.0,SEED+5));
        ridge = ridge*ridge*ridge;
        // A warped narrow valley signal: a visual incision, not hydraulic erosion.
        double valley = 1-smooth(.025,.22,Math.abs(noise(wx/380.0,wz/380.0,SEED+6)));
        double relief = smooth(85,155,base) * mountain;
        double detail = rough * (4.5*hills + (1.2 + smooth(.05,.5,slope))*fine);
        detail += relief * (40*(ridge-.55) - 12*valley);
        // Smoother valley floors, and rougher exposed ridges.
        detail *= 1 - .45*relief*valley;
        double wave = Math.sin((wx + .38*wz)/23.0 + 1.8*noise(wx/150.0,wz/150.0,SEED+7));
        detail += dunes * (5*wave + 2*hills);
        double terraceInput = base + 3*hills;
        double band = Math.floor(terraceInput/12.0);
        double terraced = 12*(band + smooth(.25,.75,terraceInput/12.0-band));
        detail += mesa * .8*(terraced-terraceInput);
        // Existing lake/river/caldera corridors are protected from added ridges.
        detail *= coast * (1-Math.clamp(protectedWater,0,1));
        // Keep elevation ordering at sea level and stay below the density top fade.
        detail = Math.clamp(detail,-Math.min(30,(base-63)*.65),32);
        return (float)Math.clamp(base+detail,63,290);
    }
}
