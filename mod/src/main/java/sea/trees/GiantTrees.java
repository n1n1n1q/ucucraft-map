package sea.trees;

import java.util.ArrayList;
import java.util.List;

/**
 * Huge trees, grown by walkers: a trunk walks upward one block at a time, turning a little
 * and pulled back into its angle band; children sprout along its upper part and walk
 * the same way, level after level (bough, branch, limb, twig). Every tip of the last level
 * carries a leaf umbrella: a thin dome cap, half filled, sitting over the tip. Many
 * overlapping umbrellas give the canopy its layered, airy look. Roots walk the same way,
 * outward and down from the trunk base.
 *
 * Coordinates as in {@link TreeVoxels}: y up, trunk base at (0,0,0), ground at y = -1.
 */
public final class GiantTrees {
    private GiantTrees() {}

    /** A value that changes along the parent: m(base) at u=0, m(peak) at u=at, m(top) at u=1. */
    record Profile(double base, double at, double peak, double top) {
        static final Profile FLAT = new Profile(1, .5, 1, 1);
        double f(double u) {
            if (u <= at) return base + (peak - base) * (at <= 0 ? 1 : u / at);
            return peak + (top - peak) * ((u - at) / Math.max(1e-6, 1 - at));
        }
    }

    /** One level of the hierarchy. Angles in degrees, pitch +90 = straight up. */
    static final class Lv {
        int n0 = 1, n1 = 1;
        double l0, l1, d0 = 1, d1 = 1;
        double from = .5;             // children sprout over the last `from` of the parent
        double lo = -90, hi = 90, pull = 4;
        double curveP = 8, curveY = 6;
        double spread = 50;           // angle off the parent axis at birth
        double out = 0;               // steering away from (+) or toward (-) the trunk axis
        double stop = 0;              // chance this branch bears no children
        boolean cont = false;         // the last child continues the parent's direction
        Profile len = Profile.FLAT, thick = Profile.FLAT, count = Profile.FLAT;

        Lv n(int a, int b) { n0 = a; n1 = b; return this; }
        Lv len(double a, double b) { l0 = a; l1 = b; return this; }
        Lv d(double a, double b) { d0 = a; d1 = b; return this; }
        Lv from(double f) { from = f; return this; }
        Lv band(double a, double b) { lo = a; hi = b; return this; }
        Lv pull(double p) { pull = p; return this; }
        Lv curve(double p, double y) { curveP = p; curveY = y; return this; }
        Lv spread(double s) { spread = s; return this; }
        Lv out(double o) { out = o; return this; }
        Lv stop(double s) { stop = s; return this; }
        Lv cont() { cont = true; return this; }
        Lv lenP(double b, double at, double p, double t) { len = new Profile(b, at, p, t); return this; }
        Lv thickP(double b, double at, double p, double t) { thick = new Profile(b, at, p, t); return this; }
        Lv countP(double b, double at, double p, double t) { count = new Profile(b, at, p, t); return this; }
    }
    static Lv lv() { return new Lv(); }

    /** Leaf umbrellas, or mushroom caps when block is a mushroom block. */
    static final class Leaves {
        String block, block2;
        double chance2, s0 = 8, s1 = 12, density = .55, thick = 1.6, cap = 30;
        double droop, upward = 0;      // droop: chance a leaf hangs down droopMin..droopMax
        int droopMin = 1, droopMax = 3;
        Profile size = Profile.FLAT;
        Leaves(String b) { block = b; }
        Leaves size(double a, double b) { s0 = a; s1 = b; return this; }
        Leaves density(double d) { density = d; return this; }
        Leaves thick(double t) { thick = t; return this; }
        Leaves cap(double c) { cap = c; return this; }
        Leaves droop(double c, int a, int b) { droop = c; droopMin = a; droopMax = b; return this; }
        Leaves second(String b, double c) { block2 = b; chance2 = c; return this; }
        Leaves sizeP(double b, double at, double p, double t) { size = new Profile(b, at, p, t); return this; }
    }

    static final class Spec {
        String wood;
        int trunks = 1;
        double trunkTilt = 0, trunkSpacing = 0;
        Lv trunk;
        List<Lv> levels = new ArrayList<>();
        Lv roots;
        double rootRise = 2;
        Leaves leaves;
        int leafDepth = -1;            // tips at this depth or deeper carry leaves; -1 = last level only
        double windYaw = Double.NaN, wind = 0;
        int dead = 0;                  // 1 leafless, 2 leafless and no last level
        double leafCut = 1;            // leaves only on children born below this share of the trunk
        double halfDead = 0;           // share of the crown (one side) that is bare
        double brokenTop = 0;          // cut the trunk at this share of its length, 0 = whole
        int hollow = 0;                // hollow the trunk base this many blocks high
        double vines, moss, propagules, propRoots;
        int knees;
        String litter;
        double litterR;
        boolean cocoa, beeNest, heart;
        Spec wood(String w) { wood = w; return this; }
        Spec trunk(Lv l) { trunk = l; return this; }
        Spec then(Lv l) { levels.add(l); return this; }
        Spec roots(Lv l, double rise) { roots = l; rootRise = rise; return this; }
        Spec leaves(Leaves l) { leaves = l; return this; }
        Spec trunks(int n, double tilt, double spacing) { trunks = n; trunkTilt = tilt; trunkSpacing = spacing; return this; }
        Spec wind(double yaw, double w) { windYaw = yaw; wind = w; return this; }
    }

