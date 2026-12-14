package sea;

import java.util.*;

/**
 * Build-time only: great navigable rivers that cross the continents from sea to sea.
 *
 * Each river is routed by a least-cost search between two coasts, preferring low ground and
 * existing lakes, avoiding open sea and protected landmarks, with noise in the cost so the
 * course meanders. The smoothed course is carved as a deep sea-level channel (wide enough for
 * ships) with lowered shoulders; the bake's shore grading then widens the valley.
 */
final class TerrainBakeRivers {
    private TerrainBakeRivers() {}

    /** Endpoints in cell coordinates (snapped to the nearest coast) and channel half-width in cells. */
    private record Route(String name, int x0, int z0, int x1, int z1, double radius) {}
    private static final Route[] ROUTES = {
        new Route("Northway", 560, 235, 1150, 240, 3.2),
        new Route("Stormgate", 660, 95, 720, 300, 2.7),
        new Route("Fjordrun", 1290, 110, 1320, 360, 2.6),
        new Route("Heartwater", 850, 600, 1375, 640, 3.4),
        new Route("Meridian", 1060, 505, 1120, 870, 3.0),
        new Route("Ashfall", 1670, 640, 1940, 770, 2.8),
        new Route("Sunward", 25, 1080, 560, 1250, 3.4),
        new Route("Longreach", 230, 925, 250, 1395, 3.0),
        new Route("Isthmus", 1530, 390, 1565, 560, 2.6),
        new Route("Eastreach Pass", 2195, 700, 2495, 720, 3.0),
    };
    private static final int[] DX = {-1, 0, 1, -1, 1, -1, 0, 1}, DZ = {-1, -1, -1, 0, 0, 1, 1, 1};

    /** Carves every route into {@code base}; returns the channel mask (true = river water). */
    static boolean[] carve(int w, int h, float[] base, float[] protect) {
        boolean[] sea = sea(w, h, base);
        float[] shore = seaDistance(w, h, sea);
        boolean[] channel = new boolean[w * h];
        float[] original = base.clone();
        List<boolean[]> own = new ArrayList<>();
        for (Route r : ROUTES) {
            int a = snap(w, h, base, sea, r.x0, r.z0), b = snap(w, h, base, sea, r.x1, r.z1);
            if (a < 0 || b < 0) throw new AssertionError("No coast near the ends of river " + r.name);
            int[] path = route(w, h, base, protect, sea, shore, a, b);
            double[][] course = smooth(path, w);
            boolean[] mine = new boolean[w * h];
            int cells = stamp(w, h, base, original, channel, mine, course, r.radius);
            own.add(mine);
            System.out.println("Great river " + r.name + ": " + path.length + " steps, " + cells + " channel cells");
        }
        // Where two great rivers cross, the crossing opens into a broad lake instead of a
        // straight X: an inland basin both rivers pass through.
        for (int p = 0; p < ROUTES.length; p++) for (int q = p + 1; q < ROUTES.length; q++) {
            boolean[] a = own.get(p), b = own.get(q);
            double sx = 0, sz = 0; int n = 0;
            for (int i = 0; i < a.length; i++) if (a[i] && b[i]) { sx += i % w; sz += i / w; n++; }
            if (n == 0) continue;
            int cells = lake(w, h, base, channel, sx / n, sz / n, 18);
            System.out.printf(Locale.ROOT, "Confluence lake %s x %s at cell %.0f,%.0f: %d lake cells%n",
                ROUTES[p].name, ROUTES[q].name, sx / n, sz / n, cells);
        }
        return channel;
    }

    /** An irregular lake with a flat ~9-block-deep floor, shelving banks and lowered shores. */
    private static int lake(int w, int h, float[] base, boolean[] channel, double cx, double cz, double radius) {
        int cells = 0, reach = (int) Math.ceil(radius * 1.7 + 8);
        for (int dz = -reach; dz <= reach; dz++) for (int dx = -reach; dx <= reach; dx++) {
            int x = (int) Math.round(cx) + dx, z = (int) Math.round(cz) + dz;
            if (x < 0 || z < 0 || x >= w || z >= h) continue;
            int j = z * w + x;
            double d = Math.hypot(.83 * (x - cx) + .27 * (z - cz), 1.13 * (z - cz)), ang = Math.atan2(z - cz, x - cx);
            double r = radius * (1 + .22 * TerrainDetail.noise(Math.cos(ang) * 1.7 + 3, Math.sin(ang) * 1.7 - 5, 1210)
                + .08 * TerrainDetail.noise(Math.cos(ang) * 4.5 - 1, Math.sin(ang) * 4.5 + 2, 1211));
            double shoulder = r + 8;
            if (d >= shoulder) continue;
            float target;
            if (d < r) {
                target = (float) (53 + 9.3 * TerrainDetail.smooth(.55, 1, d / r));
                if (!channel[j]) { channel[j] = true; cells++; }
            } else {
                double u = (d - r) / (shoulder - r);
                target = (float) (63.2 + (base[j] - 63.2) * Math.pow(u, 1.3));
            }
            if (target < base[j]) base[j] = target;
        }
        return cells;
    }

