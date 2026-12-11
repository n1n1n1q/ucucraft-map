package sea.trees;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * One tree as a voxel buffer, with the drawing primitives the species recipes use.
 * Pure Java (no game classes), so the in-game feature and the preview renderer share it.
 * Coordinates: y up, the trunk stands on (0,0,0); ground is y = -1.
 * Blocks are vanilla ids without namespace, with properties: "oak_log[axis=y]".
 */
public final class TreeVoxels {
    public final Map<Long, String> blocks = new HashMap<>();
    /** Ground cover by column (leaf litter, petals, podzol, moss), drawn on the ground's top. */
    public final Map<Long, String> ground = new HashMap<>();
    public final Random rnd;
    private final long seed;

    public TreeVoxels(long seed) { this.seed = mix(seed); this.rnd = new Random(mix(this.seed)); }

    /** SplitMix64 finaliser: java.util.Random's first draws are correlated for nearby seeds. */
    static long mix(long z) {
        z += 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    public static long key(int x, int y, int z) {
        return ((long) (x + 1024) << 42) | ((long) (y + 1024) << 21) | (long) (z + 1024);
    }
    public static int kx(long k) { return (int) (k >>> 42) - 1024; }
    public static int ky(long k) { return (int) ((k >>> 21) & 0x1FFFFF) - 1024; }
    public static int kz(long k) { return (int) (k & 0x1FFFFF) - 1024; }

    /** 3 wood, 2 leaves and caps, 1 hanging decoration. Higher ranks overwrite lower ones. */
    public static int rank(String b) {
        if (b.contains("_log") || b.contains("_wood") || b.contains("stem") || b.contains("roots")) return 3;
        if (b.contains("leaves") || b.contains("mushroom_block")) return 2;
        return 1;
    }

    public void put(int x, int y, int z, String b) {
        long k = key(x, y, z);
        String old = blocks.get(k);
        if (old == null || rank(b) > rank(old)) blocks.put(k, b);
    }
    public void putAir(int x, int y, int z) { blocks.remove(key(x, y, z)); }
    public String get(int x, int y, int z) { return blocks.get(key(x, y, z)); }
    public boolean filled(int x, int y, int z) { return blocks.containsKey(key(x, y, z)); }
    public void cover(int x, int z, String b) { ground.put(key(x, 0, z), b); }

    /** Deterministic value in [0,1) per voxel, independent of drawing order. */
    public double hash(int x, int y, int z, int salt) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (y * 0xC2B2AE3D27D4EB4FL) ^ (z * 0x165667B19E3779F9L) ^ salt * 0x27D4EB2F165667C5L;
        h ^= h >>> 31; h *= 0x7FB5D329728EA185L; h ^= h >>> 27; h *= 0x81DADEF4BC2DD44DL; h ^= h >>> 33;
        return (h >>> 11) * 0x1.0p-53;
    }

