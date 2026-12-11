package sea;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.densityfunction.*;

public final class LayoutCheck {
    public static void check(NoiseBasedChunkGenerator generator, NoiseGeneratorSettings settings,
                             RandomState random, DensitySampler caves, DensitySampler raw,
                             boolean mega,int divisor)throws Exception {
        if(!(settings.materialRule().value() instanceof RegionalSurface surface) ||
                surface.divisor()!=divisor || surface.mega()!=mega)throw new AssertionError("Material scale mismatch");
        var resolver=generator.getBiomeSource().createResolver(random.createClimateSampler(SamplerContext.EMPTY_UNCACHED));
        int carved=0,rock=0,highCaves=0,coldChecked=0;
        float highest=0;
        boolean nativeIce=generator.getBiomeSource().possibleBiomes().stream()
            .anyMatch(b->b.is(Identifier.parse("minecraft:ice_caves")));
        for(int z=-11000/divisor;z<11000/divisor;z+=128/divisor)
            for(int x=-15000/divisor;x<15000/divisor;x+=128/divisor) {
                float h=MapLayout.height(x,z,mega,divisor);
                highest=Math.max(highest,h);
                if(h<100)continue;
                if(raw.sampleValue(SamplerContext.EMPTY_UNCACHED,x,(int)h+8,z)>=0)
                    throw new AssertionError("Solid above compact surface");
                if(raw.sampleValue(SamplerContext.EMPTY_UNCACHED,x,(int)h-8,z)<=0)
                    throw new AssertionError("Missing compact land");
                if(nativeIce && coldChecked==0 && MapLayout.cold(x,z,divisor) &&
                        TerrainDetail.noise(x/160.0,z/160.0,TerrainDetail.SEED+213)>-.3) {
                    if(!resolver.getNoiseBiome(x>>2,0,z>>2).is(Identifier.parse("minecraft:ice_caves")))
                        throw new AssertionError("Native ice caves missing below winter region");
                    coldChecked++;
                }
                if(h<150)continue;
                // Sample actual mountain interiors, including above vanilla's old build limit.
                for(int y=80;y<h-24;y+=24) {
                    float value=caves.sampleValue(SamplerContext.EMPTY_UNCACHED,x,y,z);
                    if(!Float.isFinite(value))throw new AssertionError("Nonfinite mountain density");
                    if(value<0){carved++;if(y>320)highCaves++;}else rock++;
                }
            }
        if(carved==0 || rock==0 || (mega && highCaves==0))throw new AssertionError("Solid or hollow mountains: "+carved+"/"+rock);
        if(nativeIce && coldChecked==0)throw new AssertionError("No native winter biome check");
        int southEdge=(TerrainMap.Z0+TerrainMap.HEIGHT*16)/divisor;
        if(MapLayout.weight(20000/divisor,southEdge+MapLayout.SEA_BAND+MapLayout.SEA_BLEND+16,divisor)!=0)throw new AssertionError("Wrong compact bounds");
        if(MapLayout.weight(20000/divisor,southEdge+MapLayout.SEA_BAND/2,divisor)!=1
            || MapLayout.height(20000/divisor,southEdge+MapLayout.SEA_BAND/2,mega,divisor)>50)throw new AssertionError("No open sea past the map edge");
        System.out.println("PASS: divisor="+divisor+" mega="+mega+" peak="+highest+
            "; mountain cave samples="+carved+"; rock="+rock+"; caves above Y320="+highCaves+"; native ice="+nativeIce);
    }

    public static void preview(Path output)throws Exception {
        int w=512,h=384;
        var image=new BufferedImage(w*3,h+100,BufferedImage.TYPE_INT_RGB);
        var g=image.createGraphics();g.setColor(new Color(20,28,35));g.fillRect(0,0,image.getWidth(),image.getHeight());
        g.setColor(Color.WHITE);g.setFont(new Font("SansSerif",Font.BOLD,18));
        for(int panel=0;panel<3;panel++){
            int d=1<<panel;
            g.drawString((d==1?"Full":d==2?"Half":"Quarter")+" — "+32768/d+" × "+24576/d,w*panel+12,26);
            for(int iz=0;iz<h;iz++)for(int ix=0;ix<w;ix++){
                int x=(TerrainMap.X0+ix*64+32)/d,z=(TerrainMap.Z0+iz*64+32)/d;
                float height=MapLayout.height(x,z,false,d);
                double dx=MapLayout.height(x+4,z,false,d)-MapLayout.height(x-4,z,false,d);
                double dz=MapLayout.height(x,z+4,false,d)-MapLayout.height(x,z-4,false,d);
                var b=height<63?Blocks.WATER.defaultBlockState():
                    RegionalSurface.material(x,Math.round(height),z,1,Math.hypot(dx,dz)>4,false,d);
                if(b==null)b=Blocks.GRASS_BLOCK.defaultBlockState();
                int color=b.getMapColor(null,BlockPos.ZERO).col;
                double shade=Math.clamp(.87+(dz-dx)*.02,.5,1.1);
                int r=(int)Math.min(255,((color>>16)&255)*shade),
                    green=(int)Math.min(255,((color>>8)&255)*shade),
                    blue=(int)Math.min(255,(color&255)*shade);
                image.setRGB(panel*w+ix,iz+40,(r<<16)|(green<<8)|blue);
            }
        }
        g.setFont(new Font("SansSerif",Font.PLAIN,14));
        g.drawString("Runtime surface-material previews • compact coasts softened and warped • vegetation and structures omitted",12,h+67);
        g.dispose();ImageIO.write(image,"png",output.toFile());
    }
}
