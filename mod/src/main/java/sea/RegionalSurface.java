package sea;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.*;

/** Regional surface veneer; vanilla remains responsible for caves, ores and features. */
public record RegionalSurface(MaterialRule fallback, boolean mega, int divisor) implements MaterialRule {
    public static final MapCodec<RegionalSurface> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        MaterialRule.CODEC.fieldOf("fallback").forGetter(RegionalSurface::fallback),
        Codec.BOOL.optionalFieldOf("mega", false).forGetter(RegionalSurface::mega),
        MapLayout.SCALE_CODEC.optionalFieldOf("divisor",1).forGetter(RegionalSurface::divisor)
    ).apply(i, RegionalSurface::new));

    public RegionalSurface(MaterialRule fallback, boolean mega) { this(fallback,mega,1); }

    public record Palette(String name, BlockState top, BlockState sub, int depth,
                          BlockState[] rock, boolean snowy, String style) {}
    private static final class Data {
        static final List<Palette> PALETTE = new ArrayList<>();
        static final byte[] MASK = new byte[TerrainMap.WIDTH * TerrainMap.HEIGHT];
        static {
            try (var in = new BufferedReader(new InputStreamReader(
                    Objects.requireNonNull(RegionalSurface.class.getResourceAsStream("/sea/palette.tsv")),
                    StandardCharsets.UTF_8))) {
                for (String line; (line = in.readLine()) != null;) {
                    String[] p = line.split("\t");
                    PALETTE.add(new Palette(p[0], block(p[1]), block(p[2]), Integer.parseInt(p[3]),
                        Arrays.stream(p[4].split(",")).map(RegionalSurface::block).toArray(BlockState[]::new),
                        Boolean.parseBoolean(p[5]), p[6]));
                }
                if (PALETTE.size() != 32) throw new IOException("Invalid regional palette");
            } catch (IOException e) { throw new ExceptionInInitializerError(e); }
            try (var in = new DataInputStream(new BufferedInputStream(
                    Objects.requireNonNull(RegionalSurface.class.getResourceAsStream("/sea/appearance.bin"))))) {
                if (in.readInt() != 0x53534544 || in.readInt() != TerrainMap.WIDTH || in.readInt() != TerrainMap.HEIGHT)
                    throw new IOException("Invalid appearance masks");
                in.readFully(MASK);
                if (in.read() != -1) throw new IOException("Trailing appearance data");
            } catch (IOException e) { throw new ExceptionInInitializerError(e); }
        }
    }
    private static final Map<String, BlockState> BLOCK_CACHE = new HashMap<>();
    private static synchronized BlockState block(String name) {
        return BLOCK_CACHE.computeIfAbsent(name, n -> {
            var id = Identifier.parse("minecraft:" + n);
            if (!BuiltInRegistries.BLOCK.containsKey(id)) throw new IllegalArgumentException("Unknown block " + n);
            return BuiltInRegistries.BLOCK.getValue(id).defaultBlockState();
        });
    }
    public static Palette palette(int id) { return Data.PALETTE.get(id); }
    public static int mask(int x, int z) {
        int cx = Math.floorDiv(x - TerrainMap.X0, 16), cz = Math.floorDiv(z - TerrainMap.Z0, 16);
        return cx < 0 || cz < 0 || cx >= TerrainMap.WIDTH || cz >= TerrainMap.HEIGHT ? 0 :
            Data.MASK[cz * TerrainMap.WIDTH + cx];
    }

    @Override public RuleEvaluator compile(MaterialRuleContext context) {
        RuleEvaluator original = fallback.compile(context);
        return (x, y, z) -> {
            // Let native cave biomes own their surfaces and features.
            boolean nativeIce=context.getBiome().is(Identifier.parse("minecraft:ice_caves"));
            if(nativeIce)return original.tryApply(x,y,z);
            float localHeight=MapLayout.height(x,z,mega,divisor);
            // 26.3 fallback: frost the exposed walls/floors of existing cold-region caves.
            if (!nativeIce && MapLayout.weight(x,z,divisor)==1 && MapLayout.cold(x,z,divisor)
                    && y > -32 && y < localHeight-24 && context.waterHeight()<=y
                    && (context.stoneDepthAbove()<=2 || context.stoneDepthBelow()<=2))
                return block(TerrainDetail.noise(x/28.0,z/28.0,TerrainDetail.SEED+214)>.35 ? "blue_ice" : "packed_ice");
            if(localHeight<62.5 && y<63 && context.waterHeight()>y && context.stoneDepthAbove()==1
                    && Math.abs(y-localHeight)<5 && MapLayout.weight(x,z,divisor)==1) {
                int mx=MapLayout.mapX(x,z,divisor),mz=MapLayout.mapZ(x,z,divisor);
                // Dark volcanic sediment off Pyre: basalt, blackstone and gravel.
                double[] cone=Landforms.coneAt(mx,mz);
                if(cone!=null && cone[1]<1.2 && localHeight>=12)return Mixes.pick(Mixes.DARK_SEABED,x,y,z,1);
                return seabed(x,y,z,localHeight,TerrainMap.ocean(mx,mz));
            }
            // Dry ground down to Y 56 (river banks, the waterline) keeps the regional surface,
            // so vanilla biome rules no longer paint stray bands along shores.
            if (MapLayout.weight(x,z,divisor) < 1 || y < 56
                    || context.waterHeight() > y || context.stoneDepthAbove() < 1)
                return original.tryApply(x,y,z);
            float height = localHeight;
            if (height < 56 || y < height - 24) return original.tryApply(x,y,z);
            BlockState result = material(x,y,z,context.stoneDepthAbove(),
                Math.hypot(context.surfaceGradientX(),context.surfaceGradientZ()), mega, divisor);
            return result == null ? original.tryApply(x,y,z) : result;
        };
    }

    /** Also used by the material preview and deterministic checks. Depth starts at one. */
    public static BlockState material(int x,int y,int z,int depth,boolean steep,boolean mega) {
        return material(x,y,z,depth,steep?5:0,mega,1);
    }
    public static BlockState material(int x,int y,int z,int depth,boolean steep,boolean mega,int divisor) {
        return material(x,y,z,depth,steep?5:0,mega,divisor);
    }
    /** {@code slope} is the surface gradient magnitude; above 4 is a cliff face. */
    public static BlockState material(int x, int y, int z, int depth, double slope, boolean mega, int divisor) {
        if (MapLayout.weight(x,z,divisor) < 1 || y < 56 || depth < 1 || depth > 16) return null;
        boolean steep = slope > 4;
        int mx=MapLayout.mapX(x,z,divisor),mz=MapLayout.mapZ(x,z,divisor);
        int region=TerrainMap.biome(mx,mz);
        Palette p = palette(region);
        double q = TerrainDetail.noise(x/83.0,z/83.0,TerrainDetail.SEED+102);
        int flags = mask(mx,mz);
        boolean volcanic = MapClimate.volcanic(region);
        var biome=MapLayout.landBiome(x,z,mega,divisor);
        // Island surfaces take precedence over snowlines, beach blends and dry washes.
        if (region == 28 && depth <= 3)
            return depth == 1 ? Mixes.pick(Mixes.MYCELIUM,x,y,z,1) : Blocks.DIRT.defaultBlockState();
        if (region == 24 && depth <= 4)
            return steep ? Blocks.SANDSTONE.defaultBlockState() : Mixes.pick(Mixes.SAND,x,y,z,1);
        if (region == 17 && y >= 64 && depth <= 2) {
            double veil = TerrainDetail.noise(x/57.,z/57.,447) + .35*TerrainDetail.noise(x/13.,z/13.,448);
            if (steep || depth == 2) return Mixes.pick(Mixes.DEEPSLATE,x,y,z,1);
            if (veil > -.32) return Mixes.pick(Mixes.SCULK,x,y,z,1);
            if (veil > -.53) return Blocks.MOSS_BLOCK.defaultBlockState();
        }
        boolean wet = MapClimate.wetness(mx,mz) > .15 || biome==MapClimate.LandBiome.SWAMP;
        // Strata: mesas keep their banding, with a ragged one-block jitter at band edges.
        int band = Math.floorDiv(y + (int)(q*3) + (grain(x,y,z,301) > .8 ? 1 : 0), 4);
        // Mesa regions show terracotta strata only in dry country; in cooler climates the same
        // uplands are ordinary granite and stone.
        boolean strata = !MapClimate.mesa(region) || Landforms.dryCountry(biome);
        BlockState rockBase = strata ? p.rock[Math.floorMod(band, p.rock.length)]
            : region == 12 ? Blocks.GRANITE.defaultBlockState() : Blocks.STONE.defaultBlockState();
        BlockState rock = Mixes.rock(rockBase, x, y, z, depth == 1 && !steep, wet);
        // Hot springs, sinter terraces, sulfur crust and lava flows on the volcanoes.
        BlockState hot = hotGround(x, y, z, mx, mz, region, depth, steep, mega, divisor);
        if (hot != null) return hot;
        boolean follow=MapClimate.follows(region,biome);
        // Lava: summit crater lakes, and authored corridors where the ground is gentle enough to
        // hold a pool. On slopes a corridor becomes a cooled flow of magma and blackstone.
        boolean onCone = Landforms.onCone(mx,mz);
        boolean lava = Landforms.craterLava(mx,mz) || ((flags & 2) != 0 && !onCone && region == 22);
        if (lava) {
            if (depth == 1) return slope < 1.5 ? Blocks.LAVA.defaultBlockState() : Mixes.cooledFlow(x,y,z);
            return depth <= 3 ? Blocks.MAGMA_BLOCK.defaultBlockState() : rock;
        }
        if (depth > p.depth + 1) return rock;
        boolean glacier=p.style.equals("glacier");
        // The northern winter: a deep snow pack over everything, beaches and slopes included;
        // only sheer cliffs show some rock through it.
        double winter = volcanic || glacier ? 0 : MapLayout.winter(x,z,divisor);
        boolean wintry = winter > 0 && patch(x,y,z,461) < winter;
        if (wintry && depth <= 3) {
            if (!steep) return depth == 1 ? Mixes.snowCover(x,y,z,false,mountainSnow(biome,y),driftGround(biome)) : Blocks.SNOW_BLOCK.defaultBlockState();
            if (depth == 1 && (mountainSnow(biome,y) || grain(x,y,z,462) < .6)) return Mixes.snowCover(x,y,z,true,mountainSnow(biome,y),false);
        }
        // Quicksand pits: wet sand at desert oases, in dry washes, on hot river banks and in swamps.
        if (follow && depth <= 3 && quicksand(x,z,y+depth-1,mx,mz,biome,slope,mega,divisor) >= depth)
            return Quicksand.state();
        // Most palettes take the climate biome's ground; mesas do so outside the badlands belt
        // and ice sheets once thawed. Bare-rock and volcanic palettes keep their own tops.
        if (depth > 1) {
            if (steep || (strata && p.rock.length > 1)) return rock;
            return follow ? subsoil(biome.surface,p.sub,rock) : p.sub;
        }
        // Dry washes: the old drainage lines of dry country hold sand and gravel, not water.
        if (!steep) {
            double wash = TerrainMap.wadi(mx,mz);
            if (wash > 0 && grain(x,y,z,324) < wash*1.5)
                return Mixes.pick(biome.surface == MapClimate.Surface.RED_SAND || MapClimate.mesa(region)
                    ? Mixes.RED_WADI : Mixes.WADI,x,y,z,1);
        }
        BlockState top;
        if (follow) top = biome == MapClimate.LandBiome.SAVANNA && MapLayout.riverbank(x,z,mega,divisor)
            ? Mixes.pick(Mixes.RIPARIAN,x,y,z,1) : ground(biome,p,x,y,z,rock,wet);
        else top = switch (p.style) {
            case "crater" -> Mixes.crater(x,y,z);
            default -> Mixes.rock(p.top, x, y, z, true, wet);
        };
        // Beaches fade into the ground behind them over ~10 blocks instead of ending in a line.
        if (follow && !steep && y < 76) {
            boolean snowyBeach = biome == MapClimate.LandBiome.SNOWY_BEACH;
            boolean green = biome.surface == MapClimate.Surface.GRASS || biome.surface == MapClimate.Surface.DRY
                || biome.surface == MapClimate.Surface.PODZOL;
            if (snowyBeach || green) {
                int d = MapLayout.shoreDistance(x,z,mega,divisor);
                if (d < 99) {
                    double sand = 1 - TerrainDetail.smooth(10, 21, d + 4*TerrainDetail.noise(x/23.0,z/23.0,TerrainDetail.SEED+432));
                    boolean toSand = patch(x,y,z,433) < sand;
                    if (green && toSand) top = biome.snowy() ? Mixes.snow(x,y,z,rock) : Mixes.pick(Mixes.SAND,x,y,z,1);
                    else if (snowyBeach && !toSand) top = Mixes.pick(Mixes.TUNDRA,x,y,z,1);
                }
            }
        }
        // Starfall, an old impact crater: green like its climate, with shattered crater rock on
        // the steep inner walls and in scattered ejecta patches.
        if (region == 29 && follow) {
            double ejecta = TerrainDetail.noise(x/60.0, z/60.0, TerrainDetail.SEED+430);
            if (slope > 1.8 || (ejecta > .45 && patch(x,y,z,431) < (ejecta-.45)*2.5)) top = Mixes.crater(x,y,z);
        }
        // Cliff faces show bare rock (savanna uplands show terracotta bands). Moderately steep
        // ground lets rock break through the soil in ragged patches.
        if (!glacier && follow && slope > 2.4 && !steep && grain(x,y,z,302) < TerrainDetail.smooth(2.4,4,slope)*.6)
            top = rock;
        if (steep && !glacier) top = follow && biome.surface == MapClimate.Surface.DRY ? Mixes.savannaCliff(x,y,z) : rock;
        // Desert oases: a wet bank and a ring of green around the pool.
        if (follow && Landforms.dryCountry(biome) && !steep) {
            double t = Landforms.oasisDistance(x,z,divisor);
            if (t < 2.1) top = Mixes.oasis(x,y,z,t);
        }
        // Preserve the warm volcanic/mesa identities even on high mountains. The snowline
        // rises toward the hot south and falls toward the cold north.
        double latitude=MapClimate.warmth(mx,mz)-.45;
        int snowline = (int)(63+((mega ? (p.snowy ? 240 : 530) : (p.snowy ? 95 : 175))-63)*(1+.6*latitude)*Math.sqrt(1.0/divisor));
        if (!volcanic && region != 9 && region != 17 && p.rock.length == 1 && !glacier && y > snowline + q*12 + 6*(grain(x,y,z,303)-.5))
            top = Mixes.snow(x,y,z,rock,steep,true);
        // Bare ground in snowy biomes carries a snow pack; grassy ground gets vanilla snow layers.
        if (!volcanic && !steep && !follow && biome.snowy() && !glacier) top=Mixes.snow(x,y,z,rock,false,driftGround(biome));
        return top;
    }
    /**
     * Pyre and Kharadun: geyser pools (water over a vent, magma or lava below), sinter rims,
     * sulfur crust around the vents and on Pyre's crater rim, Kharadun's white sinter valley,
     * and Pyre's cooled lava flows, which turn to obsidian where they reached the sea.
     */
    private static BlockState hotGround(int x,int y,int z,int mx,int mz,int region,int depth,boolean steep,boolean mega,int divisor) {
        if (!Geothermal.near(mx,mz)) return null;
        Geothermal.Vent v = Geothermal.at(x,z,mx,mz,mega,divisor);
        if (v != null) {
            double d = Math.hypot(x - v.x(), z - v.z());
            boolean vent = x == v.x() && z == v.z();
            if (v.pool()) {
                if (d < v.radius()) {
                    if (depth <= 2) return Blocks.WATER.defaultBlockState();
                    // The vent block itself becomes potent sulfur (VentFeature); heat lies below it.
                    if (depth == 3) return vent ? block("sulfur") : Mixes.pick(Mixes.POOL_FLOOR,x,y,z,1);
                    if (depth == 4 && vent) return v.kind() == Geothermal.Kind.CONTINUOUS
                        ? Blocks.LAVA.defaultBlockState() : Blocks.MAGMA_BLOCK.defaultBlockState();
                    if (depth <= 5) return Mixes.pick(Mixes.SINTER,x,y,z,1);
                }
                if (depth == 1 && d < v.radius() + 1.6) return Mixes.pick(Mixes.SINTER,x,y,z,.6);
                // The sulfur crust thins out over several blocks around the pool.
                if (depth == 1 && !steep) {
                    double crust = 1 - TerrainDetail.smooth(v.pad(), v.pad() + 6, d + 1.5*TerrainDetail.noise(x/7.0,z/7.0,434));
                    if (patch(x,y,z,435) < crust) return Mixes.patchy(Mixes.SOLFATARA,x,y,z,.4 + .6*crust);
                }
            } else if (depth <= 2) {
                double crust = 1 - TerrainDetail.smooth(2, 6, d + 1.2*TerrainDetail.noise(x/6.0,z/6.0,436));
                if (d < 2) return depth == 1 ? Mixes.patchy(Mixes.FUMAROLE,x,y,z,1) : block("sulfur");
                if (depth == 1 && patch(x,y,z,437) < crust) return Mixes.patchy(Mixes.SOLFATARA,x,y,z,.3 + .7*crust);
            }
        }
        // Kharadun's valley: white sinter terraces with sulfur crust.
        double f = Geothermal.field(mx,mz);
        if (f > 0 && depth <= 2 && grain(x,y,z,320) < f*1.3)
            return depth == 2 ? Blocks.CALCITE.defaultBlockState()
                : steep ? Mixes.pick(Mixes.TUFF,x,y,z,1) : Mixes.pick(Mixes.GEOTHERM,x,y,z,1);
        double[] k = Landforms.coneAt(mx,mz);
        if (k == null) return null;
        // Pyre's crater: a solfatara of sulfur-crusted tuff on the rim and inner walls.
        if (depth == 1 && k[2] > .5 && k[2] < 1.9 && !Landforms.craterLava(mx,mz)
                && patch(x,y,z,321) < 1 - TerrainDetail.smooth(1.25,2.2,k[2]))
            return Mixes.patchy(Mixes.SOLFATARA,x,y,z,1);
        // Cooled lava flows: magma-veined blackstone high up, basalt lower, obsidian at the sea.
        double flow = Landforms.lavaFlow(mx,mz);
        if (flow > 0 && depth <= 3 && grain(x,y,z,322) < flow*1.6) {
            double sea = Math.max(TerrainDetail.smooth(.8,.95,k[1]), 1 - TerrainDetail.smooth(66,74,y));
            if (depth > 1) return grain(x,y,z,323) < sea*.6 ? Blocks.OBSIDIAN.defaultBlockState() : Mixes.pick(Mixes.BASALT_FLOW,x,y,z,1);
            if (grain(x,y,z,325) < sea) return Mixes.pick(Mixes.OBSIDIAN_FLOW,x,y,z,1);
            return k[1] < .45 ? Mixes.cooledFlow(x,y,z) : Mixes.pick(Mixes.BASALT_FLOW,x,y,z,1);
        }
        // A dark pebble shore of blackstone, gravel and basalt around Pyre.
        if (region == 22 && depth == 1 && y <= 66 && !steep) return Mixes.pick(Mixes.BLACK_BEACH,x,y,z,1);
        return null;
    }

    /** Sea, lake and river beds: sediment sorted by depth instead of uniform patches. */
    static BlockState seabed(int x,int y,int z,float floor,int water) {
        double depth = 62 - floor;
        double g = grain(x,y,z,310), drift = .5 + .5*TerrainDetail.noise(x/41.,z/41.,805);
        if (water == 5 || water == TerrainMap.WADI) {   // rivers: gravel bars, sand in the slack water, clay banks
            if (g < .18 + .2*drift) return Blocks.SAND.defaultBlockState();
            if (g > .9 - .1*drift) return Blocks.CLAY.defaultBlockState();
            return g > .55 && depth > 3 ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
        }
        if (floor < 12) return g < .55 ? Blocks.BASALT.defaultBlockState() : g < .8 ? Blocks.TUFF.defaultBlockState()
            : g < .93 ? Blocks.COBBLED_DEEPSLATE.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
        if (water >= 3) {   // warm seas: sand, coral rubble and gravel in the deeps
            double coarse = TerrainDetail.smooth(10, 30, depth);
            if (g > 1 - .05) return Blocks.CALCITE.defaultBlockState();
            if (g < coarse*.45) return Blocks.GRAVEL.defaultBlockState();
            return g > .88 ? Blocks.SANDSTONE.defaultBlockState() : Blocks.SAND.defaultBlockState();
        }
        // Temperate and cold: sand in the shallows grading to gravel, then gravel and clay mud.
        double gravel = TerrainDetail.smooth(1, 12, depth + 4*(drift-.5));
        if (g > 1 - .04 - .08*TerrainDetail.smooth(8, 24, depth)) return Blocks.CLAY.defaultBlockState();
        if (g < gravel) return g < gravel*.12 ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
        return Blocks.SAND.defaultBlockState();
    }
    private static BlockState subsoil(MapClimate.Surface surface,BlockState sub,BlockState rock) {
        return switch (surface) {
            case SAND -> Blocks.SAND.defaultBlockState();
            case RED_SAND -> Blocks.RED_SAND.defaultBlockState();
            case MUD -> Blocks.MUD.defaultBlockState();
            case STONE -> rock;
            case SHORE -> Blocks.GRAVEL.defaultBlockState();
            default -> sub.is(Blocks.SAND)||sub.is(Blocks.GRAVEL) ? Blocks.DIRT.defaultBlockState() : sub;
        };
    }
    /** Top block for palettes that follow their climate biome. */
    private static BlockState ground(MapClimate.LandBiome biome,Palette p,int x,int y,int z,BlockState rock,boolean wet) {
        double n = TerrainDetail.noise(x/36.0,z/36.0,TerrainDetail.SEED+101);
        double v = Mixes.variety(x,z);
        return switch (biome.surface) {
            case SNOW -> Mixes.snow(x,y,z,rock,false,driftGround(biome));
            case SAND -> Mixes.pick(Mixes.SAND,x,y,z,v);
            case RED_SAND -> Mixes.pick(Mixes.RED_SAND,x,y,z,.3 + .7*v);
            case MUD -> Mixes.pick(n > .45 ? Mixes.SWAMP : Mixes.MUD,x,y,z,.4 + .6*v);
            case MYCELIUM -> Mixes.pick(Mixes.MYCELIUM,x,y,z,v);
            case STONE -> { BlockState b = Mixes.pick(Mixes.PEAK,x,y,z,.3 + .7*v); yield b == null ? rock : b; }
            case SHORE -> Mixes.pickOr(Mixes.SHORE,rock,x,y,z);
            case DRY -> Mixes.pick(Mixes.SAVANNA,x,y,z,.35 + .65*v);
            case GRAVELLY -> Mixes.pickOr(Mixes.GRAVELLY,rock,x,y,z);
            case PODZOL -> Mixes.pick(Mixes.OLD_GROWTH,x,y,z,.4 + .6*v);
            case GRASS -> {
                Mixes.Mix m = switch (biome) {
                    case FOREST, BIRCH_FOREST, OLD_GROWTH_BIRCH_FOREST, FLOWER_FOREST, DARK_FOREST, WINDSWEPT_FOREST -> Mixes.FOREST;
                    case DAPPLED_FOREST -> Mixes.AUTUMN;
                    case TAIGA, SNOWY_TAIGA, GROVE -> Mixes.TAIGA;
                    case JUNGLE, SPARSE_JUNGLE -> Mixes.JUNGLE;
                    case SWAMP -> Mixes.SWAMP;
                    case WINDSWEPT_HILLS -> Mixes.HILLS;
                    case SNOWY_PLAINS -> Mixes.TUNDRA;
                    case PALE_GARDEN -> Mixes.PALE;
                    case CHERRY_GROVE, MEADOW -> Mixes.MEADOW;
                    default -> Mixes.PLAINS;
                };
                // Authored palettes keep a trace of their character under the climate biome.
                yield switch (p.style) {
                    case "fen" -> Mixes.pick(n > .1 ? Mixes.SWAMP : m,x,y,z,1);
                    case "pale" -> Mixes.pick(Mixes.PALE,x,y,z,1);
                    case "sculk" -> Mixes.pick(Mixes.SCULK,x,y,z,1);
                    case "ophiolite" -> Mixes.pick(Mixes.OPHIOLITE,x,y,z,1);
                    case "jungle" -> Mixes.pick(Mixes.JUNGLE,x,y,z,1);
                    default -> Mixes.pick(m,x,y,z,(wet && m==Mixes.PLAINS ? 1.3 : 1)*v);
                };
            }
        };
    }

    // ---------------------------------------------------------------- fine texture
    private static double white(int x,int y,int z,int salt) {
        long h = x*0x9E3779B97F4A7C15L ^ z*0xC2B2AE3D27D4EB4FL ^ (y*0x2545F4914F6CDD1DL + salt*0x165667B19E3779F9L);
        h ^= h>>>31; h *= 0xBF58476D1CE4E5B9L; h ^= h>>>29; h *= 0x94D049BB133111EBL; h ^= h>>>32;
        return (h>>>11)*0x1.0p-53;
    }
    /** Small rotated value noise in [0,1], so clusters are not aligned with the block grid. */
    private static double clump(int x,int y,int z,double scale,int salt) {
        double u = (.8*x + .6*z + .37*y)/scale, v = (-.6*x + .8*z - .29*y)/scale;
        return .5 + .5*TerrainDetail.noise(u, v, TerrainDetail.SEED+salt);
    }
    /** Snowy ground that counts as mountain: peaks, slopes and groves, or anything high. */
    static boolean mountainSnow(MapClimate.LandBiome b, int y) {
        return y >= 100 || b == MapClimate.LandBiome.FROZEN_PEAKS || b == MapClimate.LandBiome.JAGGED_PEAKS
            || b == MapClimate.LandBiome.SNOWY_SLOPES || b == MapClimate.LandBiome.GROVE;
    }
    /**
     * Mountain biomes where powder snow drifts, as in vanilla's snowy slopes and groves. Snow
     * caps above the snowline count too, whatever the biome below; snowy lowlands do not.
     */
    static boolean driftGround(MapClimate.LandBiome b) {
        return b == MapClimate.LandBiome.SNOWY_SLOPES || b == MapClimate.LandBiome.GROVE
            || b == MapClimate.LandBiome.FROZEN_PEAKS || b == MapClimate.LandBiome.JAGGED_PEAKS;
    }

    /**
     * Depth in blocks (0 to 3) of quicksand under a column whose surface is at {@code surface}.
     * Pits sit at desert oases (around the bank of the pool), in dry washes, on low river banks
     * in hot country and in swamp lowland just above the water. Each site scales the pits.
     */
    static int quicksand(int x,int z,int surface,int mx,int mz,MapClimate.LandBiome biome,double slope,boolean mega,int divisor) {
        if (slope > 1.2 || surface > 160) return 0;
        // Sites only shrink pits, so the cheap pit lattice goes first.
        double pit = pit(x,z);
        if (pit >= 1) return 0;
        double site = 0;
        if (Landforms.dryCountry(biome)) {
            double t = Landforms.oasisDistance(x,z,divisor);
            if (t < 2.4) site = 1 - TerrainDetail.smooth(.2,.65,Math.abs(t-1.45));
            site = Math.max(site, .8*TerrainMap.wadi(mx,mz));
            if (biome == MapClimate.LandBiome.SAVANNA && surface <= 67 && MapLayout.riverbank(x,z,mega,divisor))
                site = Math.max(site, .55*(1 - TerrainDetail.smooth(64,67.5,surface)));
        }
        if (biome == MapClimate.LandBiome.SWAMP || biome == MapClimate.LandBiome.MANGROVE_SWAMP)
            site = .6*(1 - TerrainDetail.smooth(64,67,surface));
        if (site <= .05) return 0;
        double d = pit/site;
        return d >= 1 ? 0 : d < .4 ? 3 : d < .75 ? 2 : 1;
    }
    /** Distance to the nearest pit centre over that pit's radius, warped so pits are not round. */
    private static double pit(int x,int z) {
        final int cell = 18;
        int cx = Math.floorDiv(x,cell), cz = Math.floorDiv(z,cell);
        double best = 99, warp = 1 + .25*TerrainDetail.noise(x/3.0,z/3.0,TerrainDetail.SEED+496);
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            int a = cx+dx, b = cz+dz;
            if (white(a,0,b,492) > .55) continue;
            double px = a*cell + 3 + white(a,0,b,493)*(cell-6), pz = b*cell + 3 + white(a,0,b,494)*(cell-6);
            double r = 2.5 + 4*white(a,0,b,495);
            best = Math.min(best, Math.hypot(x-px,z-pz)*warp/r);
        }
        return best;
    }
    /**
     * Patchy grain in [0,1): blobs of several blocks with ragged edges. Used as the mask of a
     * fade, so a transition breaks up into patches instead of single-block speckle.
     */
    static double patch(int x,int y,int z,int salt) {
        return Math.min(.9999, .5*clump(x,y,z,6.5,salt) + .3*clump(x,y,z,2.6,salt+1) + .2*white(x,y,z,salt));
    }
    /** Clumped grain in [0,1): ragged clusters of one to five blocks. */
    static double grain(int x,int y,int z,int salt) {
        return Math.min(.9999, .55*clump(x,y,z,3.3,salt) + .45*white(x,y,z,salt));
    }

    /** Block mixes: a base block with accents in small clusters that gather in loose drifts. */
    static final class Mixes {
        record Mix(BlockState base, BlockState[] accents, double[] shares, double total) {}
        static Mix mix(String base, Object... accents) {
            BlockState[] b = new BlockState[accents.length/2]; double[] sh = new double[b.length]; double t = 0;
            for (int i = 0; i < b.length; i++) { b[i] = block((String)accents[2*i]); sh[i] = (Double)accents[2*i+1]; t += sh[i]; }
            return new Mix(base == null ? null : block(base), b, sh, t);
        }
        /** The base block, or one of the accents. {@code density} scales how many accents appear. */
        static BlockState pick(Mix m, int x, int y, int z, double density) {
            double w = (.3 + 1.4*clump(x,y,z,3.1,401)) * (.45 + 1.1*clump(x,0,z,26,402)) * density;
            if (white(x,y,z,403) >= m.total*w) return m.base;
            // Neighbouring accents tend to be the same kind, so they read as little clusters.
            double v = clump(x,y,z,4.5,404)*m.total;
            for (int i = 0; i < m.accents.length; i++) { v -= m.shares[i]; if (v <= 0) return m.accents[i]; }
            return m.accents[m.accents.length-1];
        }
        /** As pick, but the accents gather in larger patches: for crusts like sulfur on tuff. */
        static BlockState patchy(Mix m, int x, int y, int z, double density) {
            double p = .7*clump(x,y,z,5.5,408) + .3*white(x,y,z,409);
            // clump values bunch around .5: stretch so the share of accents follows m.total
            if ((p - .5)*1.9 + .5 >= m.total*1.15*density) return m.base;
            double v = clump(x,y,z,7,404)*m.total;
            for (int i = 0; i < m.accents.length; i++) { v -= m.shares[i]; if (v <= 0) return m.accents[i]; }
            return m.accents[m.accents.length-1];
        }
        static BlockState pickOr(Mix m, BlockState base, int x, int y, int z) {
            BlockState b = pick(m,x,y,z,1);
            return b == null ? base : b;
        }

        static final Mix PLAINS = mix("grass_block", "coarse_dirt",.035, "rooted_dirt",.015, "moss_block",.02, "dirt",.012, "gravel",.006);
        static final Mix MEADOW = mix("grass_block", "moss_block",.03, "coarse_dirt",.02, "rooted_dirt",.015, "calcite",.008, "stone",.012);
        static final Mix FOREST = mix("grass_block", "podzol",.09, "coarse_dirt",.035, "moss_block",.035, "rooted_dirt",.02, "mossy_cobblestone",.006);
        static final Mix AUTUMN = mix("grass_block", "podzol",.13, "coarse_dirt",.05, "rooted_dirt",.03, "moss_block",.02);
        static final Mix TAIGA = mix("grass_block", "podzol",.16, "coarse_dirt",.06, "moss_block",.04, "mossy_cobblestone",.01, "gravel",.01);
        static final Mix OLD_GROWTH = mix("podzol", "grass_block",.22, "coarse_dirt",.1, "moss_block",.06, "rooted_dirt",.03, "mossy_cobblestone",.012);
        static final Mix JUNGLE = mix("grass_block", "podzol",.1, "moss_block",.07, "coarse_dirt",.03, "rooted_dirt",.035, "mud",.02);
        static final Mix SWAMP = mix("grass_block", "mud",.16, "moss_block",.07, "clay",.025, "coarse_dirt",.02);
        static final Mix MUD = mix("mud", "grass_block",.18, "muddy_mangrove_roots",.07, "moss_block",.05, "clay",.03);
        static final Mix HILLS = mix("grass_block", "coarse_dirt",.06, "stone",.06, "andesite",.04, "gravel",.04, "cobblestone",.02);
        static final Mix TUNDRA = mix("grass_block", "coarse_dirt",.06, "gravel",.05, "moss_block",.04, "stone",.02, "packed_ice",.006);
        static final Mix PALE = mix("pale_moss_block", "grass_block",.25, "podzol",.06, "coarse_dirt",.04);
        static final Mix SCULK = mix("sculk", "moss_block",.07, "deepslate",.07, "cobbled_deepslate",.04);
        static final Mix OPHIOLITE = mix("grass_block", "mossy_cobblestone",.1, "moss_block",.08, "tuff",.04, "coarse_dirt",.03);
        static final Mix SAVANNA = mix("grass_block", "coarse_dirt",.22, "dirt",.04, "rooted_dirt",.03, "red_sand",.015, "gravel",.01);
        static final Mix SAND = mix("sand", "sandstone",.035, "smooth_sandstone",.015, "gravel",.006);
        static final Mix RED_SAND = mix("red_sand", "red_sandstone",.04, "orange_terracotta",.025, "coarse_dirt",.02, "terracotta",.01);
        static final Mix MYCELIUM = mix("mycelium", "dirt",.03, "moss_block",.015);
        static final Mix PEAK = mix(null, "calcite",.12, "gravel",.07, "andesite",.06, "cobblestone",.04, "tuff",.03);
        static final Mix SHORE = mix(null, "gravel",.35, "cobblestone",.12, "sand",.1, "andesite",.06, "mossy_cobblestone",.03);
        static final Mix GRAVELLY = mix(null, "gravel",.5, "andesite",.08, "cobblestone",.06, "grass_block",.25);
        // Rock mixes keyed by the palette's rock.
        static final Mix STONE = mix("stone", "andesite",.13, "cobblestone",.07, "tuff",.05, "cobbled_deepslate",.04, "deepslate",.02, "gravel",.03);
        static final Mix STONE_WET = mix("stone", "andesite",.12, "mossy_cobblestone",.07, "cobblestone",.05, "moss_block",.03, "tuff",.04, "cobbled_deepslate",.03);
        static final Mix BASALT = mix("basalt", "smooth_basalt",.14, "blackstone",.14, "tuff",.06, "cobbled_deepslate",.05, "magma_block",.012);
        static final Mix BLACKSTONE = mix("blackstone", "basalt",.16, "cobbled_deepslate",.07, "tuff",.05, "smooth_basalt",.05, "magma_block",.012, "gilded_blackstone",.003);
        static final Mix TUFF = mix("tuff", "andesite",.12, "cobbled_deepslate",.08, "stone",.07, "gravel",.04, "calcite",.015);
        static final Mix DEEPSLATE = mix("deepslate", "cobbled_deepslate",.2, "tuff",.08, "polished_deepslate",.02, "sculk",.02);
        static final Mix GRANITE = mix("granite", "stone",.12, "andesite",.07, "gravel",.04, "diorite",.02);
        static final Mix CALCITE = mix("calcite", "diorite",.16, "stone",.06, "tuff",.03, "polished_diorite",.02);
        static final Mix SANDSTONE = mix("sandstone", "smooth_sandstone",.14, "sand",.08, "cut_sandstone",.03);
        static final Mix ICE = mix("packed_ice", "blue_ice",.1, "snow_block",.12, "ice",.04);
        static final Mix CLAY = mix("clay", "mud",.15, "dirt",.08, "gravel",.04);
        static final Mix GRAVEL = mix("gravel", "tuff",.1, "cobblestone",.07, "andesite",.06, "sand",.04);
        static final Mix SMOOTH_BASALT = mix("smooth_basalt", "basalt",.16, "tuff",.06, "calcite",.004);
        static final Mix COARSE = mix("coarse_dirt", "gravel",.12, "cobblestone",.05, "dirt",.05);
        static final Mix SNOW = mix("snow_block", "packed_ice",.02, "gravel",.008);
        static final Mix FLOW = mix("blackstone", "magma_block",.35, "basalt",.2, "smooth_basalt",.08);
        static final Mix CRATER = mix("coarse_dirt", "end_stone",.18, "gravel",.14, "obsidian",.03, "cobblestone",.05);
        // Volcanic and geothermal ground (0.9.3).
        static final Mix POOL_FLOOR = mix("sulfur", "calcite",.25, "tuff",.12, "cinnabar",.04);
        static final Mix SINTER = mix("calcite", "sulfur",.1, "diorite",.06, "tuff",.05);
        static final Mix SOLFATARA = mix("tuff", "sulfur",.32, "calcite",.1, "cinnabar",.05, "basalt",.08, "gravel",.04);
        static final Mix FUMAROLE = mix("sulfur", "cinnabar",.12, "tuff",.15, "calcite",.06);
        static final Mix GEOTHERM = mix("calcite", "tuff",.2, "sulfur",.1, "gravel",.05, "cinnabar",.02, "smooth_basalt",.03);
        static final Mix BASALT_FLOW = mix("basalt", "smooth_basalt",.25, "blackstone",.15, "magma_block",.02, "tuff",.03);
        static final Mix OBSIDIAN_FLOW = mix("obsidian", "crying_obsidian",.03, "blackstone",.15, "basalt",.1);
        static final Mix BLACK_BEACH = mix("blackstone", "gravel",.3, "basalt",.15, "cobbled_deepslate",.1, "tuff",.06, "obsidian",.02);
        static final Mix DARK_SEABED = mix("basalt", "blackstone",.2, "gravel",.2, "tuff",.08, "obsidian",.02);
        // Dry washes and green river banks in dry country.
        static final Mix WADI = mix("sand", "gravel",.35, "coarse_dirt",.12, "cobblestone",.03, "smooth_sandstone",.03);
        static final Mix RED_WADI = mix("red_sand", "gravel",.3, "coarse_dirt",.12, "terracotta",.04);
        static final Mix RIPARIAN = mix("grass_block", "mud",.12, "coarse_dirt",.06, "moss_block",.05, "rooted_dirt",.03, "clay",.02);

        /**
         * How mixed the ground is here, in broad patches: none at all (0) in about a third of
         * the land, sparse in much of it, up to half again the usual share in the rest.
         */
        static double variety(int x, int z) {
            double n = .7*TerrainDetail.noise(x/520.0, z/520.0, TerrainDetail.SEED+440)
                + .3*TerrainDetail.noise(x/160.0, z/160.0, TerrainDetail.SEED+441);
            return Math.clamp((n + .18)*1.75, 0, 1.6);
        }
        static BlockState rock(BlockState rock, int x, int y, int z, boolean flat, boolean wet) {
            Mix m;
            if (rock.is(Blocks.STONE)) m = wet ? STONE_WET : STONE;
            else if (rock.is(Blocks.BASALT)) m = BASALT;
            else if (rock.is(Blocks.BLACKSTONE)) m = BLACKSTONE;
            else if (rock.is(Blocks.TUFF)) m = TUFF;
            else if (rock.is(Blocks.DEEPSLATE)) m = DEEPSLATE;
            else if (rock.is(Blocks.GRANITE)) m = GRANITE;
            else if (rock.is(Blocks.CALCITE)) m = CALCITE;
            else if (rock.is(Blocks.SANDSTONE)) m = SANDSTONE;
            else if (rock.is(Blocks.PACKED_ICE)) m = ICE;
            else if (rock.is(Blocks.CLAY)) m = CLAY;
            else if (rock.is(Blocks.GRAVEL)) m = GRAVEL;
            else if (rock.is(Blocks.SMOOTH_BASALT)) m = SMOOTH_BASALT;
            else if (rock.is(Blocks.COARSE_DIRT)) m = COARSE;
            else if (rock.is(Blocks.SNOW_BLOCK)) m = SNOW;
            else return rock;   // terracotta strata and authored tops stay as they are
            BlockState b = pick(m, x, y, z, m == ICE || m == SNOW ? 1 : .25 + .75*variety(x,z));
            // Loose blocks only on flat ground; cliff faces stay solid rock.
            if (!flat && (b.is(Blocks.GRAVEL) || b.is(Blocks.SAND) || b.is(Blocks.MOSS_BLOCK) || b.is(Blocks.POWDER_SNOW))) return m.base;
            return b;
        }
        static BlockState snow(int x, int y, int z, BlockState rock) { return snow(x, y, z, rock, false, false); }
        /** {@code drifts}: mountain ground where powder snow may lie ({@link #driftGround}). */
        static BlockState snow(int x, int y, int z, BlockState rock, boolean steep, boolean drifts) {
            BlockState b = snowCover(x, y, z, steep, y >= 100, drifts);
            if (b.is(Blocks.GRAVEL) && white(x,y,z,405) < .5) return rock(rock, x, y, z, true, false);
            return b;
        }
        /**
         * Snow blocks; on {@code mountain} ground ice sheets and streaks of packed ice down the
         * steep faces; on {@code drifts} ground thin powder drifts where it is not steep.
         */
        static BlockState snowCover(int x, int y, int z, boolean steep, boolean mountain, boolean drifts) {
            long S = TerrainDetail.SEED;
            if (mountain) {
                double ice = TerrainDetail.noise(x/21.0, z/21.0, S+480) + .3*TerrainDetail.noise(x/7.0, z/7.0, S+481);
                if (ice > .5) return Blocks.PACKED_ICE.defaultBlockState();
                if (ice < -.6) return Blocks.ICE.defaultBlockState();
                if (steep) {
                    double streak = TerrainDetail.noise((.8*x+.6*z)/2.5, y/14.0, S+484);
                    if (streak > .45) return Blocks.PACKED_ICE.defaultBlockState();
                }
            }
            if (drifts && !steep && powder(x, z)) return Blocks.POWDER_SNOW.defaultBlockState();
            return pick(SNOW, x, y, z, 1);
        }
        /**
         * Powder drifts: winding ribbons two or three blocks wide along a contour of broad noise,
         * like vanilla's snowy slopes, on about half of the mountainsides. About 2.5% of drift ground.
         */
        static boolean powder(int x, int z) {
            long S = TerrainDetail.SEED;
            double field = TerrainDetail.noise(x/170.0, z/170.0, S+485);
            if (field < 0) return false;
            double n = TerrainDetail.noise(x/44.0, z/44.0, S+482) + .25*TerrainDetail.noise(x/11.0, z/11.0, S+483);
            return Math.abs(n - .25) < .07*(.4 + .6*TerrainDetail.smooth(0, .5, field));
        }
        static BlockState cooledFlow(int x, int y, int z) { return pick(FLOW, x, y, z, 1); }
        static BlockState crater(int x, int y, int z) { return pick(CRATER, x, y, z, 1); }
        /** Savanna cliffs: horizontal terracotta bands with ragged edges. */
        static BlockState savannaCliff(int x, int y, int z) {
            int band = Math.floorDiv(y + (int)(3*TerrainDetail.noise(x/40.,z/40.,406)) + (grain(x,y,z,407) > .82 ? 1 : 0), 3);
            BlockState b = switch (Math.floorMod(band*7 + (band>>2), 6)) {
                case 0 -> Blocks.TERRACOTTA.defaultBlockState();
                case 1 -> block("orange_terracotta");
                case 2 -> Blocks.TERRACOTTA.defaultBlockState();
                case 3 -> block("white_terracotta");
                case 4 -> block("brown_terracotta");
                default -> block("light_gray_terracotta");
            };
            return b;
        }
        static BlockState oasis(int x, int y, int z, double t) {
            double g = grain(x,y,z,408);
            if (t < 1.2) return g < .55 ? Blocks.MUD.defaultBlockState() : g < .85 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.MOSS_BLOCK.defaultBlockState();
            double green = 1 - TerrainDetail.smooth(1.3, 2.1, t);
            if (g < green) return g < green*.15 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
            return Blocks.SAND.defaultBlockState();
        }
    }

    @Override public MapCodec<? extends MaterialRule> codec() { return CODEC; }
}
