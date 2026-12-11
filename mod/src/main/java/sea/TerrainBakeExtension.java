package sea;

/**
 * Build-time generator for the eastern extension of the authored map (cells 2048–2559).
 * It writes authored-style inputs only: base height, region and protection. The regular
 * bake then applies thermal erosion, drainage, tidal rivers and shore grading to it.
 *
 * Contents, north to south: a polar island group, the long Eastreach continent with a
 * mountain spine (wet western lowlands, dry eastern savanna and a mesa upland), mid-sea
 * islets, a jungle island, a volcanic island and a southern atoll.
 */
final class TerrainBakeExtension {
    static final int SOURCE_WIDTH = 2048;
    private TerrainBakeExtension() {}

    // Region indices from world_data_meta.json.
    private static final int WESTWOOD=1, STORMCROWN=2, BLACKMERE=3, GLACIER=5, SNOWPINE=6, SHIVERFJORD=7,
        EMBERLEAF=10, LANTERNPORT=18, AURUM=21, PYRE=22, VERDHOLLOW=23, CORALMERE=24, FLOES=30, SKERRY=31;

    private record Island(double x, double z, double rx, double rz, double peak, double power, int region, long seed) {}
    private static final Island[] ISLANDS = {
        // Polar group.
        new Island(2180, 110, 60, 42, 58, 1.4, SNOWPINE, 11),
        new Island(2330, 70, 90, 38, 35, 1.8, FLOES, 12),
        new Island(2470, 150, 52, 60, 120, 1.1, GLACIER, 13),
        new Island(2250, 215, 30, 22, 30, 1.6, SKERRY, 14),
        // Mid-sea islets west of the continent.
        new Island(2105, 560, 26, 34, 34, 1.5, SKERRY, 15),
        new Island(2120, 1010, 32, 22, 26, 1.5, LANTERNPORT, 16),
        new Island(2520, 640, 22, 38, 46, 1.3, SHIVERFJORD, 17),
        // Tropical south.
        new Island(2190, 1290, 74, 58, 92, 1.2, VERDHOLLOW, 18),
        new Island(2420, 1320, 66, 58, 78, 1.05, VERDHOLLOW, 19),   // Palm Reach: a second jungle island
    };

    /** Spine of the Eastreach continent, in cell X for cell Z. */
    private static double spine(double z) { return 2315 + 55*Math.sin((z-300)/240.) + 18*Math.sin(z/97.); }
    private static double halfWidth(double z) {
        double t = (z-300)/870.;                      // 0 at the north cape, 1 at the south cape
        if (t <= 0 || t >= 1) return 0;
        return 150*Math.pow(Math.sin(Math.PI*t), .55) * (1 + .18*Math.sin(t*9.4));
    }
    private static double fbm(double x, double z, long salt, int octaves) {
        double sum=0, amp=1, norm=0;
        for (int i=0;i<octaves;i++) { sum+=amp*TerrainDetail.noise(x,z,salt+i*131L); norm+=amp; x*=2.07; z*=2.07; amp*=.5; }
        return sum/norm;
    }
    private static double ridged(double x, double z, long salt) {
        double sum=0, amp=1, norm=0;
        for (int i=0;i<3;i++) { double r=1-Math.abs(TerrainDetail.noise(x,z,salt+i*17L)); sum+=amp*r*r; norm+=amp; x*=2.1; z*=2.1; amp*=.5; }
        return sum/norm;
    }

