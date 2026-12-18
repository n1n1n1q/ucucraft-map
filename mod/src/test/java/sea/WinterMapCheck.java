package sea;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Regression sites and terrain distributions from the W2027 playtest. */
final class WinterMapCheck {
    static void check(NoiseBasedChunkGenerator gen, RandomState rng, boolean mega, int d, LevelHeightAccessor bounds) {
        if (d == 1 && !mega) {
            foundation();
            powder();
            quicksand();
        }
        int columns = 0;
        var peak = Landforms.PYRE;
        for (int dx = -120; dx <= 120; dx += 40) for (int dz = -120; dz <= 120; dz += 40) {
            int x = (int)(peak.cx()+dx)/d, z = (int)(peak.cz()+dz)/d;
            double[] cone = Landforms.coneAt(MapLayout.mapX(x,z,d),MapLayout.mapZ(x,z,d));
            if (cone == null || cone[2] > 1.2) continue;
            var col = gen.getBaseColumn(x,z,bounds,rng);
            int floor = (int)MapLayout.height(x,z,mega,d);
            for (int y = bounds.getMinY()+1; y < floor; y++) {
                var block = col.getBlock(y);
                if (block != null && (block.isAir() || !block.getFluidState().isEmpty()))
                    throw new AssertionError("Cavity under Pyre at "+x+","+y+","+z);
            }
            columns++;
        }
        if (columns < 20) throw new AssertionError("Too few crater samples");
        int fungi = 0, sand = 0, deep = 0, sculk = 0, cliffs = 0;
        var map = (MapBiomes)gen.getBiomeSource();
        for (int mz = -12270; mz < 12288; mz += 64) for (int mx = -16360; mx < 24576; mx += 64) {
            int x = mx/d, z = mz/d;
            int u = MapLayout.mapX(x,z,d), v = MapLayout.mapZ(x,z,d);
            int r = TerrainMap.biome(u,v);
            if (MapClimate.hard(r) && TerrainMap.height(u,v)>76 && TerrainMap.height(u+40,v)<62.5) cliffs++;
            if (r != 17 && r != 24 && r != 26 && r != 28) continue;
            float base = MapLayout.baseHeight(x,z,mega,d);
            if (base < 62.5) continue;
            int y = Math.round(MapLayout.height(x,z,mega,d));
            if (y < 64) continue;
            var top = RegionalSurface.material(x,y,z,1,false,mega,d);
            if (r == 28) {
                if (MapLayout.winter(x,z,d)>0 || !map.landBiomeAt(x,z).equals("mushroom_fields")
                        || top.is(Blocks.SNOW_BLOCK) || top.is(Blocks.POWDER_SNOW))
                    throw new AssertionError("Frozen Mushroom Island at "+x+","+z);
                for (int k = -64; k <= 64; k += 32)
                    if (TerrainMap.ocean(u+k,v)<2 || TerrainMap.ocean(u,v+k)<2)
                        throw new AssertionError("Cold water by Mushroom Island at "+u+","+v);
                fungi++;
            } else {
                if (GiantTreeFeature.roomy(map,"spruce",x,z,24,48,24))
                    throw new AssertionError("Oversized tree on region "+r);
                if (r == 17) { deep++; if (top.is(Blocks.SCULK)) sculk++; }
                if (r == 24) {
                    if (top.is(Blocks.GRASS_BLOCK) || !map.landBiomeAt(x,z).equals("beach"))
                        throw new AssertionError("Grass on sand island");
                    sand++;
                }
                if (r == 26 && top.is(Blocks.AMETHYST_BLOCK)) throw new AssertionError("Exposed amethyst");
            }
        }
        if (fungi < 50 || sand < 100 || deep < 100 || sculk*3 < deep || cliffs < 10)
            throw new AssertionError("Missing terrain samples "+fungi+"/"+sand+"/"+sculk+"/"+deep+"/"+cliffs);
        System.out.printf("PASS: W2027 divisor=%d mega=%b solid crater columns=%d mushroom=%d sand=%d sculk=%d/%d cliff samples=%d%n",
            d,mega,columns,fungi,sand,sculk,deep,cliffs);
    }

