package sea;

import java.util.List;
import java.util.stream.Stream;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.*;

public final class MapBiomes extends BiomeSource {
    public static final MapCodec<MapBiomes> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        BiomeSource.CODEC.fieldOf("delegate").forGetter((MapBiomes b) -> b.delegate),
        Biome.CODEC.listOf().fieldOf("land").forGetter((MapBiomes b) -> b.land),
        Biome.CODEC.listOf().fieldOf("oceans").forGetter((MapBiomes b) -> b.oceans),
        Biome.CODEC.listOf().fieldOf("underground").forGetter((MapBiomes b) -> b.underground),
        Codec.BOOL.optionalFieldOf("mega",false).forGetter((MapBiomes b) -> b.mega),
        MapLayout.SCALE_CODEC.optionalFieldOf("divisor",1).forGetter((MapBiomes b) -> b.divisor)
    ).apply(i, MapBiomes::new));
    private final BiomeSource delegate;
    private final List<Holder<Biome>> land, oceans, underground;
    private final boolean mega;
    private final int divisor;
    public MapBiomes(BiomeSource delegate, List<Holder<Biome>> land, List<Holder<Biome>> oceans, List<Holder<Biome>> underground,boolean mega,int divisor) {
        this.delegate = delegate; this.land = List.copyOf(land); this.oceans = List.copyOf(oceans);
        this.underground = List.copyOf(underground);
        this.mega=mega; this.divisor=divisor;
        // Saves made before 0.9 list the 32 authored region biomes; newer ones list the climate set.
        if (land.isEmpty() || (oceans.size() != 10 && oceans.size() != 12)) throw new IllegalArgumentException("Invalid terrain biome palette");
    }
    public boolean mega() { return mega; }
    public int divisor() { return divisor; }
    private volatile Holder<Biome>[] climate;
    /** Resolves climate biomes by ID from this source's biomes, with release fallbacks. */
    @SuppressWarnings("unchecked")
    Holder<Biome>[] climateHolders() {
        var table=climate;
        if(table!=null)return table;
        var byId=new java.util.HashMap<String,Holder<Biome>>();
        Stream.concat(Stream.concat(land.stream(),oceans.stream()),delegate.possibleBiomes().stream())
            .forEach(h->h.unwrapKey().ifPresent(k->byId.putIfAbsent(k.identifier().toString(),h)));
        var values=MapClimate.LandBiome.values();
        table=new Holder[values.length];
        for(var biome:values) {
            var choice=biome;
            while(choice!=null && !byId.containsKey(choice.id))choice=choice.fallback;
            if(choice==null)throw new IllegalStateException("No biome available for "+biome.id);
            table[biome.ordinal()]=byId.get(choice.id);
        }
        return climate=table;
    }
    /**
     * The land biome id the map puts at (x,z), after release fallbacks, or null over water
     * or outside the map. Needs no loaded chunk, so giants can look beyond their own.
     */
    public String landBiomeAt(int x, int z) {
        if (MapLayout.weight(x,z,divisor) < .5) return null;
        float base = MapLayout.baseHeight(x,z,mega,divisor);
        if (base < 62.5f) return null;
        return climateHolders()[MapLayout.landBiome(x,z,mega,divisor,base).ordinal()].unwrapKey()
            .map(k -> k.identifier().getPath()).orElse(null);
    }
    @Override protected MapCodec<? extends BiomeSource> codec() { return CODEC; }
    @Override protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return Stream.concat(delegate.possibleBiomes().stream(), Stream.concat(land.stream(), oceans.stream())).distinct();
    }
    @Override public NoiseBiomeResolver createResolver(Climate.Sampler sampler) {
        NoiseBiomeResolver original = delegate.createResolver(sampler);
        var table = climateHolders();
        return (qx, qy, qz) -> {
            int x = qx * 4, y = qy * 4, z = qz * 4;
            Holder<Biome> vanilla = original.getNoiseBiome(qx, qy, qz);
            if (MapLayout.weight(x,z,divisor) < .5) return vanilla;
            // Preserve vanilla's cave biome decisions, including new cave biomes.
            float height = MapLayout.height(x,z,mega,divisor);
            float base = MapLayout.baseHeight(x,z,mega,divisor);
            int mx=MapLayout.mapX(x,z,divisor),mz=MapLayout.mapZ(x,z,divisor);
            // Native ice-cave biome and its features, when present in the target release.
            if (y > -48 && y < Math.min(96,height-16) && MapLayout.cold(x,z,divisor)
                    && TerrainDetail.noise(x/160.0,z/160.0,TerrainDetail.SEED+213)>-.3) {
                for (var cave:underground)
                    if(cave.is(net.minecraft.resources.Identifier.parse("minecraft:ice_caves")))return cave;
            }
            if (y < height - 12 && underground.contains(vanilla)) return vanilla;
            // Ponds and flooded canyon floors keep their land biome; only mapped water is aquatic.
            if (base < 62.5f) {
                int ocean=MapLayout.outside(x,z,divisor)>0 ? MapLayout.edgeSea(x,z,divisor) : TerrainMap.ocean(mx,mz);
                if(ocean==TerrainMap.WADI)ocean=5;
                if(ocean==5 && oceans.size()==12)return oceans.get(MapLayout.cold(x,z,divisor)?11:10);
                return oceans.get(Math.min(ocean,4)*2+(height<38?1:0));
            }
            return table[MapLayout.landBiome(x,z,mega,divisor,base).ordinal()];
        };
    }
}
