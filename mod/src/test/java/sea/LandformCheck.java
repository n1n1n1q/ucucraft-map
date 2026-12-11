package sea;

import java.util.Locale;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.*;

/** Samples real generator columns to confirm landforms reach the blocks, including tunnel water. */
public final class LandformCheck {
    public static void check(NoiseBasedChunkGenerator gen, RandomState rng, boolean mega, int divisor, LevelHeightAccessor bounds) {
        int tunnels = 0, ponds = 0, pillars = 0, canyons = 0;
        int x0 = TerrainMap.X0 / divisor + 600 / divisor, x1 = (TerrainMap.X0 + TerrainMap.WIDTH * 16) / divisor - 600 / divisor;
        int z0 = TerrainMap.Z0 / divisor + 600 / divisor, z1 = -z0;
        for (int z = z0; z < z1 && (tunnels < 4 || ponds < 4 || pillars < 3 || canyons < 3); z += 9)
            for (int x = x0; x < x1; x += 9) {
                float h = MapLayout.height(x, z, mega, divisor), base = MapLayout.baseHeight(x, z, mega, divisor);
                if (base < 62.5f) continue;
                double t = MapLayout.tunnel(x, z, mega, divisor);
                if (tunnels < 4 && t < .25 && h > 100) {
                    var col = gen.getBaseColumn(x, z, bounds, rng);
                    for (int y = 54; y <= 60; y += 3)
                        if (!water(col.getBlock(y))) throw new AssertionError(at("Dry river tunnel", x, y, z, col.getBlock(y)));
                    if (!air(col.getBlock(65))) throw new AssertionError(at("Tunnel roof missing air", x, 65, z, col.getBlock(65)));
                    // The roof stays mostly solid above the tunnel (vanilla caves may cross it).
                    int open = 0, span = 0;
                    for (int y = 82; y < h - 3; y++, span++) if (air(col.getBlock(y))) open++;
                    if (span > 0 && open > span * .6) throw new AssertionError(at("Tunnel broke the surface (" + open + "/" + span + " open)", x, (int) h - 6, z, col.getBlock((int) h - 6)));
                    tunnels++;
                } else if (ponds < 4 && h < 60 && t > 6 && MapLayout.height(x + 4, z, mega, divisor) < 61
                        && MapLayout.height(x - 4, z, mega, divisor) < 61 && MapLayout.height(x, z + 4, mega, divisor) < 61) {
                    var col = gen.getBaseColumn(x, z, bounds, rng);
                    if (!water(col.getBlock(62))) throw new AssertionError(at("Dry pond", x, 62, z, col.getBlock(62)));
                    ponds++;
                } else if (pillars < 3 && h - base > 45 && t > 6
                        && TerrainMap.height(MapLayout.mapX(x, z, divisor), MapLayout.mapZ(x, z, divisor)) >= 66
                        && TerrainMap.height(MapLayout.mapX(x, z, divisor), MapLayout.mapZ(x, z, divisor)) <= 175 && MapLayout.height(x + 3, z, mega, divisor) - base > 40
                        && MapLayout.height(x - 3, z, mega, divisor) - base > 40 && MapLayout.height(x, z + 3, mega, divisor) - base > 40
                        && MapLayout.height(x, z - 3, mega, divisor) - base > 40) {
                    var col = gen.getBaseColumn(x, z, bounds, rng);
                    int y = (int) (base + (h - base) * .7);
                    if (air(col.getBlock(y)) || !air(col.getBlock((int) h + 6)))
                        throw new AssertionError(at("Pillar not solid", x, y, z, col.getBlock(y)));
                    pillars++;
                } else if (canyons < 3 && base - h > 25 && h > 66 && t > 6
                        && Math.abs(MapLayout.height(x + 4, z, mega, divisor) - h) < 3 && Math.abs(MapLayout.height(x, z + 4, mega, divisor) - h) < 3) {
                    // A flat floor well below the eroded ground: a canyon, not a steep mountainside.
                    var col = gen.getBaseColumn(x, z, bounds, rng);
                    // The floor is the first non-air block; a cave may open below it.
                    int floor = (int) h + 5;
                    while (floor > h - 12 && air(col.getBlock(floor))) floor--;
                    if (floor > h + 5 || floor < h - 8 || base - floor < 15)
                        { StringBuilder sb=new StringBuilder(); for(int y=(int)h-40;y<=(int)h+6;y+=2) sb.append(y).append(air(col.getBlock(y))?"_ ":"# ");
                        throw new AssertionError(at("Canyon floor wrong (found " + floor + ") base=" + base + " " + sb, x, (int) h, z, col.getBlock(floor))); }
                    canyons++;
                }
            }
        if (tunnels < 4 || ponds < 4 || pillars < 3 || canyons < 3)
            throw new AssertionError("Too few landform sites: tunnels=" + tunnels + " ponds=" + ponds + " pillars=" + pillars + " canyons=" + canyons);
        // Desert oases: a pool that floods to sea level in a hollow between the dunes.
        int oases = 0;
        for (int z = z0; z < z1 && oases < 2; z += 5)
            for (int x = x0; x < x1 && oases < 2; x += 5) {
                if (Landforms.oasisDistance(x, z, divisor) > .25) continue;
                float h = MapLayout.height(x, z, mega, divisor);
                if (h > 60 || MapLayout.baseHeight(x, z, mega, divisor) < 62.5f) continue;
                var col = gen.getBaseColumn(x, z, bounds, rng);
                if (!water(col.getBlock(62))) {
                    StringBuilder sb = new StringBuilder();
                    for (int y = 54; y <= 70; y++) sb.append(y).append('=').append(col.getBlock(y) == null ? "stone" : col.getBlock(y).getBlock().getDescriptionId().replace("block.minecraft.", "")).append(' ');
                    throw new AssertionError(at("Dry oasis h=" + h + " t=" + Landforms.oasisDistance(x, z, divisor) + " tunnel=" + MapLayout.tunnel(x, z, mega, divisor) + " " + sb, x, 62, z, col.getBlock(62)));
                }
                if (!air(col.getBlock(68))) throw new AssertionError(at("Oasis not open to the sky", x, 68, z, col.getBlock(68)));
                oases++;
                x += 400; z += 200;
            }
        if (oases == 0) throw new AssertionError("No desert oasis found");
        // The Pyre summit crater holds a flat lava lake on a rebuilt cone.
        int cx = (TerrainMap.X0 + 1517 * 16 + 8) / divisor, cz = (TerrainMap.Z0 + 1373 * 16 + 8) / divisor;
        float rim = 0, floor = MapLayout.height(cx, cz, mega, divisor);
        for (int d = 0; d < 400 / divisor; d++) rim = Math.max(rim, MapLayout.height(cx + d, cz, mega, divisor));
        if (!Landforms.craterLava(MapLayout.mapX(cx, cz, divisor), MapLayout.mapZ(cx, cz, divisor)) || rim - floor < 9 || floor < 100
                || Math.abs(MapLayout.height(cx + 2, cz, mega, divisor) - floor) > .6)
            throw new AssertionError("Volcano crater missing: floor=" + floor + " rim=" + rim);
        var lava = RegionalSurface.material(cx, (int) Math.floor(floor), cz, 1, 0.0, mega, divisor);
        var col = gen.getBaseColumn(cx, cz, bounds, rng);
        if (lava == null || !lava.is(Blocks.LAVA) || !air(col.getBlock((int) floor + 2)) || air(col.getBlock((int) floor - 2)))
            throw new AssertionError(at("Crater lava lake missing", cx, (int) floor, cz, lava));
        System.out.println(String.format(Locale.ROOT, "PASS: landforms in generator columns divisor=%d mega=%b; flooded tunnels=%d, ponds=%d, pillars=%d, canyons=%d, oases=%d; crater floor %.0f below rim %.0f",
            divisor, mega, tunnels, ponds, pillars, canyons, oases, floor, rim));
    }
    // Base columns hold null for the default (stone) block.
    private static boolean air(net.minecraft.world.level.block.state.BlockState b) { return b != null && b.isAir(); }
    private static boolean water(net.minecraft.world.level.block.state.BlockState b) { return b != null && b.is(Blocks.WATER); }
    private static String at(String what, int x, int y, int z, Object block) { return what + " at " + x + "," + y + "," + z + ": " + block; }
}
