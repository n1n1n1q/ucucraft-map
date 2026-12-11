package sea.trees;

/**
 * Original tree recipes for the Sundered Sea: 14 species, each in three tiers
 * (0 regular, 1 big, 2 huge) and three variants. Every tree is built from a few
 * primitives (trunk, roots, recursive branches, leaf clusters, conifer tiers, columns,
 * mushroom caps) with species-specific proportions. Deterministic for a given seed.
 */
public final class TreeSpecies {
    public enum Species { OAK, BIRCH, SPRUCE, PINE, DARK_OAK, PALE_OAK, CHERRY, JUNGLE, ACACIA, MANGROVE, POPLAR, SWAMP_OAK, WINDSWEPT, MUSHROOM, DRY_OAK, PALM }

    private TreeSpecies() {}

    /** Branch style: wood, leaves, segment length, target pitch, wobble, fork chance, cluster radii, roughness, taper. */
    record Style(String wood, String leaves, double seg, double pull, double jitter, double fork,
                 double rx, double ry, double rough, double taper) {}

    public static TreeVoxels grow(Species s, int tier, int variant, long seed, boolean snowy) {
        TreeVoxels t = new TreeVoxels(seed * 31 + s.ordinal() * 7919L + tier * 131 + variant);
        switch (s) {
            case OAK -> oak(t, tier, variant, false);
            case BIRCH -> birch(t, tier, variant);
            case SPRUCE -> spruce(t, tier, variant);
            case PINE -> pine(t, tier, variant);
            case DARK_OAK -> darkOak(t, tier, variant, false);
            case PALE_OAK -> darkOak(t, tier, variant, true);
            case CHERRY -> cherry(t, tier, variant);
            case JUNGLE -> jungle(t, tier, variant);
            case ACACIA -> acacia(t, tier, variant);
            case MANGROVE -> mangrove(t, tier, variant);
            case POPLAR -> poplar(t, tier, variant);
            case SWAMP_OAK -> swampOak(t, tier, variant);
            case WINDSWEPT -> windswept(t, tier, variant);
            case MUSHROOM -> mushroom(t, tier, variant);
            case DRY_OAK -> oak(t, tier, variant, true);
            case PALM -> palm(t, tier, variant);
        }
        if (snowy) t.snow();
        return t;
    }

    // ---- primitives -------------------------------------------------------------------

    static int ri(TreeVoxels t, int a, int b) { return a + t.rnd.nextInt(b - a + 1); }
    static double rd(TreeVoxels t, double a, double b) { return a + t.rnd.nextDouble() * (b - a); }
    static double[] dir(double yaw, double pitch) {
        return new double[]{Math.cos(pitch) * Math.cos(yaw), Math.sin(pitch), Math.cos(pitch) * Math.sin(yaw)};
    }
    static final double GOLDEN = 2.39996;

    /** Trunk from y0 to h; returns centre points indexed by y (null below y0). */
    static double[][] trunk(TreeVoxels t, double ox, double oz, int y0, int h, double r0, double r1,
                            double lean, double leanYaw, double wobble, String wood) {
        double[][] p = new double[h + 1][];
        double wx = 0, wz = 0;
        for (int y = y0; y <= h; y++) {
            double f = (y - y0) / (double) Math.max(1, h - y0);
            wx = (wx + (t.rnd.nextDouble() - .5) * wobble) * .85;
            wz = (wz + (t.rnd.nextDouble() - .5) * wobble) * .85;
            p[y] = new double[]{ox + lean * f * f * h * Math.cos(leanYaw) + wx, y, oz + lean * f * f * h * Math.sin(leanYaw) + wz};
        }
        for (int y = y0; y < h; y++) {
            double f0 = (y - y0) / (double) Math.max(1, h - y0), f1 = (y + 1 - y0) / (double) Math.max(1, h - y0);
            t.limb(p[y][0], y, p[y][2], p[y + 1][0], y + 1, p[y + 1][2], r0 + (r1 - r0) * f0, r0 + (r1 - r0) * f1, wood);
        }
        return p;
    }

    /** Root arms flaring from the trunk base down into the ground. */
    static void roots(TreeVoxels t, double ox, double oz, int n, double r, double reach, double rise, String wood) {
        double a0 = t.rnd.nextDouble() * 6.283;
        for (int i = 0; i < n; i++) {
            double yaw = a0 + i * 6.283 / n + rd(t, -.25, .25), c = Math.cos(yaw), s = Math.sin(yaw), far = reach * rd(t, .7, 1.15);
            double rr = Math.max(.5, r * .45);
            t.limb(ox + c * r * .4, rise, oz + s * r * .4, ox + c * (r + far * .45), rise * .4, oz + s * (r + far * .45), rr, rr * .8, wood + "#bark");
            t.limb(ox + c * (r + far * .45), rise * .4, oz + s * (r + far * .45), ox + c * (r + far), -1, oz + s * (r + far), rr * .8, .5, wood + "#bark");
        }
    }

    /** A branch that bends toward a target pitch, may fork, and ends in a leaf cluster. */
    static double[] branch(TreeVoxels t, double[] p, double yaw, double pitch, double len, double r, int depth, Style s) {
        double x = p[0], y = p[1], z = p[2], done = 0;
        while (done < len - .01) {
            double step = Math.min(s.seg(), len - done);
            pitch += (s.pull() - pitch) * .3 + (t.rnd.nextDouble() - .5) * s.jitter();
            yaw += (t.rnd.nextDouble() - .5) * s.jitter();
            double[] d = dir(yaw, pitch);
            double nx = x + d[0] * step, ny = y + d[1] * step, nz = z + d[2] * step, nr = Math.max(.5, r * s.taper());
            t.limb(x, y, z, nx, ny, nz, r, nr, s.wood());
            x = nx; y = ny; z = nz; r = nr; done += step;
            if (depth > 0 && done < len * .85 && t.rnd.nextDouble() < s.fork()) {
                double side = t.rnd.nextBoolean() ? 1 : -1;
                branch(t, new double[]{x, y, z}, yaw + side * rd(t, .5, 1.1), pitch + .1, (len - done) * .75 + 1, Math.max(.5, r * .7), depth - 1, s);
            }
        }
        if (s.leaves() != null)
            t.blob(x, y + s.ry() * .25, z, s.rx() * rd(t, .85, 1.15), s.ry() * rd(t, .9, 1.1), s.rx() * rd(t, .85, 1.15), s.leaves(), s.rough());
        return new double[]{x, y, z};
    }