    /** A tapering limb of logs from a to b; radius under 0.75 draws a single-block line. */
    public void limb(double ax, double ay, double az, double bx, double by, double bz, double r0, double r1, String wood) {
        double dx = bx - ax, dy = by - ay, dz = bz - az, len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        String axis = Math.abs(dy) >= .8 * Math.max(Math.abs(dx), Math.abs(dz)) ? "y" : Math.abs(dx) >= Math.abs(dz) ? "x" : "z";
        String log = log(wood, axis);
        int n = Math.max(1, (int) Math.ceil(len * 3));
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n, px = ax + dx * t, py = ay + dy * t, pz = az + dz * t, r = r0 + (r1 - r0) * t;
            if (r < .75) { put((int) Math.floor(px + .5), (int) Math.floor(py + .5), (int) Math.floor(pz + .5), log); continue; }
            int c = (int) Math.ceil(r);
            for (int ox = -c; ox <= c; ox++) for (int oy = -c; oy <= c; oy++) for (int oz = -c; oz <= c; oz++) {
                int vx = (int) Math.floor(px + .5) + ox, vy = (int) Math.floor(py + .5) + oy, vz = (int) Math.floor(pz + .5) + oz;
                double ex = vx - px, ey = vy - py, ez = vz - pz;
                if (ex * ex + ey * ey + ez * ez <= r * r + .25) put(vx, vy, vz, log);
            }
        }
    }

    static String log(String wood, String axis) {
        if (wood.equals("mushroom")) return "mushroom_stem";
        if (wood.equals("mangrove_roots")) return "mangrove_roots";
        if (wood.endsWith("#bark")) {   // all-bark block for roots and buttresses
            String w = wood.substring(0, wood.length() - 5);
            return w.equals("mushroom") ? "mushroom_stem" : w + "_wood[axis=" + axis + "]";
        }
        String suffix = "_log";
        return wood + suffix + "[axis=" + axis + "]";
    }

    /** A leaf cluster: an ellipsoid with a noisy, slightly ragged edge. */
    public void blob(double cx, double cy, double cz, double rx, double ry, double rz, String leaves, double rough) {
        int x0 = (int) Math.floor(cx - rx - 1), x1 = (int) Math.ceil(cx + rx + 1);
        int y0 = (int) Math.floor(cy - ry - 1), y1 = (int) Math.ceil(cy + ry + 1);
        int z0 = (int) Math.floor(cz - rz - 1), z1 = (int) Math.ceil(cz + rz + 1);
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) {
            double ex = (x - cx) / (rx + .5), ey = (y - cy) / (ry + .5), ez = (z - cz) / (rz + .5);
            double d = ex * ex + ey * ey + ez * ez;
            if (d <= 1 - rough * hash(x, y, z, 7) && !(d > .55 && hash(x, y, z, 11) < rough * .35)) put(x, y, z, leaves);
        }
    }

    /** A strand hanging from (x,y,z) downward, stopping above anything already there. */
    public void hang(int x, int y, int z, int len, String block, String tip) {
        for (int i = 0; i < len; i++) {
            if (filled(x, y - i, z) || y - i < 0) return;
            put(x, y - i, z, i == len - 1 && tip != null ? tip : block);
        }
    }

    static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    static final String[] FACE_TOWARD = {"west", "east", "north", "south"};   // face of a vine east/west/south/north of its support

    /**
     * Vines as the game grows them: on the open side of a leaf or log, the face toward it,
     * hanging straight down from there (each vine supported by the one above).
     */
    public void vines(String supportPrefix, double chance, int minLen, int maxLen) {
        var starts = new java.util.ArrayList<int[]>();
        for (var e : blocks.entrySet()) {
            if (!e.getValue().startsWith(supportPrefix)) continue;
            int x = kx(e.getKey()), y = ky(e.getKey()), z = kz(e.getKey());
            for (int i = 0; i < 4; i++) {
                int vx = x + SIDES[i][0], vz = z + SIDES[i][1];
                if (!filled(vx, y, vz) && hash(vx, y, vz, 33 + i) < chance) starts.add(new int[]{vx, y, vz, i});
            }
        }
        for (int[] p : starts) {
            String vine = "vine[" + FACE_TOWARD[p[3]] + "=true]";
            int len = minLen + rnd.nextInt(maxLen - minLen + 1);
            for (int k = 0; k < len; k++) {
                if (filled(p[0], p[1] - k, p[2]) || p[1] - k < 0) break;
                blocks.put(key(p[0], p[1] - k, p[2]), vine);
            }
        }
    }

    /** Hanging strands under leaves: chance per exposed leaf underside. */
    public void curtain(String leavesPrefix, double chance, int minLen, int maxLen, String block, String tip) {
        if (block.equals("vine")) { vines(leavesPrefix, chance * .5, minLen + 1, maxLen + 2); return; }
        var under = new java.util.ArrayList<long[]>();
        for (var e : blocks.entrySet()) {
            if (!e.getValue().startsWith(leavesPrefix)) continue;
            int x = kx(e.getKey()), y = ky(e.getKey()), z = kz(e.getKey());
            if (!filled(x, y - 1, z) && hash(x, y, z, 31) < chance) under.add(new long[]{x, y - 1, z});
        }
        for (long[] p : under) hang((int) p[0], (int) p[1], (int) p[2], minLen + rnd.nextInt(maxLen - minLen + 1), block, tip);
    }

    /** Ground cover in a disc, thinning toward the edge. */
    public void litter(double radius, String block, double density) {
        int r = (int) Math.ceil(radius);
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            double d = Math.hypot(x, z) / radius;
            if (d <= 1 && hash(x, 0, z, 41) < density * (1 - d * d)) cover(x, z, block);
        }
    }

    /** Snow on every leaf or cap with open sky above. */
    public void snow() {
        var tops = new java.util.ArrayList<Long>();
        for (var e : blocks.entrySet()) {
            int x = kx(e.getKey()), y = ky(e.getKey()), z = kz(e.getKey());
            if (rank(e.getValue()) >= 2 && !filled(x, y + 1, z)) tops.add(key(x, y + 1, z));
        }
        for (long k : tops) blocks.put(k, "snow[layers=1]");
    }

    /** {minX, minY, minZ, maxX, maxY, maxZ} of the blocks. */
    public int[] bounds() {
        int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (long k : blocks.keySet()) {
            int x = kx(k), y = ky(k), z = kz(k);
            b[0] = Math.min(b[0], x); b[1] = Math.min(b[1], y); b[2] = Math.min(b[2], z);
            b[3] = Math.max(b[3], x); b[4] = Math.max(b[4], y); b[5] = Math.max(b[5], z);
        }
        return b;
    }
}