    /** Fills cells x >= SOURCE_WIDTH. Arrays are row-major with the given width. */
    static void generate(int width, int height, float[] base, byte[] region, float[] protect) {
        // 1. Land field: signed "inside" measure, positive on land.
        float[] land = new float[width*height];
        int[] owner = new int[width*height];
        for (int z=0; z<height; z++) for (int x=SOURCE_WIDTH; x<width; x++) {
            int i=z*width+x;
            double coast = .3*fbm(x/38., z/38., 901, 4)+.18*TerrainDetail.noise(x/160.,z/160.,900);
            double best=-1; int who=-1;
            double hw=halfWidth(z + 25*TerrainDetail.noise(x/90., z/90., 902));
            if (hw > 0) {
                double d=Math.abs(x-spine(z))/hw;
                // Bays and peninsulas on both coasts.
                double inside=1-d+coast+.12*TerrainDetail.noise(x/140.,z/140.,903);
                if (inside>best){best=inside;who=-2;}
            }
            for (int k=0;k<ISLANDS.length;k++) {
                Island s=ISLANDS[k];
                double dx=(x-s.x)/s.rx, dz=(z-s.z)/s.rz, r=Math.hypot(dx,dz);
                double inside=1-r+.8*coast;
                if (inside>best){best=inside;who=k;}
            }
            // Atoll: a broken ring reef around a lagoon.
            double ar=Math.hypot((x-2290)/58., (z-1460)/40.);
            double ring=.16-Math.abs(ar-1)+.35*coast+.06*TerrainDetail.noise(x/9.,z/9.,904);
            if (ring>best && TerrainDetail.noise(x/26.,z/26.,905)>-.35){best=ring;who=-3;}
            land[i]=(float)best; owner[i]=who;
        }
        // 2. Distance to coast (in cells), both directions, for shelves and inland rise.
        float[] dist = coastDistance(width, height, land);
        for (int z=0; z<height; z++) for (int x=SOURCE_WIDTH; x<width; x++) {
            int i=z*width+x;
            double d=dist[i];
            float h;
            int reg;
            // Blend from the authored east edge into open ocean over the first 40 cells.
            double edge=base[z*width+SOURCE_WIDTH-1];
            double floor=26+9*fbm(x/70.,z/70.,906,3)-6*TerrainDetail.smooth(0,1,TerrainDetail.noise(x/300.,z/300.,907));
            double blend=TerrainDetail.smooth(0,40,x-SOURCE_WIDTH+1);
            double sea=edge*(1-blend)+floor*blend;
            if (land[i] <= 0) {
                // Continental shelf rises toward the coast.
                double shelf=TerrainDetail.smooth(0,26,26-d);
                h=(float)Math.min(62, sea+(60-sea)*Math.pow(shelf,1.6));
                reg=owner[i]==-3 || (z>1180) ? CORALMERE : SKERRY;
                if (owner[i]==-3 && land[i]>-.08) h=(float)Math.max(h, 57+5*(land[i]+.08)/.08); // reef flats inside the lagoon rim
            } else if (owner[i]==-2) {
                double[] r=continent(x,z,d);
                h=(float)r[0]; reg=(int)r[1];
            } else if (owner[i]==-3) {
                h=(float)(63+2.5*Math.min(1,d/2.)+1.5*TerrainDetail.noise(x/7.,z/7.,908)); reg=CORALMERE;
            } else {
                Island s=ISLANDS[owner[i]];
                double r=Math.hypot((x-s.x)/s.rx,(z-s.z)/s.rz);
                double cone=Math.pow(Math.max(0,1-r),s.power);
                double rough=s.region==SKERRY?.35:.18;
                h=(float)(63+Math.min(1,d/3.)*(2+s.peak*cone*(1-rough+rough*2*ridged(x/22.,z/22.,909+s.seed))));
                reg=s.region;
                if (s.region==GLACIER && r>.55) reg=SNOWPINE;
            }
            base[i]=(float)Math.clamp(h,-48,285);
            region[i]=(byte)reg;
            protect[i]=0;
        }
    }

