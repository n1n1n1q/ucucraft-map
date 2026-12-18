package sea;

import java.nio.file.Path;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.densityfunction.*;

/** Headless game-code integration check, not a substitute for a Fabric launch. */
public final class WorldgenCheck {
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        // Simulate the mod registration window without a Fabric installation.
        // This reflection is ONLY in this test, never shipped in the mod.
        var bootstrapped = Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapped.setAccessible(true);
        bootstrapped.setBoolean(null, true);
        new SunderedSea().onInitialize();
        bootstrapped.setBoolean(null, false);
        Bootstrap.bootStrap();
        var vanilla = new VanillaPackResourcesBuilder().pushJarResources().exposeNamespace("minecraft")
            .build(info("vanilla"));
        var custom = new PathPackResources(info("sundered_sea"), Path.of(args[0]));
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(vanilla.fullResources(), custom))) {
            var builtins = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
            var tags = net.minecraft.tags.TagLoader.loadTagsForExistingRegistries(resources, builtins);
            tags.forEach(Registry.PendingTags::apply);
            var lookups = net.minecraft.tags.TagLoader.buildUpdatedLookups(builtins, tags);
            var registries = RegistryDataLoader.load(resources, lookups, RegistryDataLoader.WORLD_REGISTRIES, Runnable::run).join();
            var settings = registries.lookupOrThrow(Registries.NOISE_SETTINGS).getValue(Identifier.parse("sundered_sea:overworld"));
            if (settings == null) throw new AssertionError("Missing noise settings");
            var random = GameTestCompat.random(registries.lookupOrThrow(Registries.NOISE), 8675309L, settings);
            var functions = registries.lookupOrThrow(Registries.DENSITY_FUNCTION);
            var density = functions.getValue(Identifier.parse("sundered_sea:overworld/final_density"));
            var terrain = functions.getValue(Identifier.parse("sundered_sea:overworld/sloped_cheese"));
            var raw = random.getSampler(terrain);
            var caves = random.getSampler(density);
            float height = TerrainMap.height(0, 0);
            if (height < 63 || height > 180) throw new AssertionError("Bad spawn height " + height);
            if (raw.sampleValue(SamplerContext.EMPTY_UNCACHED, 0, (int)height - 8, 0) <= 0)
                throw new AssertionError("Land not solid below surface");
            if (raw.sampleValue(SamplerContext.EMPTY_UNCACHED, 0, (int)height + 8, 0) >= 0)
                throw new AssertionError("Land not air above surface");
            int carved = 0, solid = 0;
            for (int x = -128; x <= 128; x += 8) for (int z = -128; z <= 128; z += 8)
                for (int y = -48; y <= 32; y += 4) {
                    float value = caves.sampleValue(SamplerContext.EMPTY_UNCACHED, x, y, z);
                    if (!Float.isFinite(value)) throw new AssertionError("Non-finite cave density");
                    if (value < 0) carved++; else solid++;
                }
            if (carved == 0 || solid == 0) throw new AssertionError("Missing caves or solid rock");
            if (TerrainMap.weight(40000, 40000) != 0) throw new AssertionError("Missing outside fallback");
            var vanillaTerrain = random.getSampler(functions.getValue(Identifier.parse("minecraft:overworld/sloped_cheese")));
            for (int y = -48; y < 280; y += 16) {
                float a = raw.sampleValue(SamplerContext.EMPTY_UNCACHED, 40000, y, 40000);
                float b = vanillaTerrain.sampleValue(SamplerContext.EMPTY_UNCACHED, 40000, y, 40000);
                if (a != b) throw new AssertionError("Outside map differs from vanilla terrain");
            }
            var preset = registries.lookupOrThrow(Registries.WORLD_PRESET).getValue(Identifier.parse("sundered_sea:sundered_sea"));
            if (preset == null) throw new AssertionError("Missing world preset");
            var generator = (NoiseBasedChunkGenerator) preset.overworld().orElseThrow().generator();
            var resolver = generator.getBiomeSource().createResolver(random.createClimateSampler(SamplerContext.EMPTY_UNCACHED));
            var surfaceBiome = resolver.getNoiseBiome(0, 32, 0);
            // The Heartland is temperate grassland: plains or upland meadow.
            var expectedSpawn = MapLayout.landBiome(0, 0, false, 1);
            if (!surfaceBiome.is(Identifier.parse(expectedSpawn.id)) || !Set.of(MapClimate.LandBiome.PLAINS,
                    MapClimate.LandBiome.SUNFLOWER_PLAINS, MapClimate.LandBiome.MEADOW).contains(expectedSpawn))
                throw new AssertionError("Wrong Heartland surface biome " + surfaceBiome);
            var bounds = net.minecraft.world.level.LevelHeightAccessor.create(-64, 384);
            RegionalSurfaceCheck.check(settings, random, generator, false);
            int baseHeight = GameTestCompat.height(generator,0,0,bounds,random);
            if (Math.abs(baseHeight - height) > 8) throw new AssertionError("Generator lost map surface: " + baseHeight);
            System.out.println("PASS: vanilla generator base height=" + baseHeight + "; Heartland biome=" + surfaceBiome.unwrapKey().orElseThrow().identifier());
            System.out.println("PASS: world registries loaded; spawn height=" + height + "; cave samples=" + carved + "; rock samples=" + solid + "; outside terrain matches vanilla.");
            var megaSettings=registries.lookupOrThrow(Registries.NOISE_SETTINGS).getValue(Identifier.parse("sundered_sea:mega"));
            var megaPreset=registries.lookupOrThrow(Registries.WORLD_PRESET).getValue(Identifier.parse("sundered_sea:mega_mountains"));
            var megaGenerator=(NoiseBasedChunkGenerator)megaPreset.overworld().orElseThrow().generator();
            var megaRandom=GameTestCompat.random(registries.lookupOrThrow(Registries.NOISE),8675309L,megaSettings);
            RegionalSurfaceCheck.check(megaSettings, megaRandom, megaGenerator, true);
            var tallBounds=net.minecraft.world.level.LevelHeightAccessor.create(-64,1088);
            if(megaGenerator.getGenDepth()!=1088||megaGenerator.getMinY()!=-64)throw new AssertionError("Wrong mega vertical range");
            float peak=0;int peakX=0,peakZ=0;
            for(int x=-16000;x<16000;x+=64)for(int z=-12000;z<12000;z+=64) {
                float value=TerrainMap.megaHeight(x,z);
                if(value>peak){peak=value;peakX=x;peakZ=z;}
            }
            if(peak<600||peak>=920)throw new AssertionError("Mega peak outside target: "+peak);
            int generatedPeak=GameTestCompat.height(megaGenerator,peakX,peakZ,tallBounds,megaRandom);
            // Landforms reshape the summit; the generator must follow the final surface.
            peak=MapLayout.height(peakX,peakZ,true,1);
            if(Math.abs(generatedPeak-peak)>20)throw new AssertionError("Tall terrain cut off: expected "+peak+" got "+generatedPeak);
            int megaSpawn=GameTestCompat.height(megaGenerator,0,0,tallBounds,megaRandom);
            if(Math.abs(megaSpawn-baseHeight)>3)throw new AssertionError("Mega changed Heartland lowlands");
            var megaDensity=megaRandom.getSampler(functions.getValue(Identifier.parse("sundered_sea:mega/overworld/final_density")));
            if(megaDensity.sampleValue(SamplerContext.EMPTY_UNCACHED,peakX,1000,peakZ)>=0)throw new AssertionError("Solid sky above mega peak");
            int megaCaves=0;
            for(int x=-128;x<=128;x+=16)for(int z=-128;z<=128;z+=16)for(int y=-48;y<32;y+=8)
                if(megaDensity.sampleValue(SamplerContext.EMPTY_UNCACHED,x,y,z)<0)megaCaves++;
            if(megaCaves==0)throw new AssertionError("Mega lost vanilla caves");
            for(int divisor:new int[]{1,2,3,4})for(boolean tall:new boolean[]{false,true}) {
                String name=divisor==1?(tall?"mega":"overworld"):(divisor==2?"half":divisor==3?"third":"quarter")+(tall?"_mega":"");
                String presetName=divisor==1?(tall?"mega_mountains":"sundered_sea"):name;
                String prefix=divisor==1?(tall?"mega/overworld/":"overworld/"):name+"/overworld/";
                var config=registries.lookupOrThrow(Registries.NOISE_SETTINGS).getValue(Identifier.parse("sundered_sea:"+name));
                var worldPreset=registries.lookupOrThrow(Registries.WORLD_PRESET).getValue(Identifier.parse("sundered_sea:"+presetName));
                var gen=(NoiseBasedChunkGenerator)worldPreset.overworld().orElseThrow().generator();
                var rng=GameTestCompat.random(registries.lookupOrThrow(Registries.NOISE),8675309L,config);
                if(divisor==4 && tall) {
                    for(int[] shore:new int[][]{{1432,-408},{1424,-408},{1432,-400},{-365,-432},{-800,1568}}) {
                        var column=gen.getBaseColumn(shore[0],shore[1],tallBounds,rng);
                        var surface=column.getBlock(62);
                        if(surface==null || !surface.is(net.minecraft.world.level.block.Blocks.WATER))
                            throw new AssertionError("Dry coastal shelf at "+Arrays.toString(shore));
                    }
                }
                ClimateCheck.check(gen,rng,tall,divisor);
                WinterMapCheck.check(gen,rng,tall,divisor,tall?tallBounds:bounds);
                if(divisor>=3 || !tall)LandformCheck.check(gen,rng,tall,divisor,tall?tallBounds:bounds);
                VolcanoCheck.check(gen,rng,tall,divisor,tall?tallBounds:bounds);
                OreCheck.check(gen,rng,tall,divisor,tall?tallBounds:bounds);
                LayoutCheck.check(gen,config,rng,
                    rng.getSampler(functions.getValue(Identifier.parse("sundered_sea:"+prefix+"final_density"))),
                    rng.getSampler(functions.getValue(Identifier.parse("sundered_sea:"+prefix+"sloped_cheese"))),tall,divisor);
            }
            LayoutCheck.preview(Path.of("../../dist/map-size-comparison.png"));
            System.out.println("PASS: mega dimension -64..1023; sampled peak="+peak+" at "+peakX+","+peakZ+
                "; generator height="+generatedPeak+"; spawn="+megaSpawn+"; cave samples="+megaCaves);
        }
    }
    private static PackLocationInfo info(String id) {
        return new PackLocationInfo(id, Component.literal(id), PackSource.BUILT_IN, Optional.empty());
    }
}