    // ---- the walker ---------------------------------------------------------------------

    static final class Grower {
        final TreeVoxels t;
        final Spec s;
        final String woodBlock;
        double trunkX, trunkZ;
        Grower(TreeVoxels t, Spec s) { this.t = t; this.s = s; this.woodBlock = s.wood; }

        double r(double a, double b) { return a + t.rnd.nextDouble() * (b - a); }
        int ri(int a, int b) { return a + t.rnd.nextInt(Math.max(1, b - a + 1)); }

        static double[] vec(double yaw, double pitch) {
            double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
            return new double[]{Math.cos(p) * Math.cos(y), Math.sin(p), Math.cos(p) * Math.sin(y)};
        }
        static double yawOf(double[] v) { return Math.toDegrees(Math.atan2(v[2], v[0])); }
        static double pitchOf(double[] v) { return Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, v[1])))); }

        /**
         * Walks one branch. depth -1 is the trunk, 0.. index into levels; roots use depth -2.
         * u0 is where this branch was born on its parent (0 base .. 1 tip), used for leaf cuts.
         */
        void walk(double[] p, double yaw, double pitch, double len, double dA, double dB, int depth, double u0, double trunkU, double ax, double az) {
            Lv me = depth == -1 ? s.trunk : depth == -2 ? s.roots : s.levels.get(depth);
            Lv next = depth == -2 ? null : depth + 1 < s.levels.size() ? s.levels.get(depth + 1) : null;
            boolean last = next == null;
            int steps = (int) Math.max(1, Math.round(len));
            if (depth == -1 && s.brokenTop > 0) steps = (int) Math.max(4, steps * s.brokenTop);
            // Children: how many and where.
            int n = 0;
            double[] at = new double[0];
            if (next != null && !(me.stop > 0 && t.rnd.nextDouble() < me.stop)) {
                n = (int) Math.round(ri(next.n0, next.n1) * 1.0);
                at = new double[n];
                double start = steps * (1 - next.from);
                for (int i = 0; i < n; i++) at[i] = start + (i + r(.15, .85)) * (steps - start) / Math.max(1, n);
                if (next.cont && n > 0) at[n - 1] = steps;
            }
            int child = 0;
            double x = p[0], y = p[1], z = p[2];
            double spin = r(0, 360);
            for (int i = 1; i <= steps; i++) {
                double f = (i - 1) / (double) steps, g = i / (double) steps;
                double da = dA + (dB - dA) * f, db = dA + (dB - dA) * g;
                // turn: random curvature, then the pull back into the band, wind and steering
                pitch += r(-me.curveP, me.curveP);
                yaw += r(-me.curveY, me.curveY);
                if (pitch > me.hi) pitch = Math.max(me.hi, pitch - me.pull);
                if (pitch < me.lo) pitch = Math.min(me.lo, pitch + me.pull);
                if (!Double.isNaN(s.windYaw) && depth != -2) yaw += angleDiff(s.windYaw, yaw) * s.wind * (depth == -1 ? .3 : 1);
                if (me.out != 0 && depth >= 0 && Math.hypot(x - ax, z - az) > 1.5) {
                    double radial = Math.toDegrees(Math.atan2(z - az, x - ax));
                    yaw += angleDiff(radial, yaw) * Math.min(.5, Math.abs(me.out)) * Math.signum(me.out);
                }
                double[] v = vec(yaw, pitch);
                double nx = x + v[0], ny = y + v[1], nz = z + v[2];
                t.limb(x, y, z, nx, ny, nz, Math.max(.5, (da - 1) * .5 + .5), Math.max(.5, (db - 1) * .5 + .5), woodBlock + "#bark");
                x = nx; y = ny; z = nz;
                // Leaf sleeves along the outer branches, so the crown reads as a canopy from
                // above instead of a star of bare boughs.
                if (depth >= 0 && s.leaves != null && s.dead == 0 && !s.leaves.block.contains("mushroom_block")
                        && depth >= (s.leafDepth < 0 ? s.levels.size() - 1 : s.leafDepth) - 1 && g > .3 && i % 3 == 0
                        && trunkU <= s.leafCut) {
                    double side = Math.toDegrees(Math.atan2(z - az, x - ax));
                    if (!(s.halfDead > 0 && Math.cos(Math.toRadians(side - 30)) < -1 + 2 * s.halfDead)) {
                        double rr = r(1.4, 2.3) * Math.min(1.2, .5 + s.leaves.s0 * .12);
                        String b = s.leaves.block2 != null && t.rnd.nextDouble() < s.leaves.chance2 ? s.leaves.block2 : s.leaves.block;
                        t.blob(x, y + .6, z, rr, rr * .7, rr, b, .45);
                    }
                }
                while (child < n && at[child] <= i) {
                    double u = i / (double) steps;
                    double cl = r(next.l0, next.l1) * next.len.f(u);
                    double cd0 = Math.min(db, next.d0 * next.thick.f(u)), cd1 = Math.min(cd0, next.d1);
                    double[] dir;
                    if (next.cont && child == n - 1) dir = v;
                    else {
                        spin += 137.5 + r(-20, 20);
                        dir = tilt(v, next.spread * r(.8, 1.2), spin);
                    }
                    if (cl >= 1) {
                        double tu = depth == -1 ? u : trunkU;
                        double cax = depth == -1 ? x : ax, caz = depth == -1 ? z : az;
                        walk(new double[]{x, y, z}, yawOf(dir), pitchOf(dir), cl, cd0, cd1, depth + 1, u, tu, cax, caz);
                    }
                    child++;
                }
            }
            // A tip: leaves where this is a final level, or the branch ended early.
            if (depth != -2 && s.leaves != null && s.dead == 0) {
                int minDepth = s.leafDepth < 0 ? s.levels.size() - 1 : s.leafDepth;
                boolean tip = depth >= minDepth || (last && depth >= 0) || n == 0 && depth >= 0;
                double side = Math.toDegrees(Math.atan2(z - az, x - ax));
                boolean bare = (trunkU > s.leafCut) || (s.halfDead > 0 && Math.cos(Math.toRadians(side - 30)) < -1 + 2 * s.halfDead);
                if (tip && !bare) umbrella(x, y, z, yaw, pitch, trunkU);
            }
        }

        static double angleDiff(double target, double a) {
            double d = (target - a) % 360;
            if (d > 180) d -= 360;
            if (d < -180) d += 360;
            return d;
        }

        /** Rotates v away from itself by `angle` degrees, around it by `spin` degrees. */
        static double[] tilt(double[] v, double angle, double spin) {
            double[] a = Math.abs(v[1]) < .9 ? new double[]{0, 1, 0} : new double[]{1, 0, 0};
            double[] p1 = norm(cross(v, a)), p2 = cross(v, p1);
            double sp = Math.toRadians(spin), an = Math.toRadians(angle);
            double[] perp = {p1[0] * Math.cos(sp) + p2[0] * Math.sin(sp), p1[1] * Math.cos(sp) + p2[1] * Math.sin(sp), p1[2] * Math.cos(sp) + p2[2] * Math.sin(sp)};
            return norm(new double[]{v[0] * Math.cos(an) + perp[0] * Math.sin(an), v[1] * Math.cos(an) + perp[1] * Math.sin(an), v[2] * Math.cos(an) + perp[2] * Math.sin(an)});
        }
        static double[] cross(double[] a, double[] b) { return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }
        static double[] norm(double[] a) { double l = Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]); return new double[]{a[0] / l, a[1] / l, a[2] / l}; }

        /**
         * A leaf umbrella over a tip: the part of a ball that lies outside a bigger ball set
         * below it, i.e. a dome a couple of blocks thick, facing up and out along the branch.
         */
        void umbrella(double x, double y, double z, double yaw, double pitch, double u) {
            Leaves L = s.leaves;
            double size = r(L.s0, L.s1) * L.size.f(u), R = size * .5;
            if (L.block.contains("mushroom_block")) { TreeSpecies.cap(t, x, (int) Math.round(y), z, R, L.block.startsWith("brown")); return; }
            double pc = Math.max(pitch, L.cap);                 // the dome faces at least this far up
            double[] up = vec(yaw, pc);
            double cx = x - up[0] * (R - 1), cy = y - up[1] * (R - 1), cz = z - up[2] * (R - 1);
            double inner = 2 * R - L.thick;                      // the carving ball
            double ix = cx - up[0] * R, iy = cy - up[1] * R, iz = cz - up[2] * R;
            int c = (int) Math.ceil(R + 1);
            for (int ox = -c; ox <= c; ox++) for (int oy = -c; oy <= c; oy++) for (int oz = -c; oz <= c; oz++) {
                int vx = (int) Math.floor(cx + ox), vy = (int) Math.floor(cy + oy), vz = (int) Math.floor(cz + oz);
                double ex = vx + .5 - cx, ey = vy + .5 - cy, ez = vz + .5 - cz;
                if (ex * ex + ey * ey + ez * ez > (R + .35) * (R + .35)) continue;
                double fx = vx + .5 - ix, fy = vy + .5 - iy, fz = vz + .5 - iz;
                if (fx * fx + fy * fy + fz * fz < inner * inner) continue;
                if (t.hash(vx, vy, vz, 51) > L.density) continue;
                String b = L.block2 != null && t.hash(vx, vy, vz, 53) < L.chance2 ? L.block2 : L.block;
                t.put(vx, vy, vz, b);
                if (L.droop > 0 && t.hash(vx, vy, vz, 57) < L.droop) {
                    int dl = L.droopMin + (int) (t.hash(vx, vy, vz, 59) * (L.droopMax - L.droopMin + 1));
                    for (int k = 1; k <= dl; k++) { if (t.filled(vx, vy - k, vz)) break; t.put(vx, vy - k, vz, b); }
                }
            }
        }
    }

    // ---- growing a spec -------------------------------------------------------------------

    public static TreeVoxels grow(Spec s, long seed, boolean snowy) {
        if (s.dead >= 2 && s.levels.size() > 1) s.levels.remove(s.levels.size() - 1);   // a dead tree has lost its finest twigs
        TreeVoxels t = new TreeVoxels(seed);
        Grower g = new Grower(t, s);
        double a0 = g.r(0, 360);
        for (int k = 0; k < s.trunks; k++) {
            double a = a0 + k * 360.0 / s.trunks;
            double ox = s.trunks > 1 ? Math.cos(Math.toRadians(a)) * s.trunkSpacing : 0, oz = s.trunks > 1 ? Math.sin(Math.toRadians(a)) * s.trunkSpacing : 0;
            double pitch = 90 - (s.trunks > 1 ? s.trunkTilt : g.r(0, s.trunkTilt));
            double len = g.r(s.trunk.l0, s.trunk.l1);
            g.trunkX = ox; g.trunkZ = oz;
            g.walk(new double[]{ox, 0, oz}, a, pitch, len, s.trunk.d0, s.trunk.d1, -1, 0, 0, ox, oz);
            if (s.roots != null) {
                int n = g.ri(s.roots.n0, s.roots.n1);
                for (int i = 0; i < n; i++) {
                    double ya = a + i * 360.0 / n + g.r(-12, 12);
                    double d = Math.min(s.trunk.d0, s.roots.d0);
                    double[] off = Grower.vec(ya, 0);
                    double rr = s.trunk.d0 * .35;
                    g.walk(new double[]{ox + off[0] * rr, s.rootRise * g.r(.7, 1.2), oz + off[2] * rr}, ya, g.r(s.roots.lo, s.roots.hi),
                        g.r(s.roots.l0, s.roots.l1), d, s.roots.d1, -2, 0, 0, ox, oz);
                }
            }
        }
        if (s.hollow > 0) hollow(t, s);
        decorate(t, s, g);
        if (snowy) t.snow();
        return t;
    }

    static void hollow(TreeVoxels t, Spec s) {
        double r = (s.trunk.d0 - 1) * .5 - 1.3;
        if (r < 1) return;
        double door = t.rnd.nextDouble() * Math.PI * 2;
        for (int y = 0; y < s.hollow; y++) {
            int c = (int) Math.ceil(r + 2);
            for (int x = -c; x <= c; x++) for (int z = -c; z <= c; z++) {
                double d = Math.hypot(x, z);
                double ang = Math.atan2(z, x);
                boolean opening = y < Math.min(4, s.hollow - 1) && Math.cos(ang - door) > .82;
                if (d <= r || (opening && d <= r + 2.5)) t.putAir(x, y, z);
            }
        }
    }

    static void decorate(TreeVoxels t, Spec s, Grower g) {
        String L = s.leaves == null ? null : s.leaves.block;
        if (s.vines > 0 && L != null) t.curtain(L, s.vines, 2, 9, "vine", null);
        if (s.moss > 0) {
            if (L != null && s.dead == 0) t.curtain(L, s.moss, 2, 7, "pale_hanging_moss", "pale_hanging_moss[tip=true]");
            else t.curtain(s.wood + "_wood", s.moss, 2, 6, "pale_hanging_moss", "pale_hanging_moss[tip=true]");
        }
        if (s.propagules > 0 && L != null) t.curtain(L, s.propagules, 1, 1, "mangrove_propagule[hanging=true]", null);
        if (s.propRoots > 0) {
            // Aerial roots: wood columns dropping from the undersides of boughs to the ground.
            var spots = new ArrayList<int[]>();
            for (long k : t.blocks.keySet()) {
                String b = t.blocks.get(k);
                int x = TreeVoxels.kx(k), y = TreeVoxels.ky(k), z = TreeVoxels.kz(k);
                if (!b.startsWith(s.wood + "_wood") || y < 6 || Math.hypot(x, z) < s.trunk.d0 * .5 + 3) continue;
                if (!t.filled(x, y - 1, z) && t.hash(x, y, z, 71) < s.propRoots) spots.add(new int[]{x, y, z});
            }
            for (int[] p : spots) for (int y = p[1] - 1; y >= -1; y--) { if (t.filled(p[0], y, p[2])) break; t.put(p[0], y, p[2], s.wood + "_wood[axis=y]"); }
        }
        for (int i = 0; i < s.knees; i++) {
            double a = g.r(0, 6.283), rr = g.r(s.trunk.d0 * .5 + 2, s.trunk.d0 * .5 + 9);
            int x = (int) Math.round(Math.cos(a) * rr), z = (int) Math.round(Math.sin(a) * rr), h = g.ri(0, 2);
            for (int y = -1; y <= h; y++) t.put(x, y, z, s.wood + "_wood[axis=y]");
        }
        if (s.cocoa) {
            int placed = 0;
            for (int tries = 0; tries < 400 && placed < 6; tries++) {
                int y = g.ri(2, 14); double a = g.r(0, 6.283), rr = (s.trunk.d0 - 1) * .5 + 1;
                int x = (int) Math.round(Math.cos(a) * rr), z = (int) Math.round(Math.sin(a) * rr);
                if (!t.filled(x, y, z)) { TreeSpecies.cocoa(t, x, y, z); if (t.filled(x, y, z)) placed++; }
            }
        }
        if (s.beeNest && L != null) {
            for (long k : t.blocks.keySet()) {
                int x = TreeVoxels.kx(k), y = TreeVoxels.ky(k), z = TreeVoxels.kz(k);
                if (t.blocks.get(k).startsWith(s.wood + "_wood") && y > 8 && !t.filled(x, y - 1, z) && t.hash(x, y, z, 77) < .02) { t.put(x, y - 1, z, "bee_nest[facing=south]"); break; }
            }
        }
        if (s.heart) {
            int y = 3 + t.rnd.nextInt(5);
            t.blocks.put(TreeVoxels.key(0, y, 0), "creaking_heart[axis=y,natural=true]");
        }
        if (s.litter != null) t.litter(s.litterR, s.litter, .45);
    }

    // ---- the catalogue ----------------------------------------------------------------------

    public static final String[] GROUPS = {"forest", "plains", "birch", "dappled", "dark", "pale", "cherry", "swamp", "mangrove",
        "taiga", "pine", "snowy", "windswept", "savanna", "badlands", "jungle", "mushroom"};

    public static TreeVoxels grow(String group, int variant, long seed, boolean snowy) {
        return grow(spec(group, variant), seed * 1_000_003L + group.hashCode() * 31L + variant, snowy);
    }

    public static Spec spec(String group, int v) {
        return switch (group) {
            case "forest" -> oak(v == 0 ? "elder" : v == 1 ? "council" : "twin");
            case "plains" -> oak(v == 0 ? "landmark" : v == 1 ? "layered" : "deadoak");
            case "birch" -> birch(v);
            case "dappled" -> poplar(v);
            case "dark" -> darkOak(v);
            case "pale" -> paleOak(v);
            case "cherry" -> cherry(v);
            case "swamp" -> cypress(v);
            case "mangrove" -> mangrove(v);
            case "taiga" -> spruce(v, false);
            case "pine" -> pine(v);
            case "snowy" -> spruce(v, true);
            case "windswept" -> storm(v);
            case "savanna" -> acacia(v);
            case "badlands" -> ironwood(v);
            case "jungle" -> kapok(v);
            case "mushroom" -> fungus(v);
            default -> throw new IllegalArgumentException(group);
        };
    }

    static Lv oakRoots() { return lv().n(6, 8).len(9, 14).d(4, 1).band(-40, -12).pull(5).curve(6, 10); }

    static Spec oak(String kind) {
        Spec s = new Spec().wood("oak").roots(oakRoots(), 2);
        Leaves leaves = new Leaves("oak_leaves[persistent=true]").size(9, 13).density(.6).thick(2).cap(30);
        switch (kind) {
            case "elder" -> s.trunk(lv().len(24, 30).d(8, 3.5).band(80, 90).curve(4, 4))
                .then(lv().n(7, 9).len(20, 27).d(3.5, 1.5).from(.6).band(15, 50).spread(55).curve(9, 8).out(.15).lenP(1, .3, 1.1, .5))
                .then(lv().n(3, 4).len(8, 11).d(1.5, 1).from(.6).band(5, 50).spread(45).curve(10, 8))
                .then(lv().n(3, 3).len(4, 6).from(.5).band(10, 60).spread(40))
                .leaves(leaves);
            case "council" -> s.trunk(lv().len(15, 18).d(9, 5).band(82, 90).curve(3, 3))
                .then(lv().n(6, 7).len(28, 34).d(4.5, 1.5).from(.45).band(0, 22).spread(75).curve(8, 8).out(.2).lenP(1, .5, 1, .8))
                .then(lv().n(4, 5).len(9, 13).d(1.5, 1).from(.7).band(0, 40).spread(45))
                .then(lv().n(3, 3).len(4, 6).from(.5).band(10, 55).spread(40))
                .leaves(leaves.size(10, 14));
            case "twin" -> s.trunks(2, 14, 2.2).trunk(lv().len(28, 33).d(6, 2.5).band(70, 82).curve(4, 4))
                .then(lv().n(5, 6).len(16, 22).d(2.5, 1.2).from(.55).band(15, 55).spread(55).curve(9, 8).out(.2))
                .then(lv().n(3, 4).len(7, 10).from(.6).band(5, 50).spread(45))
                .then(lv().n(2, 3).len(4, 5).from(.5).band(10, 60).spread(40))
                .leaves(leaves);
            case "landmark" -> s.trunk(lv().len(16, 20).d(7, 4).band(84, 90).curve(3, 3))
                .then(lv().n(8, 9).len(22, 28).d(3.5, 1.5).from(.5).band(10, 45).spread(65).curve(8, 8).out(.2))
                .then(lv().n(3, 4).len(9, 12).from(.65).band(5, 45).spread(45))
                .then(lv().n(3, 3).len(4, 6).from(.5).band(10, 60).spread(40))
                .leaves(leaves.size(11, 15));
            case "layered" -> s.trunk(lv().len(26, 30).d(7, 3).band(85, 90).curve(3, 3))
                .then(lv().n(11, 13).len(24, 32).d(3, 1.2).from(.72).band(-2, 10).spread(85).curve(4, 6).out(.35).lenP(1, .15, 1, .3))
                .then(lv().n(3, 4).len(7, 10).from(.6).band(-5, 25).spread(50))
                .leaves(leaves.size(10, 13).cap(65).thick(1.6));
            default -> {   // a dead giant: bare grey limbs, hollow at the foot
                s.wood("oak").trunk(lv().len(18, 22).d(8, 4).band(82, 90).curve(4, 4))
                    .then(lv().n(6, 8).len(18, 26).d(3.5, 1.2).from(.55).band(10, 50).spread(60).curve(12, 10).out(.15).stop(.2))
                    .then(lv().n(2, 3).len(6, 10).from(.6).band(0, 60).spread(45).stop(.3))
                    .leaves(leaves);
                s.dead = 1; s.hollow = 6; s.brokenTop = .85;
            }
        }
        s.litter = "leaf_litter"; s.litterR = 16;
        if (kind.equals("elder") || kind.equals("landmark")) s.beeNest = true;
        return s;
    }

    static Spec birch(int v) {
        Spec s = new Spec().wood("birch");
        Leaves leaves = new Leaves("birch_leaves[persistent=true]").size(7, 10).density(.6).thick(1.8).cap(35).droop(.12, 2, 5);
        switch (v) {
            case 0 -> s.trunk(lv().len(52, 60).d(3.5, 1.5).band(86, 90).curve(2, 2))
                .then(lv().n(14, 18).len(8, 12).d(1.5, 1).from(.6).band(20, 70).spread(55).curve(8, 8).lenP(1, .2, 1, .3))
                .then(lv().n(3, 3).len(4, 6).from(.5).band(10, 60).spread(40))
                .roots(lv().n(4, 5).len(5, 8).d(2.5, 1).band(-40, -15), 1).leaves(leaves);
            case 1 -> s.trunk(lv().len(28, 32).d(4, 2).band(86, 90).curve(2, 2))
                .then(lv().n(4, 5).len(30, 36).d(2.2, 1).from(.35).band(45, 80).spread(35).curve(5, 6).out(.25))
                .then(lv().n(5, 6).len(9, 13).from(.6).band(-60, -20).spread(70).pull(6))
                .roots(lv().n(4, 5).len(5, 8).d(3, 1).band(-40, -15), 1).leaves(leaves.droop(.35, 3, 9).cap(10));
            default -> s.trunks(4, 9, 2.6).trunk(lv().len(42, 50).d(3, 1.3).band(78, 86).curve(2, 2))
                .then(lv().n(8, 10).len(7, 10).from(.55).band(20, 70).spread(55).lenP(1, .2, 1, .3))
                .then(lv().n(2, 3).len(3, 5).from(.5).band(10, 60).spread(40))
                .leaves(leaves);
        }
        s.litter = "leaf_litter"; s.litterR = 10;
        return s;
    }

    static Spec poplar(int v) {
        String L = new String[]{"orange_poplar_leaves", "red_poplar_leaves", "yellow_poplar_leaves"}[v] + "[persistent=true]";
        double w = v == 2 ? 1.3 : 1;
        Spec s = new Spec().wood("poplar")
            .trunk(lv().len(56, 66).d(4.5, 1.5).band(87, 90).curve(1.5, 2))
            .then(lv().n(26, 32).len(6 * w, 10 * w).d(1.5, 1).from(.82).band(55, 80).spread(35).curve(6, 6).lenP(.5, .35, 1.1, .2))
            .then(lv().n(2, 3).len(3, 5).from(.5).band(45, 80).spread(30))
            .roots(lv().n(4, 5).len(6, 9).d(3, 1).band(-40, -15), 1.5)
            .leaves(new Leaves(L).size(6, 9).density(.65).thick(2).cap(60));
        s.litter = "leaf_litter"; s.litterR = 11;
        return s;
    }

    static Spec darkOak(int v) {
        Spec s = new Spec().wood("dark_oak")
            .trunk(lv().len(18, 22).d(12, 7).band(84, 90).curve(4, 4))
            .then(lv().n(6, 7).len(26, 33).d(5, 2).from(.45).band(-5, 25).spread(70).curve(12, 10).out(.2))
            .then(lv().n(3, 4).len(11, 15).d(2, 1).from(.65).band(-5, 40).spread(50).curve(10, 10))
            .then(lv().n(3, 3).len(4, 6).from(.5).band(5, 50).spread(40))
            .roots(lv().n(8, 10).len(14, 20).d(5, 1).band(-38, -8).pull(4).curve(8, 12), 4)
            .leaves(new Leaves("dark_oak_leaves[persistent=true]").size(10, 14).density(.62).thick(2.2).cap(30));
        s.vines = .05;
        if (v == 1) s.propRoots = .03;
        if (v == 2) { s.hollow = 9; s.brokenTop = .8; }
        s.litter = "leaf_litter"; s.litterR = 18;
        return s;
    }

    static Spec paleOak(int v) {
        Spec s = new Spec().wood("pale_oak")
            .trunk(lv().len(16, 20).d(10, 6).band(v == 1 ? 58 : 80, v == 1 ? 66 : 90).curve(6, 8))
            .then(lv().n(6, 7).len(22, 28).d(4, 1.5).from(.5).band(-10, 30).spread(70).curve(22, 18).out(.15))
            .then(lv().n(3, 4).len(9, 13).from(.65).band(-20, 40).spread(55).curve(20, 18))
            .roots(lv().n(7, 9).len(12, 18).d(4, 1).band(-35, -10).curve(12, 14), 3)
            .leaves(new Leaves("pale_oak_leaves[persistent=true]").size(8, 12).density(.55).thick(2).cap(25));
        s.moss = .18; s.hollow = 7; s.heart = true;
        if (v == 2) { s.dead = 1; s.moss = .25; }
        s.litter = "pale_moss_carpet"; s.litterR = 16;
        return s;
    }

    static Spec cherry(int v) {
        Spec s = new Spec().wood("cherry")
            .trunk(lv().len(11, 14).d(8, 5).band(82, 90).curve(4, 4))
            .then(lv().n(6, 7).len(26, 33).d(4, 1.5).from(.35).band(v == 1 ? -8 : 0, v == 1 ? 25 : 35).spread(70).curve(9, 8).out(.25))
            .then(lv().n(3, 4).len(10, 13).from(.6).band(-10, 40).spread(50))
            .then(lv().n(3, 3).len(4, 6).from(.5).band(0, 45).spread(40))
            .roots(lv().n(6, 7).len(9, 13).d(4, 1).band(-38, -12), 2)
            .leaves(new Leaves("cherry_leaves[persistent=true]").size(9, 13).density(.6).thick(2).cap(25)
                .droop(v == 1 ? .4 : .18, v == 1 ? 4 : 2, v == 1 ? 11 : 6));
        if (v == 2) s.trunks(2, 18, 2.4).trunk.d(6, 3.5);
        s.litter = "pink_petals"; s.litterR = 22;
        return s;
    }

    static Spec cypress(int v) {
        Spec s = new Spec().wood("oak")
            .trunk(lv().len(38, 46).d(7, 2.5).band(86, 90).curve(2, 2))
            .then(lv().n(11, 14).len(10, 16).d(2, 1).from(.5).band(0, 30).spread(75).curve(6, 8).lenP(.8, .3, 1, .35))
            .then(lv().n(3, 4).len(5, 7).from(.6).band(-5, 35).spread(45))
            .roots(lv().n(9, 11).len(7, 11).d(4, 1).band(-50, -25).curve(6, 10), 5)
            .leaves(new Leaves("oak_leaves[persistent=true]").size(8, 11).density(.6).thick(1.8).cap(55)
                .droop(v == 1 ? .35 : .12, 2, v == 1 ? 9 : 5));
        s.vines = v == 1 ? .2 : .1; s.knees = 14;
        if (v == 2) { s.dead = 2; s.brokenTop = .75; s.vines = 0; }
        return s;
    }

    static Spec mangrove(int v) {
        Spec s = new Spec().wood("mangrove")
            .trunk(lv().len(30, 36).d(4.5, 2).band(v == 2 ? 64 : 84, v == 2 ? 70 : 90).curve(3, 4))
            .then(lv().n(7, 8).len(16, 22).d(2.2, 1).from(.45).band(10, 45).spread(60).curve(9, 8).out(.2))
            .then(lv().n(3, 3).len(6, 9).from(.6).band(5, 50).spread(45))
            .roots(lv().n(15, 18).len(20, 26).d(2, 1).band(-60, -35).pull(3).curve(5, 6), 12)
            .leaves(new Leaves("mangrove_leaves[persistent=true]").size(9, 12).density(.6).thick(2).cap(30));
        if (v == 1) { s.trunks(3, 14, 3); s.trunk.d(3.5, 1.5); s.roots.n(8, 10); }
        s.propagules = .06; s.vines = .04;
        return s;
    }

    static Spec spruce(int v, boolean snowy) {
        Leaves leaves = new Leaves("spruce_leaves[persistent=true]").size(5, 7).density(.68).thick(1.6).cap(15).sizeP(1, .5, 1, .6);
        Spec s = new Spec().wood("spruce");
        if (v == 1 && !snowy) {   // sequoia: red bark, crown only in the top 40%
            s.wood("mangrove").trunk(lv().len(100, 115).d(12, 4).band(88, 90).curve(1, 1))
                .then(lv().n(40, 48).len(10, 18).d(2.5, 1).from(.4).band(-10, 20).spread(80).curve(6, 8).lenP(1, .3, 1.1, .3))
                .then(lv().n(2, 3).len(4, 7).from(.6).band(-20, 30).spread(45))
                .roots(lv().n(10, 12).len(14, 20).d(6, 1).band(-40, -12).curve(5, 8), 6)
                .leaves(new Leaves("spruce_leaves[persistent=true]").size(8, 12).density(.62).thick(2).cap(30));
            return s;
        }
        double h = snowy ? (v == 1 ? 1.15 : .72) : 1;
        s.trunk(lv().len(85 * h, 98 * h).d(8 * Math.sqrt(h), 1.5).band(88, 90).curve(1, 1))
            .then(lv().n((int) (64 * h), (int) (76 * h)).len(20 * h, 27 * h).d(2.2, 1).from(.84).band(-30, -8).spread(85).curve(4, 6).lenP(1, .05, 1, .05))
            .then(lv().n(2, 3).len(4, 7).from(.6).band(-30, 5).spread(50))
            .roots(lv().n(8, 9).len(12, 18).d(5, 1).band(-40, -12).curve(5, 8), 4)
            .leaves(leaves);
        if (v == 2) {
            if (snowy) { s.dead = 2; }
            else { s.leafCut = .7; s.brokenTop = .92; }
        }
        return s;
    }

    static Spec pine(int v) {
        Spec s = new Spec().wood("spruce")
            .trunk(lv().len(56, 64).d(5, 2).band(v == 2 ? 70 : 86, v == 2 ? 76 : 90).curve(2, 3))
            .then(lv().n(12, 14).len(17, 23).d(2.2, 1).from(.27).band(10, 35).spread(65).curve(6, 8).out(.3))
            .then(lv().n(3, 3).len(6, 9).from(.6).band(0, 30).spread(45))
            .then(lv().n(2, 2).len(3, 4).from(.5).band(0, 30).spread(40))
            .roots(lv().n(6, 7).len(9, 13).d(4, 1).band(-40, -12), 3)
            .leaves(new Leaves("spruce_leaves[persistent=true]").size(9, 13).density(.62).thick(1.8).cap(70));
        if (v == 1) { s.halfDead = .5; s.brokenTop = .95; }
        if (v == 2) s.wind(200, .04);
        return s;
    }

    static Spec storm(int v) {
        boolean oak = v == 1;
        Spec s = new Spec().wood(oak ? "oak" : "spruce").wind(0, .12)
            .trunk(lv().len(40, 46).d(6.5, 2).band(68, 78).curve(3, 2))
            .then(lv().n(11, 13).len(16, 22).d(2.2, 1).from(.62).band(-5, 15).spread(80).curve(6, 4))
            .then(lv().n(3, 3).len(5, 7).from(.6).band(-5, 20).spread(40))
            .roots(lv().n(6, 7).len(9, 14).d(4, 1).band(-40, -12), 2)
            .leaves(new Leaves(oak ? "oak_leaves[persistent=true]" : "spruce_leaves[persistent=true]").size(7, 10).density(.62).thick(1.8).cap(45));
        if (v == 2) { s.dead = 2; s.brokenTop = .9; }
        return s;
    }

    static Spec acacia(int v) {
        Spec s = new Spec().wood("acacia");
        Leaves flat = new Leaves("acacia_leaves[persistent=true]").size(10, 14).density(.6).thick(1.5).cap(80);
        switch (v) {
            case 0 -> s.trunk(lv().len(14, 17).d(6, 3).band(80, 90).curve(5, 5))
                .then(lv().n(4, 5).len(22, 28).d(3, 1.5).from(.25).band(25, 50).spread(40).curve(8, 8).out(.3))
                .then(lv().n(3, 3).len(10, 14).from(.6).band(5, 25).spread(40))
                .then(lv().n(3, 3).len(5, 7).from(.5).band(0, 15).spread(40))
                .roots(lv().n(5, 6).len(8, 12).d(3.5, 1).band(-40, -15), 2).leaves(flat);
            case 1 -> s.trunk(lv().len(27, 31).d(16, 12).band(88, 90).curve(1, 1))
                .then(lv().n(6, 7).len(8, 12).d(4, 1.5).from(.15).band(35, 70).spread(45).curve(10, 10).cont())
                .then(lv().n(2, 3).len(5, 7).from(.6).band(20, 60).spread(40))
                .roots(lv().n(7, 8).len(6, 9).d(6, 2).band(-40, -15), 2)
                .leaves(new Leaves("acacia_leaves[persistent=true]").size(6, 9).density(.55).thick(1.8).cap(55));
            default -> s.trunk(lv().len(9, 11).d(5, 3).band(78, 90).curve(5, 5))
                .then(lv().n(6, 6).len(32, 40).d(3, 1.2).from(.2).band(5, 20).spread(70).curve(6, 8).out(.35))
                .then(lv().n(3, 4).len(9, 12).from(.6).band(0, 20).spread(45))
                .roots(lv().n(5, 6).len(8, 12).d(3.5, 1).band(-40, -15), 2).leaves(flat);
        }
        return s;
    }

    static Spec ironwood(int v) {
        Spec s = new Spec().wood(v == 1 ? "stripped_oak" : "oak")
            .trunk(lv().len(16, 20).d(6, 3).band(70, 90).curve(8, 8))
            .then(lv().n(5, 6).len(18, 24).d(3, 1.2).from(.55).band(10, 45).spread(60).curve(16, 14).out(.15).stop(.15))
            .then(lv().n(3, 3).len(8, 10).from(.6).band(0, 50).spread(50).curve(14, 12).stop(.25))
            .roots(lv().n(5, 6).len(8, 12).d(3.5, 1).band(-40, -12).curve(10, 10), 2)
            .leaves(new Leaves("oak_leaves[persistent=true]").size(7, 10).density(.35).thick(1.6).cap(40));
        if (v == 1) { s.dead = 1; s.brokenTop = .85; }
        if (v == 2) s.halfDead = .5;
        return s;
    }

    static Spec kapok(int v) {
        Spec s = new Spec().wood("jungle")
            .trunk(lv().len(70, 80).d(v == 1 ? 8 : 6, 3).band(87, 90).curve(1.5, 2))
            .then(lv().n(7, 9).len(22, 28).d(3, 1.2).from(.2).band(10, 35).spread(75).curve(7, 8).out(.25))
            .then(lv().n(3, 3).len(8, 12).from(.6).band(5, 40).spread(45))
            .then(lv().n(3, 3).len(4, 6).from(.5).band(5, 45).spread(40))
            .roots(lv().n(6, 7).len(12, 16).d(3, 1).band(-55, -30).pull(3).curve(3, 4), 9)
            .leaves(new Leaves("jungle_leaves[persistent=true]").size(10, 14).density(.62).thick(2).cap(60));
        s.vines = .08; s.cocoa = true;
        if (v == 1) s.propRoots = .025;
        if (v == 2) s.trunks(2, 10, 3).trunk.d(5, 2.5);
        return s;
    }

    static Spec fungus(int v) {
        Spec s = new Spec().wood("mushroom");
        switch (v) {
            case 0 -> s.trunk(lv().len(22, 26).d(6, 4).band(85, 90).curve(2, 2))
                .then(lv().n(4, 5).len(12, 18).d(3, 2).from(.3).band(50, 80).spread(35).curve(5, 6).out(.3))
                .leaves(new Leaves("red_mushroom_block").size(12, 17));
            case 1 -> s.trunk(lv().len(38, 44).d(5, 3).band(85, 90).curve(2, 2))
                .then(lv().n(1, 1).len(1, 1).from(.01).cont())
                .leaves(new Leaves("brown_mushroom_block").size(34, 38));
            default -> s.trunk(lv().len(30, 34).d(5, 3).band(86, 90).curve(2, 2))
                .then(lv().n(5, 6).len(5, 9).d(2, 2).from(.75).band(25, 55).spread(60).curve(4, 4))
                .leaves(new Leaves("red_mushroom_block").size(9, 13));
        }
        s.roots(lv().n(5, 6).len(6, 9).d(3, 1).band(-40, -15), 1.5);
        s.leafDepth = 0;
        return s;
    }
}