    /** Conical tiers of a conifer around a trunk centreline. */
    static void conifer(TreeVoxels t, double[][] c, int from, int h, double rmax, double shape, int gap,
                        boolean droop, double skip, double shift, String leaves, String wood) {
        for (int y = from; y <= h; y++) {
            double f = (y - from) / (double) Math.max(1, h - from), R = rmax * Math.pow(1 - f, shape) + .6;
            boolean tier = (h - y) % gap == 0;
            if (tier && skip > 0 && t.rnd.nextDouble() < skip && f < .8) tier = false;
            double rr = tier ? R : R * .5, cx = c[y][0] + shift * R, cz = c[y][2];
            disc(t, cx, y, cz, rr, leaves, .3);
            if (tier && droop && R > 2.5) ring(t, cx, y - 1, cz, rr * .72, rr + .3, leaves);
            if (tier && R > 2.2) for (int i = 0; i < 5; i++) {
                double yaw = i * 1.2566 + y, l = R * .55;
                t.limb(c[y][0], y, c[y][2], c[y][0] + Math.cos(yaw) * l, y - (droop ? .4 : 0), c[y][2] + Math.sin(yaw) * l, .5, .5, wood);
            }
        }
        t.put((int) Math.round(c[h][0]), h + 1, (int) Math.round(c[h][2]), leaves);
        t.put((int) Math.round(c[h][0]), h + 2, (int) Math.round(c[h][2]), leaves);
    }

    static void disc(TreeVoxels t, double cx, int y, double cz, double r, String leaves, double rough) {
        int c = (int) Math.ceil(r + 1);
        for (int x = -c; x <= c; x++) for (int z = -c; z <= c; z++) {
            int vx = (int) Math.round(cx) + x, vz = (int) Math.round(cz) + z;
            double d = Math.hypot(vx - cx, vz - cz) / (r + .5);
            if (d <= 1 - rough * t.hash(vx, y, vz, 3)) t.put(vx, y, vz, leaves);
        }
    }
    static void ring(TreeVoxels t, double cx, int y, double cz, double r0, double r1, String leaves) {
        int c = (int) Math.ceil(r1 + 1);
        for (int x = -c; x <= c; x++) for (int z = -c; z <= c; z++) {
            int vx = (int) Math.round(cx) + x, vz = (int) Math.round(cz) + z;
            double d = Math.hypot(vx - cx, vz - cz);
            if (d >= r0 && d <= r1 && t.hash(vx, y, vz, 5) < .75) t.put(vx, y, vz, leaves);
        }
    }