    /** Open sea: water connected to the map edge. Inland lakes are not sea. */
    private static boolean[] sea(int w, int h, float[] base) {
        boolean[] sea = new boolean[w * h];
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int x = 0; x < w; x++) { seed(sea, queue, base, x); seed(sea, queue, base, (h - 1) * w + x); }
        for (int z = 0; z < h; z++) { seed(sea, queue, base, z * w); seed(sea, queue, base, z * w + w - 1); }
        while (!queue.isEmpty()) {
            int i = queue.poll(), x = i % w, z = i / w;
            for (int d = 0; d < 8; d += 1) {
                int nx = x + DX[d], nz = z + DZ[d];
                if (nx < 0 || nz < 0 || nx >= w || nz >= h) continue;
                seed(sea, queue, base, nz * w + nx);
            }
        }
        return sea;
    }
    private static void seed(boolean[] sea, ArrayDeque<Integer> queue, float[] base, int i) {
        if (!sea[i] && base[i] <= 62.5f) { sea[i] = true; queue.add(i); }
    }

    /** Approximate distance in cells to open sea (two-pass chamfer transform). */
    static float[] seaDistance(int w, int h, boolean[] sea) {
        float[] d = new float[w * h];
        for (int i = 0; i < d.length; i++) d[i] = sea[i] ? 0 : 1e9f;
        for (int z = 0; z < h; z++) for (int x = 0; x < w; x++) {
            int i = z * w + x;
            if (x > 0) d[i] = Math.min(d[i], d[i - 1] + 1);
            if (z > 0) d[i] = Math.min(d[i], d[i - w] + 1);
            if (x > 0 && z > 0) d[i] = Math.min(d[i], d[i - w - 1] + 1.414f);
            if (x < w - 1 && z > 0) d[i] = Math.min(d[i], d[i - w + 1] + 1.414f);
        }
        for (int z = h - 1; z >= 0; z--) for (int x = w - 1; x >= 0; x--) {
            int i = z * w + x;
            if (x < w - 1) d[i] = Math.min(d[i], d[i + 1] + 1);
            if (z < h - 1) d[i] = Math.min(d[i], d[i + w] + 1);
            if (x < w - 1 && z < h - 1) d[i] = Math.min(d[i], d[i + w + 1] + 1.414f);
            if (x > 0 && z < h - 1) d[i] = Math.min(d[i], d[i + w - 1] + 1.414f);
        }
        return d;
    }

    /** The land cell touching open sea nearest to (x, z). */
    private static int snap(int w, int h, float[] base, boolean[] sea, int x, int z) {
        int best = -1; double bestD = Double.MAX_VALUE;
        for (int dz = -70; dz <= 70; dz++) for (int dx = -70; dx <= 70; dx++) {
            int nx = x + dx, nz = z + dz;
            if (nx < 1 || nz < 1 || nx >= w - 1 || nz >= h - 1) continue;
            int i = nz * w + nx;
            if (base[i] <= 62.5f) continue;
            boolean coast = false;
            for (int d = 0; d < 8 && !coast; d++) coast = sea[(nz + DZ[d]) * w + nx + DX[d]];
            double dist = Math.hypot(dx, dz);
            if (coast && dist < bestD) { bestD = dist; best = i; }
        }
        return best;
    }

    private static int[] route(int w, int h, float[] base, float[] protect, boolean[] sea, float[] shore, int a, int b) {
        int ax = a % w, az = a / w, bx = b % w, bz = b / w, margin = 220;
        int minX = Math.max(0, Math.min(ax, bx) - margin), maxX = Math.min(w - 1, Math.max(ax, bx) + margin);
        int minZ = Math.max(0, Math.min(az, bz) - margin), maxZ = Math.min(h - 1, Math.max(az, bz) + margin);
        int bw = maxX - minX + 1, bh = maxZ - minZ + 1;
        double[] dist = new double[bw * bh];
        int[] from = new int[bw * bh];
        Arrays.fill(dist, Double.MAX_VALUE);
        PriorityQueue<double[]> queue = new PriorityQueue<>(Comparator.comparingDouble(v -> v[0]));
        int start = (az - minZ) * bw + ax - minX, goal = (bz - minZ) * bw + bx - minX;
        dist[start] = 0; from[start] = -1;
        queue.add(new double[]{0, start});
        while (!queue.isEmpty()) {
            double[] top = queue.poll();
            int k = (int) top[1];
            if (top[0] > dist[k]) continue;
            if (k == goal) break;
            int lx = k % bw, lz = k / bw;
            for (int d = 0; d < 8; d++) {
                int nx = lx + DX[d], nz = lz + DZ[d];
                if (nx < 0 || nz < 0 || nx >= bw || nz >= bh) continue;
                int j = nz * bw + nx, gi = (nz + minZ) * w + nx + minX;
                int gx = gi % w, gz = gi / w;
                // Cross the land: running along the coast is expensive except near the mouths.
                double mouth = Math.min(Math.hypot(gx - ax, gz - az), Math.hypot(gx - bx, gz - bz));
                double coastal = 9 * (1 - TerrainDetail.smooth(0, 26, shore[gi])) * TerrainDetail.smooth(18, 40, mouth);
                double step = (d == 0 || d == 2 || d == 5 || d == 7 ? 1.414 : 1) * (cost(gx, gz, base[gi], protect[gi], sea[gi]) + coastal);
                if (dist[k] + step < dist[j]) { dist[j] = dist[k] + step; from[j] = k; queue.add(new double[]{dist[j], j}); }
            }
        }
        if (dist[goal] == Double.MAX_VALUE) throw new AssertionError("Unreachable river end");
        ArrayList<Integer> cells = new ArrayList<>();
        for (int k = goal; k >= 0; k = from[k]) cells.add((k / bw + minZ) * w + k % bw + minX);
        Collections.reverse(cells);
        return cells.stream().mapToInt(Integer::intValue).toArray();
    }
    private static double cost(int x, int z, float height, float protect, boolean sea) {
        if (sea) return 400;                        // stay inland; don't shortcut around the coast
        if (height <= 62.5f) return .5;             // inland lakes are welcome
        if (protect > 0) return 120;                // authored landmarks stay intact
        double rise = Math.max(0, height - 63) / 18;
        double meander = .55 * (1 + TerrainDetail.noise(x / 23., z / 23., 1201)) + .3 * (1 + TerrainDetail.noise(x / 7., z / 7., 1202));
        return 1 + rise * rise + meander;
    }

    /** Moving-average course in cell coordinates, so the channel curves instead of stepping. */
    private static double[][] smooth(int[] path, int w) {
        int n = path.length, win = 13;
        double[][] out = new double[n][2];
        for (int i = 0; i < n; i++) {
            double sx = 0, sz = 0; int c = 0;
            for (int k = Math.max(0, i - win); k <= Math.min(n - 1, i + win); k++) { sx += path[k] % w; sz += path[k] / w; c++; }
            // Bend even a long diagonal least-cost segment. Ease to the actual mouth
            // rather than joining a truncated moving average with a straight jump.
            double bend = TerrainDetail.smooth(0, 24, Math.min(i,n-1-i));
            double x = sx/c, z = sz/c;
            out[i][0] = (1-bend)*(path[i]%w) + bend*(x + 8*TerrainDetail.noise(x/31,z/31,1231));
            out[i][1] = (1-bend)*(path[i]/w) + bend*(z + 8*TerrainDetail.noise(x/31,z/31,1232));
        }
        return out;
    }

    /** Deep channel, gentle inner banks and lowered shoulders; only ever lowers the land. */
    private static int stamp(int w, int h, float[] base, float[] original, boolean[] channel, boolean[] own, double[][] course, double radius) {
        int cells = 0;
        double shoulder = radius + 7;
        for (int i = 0; i + 1 < course.length; i++) {
            double x0 = course[i][0], z0 = course[i][1], x1 = course[i + 1][0], z1 = course[i + 1][1];
            int steps = Math.max(1, (int) Math.ceil(Math.hypot(x1 - x0, z1 - z0) * 2));
            for (int s = 0; s < steps; s++) {
                double t = s / (double) steps, cx = x0 + (x1 - x0) * t, cz = z0 + (z1 - z0) * t;
                // Width breathes along the course: pools and narrows.
                double r = radius * (1 + .22 * TerrainDetail.noise(cx / 19., cz / 19., 1203));
                int reach = (int) Math.ceil(shoulder);
                for (int dz = -reach; dz <= reach; dz++) for (int dx = -reach; dx <= reach; dx++) {
                    int x = (int) Math.round(cx) + dx, z = (int) Math.round(cz) + dz;
                    if (x < 0 || z < 0 || x >= w || z >= h) continue;
                    int j = z * w + x;
                    double d = Math.hypot(x - cx, z - cz);
                    if (d >= shoulder) continue;
                    float target;
                    if (d < r) {
                        // Flat navigable bed ~10 blocks deep, rising to the waterline at the bank.
                        target = (float) (52.5 + 9.8 * TerrainDetail.smooth(.5, 1, d / r));
                        if (!channel[j]) { channel[j] = true; cells++; }
                        own[j] = true;
                    } else {
                        // Overlapping stamps must grade from the original hillside each time.
                        double u = (d - r) / (shoulder - r);
                        target = (float) (63.2 + (original[j] - 63.2) * Math.pow(u, 1.3));
                    }
                    if (target < base[j]) base[j] = target;
                }
            }
        }
        return cells;
    }
}
