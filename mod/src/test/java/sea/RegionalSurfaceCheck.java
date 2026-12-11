package sea;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.densityfunction.*;
import net.minecraft.world.level.levelgen.material.*;
import net.minecraft.world.level.levelgen.material.rule.*;

/** Tests decoded preset rules against real Minecraft material contexts. */
public final class RegionalSurfaceCheck {
    public static void check(NoiseGeneratorSettings settings, RandomState random,
                             NoiseBasedChunkGenerator generator, boolean mega) throws Exception {
        if (!(settings.materialRule().value() instanceof RegionalSurface regional) || regional.mega() != mega)
            throw new AssertionError("Preset missing regional rule or wrong height mode");
        int[][] sites = new int[32][];
        int[] lava = null;
        for (int z=-11768;z<11768;z+=16) for (int x=-15864;x<15864;x+=16) {
            float h=MapLayout.height(x,z,mega,1);
            if(h<65 || TerrainMap.weight(x,z)<1) continue;
            int id=TerrainMap.biome(x,z);
            if(sites[id]==null || h<MapLayout.height(sites[id][0],sites[id][1],mega,1)) sites[id]=new int[]{x,z};
        }
        var constructor=MaterialRuleContext.class.getDeclaredConstructors()[0];
        constructor.setAccessible(true); // Test fixture only; no reflection in shipped code.
        var updateXZ=MaterialRuleContext.class.getDeclaredMethod("updateXZ",int.class,int.class,int.class,int.class);
        var updateY=MaterialRuleContext.class.getDeclaredMethod("updateY",int.class,int.class,int.class,int.class);
        updateXZ.setAccessible(true); updateY.setAccessible(true);
        var resolver=generator.getBiomeSource().createResolver(random.createClimateSampler(SamplerContext.EMPTY_UNCACHED));
        int checked=0;
        for(int[] site:sites) {
            if(site==null) continue;
            int x=site[0],z=site[1],y=Math.round(MapLayout.height(x,z,mega,1));
            MaterialRuleContext context;
            var volume=new DensityVolume(16,1,16,x,0,z);
            var samplers=random.samplersWithContext(SamplerContext.EMPTY_UNCACHED);
            if(constructor.getParameterCount()==7) {
                context=(MaterialRuleContext)constructor.newInstance(GameTestCompat.materials(random),random,volume,samplers,
                    (java.util.function.Function<BlockPos,Holder<net.minecraft.world.level.biome.Biome>>)
                        pos->resolver.getNoiseBiome(pos.getX()>>2,pos.getY()>>2,pos.getZ()>>2),
                    GameTestCompat.context(generator,LevelHeightAccessor.create(-64,mega?1088:384)),
                    generator.getBiomeSource().possibleBiomes());
            } else {
                Class<?> type=constructor.getParameterTypes()[4];
                Object biomeResolver=java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},
                    (proxy,method,args)-> {
                        if(args.length==1 && args[0] instanceof BlockPos pos)
                            return resolver.getNoiseBiome(pos.getX()>>2,pos.getY()>>2,pos.getZ()>>2);
                        return resolver.getNoiseBiome(((Integer)args[0])>>2,((Integer)args[1])>>2,((Integer)args[2])>>2);
                    });
                context=(MaterialRuleContext)constructor.newInstance(GameTestCompat.materials(random),random,volume,samplers,
                    biomeResolver,generator.getBiomeSource().possibleBiomes());
            }
            updateXZ.invoke(context,x,z,0,0);
            updateY.invoke(context,1,64,Integer.MIN_VALUE,y);
            var rule=regional.compile(context);
            BlockState expected=RegionalSurface.material(x,y,z,1,false,mega);
            if(!Objects.equals(rule.tryApply(x,y,z),expected))
                throw new AssertionError("Surface evaluator failed for "+RegionalSurface.palette(TerrainMap.biome(x,z)).name()+" at "+x+","+y+","+z+" min="+context.getMinSurfaceLevel()+" expected="+expected+" actual="+rule.tryApply(x,y,z));
            // A sentinel fallback proves guards delegate, rather than painting caves/water.
            var guarded=new RegionalSurface(new BlockRule(Blocks.DIAMOND_BLOCK.defaultBlockState()),mega).compile(context);
            updateY.invoke(context,1,64,y+5,y);
            if(!guarded.tryApply(x,y,z).is(Blocks.DIAMOND_BLOCK))throw new AssertionError("Underwater override");
            updateY.invoke(context,1,64,Integer.MIN_VALUE,-48);
            if(!guarded.tryApply(x,-48,z).is(Blocks.DIAMOND_BLOCK))throw new AssertionError("Deep cave override");
            if(!guarded.tryApply(40000,y,40000).is(Blocks.DIAMOND_BLOCK))throw new AssertionError("Outside override");
            checked++;
        }
        // The one active volcano: Pyre's summit crater holds a lava lake over magma.
        lava=new int[]{TerrainMap.X0+1517*16+8,TerrainMap.Z0+1373*16+8};
        if(!Landforms.craterLava(lava[0],lava[1]))throw new AssertionError("Pyre crater lake missing");
        if(checked<30 || lava==null)throw new AssertionError("Insufficient regional coverage: "+checked);
        int x=lava[0],z=lava[1],y=Math.round(MapLayout.height(x,z,mega,1));
        if(!RegionalSurface.material(x,y,z,1,false,mega).is(Blocks.LAVA) ||
           !RegionalSurface.material(x,y-1,z,2,false,mega).is(Blocks.MAGMA_BLOCK))
            throw new AssertionError("Missing lava/magma channel");
        // These regions share vanilla biomes but must keep different custom rocks.
        for(int id:new int[]{13,19,21,22,26,29}) {
            int[] s=sites[id];
            var rock=RegionalSurface.material(s[0],100,s[1],12,false,mega);
            if(rock==null || rock.is(Blocks.GRASS_BLOCK) || rock.is(Blocks.SNOW_BLOCK))
                throw new AssertionError("Regional geology missing: "+id);
        }
        System.out.println("PASS: "+checked+" regional material contexts; lava/magma; cave, water and outside fallback; mega="+mega);
        if(!mega) preview(Path.of("../../dist/regional-materials.png"));
    }

    private static void preview(Path output)throws Exception {
        int w=1024,h=768;
        BufferedImage image=new BufferedImage(w,h+190,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=image.createGraphics();
        g.setColor(new Color(20,28,35));g.fillRect(0,0,w,h+190);
        g.setColor(Color.WHITE);g.setFont(new Font("SansSerif",Font.BOLD,22));
        g.drawString("Sundered Sea — regional surface materials",20,30);
        g.setFont(new Font("SansSerif",Font.PLAIN,14));
        g.drawString("Runtime material sampler • approximate block map colours • vegetation and structures omitted",20,54);
        for(int iz=0;iz<h;iz++)for(int ix=0;ix<w;ix++){
            int x=TerrainMap.X0+ix*32+16,z=TerrainMap.Z0+iz*32+16;
            float y=TerrainMap.height(x,z);
            double dx=TerrainMap.height(x+8,z)-TerrainMap.height(x-8,z);
            double dz=TerrainMap.height(x,z+8)-TerrainMap.height(x,z-8);
            BlockState b=y<63?Blocks.WATER.defaultBlockState():
                RegionalSurface.material(x,Math.round(y),z,1,Math.hypot(dx,dz)>4,false);
            if(b==null)b=Blocks.GRASS_BLOCK.defaultBlockState();
            int rgb=b.getMapColor(null,BlockPos.ZERO).col;
            double shade=Math.clamp(.86+(dz-dx)*.014,.5,1.1);
            int r=(int)Math.min(255,((rgb>>16)&255)*shade);
            int green=(int)Math.min(255,((rgb>>8)&255)*shade),blue=(int)Math.min(255,(rgb&255)*shade);
            image.setRGB(ix,iz+70,(r<<16)|(green<<8)|blue);
        }
        String[] labels={"Basalt / blackstone: volcanic regions","Calcite: Marblehold","Terracotta bands: mesas",
                         "Ice / snow: glaciers","Pale moss: Pale Hollow","Lava: authored channels"};
        for(int i=0;i<labels.length;i++)g.drawString(labels[i],20+(i%3)*340,h+96+(i/3)*25);
        g.dispose();ImageIO.write(image,"png",output.toFile());
    }
}
