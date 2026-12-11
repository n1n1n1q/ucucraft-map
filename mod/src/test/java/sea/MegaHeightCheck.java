package sea;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Heightmap exports and measured before/after profile for the optional tall preset. */
public final class MegaHeightCheck {
    public static void main(String[] args)throws Exception {
        Path out=Path.of(args[0]);Files.createDirectories(out);
        int w=TerrainMap.WIDTH,h=TerrainMap.HEIGHT;
        BufferedImage normal=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        BufferedImage mega=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        BufferedImage heightmap=new BufferedImage(w,h,BufferedImage.TYPE_USHORT_GRAY);
        float peak=-1000,min=1000;int peakX=0,peakZ=0,tall=0,unchanged=0;
        try(var floats=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(out.resolve("mega-heightmap.f32"))))) {
            for(int iz=0;iz<h;iz++)for(int ix=0;ix<w;ix++) {
                int x=TerrainMap.X0+ix*16+8,z=TerrainMap.Z0+iz*16+8;
                float a=TerrainMap.height(x,z),b=TerrainMap.megaHeight(x,z);
                if(!Float.isFinite(b)||(a>=62.5)!=(b>=62.5)||b<a||b>=920)throw new AssertionError("Bad mega height at "+x+","+z);
                if(a<=90&&a!=b)throw new AssertionError("Changed lowland/coast");
                if(a==b)unchanged++;if(b>512)tall++;
                if(b>peak){peak=b;peakX=x;peakZ=z;}min=Math.min(min,b);
                int sample=Math.round((b+64)*32);heightmap.getRaster().setSample(ix,iz,0,sample);
                if(Math.abs(sample/32f-64-b)>.016)throw new AssertionError("Height export quantization error");
                floats.writeInt(Integer.reverseBytes(Float.floatToIntBits(b)));
                normal.setRGB(ix,iz,shade(x,z,a,false));mega.setRGB(ix,iz,shade(x,z,b,true));
            }
        }
        if(peak<600||tall<1000)throw new AssertionError("Mountains not substantially taller");
        ImageIO.write(heightmap,"png",out.resolve("mega-heightmap-16bit.png").toFile());
        BufferedImage decoded=ImageIO.read(out.resolve("mega-heightmap-16bit.png").toFile());
        if(decoded.getRaster().getDataBuffer().getDataType()!=java.awt.image.DataBuffer.TYPE_USHORT)throw new AssertionError("PNG lost 16-bit depth");
        for(int y=0;y<h;y+=37)for(int x=0;x<w;x+=31)
            if(decoded.getRaster().getSample(x,y,0)!=heightmap.getRaster().getSample(x,y,0))throw new AssertionError("PNG altered height samples");
        overview(normal,mega,out.resolve("mega-mountains-comparison.png"));
        profile(peakX,peakZ,out.resolve("mega-mountains-profile.png"));
        String metadata="""
            {
              "preset": "sundered_sea:mega_mountains",
              "width": 2048, "height": 1536,
              "blocks_per_pixel": 16,
              "first_sample_x": -16376, "first_sample_z": -12280,
              "columns": "+X", "rows": "+Z",
              "png_encoding": "unsigned 16-bit grayscale; Y = value / 32 - 64",
              "raw_encoding": "float32 little-endian, row-major, absolute Minecraft Y",
              "dimension_min_y": -64, "dimension_max_y": 1023,
              "sea_level": 63,
              "sample_min_y": %s, "sample_max_y": %s,
              "peak_x": %s, "peak_z": %s,
              "samples_above_y512": %s,
              "note": "Surface sampler only: caves, blocks, vegetation and structures are not included."
            }
            """.formatted(min,peak,peakX,peakZ,tall);
        Files.writeString(out.resolve("mega-heightmap.json"),metadata);
        System.out.println("PASS: mega heightmap "+w+"x"+h+"; peak Y="+peak+" at "+peakX+","+peakZ+
            "; samples above Y512="+tall+"; unchanged samples="+unchanged+"; 16-bit PNG round-trip passed.");
    }
    private static int shade(int x,int z,float height,boolean mega) {
        float hx=mega?TerrainMap.megaHeight(x+16,z):TerrainMap.height(x+16,z);
        float hz=mega?TerrainMap.megaHeight(x,z+16):TerrainMap.height(x,z+16);
        double shade=Math.clamp(1-.022*(hx-height)-.03*(hz-height),.3,1.5);
        Color c=height<62.5?new Color(26,90,142):height<67?new Color(194,180,127):height<160?new Color(83,133,78):
            height<300?new Color(138,145,111):height<500?new Color(143,143,137):new Color(229,236,239);
        return new Color((int)Math.clamp(c.getRed()*shade,0,255),(int)Math.clamp(c.getGreen()*shade,0,255),
            (int)Math.clamp(c.getBlue()*shade,0,255)).getRGB();
    }
    private static Graphics2D canvas(BufferedImage image) {
        Graphics2D g=image.createGraphics();g.setColor(new Color(20,28,35));g.fillRect(0,0,image.getWidth(),image.getHeight());
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(Color.WHITE);g.setFont(new Font("SansSerif",Font.BOLD,23));return g;
    }
    private static void overview(BufferedImage normal,BufferedImage mega,Path path)throws IOException {
        BufferedImage image=new BufferedImage(2120,900,BufferedImage.TYPE_INT_RGB);Graphics2D g=canvas(image);
        g.drawString("The Sundered Sea — same land layout, much taller mountain ranges",24,34);
        g.setFont(new Font("SansSerif",Font.PLAIN,17));g.drawString("Standard preset",24,66);g.drawString("Mega Mountains preset",1080,66);
        g.drawImage(normal,24,82,1024,768,null);g.drawImage(mega,1080,82,1024,768,null);
        g.drawString("Elevation colours and hillshade; not an in-game screenshot. Heightmap sampling: 16 blocks per pixel.",24,880);
        g.dispose();ImageIO.write(image,"png",path.toFile());
    }
    private static void profile(int cx,int z,Path path)throws IOException {
        BufferedImage image=new BufferedImage(1450,540,BufferedImage.TYPE_INT_RGB);Graphics2D g=canvas(image);
        g.drawString("Mountain height profile — 4,096 blocks across; Z="+z,70,35);
        g.setFont(new Font("SansSerif",Font.PLAIN,15));g.drawString("Standard: green     Mega Mountains: white     Sea level: blue",70,63);
        for(int y=0;y<=1000;y+=200) {
            int py=480-(int)(y*.38);g.setColor(new Color(55,65,74));g.drawLine(70,py,1380,py);
            g.setColor(Color.LIGHT_GRAY);g.drawString("Y "+y,8,py+5);
        }
        g.setColor(new Color(55,142,220));int sea=480-(int)(63*.38);g.drawLine(70,sea,1380,sea);
        for(int kind=0;kind<2;kind++) {
            g.setColor(kind==0?new Color(110,195,100):Color.WHITE);g.setStroke(new BasicStroke(2));
            int last=0;
            for(int i=0;i<=1310;i++) {
                int x=cx-2048+(int)(i*4096.0/1310);
                float h=kind==0?TerrainMap.height(x,z):TerrainMap.megaHeight(x,z);int py=480-Math.round(h*.38f);
                if(i>0)g.drawLine(69+i,last,70+i,py);last=py;
            }
        }
        g.setColor(Color.LIGHT_GRAY);g.drawString("X="+(cx-2048),70,510);g.drawString("X="+cx,700,510);g.drawString("X="+(cx+2048),1290,510);
        g.dispose();ImageIO.write(image,"png",path.toFile());
    }
}