    /** Vines (or another block) on the open sides of a trunk's logs. */
    static void trunkCling(TreeVoxels t, String woodPrefix, double chance, String block, int maxY) {
        if (block.equals("vine")) { t.vines(woodPrefix, chance * .6, 2, Math.max(3, maxY / 2)); return; }
        var spots = new java.util.ArrayList<int[]>();
        for (var e : t.blocks.entrySet()) {
            if (!e.getValue().startsWith(woodPrefix)) continue;
            int x = TreeVoxels.kx(e.getKey()), y = TreeVoxels.ky(e.getKey()), z = TreeVoxels.kz(e.getKey());
            if (y > maxY) continue;
            int[][] n = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int[] d : n) if (!t.filled(x + d[0], y, z + d[1]) && t.hash(x + d[0], y, z + d[1], 17) < chance) spots.add(new int[]{x + d[0], y, z + d[1]});
        }
        for (int[] p : spots) t.put(p[0], p[1], p[2], block);
    }

    // ---- species ----------------------------------------------------------------------

    static void oak(TreeVoxels t, int tier, int v, boolean dry) {
        String W = "oak", L = "oak_leaves";
        double rough = dry ? .55 : .32;
        if (tier == 0) {
            int h = ri(t, 5, 7);
            double[][] c = trunk(t, 0, 0, 0, h, .5, .5, v == 1 ? 0 : .1, rd(t, 0, 6.28), .3, W);
            Style st = new Style(W, L, 1.5, .45, .5, 0, 2.2, 1.7, rough, .9);
            if (v == 2) {
                double a = rd(t, 0, 6.28);
                for (int i = 0; i < 2; i++) branch(t, c[h / 2 + 1], a + i * 3.14, .9, h * .65, .5, 0, new Style(W, L, 1.5, .7, .3, 0, 2.6, 2.0, rough, .9));
            } else if (v == 1) {
                t.blob(c[h][0], h - .5, c[h][2], 3.0, 2.6, 3.0, L, rough);
            } else {
                int n = ri(t, 3, 4);
                for (int i = 0; i < n; i++) branch(t, c[(int) (h * .55 + rd(t, 0, h * .35))], i * GOLDEN + rd(t, 0, .5), .55, rd(t, 2, 3.5), .5, 0, st);
                t.blob(c[h][0], h + .5, c[h][2], 2.6, 2.0, 2.6, L, rough);
            }
            t.litter(4, "leaf_litter", dry ? .1 : .3);
        } else if (tier == 1) {
            int h = ri(t, 10, 13);
            double[][] c = trunk(t, 0, 0, 0, h, 1.0, .55, .08, rd(t, 0, 6.28), .4, W);
            roots(t, 0, 0, 4, 1.0, 2.5, 1.5, W);
            double pitch = v == 1 ? .2 : v == 2 ? .7 : .4, extra = v == 1 ? 2 : v == 2 ? -1 : 0;
            Style st = new Style(W, L, 2.0, pitch, .45, .35, 3.0, 2.2, rough, .86);
            int n = ri(t, 5, 7);
            for (int i = 0; i < n; i++)
                branch(t, c[(int) (h * (.45 + .45 * i / n))], i * GOLDEN + rd(t, 0, .5), pitch + rd(t, 0, .2), rd(t, 5, 8) + extra, .75, 1, st);
            t.blob(c[h][0], h + 1, c[h][2], 3.5, 2.6, 3.5, L, rough);
            if (v == 2) beeNest(t);
            t.litter(7, "leaf_litter", dry ? .1 : .35);
        } else {
            int h = ri(t, 19, 23) + (v == 2 ? 4 : 0);
            double[][] c = trunk(t, 0, 0, 0, h, 2.4, 1.1, .05, rd(t, 0, 6.28), .4, W);
            roots(t, 0, 0, 7, 2.4, 5.5, 3.5, W);
            double pitch = v == 1 ? .18 : v == 2 ? .7 : .42, extra = v == 1 ? 4 : v == 2 ? -3 : 0;
            Style st = new Style(W, L, 3.0, pitch, .4, .45, 4.0, 2.8, rough, .88);
            int n = ri(t, 7, 9);
            for (int i = 0; i < n; i++)
                branch(t, c[(int) (h * (.4 + .5 * i / n))], i * GOLDEN + rd(t, 0, .4), pitch + rd(t, 0, .2), rd(t, 12, 17) + extra, 1.4, 2, st);
            t.blob(c[h][0], h + 1.5, c[h][2], 4.5, 3, 4.5, L, rough);
            t.curtain(L, .04, 1, 4, "vine", null);
            t.litter(14, "leaf_litter", dry ? .15 : .45);
        }
    }

    static void beeNest(TreeVoxels t) {
        for (var e : t.blocks.entrySet()) {
            if (!e.getValue().startsWith("oak_leaves")) continue;
            int x = TreeVoxels.kx(e.getKey()), y = TreeVoxels.ky(e.getKey()), z = TreeVoxels.kz(e.getKey());
            if (y > 4 && !t.filled(x, y - 1, z) && Math.abs(x) + Math.abs(z) <= 3) { t.put(x, y - 1, z, "bee_nest[facing=south]"); return; }
        }
    }

    static void birch(TreeVoxels t, int tier, int v) {
        String W = "birch", L = "birch_leaves";
        if (tier == 0) {
            int h = ri(t, 7, 10) + (v == 1 ? 2 : 0);
            double[][] c = trunk(t, 0, 0, 0, h, .5, .5, v == 2 ? .2 : .05, rd(t, 0, 6.28), .2, W);
            for (double y = h * .45; y <= h; y += 1.5) {
                double[] p = c[(int) y];
                double r = v == 1 ? 1.4 : 1.8;
                t.blob(p[0] + rd(t, -.6, .6), y, p[2] + rd(t, -.6, .6), r, 1.4, r, L, .4);
            }
            t.blob(c[h][0], h + 1, c[h][2], 1.4, 1.6, 1.4, L, .3);
            t.litter(3, "leaf_litter", .15);
        } else if (tier == 1) {
            int trunks = v == 2 ? 3 : 1;
            for (int k = 0; k < trunks; k++) {
                double a = k * 2.094 + rd(t, 0, .5), ox = trunks > 1 ? Math.cos(a) * 1.2 : 0, oz = trunks > 1 ? Math.sin(a) * 1.2 : 0;
                int h = trunks > 1 ? ri(t, 13, 17) : ri(t, 15, 19);
                double[][] c = trunk(t, ox, oz, 0, h, .5, .5, trunks > 1 ? .12 : v == 1 ? .1 : .05, trunks > 1 ? a : rd(t, 0, 6.28), .25, W);
                Style st = new Style(W, L, 1.5, .7, .4, 0, 1.9, 1.6, .4, .9);
                for (int y = (int) (h * .4); y < h; y += 2)
                    branch(t, c[y], y * GOLDEN + k, .6, rd(t, 1.5, 3), .5, 0, st);
                t.blob(c[h][0], h + 1, c[h][2], 1.8, 2.2, 1.8, L, .35);
            }
            t.litter(5, "leaf_litter", .2);
        } else {
            int h = ri(t, 28, 33);
            double[][] c = trunk(t, 0, 0, 0, h, 1.0, .5, .05, rd(t, 0, 6.28), .25, W);
            roots(t, 0, 0, 4, 1.0, 2.0, 1.2, W);
            if (v == 2) {
                int f = (int) (h * .4);
                for (int k = 0; k < 2; k++) {
                    double[] p = branch(t, c[f], k * 3.14 + rd(t, 0, .3), 1.25, h * .6, .7, 0, new Style(W, null, 2, 1.3, .1, 0, 0, 0, 0, .95));
                    weepingCrown(t, new double[][]{p}, (int) p[1], W, L, 7);
                }
            } else {
                double pull = v == 1 ? .4 : -.5;
                Style st = new Style(W, L, 1.5, pull, .35, .25, 2.0, 1.6, .35, .9);
                int n = ri(t, 13, 16);
                for (int i = 0; i < n; i++) {
                    int y = (int) (h * (.35 + .62 * i / n));
                    branch(t, c[y], i * GOLDEN, .5, rd(t, 5, 8) * (1 - .4 * i / n), .5, 1, st);
                }
                t.blob(c[h][0], h + 1, c[h][2], 2, 2.5, 2, L, .3);
                if (v == 0) t.curtain(L, .25, 2, 5, L, null);
            }
            t.litter(9, "leaf_litter", .3);
        }
    }

    static void weepingCrown(TreeVoxels t, double[][] tops, int y, String W, String L, int n) {
        for (double[] p : tops) for (int i = 0; i < n; i++)
            branch(t, p, i * GOLDEN, .5, rd(t, 4, 6), .5, 0, new Style(W, L, 1.5, -.5, .3, 0, 2, 1.5, .35, .9));
        t.curtain(L, .25, 2, 5, L, null);
    }

    static void spruce(TreeVoxels t, int tier, int v) {
        String W = "spruce", L = "spruce_leaves";
        double narrow = v == 1 ? .68 : 1, skip = v == 2 ? .3 : 0;
        if (tier == 0) {
            int h = ri(t, 8, 11);
            double[][] c = trunk(t, 0, 0, 0, h, .5, .5, v == 2 ? .06 : 0, rd(t, 0, 6.28), .1, W);
            conifer(t, c, 2, h, 3.2 * narrow, .9, 2, false, skip, 0, L, W);
        } else if (tier == 1) {
            int h = ri(t, 19, 24);
            double[][] c = trunk(t, 0, 0, 0, h, 1.0, .5, 0, 0, .15, W);
            roots(t, 0, 0, 4, 1.0, 1.8, 1.2, W);
            conifer(t, c, 4, h, 5.5 * narrow, 1.0, 3, true, skip, 0, L, W);
        } else {
            int h = ri(t, 42, 50);
            double[][] c = trunk(t, 0, 0, 0, h, 2.6, .8, 0, 0, .2, W);
            roots(t, 0, 0, 8, 2.6, 4.0, 4, W);
            int from = (int) (h * .3);
            for (int y = 6; y < from; y += 3)
                branch(t, c[y], y * GOLDEN, -.1, rd(t, 2, 4), .5, 0, new Style(W, null, 1.5, -.15, .2, 0, 0, 0, 0, .9));
            conifer(t, c, from, h, 8.5 * narrow, 1.05, 3, true, skip, 0, L, W);
        }
    }

    static void pine(TreeVoxels t, int tier, int v) {
        String W = "spruce", L = "spruce_leaves";
        double lean = v == 2 ? .14 : .04, flat = v == 1 ? .1 : .3, longer = v == 1 ? 1.4 : 1;
        if (tier == 0) {
            int h = ri(t, 11, 14);
            double[][] c = trunk(t, 0, 0, 0, h, .5, .5, lean, rd(t, 0, 6.28), .2, W);
            Style st = new Style(W, L, 1.5, flat, .3, 0, 2.0, 1.1, .35, .9);
            for (int i = 0; i < 4; i++) branch(t, c[(int) (h * (.65 + .3 * i / 4))], i * GOLDEN, .35, rd(t, 1.5, 2.5) * longer, .5, 0, st);
            t.blob(c[h][0], h + .5, c[h][2], 2, 1.3, 2, L, .3);
        } else if (tier == 1) {
            int h = ri(t, 22, 27);
            double[][] c = trunk(t, 0, 0, 0, h, 1.0, .5, lean, rd(t, 0, 6.28), .25, W);
            roots(t, 0, 0, 4, 1.0, 1.8, 1, W);
            Style st = new Style(W, L, 2, flat, .35, .3, 2.8, 1.3, .32, .88);
            int n = ri(t, 6, 8);
            for (int i = 0; i < n; i++) branch(t, c[(int) (h * (.62 + .34 * i / n))], i * GOLDEN, .3, rd(t, 3, 6) * longer, .6, 1, st);
            t.blob(c[h][0], h + 1, c[h][2], 2.6, 1.6, 2.6, L, .3);
        } else {
            int h = ri(t, 38, 45);
            double[][] c = trunk(t, 0, 0, 0, h, 1.8, .7, lean, rd(t, 0, 6.28), .3, W);
            roots(t, 0, 0, 5, 1.8, 2.5, 2, W);
            for (int y = 8; y < h * .6; y += 4)
                branch(t, c[y], y * GOLDEN, -.05, rd(t, 1.5, 3), .5, 0, new Style(W, null, 1.5, -.1, .2, 0, 0, 0, 0, .9));
            Style st = new Style(W, L, 2.5, flat, .35, .45, 3.5, 1.6, .3, .88);
            int n = ri(t, 8, 10);
            for (int i = 0; i < n; i++) branch(t, c[(int) (h * (.68 + .3 * i / n))], i * GOLDEN, .25, rd(t, 6, 10) * longer, 1.0, 1, st);
            t.blob(c[h][0], h + 1, c[h][2], 3.2, 2, 3.2, L, .3);
        }
    }

    static void darkOak(TreeVoxels t, int tier, int v, boolean pale) {
        String W = pale ? "pale_oak" : "dark_oak", L = pale ? "pale_oak_leaves" : "dark_oak_leaves";
        double jitter = pale ? .9 : .35, shrink = pale ? .75 : 1, rough = pale ? .5 : .3;
        double pitch = v == 1 ? .45 : .18;
        if (tier == 0) {
            int h = ri(t, 6, 8);
            double[][] c = trunk(t, .5, .5, 0, h, .75, .75, v == 2 ? .1 : 0, rd(t, 0, 6.28), .2, W);
            Style st = new Style(W, L, 1.5, pitch, jitter, 0, 3 * shrink, 1.6, rough, .9);
            for (int i = 0; i < 4; i++) branch(t, c[h - 1 - i % 2], i * 1.57 + rd(t, 0, .4), pitch, rd(t, 2, 3), .5, 0, st);
            t.blob(c[h][0], h + .5, c[h][2], 4.2 * shrink, 1.8, 4.2 * shrink, L, rough);
        } else if (tier == 1) {
            int h = ri(t, 10, 12);
            double[][] c = trunk(t, .5, .5, 0, h, 1.5, 1.0, v == 2 ? .1 : 0, rd(t, 0, 6.28), .3, W);
            roots(t, .5, .5, 5, 1.5, 3, 2, W);
            Style st = new Style(W, L, 2, pitch * .8, jitter, .3, 4 * shrink, 1.8, rough, .86);
            int n = 5;
            for (int i = 0; i < n; i++) branch(t, c[(int) (h * (.55 + .4 * i / n))], i * GOLDEN, pitch, rd(t, 6, 8), .9, 1, st);
            t.blob(c[h][0], h + 1, c[h][2], 5 * shrink, 2, 5 * shrink, L, rough);
        } else {
            int h = ri(t, 15, 18);
            double[][] c = trunk(t, .5, .5, 0, h, 3.0, 1.7, v == 2 ? .12 : 0, rd(t, 0, 6.28), .35, W);
            roots(t, .5, .5, 9, 3.0, 7, 5, W);
            Style st = new Style(W, L, 3, pitch * .6, jitter, .45, 5 * shrink, 2.2, rough, .87);
            int n = 7;
            for (int i = 0; i < n; i++) branch(t, c[(int) (h * (.45 + .5 * i / n))], i * GOLDEN, pitch, rd(t, 12, 15), 1.5, 2, st);
            t.blob(c[h][0], h + 1, c[h][2], 6 * shrink, 2.5, 6 * shrink, L, rough);
            if (pale) {
                // A hollow heart, open on the south side.
                for (int y = 0; y <= 8; y++) for (int x = -2; x <= 3; x++) for (int z = -2; z <= 3; z++) {
                    double d = Math.hypot(x - .5, z - .5);
                    if (d < 1.7 || (y <= 4 && z > 1 && Math.abs(x - .5) < 1.3)) t.putAir(x, y, z);
                }
            } else t.curtain(L, .05, 2, 6, "vine", null);
        }
        if (pale) {
            t.curtain(L, .14, 2, 6, "pale_hanging_moss", "pale_hanging_moss[tip=true]");
            t.litter(tier == 2 ? 16 : 6 + tier * 3, "pale_moss_carpet", .55);
        }
    }

    static void cherry(TreeVoxels t, int tier, int v) {
        String W = "cherry", L = "cherry_leaves";
        double pull = v == 1 ? .2 : v == 2 ? -.1 : -.3;
        int h = tier == 0 ? ri(t, 4, 5) : tier == 1 ? ri(t, 6, 7) : ri(t, 8, 10);
        double r0 = tier == 0 ? .5 : tier == 1 ? 1.0 : 1.7, r1 = tier == 0 ? .5 : tier == 1 ? .6 : 1.0;
        double[][] c = trunk(t, 0, 0, 0, h, r0, r1, v == 2 ? .25 : .05, rd(t, 0, 6.28), .3, W);
        if (tier == 2) roots(t, 0, 0, 5, 1.7, 3, 2, W);
        int n = tier == 0 ? ri(t, 2, 3) : tier == 1 ? 4 : 7;
        double len = tier == 0 ? 4.5 : tier == 1 ? 8 : 14, rx = tier == 0 ? 2.8 : tier == 1 ? 3.6 : 4.6, ry = tier == 0 ? 1.8 : tier == 1 ? 2.2 : 2.6;
        Style st = new Style(W, L, tier == 0 ? 1.5 : 2.2, pull, .35, tier == 0 ? 0 : .35, rx, ry, .3, .85);
        double a0 = rd(t, 0, 6.28);
        for (int i = 0; i < n; i++)
            branch(t, c[h - (tier == 2 ? i % 3 : 0)], a0 + i * 6.283 / n + rd(t, -.3, .3), .85, len * rd(t, .85, 1.15), tier == 2 ? 1.0 : .6, tier == 2 ? 2 : 1, st);
        t.curtain(L, tier == 2 ? .4 : .3, 1, tier == 2 ? 6 : 3, L, null);
        t.litter(tier == 0 ? 5 : tier == 1 ? 9 : 17, "pink_petals", .45);
    }

    static void jungle(TreeVoxels t, int tier, int v) {
        String W = "jungle", L = "jungle_leaves";
        if (tier == 0) {
            int h = ri(t, 8, 11);
            double[][] c = trunk(t, 0, 0, 0, h, .5, .5, .05, rd(t, 0, 6.28), .2, W);
            Style st = new Style(W, L, 1.5, .3, .3, 0, 2.2, 1.6, .3, .9);
            for (int i = 0; i < 2; i++) branch(t, c[h - 2 - i], i * 3.1, .3, 2.5, .5, 0, st);
            t.blob(c[h][0], h + .5, c[h][2], 2.8, 1.8, 2.8, L, .3);
            trunkCling(t, "jungle_log", .12, "vine", h);
            t.put(1, 3, 0, "cocoa[age=2,facing=west]");
        } else {
            boolean huge = tier == 2;
            int h = huge ? ri(t, 40, 46) : ri(t, 20, 25);
            double r0 = huge ? 2.6 : .75, r1 = huge ? 1.1 : .75, ox = huge ? 0 : .5;
            double[][] c = trunk(t, ox, ox, 0, h, r0, r1, .04, rd(t, 0, 6.28), .25, W);
            int fins = huge ? 7 : 4;
            double a0 = rd(t, 0, 6.28);
            for (int i = 0; i < fins; i++) {
                double a = a0 + i * 6.283 / fins, cs = Math.cos(a), sn = Math.sin(a);
                int layers = huge ? 5 : 3;
                for (int k = 0; k < layers; k++) {
                    double top = (huge ? 2.5 : 1.5) * (k + 1), reach = (huge ? 8 : 4.5) - k * (huge ? 1.1 : .9);
                    t.limb(ox + cs * r0 * .8, top, ox + sn * r0 * .8, ox + cs * reach, -.5, ox + sn * reach, .5, .5, W + "#bark");
                }
            }
            if (v == 2) for (int i = 0; i < 6; i++) {   // aerial roots dropping from the lower crown
                double a = i * GOLDEN, rr = huge ? rd(t, 5, 9) : rd(t, 3, 5);
                int top = (int) (h * .75);
                t.limb(ox + Math.cos(a) * rr, top, ox + Math.sin(a) * rr, ox + Math.cos(a) * rr * 1.1, -1, ox + Math.sin(a) * rr * 1.1, .5, .5, W + "#bark");
                t.limb(c[top][0], top, c[top][2], ox + Math.cos(a) * rr, top, ox + Math.sin(a) * rr, .5, .5, W);
            }
            int n = huge ? 6 : ri(t, 4, 5);
            Style st = new Style(W, L, huge ? 3 : 2, .2, .35, .4, huge ? 4.6 : 3.2, huge ? 2.2 : 2, .3, .87);
            int base = (int) (h * (v == 1 ? .6 : .75));
            for (int i = 0; i < n; i++)
                branch(t, c[base + (h - base) * i / n], i * GOLDEN, .35, huge ? rd(t, 9, 13) : rd(t, 4, 6), huge ? 1.1 : .5, 1, st);
            t.blob(c[h][0], h + 1, c[h][2], huge ? 5 : 3.5, huge ? 2.4 : 2.2, huge ? 5 : 3.5, L, .3);
            t.curtain(L, huge ? .07 : .06, 2, huge ? 12 : 7, "vine", null);
            trunkCling(t, "jungle_log", .18, "vine", h);
            for (int i = 0; i < (huge ? 5 : 2); i++) {
                int y = ri(t, 3, Math.min(12, h / 2));
                double a = rd(t, 0, 6.28);
                cocoa(t, (int) Math.round(c[y][0] + Math.cos(a) * (r0 + 1)), y, (int) Math.round(c[y][2] + Math.sin(a) * (r0 + 1)));
            }
        }
    }

    /** A cocoa pod beside a jungle log, facing it; nothing if no log touches the spot. */
    static void cocoa(TreeVoxels t, int x, int y, int z) {
        if (t.filled(x, y, z)) return;
        String[] face = {"east", "west", "south", "north"};
        for (int i = 0; i < 4; i++) {
            String b = t.get(x + TreeVoxels.SIDES[i][0], y, z + TreeVoxels.SIDES[i][1]);
            if (b != null && (b.startsWith("jungle_log") || b.startsWith("jungle_wood"))) { t.put(x, y, z, "cocoa[age=2,facing=" + face[i] + "]"); return; }
        }
    }

    static void acacia(TreeVoxels t, int tier, int v) {
        String W = "acacia", L = "acacia_leaves";
        if (tier == 2 && v == 2) {          // baobab-like bottle tree
            int h = 13;
            double[][] c = trunk(t, 0, 0, 0, h, 3.4, 2.6, 0, 0, .1, W);
            t.limb(0, 4, 0, 0, 8, 0, 3.8, 3.4, W);   // the bulge
            Style st = new Style(W, L, 1.5, .5, .4, .4, 2.6, 1.0, .3, .85);
            for (int i = 0; i < 7; i++) branch(t, c[h], i * GOLDEN, .75, rd(t, 4, 6), .9, 1, st);
            return;
        }
        int h = tier == 0 ? ri(t, 3, 4) : tier == 1 ? ri(t, 4, 5) : ri(t, 7, 8);
        double r0 = tier == 0 ? .5 : tier == 1 ? 1.0 : 1.8, r1 = tier == 0 ? .5 : tier == 1 ? .6 : 1.1;
        double[][] c = trunk(t, 0, 0, 0, h, r0, r1, .12, rd(t, 0, 6.28), .3, W);
        if (tier == 2) roots(t, 0, 0, 5, 1.8, 3, 1.5, W);
        int n = tier == 0 ? ri(t, 2, 3) : tier == 1 ? ri(t, 3, 4) : 6;
        double len = tier == 0 ? 3.5 : tier == 1 ? 7 : 14, pad = tier == 0 ? 2.6 : tier == 1 ? 3.8 : 5;
        Style st = new Style(W, L, tier == 0 ? 1.5 : 2.5, v == 1 ? .25 : .12, .35, tier == 0 ? 0 : .4, pad, .9, .3, .86);
        double a0 = rd(t, 0, 6.28);
        for (int i = 0; i < n; i++) {
            double[] tip = branch(t, c[h], a0 + i * 6.283 / n + rd(t, -.3, .3), .6, len * rd(t, .8, 1.2), tier == 2 ? 1.0 : .5, tier == 0 ? 0 : tier == 1 ? 1 : 2, st);
            if (v == 1 || tier == 0) t.blob(tip[0], tip[1] + 1.5, tip[2], pad * .6, .7, pad * .6, L, .3);
        }
    }

    /**
     * A palm: a slim trunk arching away from the wind, a tuft of drooping fronds and a few
     * coconuts (cocoa pods) under the crown. Variant 1 leans harder, variant 2 is a pair.
     */
    static void palm(TreeVoxels t, int tier, int v) {
        String W = "jungle", L = "jungle_leaves";
        double yaw = rd(t, 0, 6.283);
        palmStem(t, 0, 0, tier, v == 1 ? 1.6 : 1, yaw, W, L);
        if (v == 2) palmStem(t, Math.cos(yaw + 2.4) * 1, Math.sin(yaw + 2.4) * 1, Math.max(0, tier - 1), .7, yaw + 2.4, W, L);
    }

    static void palmStem(TreeVoxels t, double ox, double oz, int tier, double bend, double yaw, String W, String L) {
        int h = tier == 0 ? ri(t, 7, 9) : tier == 1 ? ri(t, 10, 13) : ri(t, 15, 18);
        double lean = bend * (tier == 0 ? 2.2 : tier == 1 ? 3.5 : 5) * rd(t, .6, 1.1);
        double r0 = tier == 2 ? .9 : .5;
        double px = ox, pz = oz, py = 0;
        for (int i = 1; i <= h; i++) {
            double f = i / (double) h, d = lean * f * f;
            double nx = ox + Math.cos(yaw) * d, nz = oz + Math.sin(yaw) * d;
            t.limb(px, py, pz, nx, i, nz, i < 4 ? r0 : .5, .5, W);
            // keep the single-block trunk connected where it steps sideways
            t.put((int) Math.floor(nx + .5), i - 1, (int) Math.floor(nz + .5), TreeVoxels.log(W, "y"));
            px = nx; py = i; pz = nz;
        }
        double cx = px, cy = h + .5, cz = pz;
        t.blob(cx, cy, cz, 1.1, .7, 1.1, L, 0);
        int fronds = tier == 0 ? ri(t, 6, 7) : ri(t, 7, 9);
        double reach = tier == 0 ? 4.5 : tier == 1 ? 5.5 : 7;
        double a0 = rd(t, 0, 6.283);
        for (int k = 0; k < fronds; k++) {
            double a = a0 + k * 6.283 / fronds + rd(t, -.25, .25);
            double len = reach * rd(t, .85, 1.2), lift = rd(t, .5, 1.0);
            double ca = Math.cos(a), sa = Math.sin(a);
            int lastX = Integer.MIN_VALUE, lastY = 0, lastZ = 0;
            for (double s = 0; s <= len; s += .35) {
                double u = s / len;
                double fx = cx + ca * s, fz = cz + sa * s, fy = cy + lift * 1.8 * u - 3.2 * u * u * (len / 5);
                int bx = (int) Math.floor(fx + .5), by = (int) Math.floor(fy + .5), bz = (int) Math.floor(fz + .5);
                if (lastX != Integer.MIN_VALUE && by < lastY && bx != lastX && bz != lastZ) t.put(bx, lastY, bz, L);   // no diagonal gaps
                t.put(bx, by, bz, L);
                // the leaflets: a little width along the middle of the frond
                if (u > .25 && u < .75) {
                    double h1 = t.hash(bx, by, bz, 71), h2 = t.hash(bx, by, bz, 72);
                    if (h1 < .35) t.put((int) Math.floor(fx - sa * .9 + .5), by, (int) Math.floor(fz + ca * .9 + .5), L);
                    if (h2 < .35) t.put((int) Math.floor(fx + sa * .9 + .5), by, (int) Math.floor(fz - ca * .9 + .5), L);
                }
                if (u > .85 && t.hash(bx, by, bz, 73) < .5) t.put(bx, by - 1, bz, L);
                lastX = bx; lastY = by; lastZ = bz;
            }
        }
        // Coconuts under the crown, facing the top log.
        int top = (int) Math.floor(cy - .5), tx = (int) Math.floor(cx + .5), tz = (int) Math.floor(cz + .5);
        for (int k = 0; k < 4; k++) if (t.rnd.nextDouble() < .5) {
            int[] d = {k == 0 ? 1 : k == 1 ? -1 : 0, k == 2 ? 1 : k == 3 ? -1 : 0};
            int x = tx + d[0], z = tz + d[1], y = top - 1;
            if (!t.filled(x, y, z) && t.filled(tx, y, tz)) cocoa(t, x, y, z);
        }
    }

    static void mangrove(TreeVoxels t, int tier, int v) {
        String W = "mangrove", L = "mangrove_leaves";
        int base = tier == 0 ? 2 : tier == 1 ? 4 : 7, h = tier == 0 ? ri(t, 8, 10) : tier == 1 ? ri(t, 14, 16) : ri(t, 24, 28);
        double r0 = tier == 0 ? .5 : tier == 1 ? 1.0 : 1.6;
        double[][] c = trunk(t, 0, 0, base, h, r0, tier == 0 ? .5 : .7, v == 2 ? .1 : .03, rd(t, 0, 6.28), .25, W);
        int n = tier == 0 ? 5 : tier == 1 ? 8 : 14;
        double ring = tier == 0 ? 3 : tier == 1 ? 5.5 : 9.5;
        for (int i = 0; i < n; i++) {
            double a = i * 6.283 / n + rd(t, -.2, .2), rr = ring * rd(t, .75, 1.1), y0 = base + rd(t, -.5, 1.5);
            double mx = Math.cos(a) * rr * .5, mz = Math.sin(a) * rr * .5;
            t.limb(Math.cos(a) * r0, y0, Math.sin(a) * r0, mx, y0 + .6, mz, .5, .5, "mangrove_roots");
            t.limb(mx, y0 + .6, mz, Math.cos(a) * rr, -1, Math.sin(a) * rr, .5, .5, "mangrove_roots");
        }
        Style st = new Style(W, L, 2, .35, .4, .35, tier == 0 ? 2.4 : tier == 1 ? 3.4 : 4.4, tier == 0 ? 2 : tier == 1 ? 2.4 : 2.8, .3, .87);
        int nb = tier == 0 ? 2 : tier == 1 ? 4 : 6;
        for (int i = 0; i < nb; i++)
            branch(t, c[(int) (base + (h - base) * (.6 + .35 * i / nb))], i * GOLDEN, .4, tier == 0 ? 2.5 : tier == 1 ? 5 : rd(t, 9, 12), tier == 2 ? .9 : .5, tier == 2 ? 1 : 0, st);
        t.blob(c[h][0], h + 1, c[h][2], st.rx() + .6, st.ry(), st.rx() + .6, L, .3);
        t.curtain(L, .06, 1, 1, "mangrove_propagule[hanging=true]", null);
        if (tier > 0) t.curtain(L, .06, 2, 6, "vine", null);
    }

    static void poplar(TreeVoxels t, int tier, int v) {
        String W = "poplar", L = new String[]{"orange_poplar_leaves", "red_poplar_leaves", "yellow_poplar_leaves"}[v];
        double wide = new double[]{.9, 1.0, 1.15}[v];
        int h = tier == 0 ? ri(t, 9, 11) : tier == 1 ? ri(t, 18, 21) : ri(t, 30, 35);
        double[][] c = trunk(t, 0, 0, 0, h, tier == 0 ? .5 : tier == 1 ? 1.0 : 1.6, tier == 0 ? .5 : .5, .03, rd(t, 0, 6.28), .15, W);
        if (tier == 2) roots(t, 0, 0, 4, 1.6, 2.5, 1.5, W);
        int from = tier == 0 ? 2 : tier == 1 ? 3 : 4, top = h + 1 + tier;
        double rmax = (tier == 0 ? 1.7 : tier == 1 ? 2.9 : 4.4) * wide;
        for (int y = from; y <= top; y++) {
            double f = (y - from) / (double) (top - from);
            double R = rmax * (f < .3 ? Math.sqrt(f / .3) * .85 + .15 : 1 - Math.pow((f - .3) / .7, 1.6) * .85);
            double[] p = c[Math.min(y, h)];
            disc(t, p[0], y, p[2], R, L, .3);
        }
        int lumps = tier == 0 ? 0 : tier == 1 ? 6 : 14;
        for (int i = 0; i < lumps; i++) {
            int y = ri(t, from + 2, top - 2);
            double a = rd(t, 0, 6.28), r = rmax * .8;
            t.blob(c[Math.min(y, h)][0] + Math.cos(a) * r, y, c[Math.min(y, h)][2] + Math.sin(a) * r, tier == 1 ? 1.5 : 2.2, 1.8, tier == 1 ? 1.5 : 2.2, L, .35);
        }
        t.litter(tier == 0 ? 3 : tier == 1 ? 6 : 9, "leaf_litter", .4);
    }

    static void swampOak(TreeVoxels t, int tier, int v) {
        String W = "oak", L = "oak_leaves";
        if (tier == 0) {
            int h = ri(t, 5, 7);
            double[][] c = trunk(t, 0, 0, 0, h, .5, .5, .08, rd(t, 0, 6.28), .3, W);
            Style st = new Style(W, L, 1.5, .1, .4, 0, 2.4, 1.2, .3, .9);
            for (int i = 0; i < 4; i++) branch(t, c[h - 1], i * 1.57 + rd(t, 0, .5), .15, rd(t, 2, 3), .5, 0, st);
            t.blob(c[h][0], h + .3, c[h][2], 3.5, 1.3, 3.5, L, .3);
            t.curtain(L, .25, 1, 4, "vine", null);
        } else {
            boolean huge = tier == 2;
            int h = huge ? ri(t, 16, 18) : ri(t, 9, 11);
            double[][] c = trunk(t, 0, 0, 0, h, huge ? 2.3 : 1.0, huge ? 1.2 : .6, .06, rd(t, 0, 6.28), .35, W);
            roots(t, 0, 0, huge ? 8 : 4, huge ? 2.3 : 1, huge ? 4 : 2, huge ? 2.5 : 1, W);
            if (huge) for (int i = 0; i < 10; i++) {   // cypress-like knees around the base
                double a = i * GOLDEN, r = rd(t, 4, 8);
                int x = (int) Math.round(Math.cos(a) * r), z = (int) Math.round(Math.sin(a) * r), kh = ri(t, 0, 1);
                for (int y = 0; y <= kh; y++) t.put(x, y, z, "oak_log[axis=y]");
            }
            double pitch = v == 1 ? .3 : .12;
            Style st = new Style(W, L, huge ? 3 : 2, pitch * .5, .4, .4, huge ? 4.4 : 3.4, huge ? 1.7 : 1.4, .3, .87);
            int n = huge ? 7 : 5;
            for (int i = 0; i < n; i++)
                branch(t, c[(int) (h * (.5 + .45 * i / n))], i * GOLDEN, pitch, huge ? rd(t, 10, 13) : rd(t, 5, 7), huge ? 1.2 : .6, huge ? 2 : 1, st);
            t.blob(c[h][0], h + 1, c[h][2], huge ? 5 : 4, huge ? 2 : 1.6, huge ? 5 : 4, L, .3);
            t.curtain(L, v == 2 ? .45 : .3, 2, huge ? 12 : 6, "vine", null);
        }
    }

    static void windswept(TreeVoxels t, int tier, int v) {
        boolean oakish = v == 1;
        String W = oakish ? "oak" : "spruce", L = oakish ? "oak_leaves" : "spruce_leaves";
        int h = tier == 0 ? ri(t, 6, 8) : tier == 1 ? ri(t, 13, 16) : ri(t, 22, 26);
        double r0 = tier == 0 ? .5 : tier == 1 ? 1.0 : 1.8;
        double[][] c = trunk(t, 0, 0, 0, h, r0, tier == 0 ? .5 : .6, tier == 0 ? .3 : .2, 0, .5, W);
        if (tier > 0) roots(t, 0, 0, 4, r0, tier == 2 ? 3 : 1.8, 1.5, W);
        int n = tier == 0 ? 4 : tier == 1 ? 7 : 10;
        double len = tier == 0 ? 3 : tier == 1 ? 6 : 10;
        Style st = new Style(W, L, 1.8, .02, .3, tier == 0 ? 0 : .35, tier == 0 ? 2.2 : tier == 1 ? 2.8 : 3.6, tier == 0 ? 1.1 : 1.3, .3, .87);
        for (int i = 0; i < n; i++) {
            int y = (int) (h * (.35 + .62 * i / n));
            branch(t, c[y], rd(t, -.7, .7), .05, len * (1 - .35 * i / n) * rd(t, .8, 1.2), tier == 2 ? .8 : .5, tier == 0 ? 0 : 1, st);
        }
        for (int i = 0; i < n / 2; i++) {   // stunted stubs on the windward side
            int y = (int) (h * (.3 + .6 * i / Math.max(1, n / 2)));
            branch(t, c[y], 3.14 + rd(t, -.5, .5), 0, len * .25, .5, 0, new Style(W, null, 1.2, -.05, .2, 0, 0, 0, 0, .9));
        }
        if (v == 2) for (int y = h + 1; y <= h + 3; y++) t.put((int) Math.round(c[h][0]), y, (int) Math.round(c[h][2]), W + "_log[axis=y]");
        else t.blob(c[h][0] + 1, h + .5, c[h][2], 2.4, 1.2, 1.8, L, .3);
    }

    static void mushroom(TreeVoxels t, int tier, int v) {
        boolean brown = v == 1;
        if (tier == 2 && v == 2) {          // twin giants
            for (int k = 0; k < 2; k++) {
                double a = k * 3.14 + .6;
                int h = k == 0 ? 18 : 24;
                double[][] c = trunk(t, Math.cos(a) * 2, Math.sin(a) * 2, 0, h, 1.4, 1.1, .18, a, .2, "mushroom");
                cap(t, c[h][0], h, c[h][2], k == 0 ? 7 : 8, k == 1);
            }
            return;
        }
        int h = tier == 0 ? 5 : tier == 1 ? 11 : 22;
        double r = tier == 0 ? (brown ? 3 : 2.5) : tier == 1 ? (brown ? 6.5 : 5) : (brown ? 12 : 9.5);
        double[][] c = trunk(t, 0, 0, 0, h, tier == 0 ? .5 : tier == 1 ? 1.0 : 2.0, tier == 0 ? .5 : tier == 1 ? .75 : 1.5,
            v == 2 ? .2 : .06, rd(t, 0, 6.28), .15, "mushroom");
        cap(t, c[h][0], h, c[h][2], r, brown);
    }

    /** A red dome (shell) or a brown flat cap with a turned-down rim. */
    static void cap(TreeVoxels t, double cx, int cy, double cz, double r, boolean brown) {
        String b = brown ? "brown_mushroom_block" : "red_mushroom_block";
        int c = (int) Math.ceil(r + 1);
        for (int x = -c; x <= c; x++) for (int z = -c; z <= c; z++) {
            int vx = (int) Math.round(cx) + x, vz = (int) Math.round(cz) + z;
            double d = Math.hypot(vx - cx, vz - cz);
            if (brown) {
                if (d <= r) t.put(vx, cy + 1, vz, b);
                if (d > r - 1.2 && d <= r + .3) t.put(vx, cy, vz, b);
                if (r > 6 && d > r - .8 && d <= r + .3 && t.hash(vx, cy, vz, 9) < .6) t.put(vx, cy - 1, vz, b);
            } else {
                double ry = r * .78;
                for (int y = 0; y <= (int) Math.ceil(ry) + 1; y++) {
                    double e = Math.sqrt(Math.pow(d / (r + .5), 2) + Math.pow(y / (ry + .5), 2));
                    if (e <= 1 && e > 1 - 1.4 / r) t.put(vx, cy + y - 1, vz, b);
                }
            }
        }
    }
}
