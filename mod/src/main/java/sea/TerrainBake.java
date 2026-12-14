package sea;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Offline, deterministic catchment analysis and constrained landscape evolution. */
public final class TerrainBake {
    private static final int W=2560,H=1536,N=W*H;
    private static final int[] DX={-1,0,1,-1,1,-1,0,1}, DZ={-1,-1,-1,0,0,1,1,1};
    private record Cell(int index,float level) implements Comparable<Cell> {
        public int compareTo(Cell b) {int c=Float.compare(level,b.level);return c!=0?c:Integer.compare(index,b.index);}
    }
    public static void main(String[] args)throws Exception {
        Path input=Path.of(args[0]),output=Path.of(args[1]);
        float[] base=new float[N],terrain=new float[N],protect=new float[N],flow=new float[N];
        byte[] biomeIds=new byte[N], oceanIds=new byte[N];
        try(var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(input)))) {
            if(in.readInt()!=0x53534542||in.readInt()!=W||in.readInt()!=H)throw new IOException("Bad terrain source");
            for(int i=0;i<N;i++) {
                base[i]=Float.float16ToFloat(in.readShort());
                biomeIds[i]=in.readByte(); in.readUnsignedByte();protect[i]=in.readUnsignedByte()/255f;
            }
        }
        // The eastern extension is generated here; the authored map keeps its plate reconstruction.
        TerrainBakeExtension.generate(W,H,base,biomeIds,protect);
        {
            for(int i=0;i<N;i++) {
                int biome=Byte.toUnsignedInt(biomeIds[i]);
                if(i%W<TerrainBakeExtension.SOURCE_WIDTH)base[i]=PlateTerrain.elevation(i%W,i/W,base[i]);
                int mx=TerrainMap.X0+16*(i%W)+8, mz=TerrainMap.Z0+16*(i/W)+8;
                // Break down Kharadun's old caldera into uneven ridges above the spring valley.
                if(biome==19 && base[i]>100){
                    double erosion=1-TerrainDetail.smooth(950,1850,Math.hypot(mx-12536,mz+440));
                    base[i]-=(base[i]-100)*erosion*(.55+.24*TerrainDetail.noise(mx/340.,mz/540.,1290));
                }
                terrain[i]=base[i];
                double latitude=(double)(i/W)/(H-1)+.045*TerrainDetail.noise((i%W)/110.,(i/W)/110.,793);
                latitude=Math.max(latitude,.55*MapClimate.mushroomShelter(mx,mz));
                oceanIds[i]=(byte)Math.clamp((int)(latitude*5),0,4);
                flow[i]=switch(biome) {case 8,9,12,19,21,22 -> .35f;case 1,3,4,17,23,27 -> 1.4f;default -> 1f;};
            }
        }
        // Great navigable rivers, carved before erosion so tributaries drain into them.
        boolean[] channel=TerrainBakeRivers.carve(W,H,base,protect);
        for(int i=0;i<N;i++){ terrain[i]=base[i]; if(channel[i])oceanIds[i]=5; }
        double before=0,energyBefore=0;for(float v:terrain){before+=v;energyBefore+=(double)v*v;}
        long transfers=0;
        // Talus transport conserves material: each transfer removes and adds the
        // same amount. Absolute source-relative budgets keep the authored relief.
        for(int pass=0;pass<12;pass++) {
            for(int k=0;k<N;k++) {
                int i=(pass&1)==0?k:N-1-k,x=i%W,z=i/W;
                if(x+1<W)transfers+=transport(i,i+1,base,terrain,protect);
                if(z+1<H)transfers+=transport(i,i+W,base,terrain,protect);
            }
        }
        double after=0,energyAfter=0;for(float v:terrain){after+=v;energyAfter+=(double)v*v;}
        if(energyAfter>=energyBefore)throw new AssertionError("Thermal transport did not relax relief");
        System.out.println("Thermal transport: "+transfers+" transfers; net height-sum drift="+(after-before));
        // Priority flood: fill depressions for ROUTING ONLY, never fill the map's
        // actual lakes. Parent-before-child order yields an acyclic outlet graph.
        float[] filled=terrain.clone();int[] parent=new int[N],order=new int[N];
        Arrays.fill(parent,-2);PriorityQueue<Cell> queue=new PriorityQueue<>();
        for(int i=0;i<N;i++) {
            if(base[i]<=63){parent[i]=-1;continue;}
            int x=i%W,z=i/W;boolean outlet=x==0||z==0||x==W-1||z==H-1;
            for(int d=0;d<8&&!outlet;d++) {
                int nx=x+DX[d],nz=z+DZ[d];
                if(nx>=0&&nx<W&&nz>=0&&nz<H&&base[nz*W+nx]<=63)outlet=true;
            }
            if(outlet){parent[i]=-1;queue.add(new Cell(i,filled[i]));}
        }
        int count=0;
        while(!queue.isEmpty()) {
            Cell cell=queue.remove();int i=cell.index;order[count++]=i;
            int x=i%W,z=i/W;
            for(int d=0;d<8;d++) {
                int nx=x+DX[d],nz=z+DZ[d];if(nx<0||nx>=W||nz<0||nz>=H)continue;
                int j=nz*W+nx;if(parent[j]!=-2)continue;
                parent[j]=i;filled[j]=Math.max(terrain[j],filled[i]);queue.add(new Cell(j,filled[j]));
            }
        }
        int[] rank=new int[N];Arrays.fill(rank,-1);
        for(int k=0;k<count;k++)rank[order[k]]=k;
        double rain=0,outflow=0;float largest=0;
        for(int k=0;k<count;k++)rain+=flow[order[k]];
        for(int k=count-1;k>=0;k--) {
            int i=order[k],p=parent[i];
            if(p>=0) {
                if(rank[p]>=k||filled[p]>filled[i])throw new AssertionError("Invalid drainage graph");
                flow[p]+=flow[i];
            } else outflow+=flow[i];
            largest=Math.max(largest,flow[i]);
        }
        for(int i=0;i<N;i++)if(parent[i]==-2)throw new AssertionError("Unrouted land cell "+i);
        if(Math.abs(rain-outflow)>rain*1e-5)throw new AssertionError("Lost drainage accumulation");
        if(Math.abs(after-before)>1)throw new AssertionError("Thermal transport lost material");
        float[] incision=new float[N];int channels=0;
        for(int k=0;k<count;k++) {
            int i=order[k],p=parent[i];
            if(p<0||flow[i]<32||protect[i]>0||filled[i]-terrain[i]>3)continue;
            double distance=16*Math.hypot(i%W-p%W,i/W-p/W);
            double slope=Math.max(0,(terrain[i]-terrain[p])/distance);
            double area=Math.log1p(flow[i]/32.0);
            incision[i]=(float)Math.min(14,area*(1.5+3*Math.sqrt(slope)));
            if(incision[i]>.5)channels++;
        }
        // A wide valley shoulder, with a narrower thalweg remaining at its core.
        float[] shoulder=blur(blur(incision));
        double removed=0;int changed=0;
        try(var out=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(output)))) {
            out.writeInt(0x53534543);out.writeInt(W);out.writeInt(H);
            for(int i=0;i<N;i++) {
                double mask=TerrainDetail.smooth(63,90,base[i])*(1-protect[i]);
                double cut=(.55*incision[i]+.7*shoulder[i])*mask;
                float delta=(float)Math.clamp(terrain[i]-base[i]-cut,-22,8);
                if(base[i]<=63||protect[i]>0)delta=0;
                removed+=Math.max(0,terrain[i]-base[i]-delta);if(Math.abs(delta)>.1)changed++;
                out.writeFloat(delta);
                out.writeFloat(base[i]>63?flow[i]:0);
            }
        }
        // Extend water inland only along lowland drainage paths connected to tidewater.
        // Volcano cones and the geothermal valley get none: lava, not water, runs down Pyre.
        // In dry country the same lines are dry washes (wadis, arroyos) beyond the river mouth.
        boolean[] noRiver=new boolean[N], dry=new boolean[N], water=new boolean[N];
        for(int i=0;i<N;i++) {
            int mx=TerrainMap.X0+(i%W)*16+8, mz=TerrainMap.Z0+(i/W)*16+8, region=Byte.toUnsignedInt(biomeIds[i]);
            noRiver[i]=Landforms.coneAt(mx,mz)!=null || Geothermal.field(mx,mz)>0;
            dry[i]=region==8||region==9||region==21
                || (region!=19 && region!=22 && MapClimate.warmth(mx,mz)>.66 && MapClimate.wetness(mx,mz,region)<-.32);
            water[i]=base[i]<=62.5f;
        }
        float[] waterDistance=TerrainBakeRivers.seaDistance(W,H,water);
        // Small tidal cuts running alongside a shipping channel strand thin sand ridges.
        float[] riverDistance=TerrainBakeRivers.seaDistance(W,H,channel);
        boolean[] tidal=new boolean[N];
        float[] beds=base.clone();
        int riverCells=0, reefCells=0, washCells=0;
        for(int k=0;k<count;k++) {
            int i=order[k], p=parent[i];
            if(flow[i]<80 || riverDistance[i]<8 || filled[i]>90 || noRiver[i] || (p>=0 && !tidal[p]))continue;
            tidal[i]=true;
            // A short wet mouth, then a dry wash with a sand and gravel floor above sea level.
            boolean wash=dry[i] && waterDistance[i]>5;
            double radius=Math.min(4,1.4+Math.log(flow[i]/80)*.5);
            float floor=(float)Math.max(64.4,base[i]-3.5);
            int reach=(int)Math.ceil(radius);
            for(int dz=-reach;dz<=reach;dz++)for(int dx=-reach;dx<=reach;dx++) {
                int x=i%W+dx,z=i/W+dz;
                if(x<0||x>=W||z<0||z>=H)continue;
                int j=z*W+x;
                double bank=Math.hypot(dx,dz)/radius;
                if(bank>=1||base[j]<=62.5||noRiver[j])continue;
                if(wash) {
                    float bed=(float)(floor+Math.max(0,base[j]-floor)*TerrainDetail.smooth(.35,1,bank));
                    beds[j]=Math.min(beds[j],Math.max(bed,63.6f));
                    if(bank<.65 && oceanIds[j]!=5 && beds[j]>=62.5){oceanIds[j]=(byte)TerrainMap.WADI;}
                    continue;
                }
                float bed=(float)(55+(base[j]-55)*TerrainDetail.smooth(.4,1,bank));
                beds[j]=Math.min(beds[j],bed);
                if(beds[j]<62.5) oceanIds[j]=5;
            }
        }
        gradeShore(beds,biomeIds,oceanIds,channel);
        try(var out=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(input)))) {
            out.writeInt(0x53534542);out.writeInt(W);out.writeInt(H);
            for(int i=0;i<N;i++) {
                out.writeShort(Float.floatToFloat16(beds[i]));
                out.writeByte(biomeIds[i]);out.writeByte(oceanIds[i]);out.writeByte((int)(protect[i]*255));
                if(oceanIds[i]==5)riverCells++;
                if(oceanIds[i]==TerrainMap.WADI)washCells++;
                if(oceanIds[i]==4 && beds[i]>=38 && beds[i]<62.5)reefCells++;
            }
        }
        if(riverCells==0||reefCells==0)throw new AssertionError("Missing rivers or warm shelves");
        if(washCells==0)throw new AssertionError("Missing dry washes");
        System.out.println("Tidal river cells: "+riverCells+"; dry wash cells: "+washCells+"; warm shelf cells: "+reefCells);
        String report="Thermal transfers: "+transfers+"\nThermal net height-sum drift: "+(after-before)+
            "\nThermal squared-height energy decrease: "+(energyBefore-energyAfter)+
            "\nRouted land cells: "+count+"\nWeighted rainfall: "+rain+"\nOutlet accumulation: "+outflow+
            "\nLargest catchment: "+largest+"\nIncision cells: "+channels+"\nChanged bake cells (>0.1): "+changed+
            "\nIncision removed height sum: "+removed+" (treated as exported sediment, not deposited)\n"+
            "PASS: routing acyclic and downhill on filled analysis surface; all land routed; accumulation conserved.\n";
        Files.writeString(output.resolveSibling("erosion-validation.txt"),report);System.out.print(report);
    }
    // Limit the slope near a land/water crossing. Two distance-transform passes
    // propagate a coastal ramp inland and offshore while retaining deep basins.
    private static void gradeShore(float[] beds, byte[] regions, byte[] oceans, boolean[] channel) {
        boolean[] edge=new boolean[N], sea=new boolean[N];
        for(int i=0;i<N;i++) {
            sea[i]=beds[i]<62.5 && oceans[i]!=5;
            if(i%W>0 && (beds[i]>=62.5)!=(beds[i-1]>=62.5))edge[i]=edge[i-1]=true;
            if(i>=W && (beds[i]>=62.5)!=(beds[i-W]>=62.5))edge[i]=edge[i-W]=true;
        }
        float[] distance=TerrainBakeRivers.seaDistance(W,H,edge);
        float[] coast=TerrainBakeRivers.seaDistance(W,H,sea);
        for(int i=0;i<N;i++) {
            float d=distance[i]+.5f;
            if(beds[i]<62.5){
                if(!channel[i])beds[i]=Math.max(beds[i],62-2*d-.24f*d*d);
                continue;
            }
            beds[i]=Math.clamp(beds[i],63,63+2*d+.24f*d*d);
            int r=regions[i];
            if(coast[i]>10 || coast[i]>d+1 || r==9 || r==24 || r==28 || MapClimate.volcanic(r))continue;
            int mx=TerrainMap.X0+16*(i%W)+8, mz=TerrainMap.Z0+16*(i/W)+8;
            double crags=MapClimate.rockiness(mx,mz)+(MapClimate.hard(r) || MapClimate.mesa(r) ? .52 : 0);
            double rise=TerrainDetail.smooth(.28,.7,crags)*(29+9*TerrainDetail.noise(mx/170.,mz/170.,1302));
            beds[i]+=rise*TerrainDetail.smooth(0,2,coast[i])*(1-TerrainDetail.smooth(2,10,coast[i]));
        }
    }
    private static int transport(int a,int b,float[] base,float[] h,float[] protect) {
        if(base[a]<=63||base[b]<=63||protect[a]>0||protect[b]>0)return 0;
        if(h[b]>h[a]){int t=a;a=b;b=t;}
        double excess=h[a]-h[b]-7.5;if(excess<=0)return 0;
        double amount=Math.min(excess*.18,Math.min(h[a]-Math.max(63,base[a]-12),base[b]+6-h[b]));
        if(amount<.0001)return 0;
        h[a]-=(float)amount;h[b]+=(float)amount;return 1;
    }
    private static float[] blur(float[] values) {
        float[] result=new float[N];
        for(int z=0;z<H;z++)for(int x=0;x<W;x++) {
            double sum=0,weights=0;
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
                int nx=Math.clamp(x+dx,0,W-1),nz=Math.clamp(z+dz,0,H-1);
                int weight=(2-Math.abs(dx))*(2-Math.abs(dz));sum+=values[nz*W+nx]*weight;weights+=weight;
            }
            result[z*W+x]=(float)(sum/weights);
        }
        return result;
    }
}
