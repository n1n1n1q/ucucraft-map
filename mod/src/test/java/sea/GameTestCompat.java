package sea;

import net.minecraft.core.HolderGetter;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

/** Test-only adapters for API names changed between the two supported releases. */
public final class GameTestCompat {
    public static RandomState random(HolderGetter<NormalNoise> noises,long seed,NoiseGeneratorSettings settings)throws Exception {
        String method;
        try { RandomState.class.getMethod("createForTesting",HolderGetter.class,long.class,NoiseGeneratorSettings.class);method="createForTesting"; }
        catch(NoSuchMethodException e){method="create";}
        return (RandomState)RandomState.class.getMethod(method,HolderGetter.class,long.class,NoiseGeneratorSettings.class)
            .invoke(null,noises,seed,settings);
    }
    public static int height(NoiseBasedChunkGenerator gen,int x,int z,LevelHeightAccessor bounds,RandomState random) {
        var column=gen.getBaseColumn(x,z,bounds,random);
        for(int y=gen.getMinY()+gen.getGenDepth()-1;y>=gen.getMinY();y--) {
            var block=column.getBlock(y);
            // 26.4 uses null as NoiseColumn.SOLID before the material pass.
            if(block==null || (!block.isAir() && block.getFluidState().isEmpty()))return y+1;
        }
        return gen.getMinY();
    }
    public static Object materials(RandomState random)throws Exception {
        try{return RandomState.class.getMethod("materialSystem").invoke(random);}
        catch(NoSuchMethodException e){return RandomState.class.getMethod("surfaceSystem").invoke(random);}
    }
    public static Object context(ChunkGenerator generator,LevelHeightAccessor bounds)throws Exception {
        return Class.forName("net.minecraft.world.level.levelgen.WorldGenerationContext")
            .getConstructor(ChunkGenerator.class,LevelHeightAccessor.class).newInstance(generator,bounds);
    }
}