    private static void powder() {
        int drifts = 0, samples = 0;
        for (int x = 0; x < 4096; x += 4) for (int z = 0; z < 4096; z += 4) {
            if (RegionalSurface.Mixes.snowCover(x,68,z,false,false,false).is(Blocks.POWDER_SNOW)
                    || RegionalSurface.Mixes.snowCover(x,160,z,false,true,false).is(Blocks.POWDER_SNOW)
                    || RegionalSurface.Mixes.snowCover(x,160,z,true,true,true).is(Blocks.POWDER_SNOW))
                throw new AssertionError("Powder off mountain drift ground or on steep terrain");
            samples++;
            if (RegionalSurface.Mixes.snowCover(x,160,z,false,true,true).is(Blocks.POWDER_SNOW)) drifts++;
        }
        if (drifts*200 < samples || drifts*20 > samples) throw new AssertionError("Powder distribution "+drifts+"/"+samples);
        System.out.println("PASS: powder snow in "+drifts+"/"+samples+" mountain drift samples");
    }

    /** Quicksand only in deserts, savanna and swamps, sparse there, and pits more than a block deep. */
    private static void quicksand() {
        int pits = 0, deep = 0, hosts = 0;
        for (int z = -12270; z < 12288; z += 24) for (int x = -16360; x < 24576; x += 24) {
            if (MapLayout.weight(x,z,1) < 1 || MapLayout.baseHeight(x,z,false,1) < 63.5) continue;
            int y = Math.round(MapLayout.height(x,z,false,1));
            var biome = MapLayout.landBiome(x,z,false,1);
            boolean host = Landforms.dryCountry(biome) || biome == MapClimate.LandBiome.SWAMP
                || biome == MapClimate.LandBiome.MANGROVE_SWAMP;
            if (host) hosts++;
            if (!Quicksand.is(RegionalSurface.material(x,y,z,1,0.0,false,1))) continue;
            if (!host) throw new AssertionError("Quicksand in "+biome+" at "+x+","+z);
            pits++;
            if (Quicksand.is(RegionalSurface.material(x,y-1,z,2,0.0,false,1))) deep++;
        }
        if (pits < 20 || pits*25 > hosts || deep == 0)
            throw new AssertionError("Quicksand distribution "+pits+"/"+hosts+" deep "+deep);
        System.out.println("PASS: quicksand in "+pits+"/"+hosts+" desert, savanna and swamp samples, "+deep+" deeper than a block");
    }

    private static void foundation() {
        // A synthetic sea column crossing a negative chunk edge. Keep the original floor
        // and a pre-existing pillar, then verify that a second pass does no work.
        var blocks = new HashMap<BlockPos,BlockState>();
        var level = (WorldGenLevel)Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),
            new Class[]{WorldGenLevel.class}, (object, method, args) -> switch (method.getName()) {
                case "getMinY" -> -64;
                case "getBlockState" -> {
                    var pos = (BlockPos)args[0];
                    yield blocks.getOrDefault(pos, (pos.getY()<=20 ? Blocks.GRAVEL : pos.getX()==-1 ?
                        Blocks.PRISMARINE : Blocks.WATER).defaultBlockState());
                }
                case "setBlock" -> { blocks.put(((BlockPos)args[0]).immutable(),(BlockState)args[1]); yield true; }
                default -> throw new UnsupportedOperationException(method.getName());
            });
        var box = new BoundingBox(-3,39,3,54,61,60);
        if (!MonumentBaseFeature.support(level,box,-1,0) || blocks.size()!=2*13*18
                || !blocks.get(new BlockPos(-2,38,3)).is(Blocks.PRISMARINE_BRICKS)
                || !blocks.get(new BlockPos(-3,21,15)).is(Blocks.STONE)
                || MonumentBaseFeature.support(level,box,-1,0))
            throw new AssertionError("Monument foundation missed its footprint");
        System.out.println("PASS: monument foundation, chunk clipping and existing supports");
    }
}