    /** Height and region for the Eastreach continent. */
    private static double[] continent(int x, int z, double coastDistance) {
        double sx=spine(z), hw=Math.max(1,halfWidth(z));
        double across=(x-sx)/hw;                      // -1 west coast, +1 east coast
        double t=(z-300)/870.;
        double inland=TerrainDetail.smooth(0,30,coastDistance);
        // Rolling interior well above sea level, so drainage forms rivers rather than a delta maze.
        double lowland=63+Math.min(1,coastDistance/2.)*2+34*inland
            +13*fbm(x/60.,z/60.,910,4)*TerrainDetail.smooth(2,12,coastDistance)
            +10*fbm(x/190.,z/190.,916,3)*TerrainDetail.smooth(4,20,coastDistance);
        // Mountain spine slightly east of center, strongest through the middle latitudes. Its
        // flanks stay below the bake's talus slope, so thermal relaxation leaves no steps.
        double envelope=Math.pow(Math.sin(Math.PI*Math.clamp(t,0,1)),.7)*(.8+.2*TerrainDetail.noise(z/120.,x/120.,911));
        double offset=across-.15-.12*TerrainDetail.noise(z/150.,x/400.,912);
        double core=Math.exp(-offset*offset/.14);
        double wx=x+12*TerrainDetail.noise(x/50.,z/50.,917), wz=z+12*TerrainDetail.noise(x/50.,z/50.,918);
        double spurs=1-Math.abs(TerrainDetail.noise(wx/42.,wz/85.,913));
        double range=150*envelope*core*(.72+.38*spurs*spurs);
        range+=26*envelope*Math.exp(-offset*offset/.5)*fbm(x/34.,z/34.,914,3);
        // Fine relief roughness, so the drainage router follows natural courses instead of the grid.
        // Rotated coordinates avoid value-noise banding along the grid axes.
        double ru=x*.866-z*.5, rv=x*.5+z*.866;
        double rough=fbm(ru/11.,rv/11.,920,2)*(2.5+.07*Math.max(0,range))+4*fbm(rv/22.,ru/22.,921,3)*inland;
        double h=lowland+Math.max(0,range)+rough;
        int region;
        if (core>.42 && envelope>.25) region=SNOWPINE;   // snow-capped spine; milder detail profile than Stormcrown
        else if (across<0) region = z<720 ? WESTWOOD : BLACKMERE;
        else if (z>880 && z<1130 && across>.3 && fbm(x/90.,z/90.,919,3)>-.08) region=AURUM;
        else region = z>760 ? EMBERLEAF : LANTERNPORT;
        // A raised mesa upland in the dry southeast.
        if (region==AURUM) h=Math.max(h, 63+inland*(44+14*TerrainDetail.smooth(-.2,.4,fbm(x/40.,z/40.,915,3))));
        // Wet western lowlands stay low and flat: the wetland coast.
        double wetland=TerrainDetail.smooth(660,780,z)*(1-TerrainDetail.smooth(1100,1170,z))*TerrainDetail.smooth(-.05,-.35,across);
        h=63+(h-63)*(1-.5*wetland);
        return new double[]{h, region};
    }

    private static float[] coastDistance(int width, int height, float[] land) {
        float[] d=new float[width*height];
        java.util.Arrays.fill(d, 1e6f);
        for (int z=0; z<height; z++) for (int x=SOURCE_WIDTH; x<width; x++) {
            int i=z*width+x;
            boolean l=land[i]>0;
            if ((x>SOURCE_WIDTH && (land[i-1]>0)!=l) || (z>0 && (land[i-width]>0)!=l)
                || (x+1<width && (land[i+1]>0)!=l) || (z+1<height && (land[i+width]>0)!=l)) d[i]=.5f;
        }
        for (int pass=0; pass<2; pass++) {
            for (int z=0; z<height; z++) for (int x=SOURCE_WIDTH; x<width; x++) {
                int i=z*width+x;
                if (x>SOURCE_WIDTH) d[i]=Math.min(d[i], d[i-1]+1);
                if (z>0) d[i]=Math.min(d[i], d[i-width]+1);
                if (x>SOURCE_WIDTH && z>0) d[i]=Math.min(d[i], d[i-width-1]+1.414f);
                if (x+1<width && z>0) d[i]=Math.min(d[i], d[i-width+1]+1.414f);
            }
            for (int z=height-1; z>=0; z--) for (int x=width-1; x>=SOURCE_WIDTH; x--) {
                int i=z*width+x;
                if (x+1<width) d[i]=Math.min(d[i], d[i+1]+1);
                if (z+1<height) d[i]=Math.min(d[i], d[i+width]+1);
                if (x+1<width && z+1<height) d[i]=Math.min(d[i], d[i+width+1]+1.414f);
                if (x>SOURCE_WIDTH && z+1<height) d[i]=Math.min(d[i], d[i+width-1]+1.414f);
            }
        }
        return d;
    }
}
