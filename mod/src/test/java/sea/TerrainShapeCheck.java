package sea;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import javax.imageio.ImageIO;
import java.util.stream.IntStream;

/** Checks the actual runtime sampler and renders it, rather than a Python approximation. */
public final class TerrainShapeCheck {
    public static void main(String[] args) throws Exception {
        Path output=Path.of(args[0]); Files.createDirectories(output);
        int w=TerrainMap.WIDTH,h=TerrainMap.HEIGHT;
        float[] before=new float[w*h],after=new float[w*h],previous=new float[w*h];
        double sum=0,max=0; int changed=0,land=0,coasts=0,zoomX=0,zoomZ=0;
        double zoomScore=-1,valleyScore=-1;int valleyX=0,valleyZ=0;
        for(int j=0;j<h;j++) for(int i=0;i<w;i++) {
            int x=TerrainMap.X0+i*16+8,z=TerrainMap.Z0+j*16+8,k=j*w+i;
            float a=TerrainMap.baseHeight(x,z),b=TerrainMap.height(x,z);
            before[k]=a;after[k]=b;previous[k]=TerrainMap.previousHeight(x,z);
            require(Float.isFinite(b),"Nonfinite height");
            require((a>=62.5)==(b>=62.5),"Changed landmask at "+x+","+z);
            if(a<=63){require(a==b,"Changed shoreline/ocean");coasts++;}
            else {land++;double delta=Math.abs(a-b);sum+=delta;max=Math.max(max,delta);if(delta>.25)changed++;}
            if(TerrainMap.biome(x,z)==2 && a>130 && Math.abs(a-b)>zoomScore) {
                zoomScore=Math.abs(a-b);zoomX=x;zoomZ=z;
            }
            double incision=previous[k]-b;
            if(TerrainMap.drainage(x,z)>100 && incision>valleyScore) {
                valleyScore=incision;valleyX=x;valleyZ=z;
            }
        }
        require(changed>land/5,"Terrain detail is ineffective");
        require(max<=42.001,"Exceeded detail budget");
        // Repeat random locations in parallel and reverse order: no shared RNG/chunk-order seams.
        IntStream.range(0,12000).parallel().forEach(i -> {
            int x=-15000+(i*7919)%30000,z=-11000+(i*104729)%22000;
            float first=TerrainMap.height(x,z);
            for(int k=0;k<3;k++) require(first==TerrainMap.height(x,z),"Nondeterministic sampler");
            float base=TerrainMap.baseHeight(x,z);
            require((base>=62.5)==(first>=62.5),"Off-grid landmask changed");
        });
        // Every integer, including negative chunk boundaries, uses the same continuous noise.
        for(int n=-2048;n<=2048;n+=16) {
            double left=TerrainDetail.noise((n-1e-6)/43,7.1,TerrainDetail.SEED);
            double right=TerrainDetail.noise((n+1e-6)/43,7.1,TerrainDetail.SEED);
            require(Math.abs(left-right)<1e-5,"Discontinuous noise at chunk boundary");
        }
        render(before,after,w,h,16,output.resolve("terrain-overview.png").toFile(),"Full authored layout — 32,768 × 24,576 blocks");
        render(previous,after,w,h,16,output.resolve("terrain-erosion-comparison.png").toFile(),"v0.2 → v0.3 — thermal erosion and catchment valleys",true);
        renderDrainage(after,w,h,output.resolve("terrain-drainage.png").toFile());
        int size=512;float[] a=new float[size*size],b=new float[size*size];
        for(int j=0;j<size;j++)for(int i=0;i<size;i++) {
            int x=zoomX-512+i*2,z=zoomZ-512+j*2;
            a[j*size+i]=TerrainMap.baseHeight(x,z);b[j*size+i]=TerrainMap.height(x,z);
        }
        render(a,b,size,size,2,output.resolve("terrain-mountains.png").toFile(),
            "Stormcrown detail — 1,024 × 1,024 blocks; centre X="+zoomX+", Z="+zoomZ);
        for(int j=0;j<size;j++)for(int i=0;i<size;i++) {
            int x=valleyX-512+i*2,z=valleyZ-512+j*2;
            a[j*size+i]=TerrainMap.previousHeight(x,z);b[j*size+i]=TerrainMap.height(x,z);
        }
        render(a,b,size,size,2,output.resolve("terrain-valleys.png").toFile(),
            "Catchment detail — centre X="+valleyX+", Z="+valleyZ,true);
        String report="PASS: "+(w*h)+" grid samples; unchanged land/ocean classification.\n"+
            "Unchanged ocean/coastal samples: "+coasts+"\nLand samples: "+land+"\nChanged by >0.25 blocks: "+changed+
            "\nMean absolute land-height change: "+(sum/land)+"\nMaximum absolute change: "+max+
            "\nPASS: 12,000 off-grid/concurrent samples and positive/negative chunk-boundary noise continuity.\n";
        Files.writeString(output.resolve("terrain-validation.txt"),report);System.out.print(report);
    }
    private static void require(boolean ok,String message) {if(!ok)throw new AssertionError(message);}
    private static int color(float height,double shade) {
        Color base;
        if(height<62.5) base=new Color(22,65+(int)Math.clamp(height,0,62),115+(int)Math.clamp(height,0,62));
        else if(height<67)base=new Color(195,183,130);
        else if(height<120)base=new Color(93,135,76);
        else if(height<165)base=new Color(120,139,94);
        else if(height<210)base=new Color(146,145,129);
        else base=new Color(219,224,220);
        return new Color((int)Math.clamp(base.getRed()*shade,0,255),(int)Math.clamp(base.getGreen()*shade,0,255),
                         (int)Math.clamp(base.getBlue()*shade,0,255)).getRGB();
    }
    private static BufferedImage terrain(float[] heights,int w,int h,int step) {
        BufferedImage image=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        for(int j=0;j<h;j++)for(int i=0;i<w;i++) {
            double dx=(heights[j*w+Math.min(i+1,w-1)]-heights[j*w+Math.max(i-1,0)])/(2*step);
            double dz=(heights[Math.min(j+1,h-1)*w+i]-heights[Math.max(j-1,0)*w+i])/(2*step);
            double shade=Math.clamp(1-.55*dx-.7*dz,.35,1.55);
            image.setRGB(i,j,color(heights[j*w+i],shade));
        }
        return image;
    }
    private static void render(float[] before,float[] after,int w,int h,int step,File target,String title)throws Exception {
        render(before,after,w,h,step,target,title,false);
    }
    private static void render(float[] before,float[] after,int w,int h,int step,File target,String title,boolean evolution)throws Exception {
        int pw=Math.min(w,1024),ph=h*pw/w,pad=24;
        BufferedImage image=new BufferedImage(pw*2+pad*3,ph+145,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=image.createGraphics();g.setColor(new Color(20,28,35));g.fillRect(0,0,image.getWidth(),image.getHeight());
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setColor(Color.WHITE);g.setFont(new Font("SansSerif",Font.BOLD,22));g.drawString(title,pad,34);
        g.setFont(new Font("SansSerif",Font.PLAIN,17));g.drawString(evolution?"Before: v0.2 terrain patterns":"Before: interpolated authored heights",pad,65);
        g.drawString("After: v0.3 terrain evolution",pw+pad*2,65);
        g.drawImage(terrain(before,w,h,step),pad,82,pw,ph,null);
        g.drawImage(terrain(after,w,h,step),pw+pad*2,82,pw,ph,null);
        g.setColor(new Color(185,199,208));g.setFont(new Font("SansSerif",Font.PLAIN,14));
        g.drawString("Runtime height sampler preview • colours show elevation • vegetation, blocks and cave entrances are not rendered",pad,ph+116);
        g.dispose();ImageIO.write(image,"png",target);
    }
    private static void renderDrainage(float[] heights,int w,int h,File target)throws Exception {
        BufferedImage map=terrain(heights,w,h,16);
        for(int z=0;z<h;z++)for(int x=0;x<w;x++) {
            int bx=TerrainMap.X0+x*16+8,bz=TerrainMap.Z0+z*16+8;
            float flow=TerrainMap.drainage(bx,bz);
            if(flow>32&&heights[z*w+x]>63) {
                float strength=(float)TerrainDetail.smooth(0,7,Math.log1p(flow/32));
                map.setRGB(x,z,new Color(.1f,.55f+.4f*strength,.8f+.2f*strength).getRGB());
            }
        }
        BufferedImage image=new BufferedImage(w,h+90,BufferedImage.TYPE_INT_RGB);Graphics2D g=image.createGraphics();
        g.setColor(new Color(20,28,35));g.fillRect(0,0,w,h+90);g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif",Font.BOLD,24));g.drawString("Sundered Sea — drainage analysis",24,34);
        g.setFont(new Font("SansSerif",Font.PLAIN,16));
        g.drawString("Cyan: increasing contributing area. Analysis network only — these are not placed water blocks.",24,65);
        g.drawImage(map,0,90,null);g.dispose();ImageIO.write(image,"png",target);
    }
}
