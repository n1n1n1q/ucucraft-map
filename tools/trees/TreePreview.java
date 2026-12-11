import sea.trees.TreeSpecies;
import sea.trees.TreeSpecies.Species;
import sea.trees.TreeVoxels;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileWriter;
import java.nio.file.Files;
import java.util.*;
import java.util.List;
import java.util.zip.ZipFile;

/**
 * Renders tree candidates as isometric voxel previews, coloured from the game jar's textures
 * and the biome's foliage and grass tints.
 * Usage: java TreePreview <game.jar> <outdir>
 */
public final class TreePreview {
    record Group(String id, String title, String biomes, Species species, int foliage, int grass, String ground, boolean snowy) {}

    static ZipFile jar;
    static final Map<String, Integer> texCache = new HashMap<>();
    static BufferedImage foliageMap, grassMap;

    public static void main(String[] a) throws Exception {
        jar = new ZipFile(a[0]);
        File out = new File(a[1]);
        out.mkdirs();
        foliageMap = img("colormap/foliage");
        grassMap = img("colormap/grass");
        List<Group> groups = groups();
        StringBuilder man = new StringBuilder("[\n");
        for (Group g : groups) {
            BufferedImage[][] grid = new BufferedImage[3][3];
            for (int tier = 0; tier < 3; tier++) for (int v = 0; v < 3; v++) {
                TreeVoxels t = grow(g, tier, v);
                double scale = new double[]{9, 6, 2.6}[tier];
                BufferedImage im = render(t, g, scale, true);
                String name = g.id + "_" + tier + "_" + "abc".charAt(v) + ".png";
                ImageIO.write(im, "png", new File(out, name));
                grid[tier][v] = im;
                int[] b = t.bounds();
                man.append(String.format("{\"group\":\"%s\",\"tier\":%d,\"variant\":%d,\"file\":\"%s\",\"height\":%d,\"width\":%d,\"blocks\":%d},\n",
                    g.id, tier, v, name, b[4] + 1, Math.max(b[3] - b[0], b[5] - b[2]) + 1, t.blocks.size()));
            }
            sheet(grid, new File(out, g.id + "_sheet.png"));
            // Same-scale lineup: regular, big, huge (variant A) side by side.
            BufferedImage[] parts = new BufferedImage[3];
            for (int tier = 0; tier < 3; tier++)
                parts[tier] = render(grow(g, tier, 0), g, 2, tier == 2);
            int w = 0, h = 0;
            for (BufferedImage p : parts) { w += p.getWidth(); h = Math.max(h, p.getHeight()); }
            BufferedImage line = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D lg = line.createGraphics();
            int x = 0;
            for (BufferedImage p : parts) { lg.drawImage(p, x, h - p.getHeight(), null); x += p.getWidth(); }
            lg.dispose();
            ImageIO.write(line, "png", new File(out, g.id + "_lineup.png"));
        }
        // Panorama: the huge variant A of every group at one scale, overlapping a little.
        List<BufferedImage> giants = new ArrayList<>();
        for (Group g : groups) giants.add(render(grow(g, 2, 0), g, 1.6, true));
        int pw = 0, ph = 0;
        for (BufferedImage p : giants) { pw += (int) (p.getWidth() * .82); ph = Math.max(ph, p.getHeight()); }
        BufferedImage pano = new BufferedImage(pw + 40, ph, BufferedImage.TYPE_INT_ARGB);
        Graphics2D pg = pano.createGraphics();
        int px = 0;
        for (int i = 0; i < giants.size(); i++) {
            BufferedImage p = giants.get(i);
            int drop = (i % 2) * 14;   // alternate rows so neighbours overlap front and back
            pg.drawImage(p, px, ph - p.getHeight() - 14 + drop, null);
            px += (int) (p.getWidth() * .82);
        }
        pg.dispose();
        ImageIO.write(crop(pano), "png", new File(out, "giants.png"));
        man.setLength(man.length() - 2);
        man.append("\n]\n");
        try (var w = new FileWriter(new File(out, "manifest.json"))) { w.write(man.toString()); }
        System.out.println("rendered " + groups.size() + " groups to " + out);
    }

    static void sheet(BufferedImage[][] grid, File f) throws Exception {
        int W = 0, H = 0;
        int[] rowH = new int[3];
        for (int r = 0; r < 3; r++) {
            int w = 0;
            for (BufferedImage im : grid[r]) { w += im.getWidth() + 8; rowH[r] = Math.max(rowH[r], im.getHeight()); }
            W = Math.max(W, w); H += rowH[r] + 8;
        }
        BufferedImage s = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = s.createGraphics();
        g.setColor(new Color(0x20242a)); g.fillRect(0, 0, W, H);
        int y = 0;
        for (int r = 0; r < 3; r++) {
            int x = 0;
            for (BufferedImage im : grid[r]) { g.drawImage(im, x, y + rowH[r] - im.getHeight(), null); x += im.getWidth() + 8; }
            y += rowH[r] + 8;
        }
        g.dispose();
        ImageIO.write(s, "png", f);
    }

    static TreeVoxels grow(Group g, int tier, int v) {
        long seed = 1000 + g.id.hashCode() % 97;
        if (g.species == Species.PALM) return TreeSpecies.grow(g.species, tier, v, seed, g.snowy);   // palms have no giant form
        return tier == 2 ? sea.trees.GiantTrees.grow(g.id, v, seed, g.snowy) : TreeSpecies.grow(g.species, tier, v, seed, g.snowy);
    }

    // ---- biome groups -----------------------------------------------------------------

    static List<Group> groups() {
        List<Group> g = new ArrayList<>();
        g.add(new Group("forest", "Forest & Flower Forest", "forest, flower_forest", Species.OAK, fol(.7, .8), gr(.7, .8), "grass", false));
        g.add(new Group("plains", "Plains, Sunflower Plains & Meadow", "plains, sunflower_plains, meadow", Species.OAK, fol(.8, .4), gr(.8, .4), "grass", false));
        g.add(new Group("birch", "Birch Forest & Old Growth Birch", "birch_forest, old_growth_birch_forest", Species.BIRCH, 0x80a755, gr(.6, .6), "grass", false));
        g.add(new Group("dappled", "Dappled Forest", "dappled_forest", Species.POPLAR, 0xe68e30, 0xdf6827, "grass", false));
        g.add(new Group("dark", "Dark Forest", "dark_forest", Species.DARK_OAK, fol(.7, .8), darkGrass(gr(.7, .8)), "grass", false));
        g.add(new Group("pale", "Pale Garden", "pale_garden", Species.PALE_OAK, 0x878d76, 0x778272, "grass", false));
        g.add(new Group("cherry", "Cherry Grove", "cherry_grove", Species.CHERRY, 0xb6db61, 0xb6db61, "grass", false));
        g.add(new Group("swamp", "Swamp", "swamp", Species.SWAMP_OAK, 0x6a7039, 0x6a7039, "grass", false));
        g.add(new Group("mangrove", "Mangrove Swamp", "mangrove_swamp", Species.MANGROVE, 0x8db127, 0x6a7039, "mud", false));
        g.add(new Group("taiga", "Taiga & Old Growth Spruce Taiga", "taiga, old_growth_spruce_taiga", Species.SPRUCE, 0x619961, gr(.25, .8), "podzol", false));
        g.add(new Group("pine", "Old Growth Pine Taiga", "old_growth_pine_taiga", Species.PINE, 0x619961, gr(.3, .8), "podzol", false));
        g.add(new Group("snowy", "Snowy Taiga, Grove & Snowy Plains", "snowy_taiga, grove, snowy_plains", Species.SPRUCE, 0x619961, gr(0, .5), "snow", true));
        g.add(new Group("windswept", "Windswept Hills & Forest", "windswept_hills, windswept_forest, windswept_gravelly_hills", Species.WINDSWEPT, fol(.2, .3), gr(.2, .3), "grass", false));
        g.add(new Group("savanna", "Savanna, Plateau & Windswept Savanna", "savanna, savanna_plateau, windswept_savanna", Species.ACACIA, fol(2, 0), gr(2, 0), "grass", false));
        g.add(new Group("badlands", "Wooded Badlands", "wooded_badlands", Species.DRY_OAK, 0x9e814d, 0x90814d, "coarse_dirt", false));
        g.add(new Group("jungle", "Jungle, Sparse & Bamboo Jungle", "jungle, sparse_jungle, bamboo_jungle", Species.JUNGLE, fol(.95, .9), gr(.95, .9), "grass", false));
        g.add(new Group("palm", "Palms: Warm Beaches, Islands & Oases", "beach, desert oases, warm island ground", Species.PALM, fol(.95, .8), gr(.95, .8), "sand", false));
        g.add(new Group("mushroom", "Mushroom Fields", "mushroom_fields", Species.MUSHROOM, fol(.9, 1), gr(.9, 1), "mycelium", false));
        return g;
    }

    static int sample(BufferedImage map, double temp, double down) {
        double t = Math.max(0, Math.min(1, temp)), d = Math.max(0, Math.min(1, down)) * t;
        return map.getRGB((int) ((1 - t) * 255), (int) ((1 - d) * 255)) & 0xFFFFFF;
    }
    static int fol(double t, double d) { return sample(foliageMap, t, d); }
    static int gr(double t, double d) { return sample(grassMap, t, d); }
    static int darkGrass(int c) { return ((c & 0xFEFEFE) + 0x28340A) >> 1; }

    // ---- colours ----------------------------------------------------------------------

    static BufferedImage img(String path) throws Exception {
        var e = jar.getEntry("assets/minecraft/textures/" + path + ".png");
        if (e == null) return null;
        try (var in = jar.getInputStream(e)) { return ImageIO.read(in); }
    }

    static int avg(String tex) {
        return texCache.computeIfAbsent(tex, k -> {
            try {
                BufferedImage im = img("block/" + k);
                if (im == null) return 0xFF00FF;
                long r = 0, g = 0, b = 0, n = 0;
                for (int y = 0; y < Math.min(16, im.getHeight()); y++) for (int x = 0; x < im.getWidth(); x++) {
                    int p = im.getRGB(x, y);
                    if ((p >>> 24) < 128) continue;
                    r += (p >> 16) & 255; g += (p >> 8) & 255; b += p & 255; n++;
                }
                return n == 0 ? 0xFF00FF : (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
            } catch (Exception ex) { return 0xFF00FF; }
        });
    }
    static int mul(int c, int tint) {
        return (((c >> 16) & 255) * ((tint >> 16) & 255) / 255) << 16 | (((c >> 8) & 255) * ((tint >> 8) & 255) / 255) << 8 | ((c & 255) * (tint & 255) / 255);
    }

    /** Colours for the top face and the two side faces of a block. */
    static int[] colours(String block, Group g) {
        String id = block.contains("[") ? block.substring(0, block.indexOf('[')) : block;
        String axis = block.contains("axis=") ? block.substring(block.indexOf("axis=") + 5, block.indexOf("axis=") + 6) : "y";
        if (id.endsWith("_log")) {
            int side = avg(id), end = avg(id + "_top");
            return new int[]{axis.equals("y") ? end : side, axis.equals("x") ? end : side, axis.equals("z") ? end : side};
        }
        int c = switch (id) {
            case "creaking_heart" -> avg("creaking_heart");
            case "mangrove_roots" -> avg("mangrove_roots_side");
            case "mushroom_stem" -> avg("mushroom_stem");
            case "oak_leaves", "jungle_leaves", "acacia_leaves", "dark_oak_leaves", "mangrove_leaves" -> mul(avg(id), g.foliage);
            case "birch_leaves" -> mul(avg(id), 0x80a755);
            case "spruce_leaves" -> mul(avg(id), 0x619961);
            case "vine" -> mul(avg("vine"), g.foliage);
            case "cocoa" -> avg("cocoa_stage2");
            case "bee_nest" -> avg("bee_nest_side");
            case "pale_hanging_moss" -> avg("pale_hanging_moss");
            case "mangrove_propagule" -> avg("mangrove_propagule_hanging");
            case "snow" -> 0xF4F8FC;
            default -> id.endsWith("_wood") ? avg(id.replace("_wood", "_log")) : avg(id);
        };
        return new int[]{c, c, c};
    }

    static int groundColour(Group g, String cover) {
        if (cover != null) return switch (cover) {
            case "leaf_litter" -> g.id.equals("dappled") ? 0xb4561c : 0x8a6235;
            case "pink_petals" -> 0xf3a9c8;
            case "pale_moss_carpet" -> avg("pale_moss_carpet");
            default -> cover.endsWith("_leaves") ? avg(cover) : avg(cover);
        };
        return switch (g.ground) {
            case "grass" -> mul(avg("grass_block_top"), g.grass);
            case "podzol" -> avg("podzol_top");
            case "mud" -> avg("mud");
            case "snow" -> 0xEEF3F8;
            case "mycelium" -> avg("mycelium_top");
            case "coarse_dirt" -> avg("coarse_dirt");
            case "sand" -> avg("sand");
            default -> avg("dirt");
        };
    }

    // ---- isometric renderer -----------------------------------------------------------

    static final double VERT = 1.18;

    static BufferedImage render(TreeVoxels t, Group g, double a, boolean person) {
        Map<Long, int[]> col = new HashMap<>();
        Map<Long, String> all = new HashMap<>(t.blocks);
        int[] b = t.bounds();
        int reach = Math.max(4, Math.max(Math.max(-b[0], b[3]), Math.max(-b[2], b[5])) + 2);
        int gr = Math.min(reach, 48);
        // Ground: two layers in a disc, with cover on top.
        for (int x = -gr; x <= gr; x++) for (int z = -gr; z <= gr; z++) {
            double d = Math.hypot(x, z);
            if (d > gr + .3) continue;
            for (int y = -2; y <= -1; y++) {
                long k = TreeVoxels.key(x, y, z);
                if (all.containsKey(k)) continue;
                all.put(k, "#ground");
                String cover = y == -1 ? t.ground.get(TreeVoxels.key(x, 0, z)) : null;
                int top = y == -1 ? groundColour(g, cover) : avg("dirt");
                int side = g.ground.equals("snow") && y == -1 ? 0xE6ECF2 : avg(g.ground.equals("mud") ? "mud" : "dirt");
                col.put(k, new int[]{top, side, side});
            }
        }
        if (person) {   // a 2-block figure for scale, in front of the trunk
            int r = 1;
            for (long k : t.blocks.keySet()) if (TreeVoxels.ky(k) <= 1 && TreeVoxels.rank(t.blocks.get(k)) == 3)
                r = Math.max(r, Math.max(TreeVoxels.kx(k), TreeVoxels.kz(k)));
            int px = Math.min(r + 2, gr - 1), pz = Math.min(r + 3, gr - 1);
            while (all.containsKey(TreeVoxels.key(px, 0, pz)) || all.containsKey(TreeVoxels.key(px, 1, pz))) { px++; pz++; }
            all.put(TreeVoxels.key(px, 0, pz), "#person");
            col.put(TreeVoxels.key(px, 0, pz), new int[]{0x3b4e9a, 0x3b4e9a, 0x3b4e9a});
            all.put(TreeVoxels.key(px, 1, pz), "#person");
            col.put(TreeVoxels.key(px, 1, pz), new int[]{0xc89f7c, 0x2fa8b5, 0x2fa8b5});
            b[3] = Math.max(b[3], px); b[5] = Math.max(b[5], pz);
        }
        return draw(all, col, g, a, t, Math.min(b[0], -gr), Math.max(b[3], gr), Math.min(b[2], -gr), Math.max(b[5], gr), b[4] + 1, -2);
    }

    /** A piece of a real world (terrain and trees) with block colours for terrain too. */
    static BufferedImage renderWorld(TreeVoxels t, Group g, double a) {
        Map<Long, int[]> col = new HashMap<>();
        Map<Long, String> all = new HashMap<>();
        for (var e : t.blocks.entrySet()) {
            String n = e.getValue();
            String id = n.contains("[") ? n.substring(0, n.indexOf('[')) : n;
            int[] c = switch (id) {
                case "grass_block" -> new int[]{mul(avg("grass_block_top"), g.grass), avg("dirt"), avg("dirt")};
                case "short_grass", "tall_grass", "fern", "large_fern", "bush" -> null;
                case "water" -> new int[]{0x3f60d0, 0x3355b8, 0x3355b8};
                case "podzol", "mycelium" -> new int[]{avg(id + "_top"), avg("dirt"), avg("dirt")};
                case "snow", "snow_block", "powder_snow" -> new int[]{0xF4F8FC, 0xE6ECF2, 0xE6ECF2};
                case "leaf_litter" -> new int[]{0x8a6235, 0x8a6235, 0x8a6235};
                case "moss_carpet", "pale_moss_carpet", "pink_petals", "wildflowers" -> null;
                default -> {
                    if (TreeVoxels.rank(n) >= 2 || id.startsWith("vine") || id.startsWith("cocoa") || id.endsWith("_log")) yield colours(n, g);
                    int c0 = avg(id);
                    if (c0 == 0xFF00FF) c0 = avg(id + "_top");
                    if (c0 == 0xFF00FF) yield null;
                    yield new int[]{c0, c0, c0};
                }
            };
            if (c == null) continue;           // small plants: leave out
            all.put(e.getKey(), n);
            col.put(e.getKey(), c);
        }
        int[] b = t.bounds();
        return draw(all, col, g, a, t, b[0], b[3], b[2], b[5], b[4] + 1, 0);
    }

    static BufferedImage draw(Map<Long, String> all, Map<Long, int[]> col, Group g, double a, TreeVoxels t,
                              int minX, int maxX, int minZ, int maxZ, int maxY, int minY) {
        double u0 = (minX - maxZ - 1) * a, u1 = (maxX + 1 - minZ) * a;
        double v0 = (minX + minZ) * a / 2 - (maxY + 1) * a * VERT, v1 = (maxX + maxZ + 2) * a / 2 - minY * a * VERT;
        int W = (int) Math.ceil(u1 - u0) + 4, H = (int) Math.ceil(v1 - v0) + 4;
        BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gfx = im.createGraphics();
        gfx.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        double ou = -u0 + 2, ov = -v0 + 2;

        List<Long> keys = new ArrayList<>(all.keySet());
        keys.sort(Comparator.comparingInt(k -> TreeVoxels.kx(k) + TreeVoxels.ky(k) + TreeVoxels.kz(k)));
        for (long k : keys) {
            int x = TreeVoxels.kx(k), y = TreeVoxels.ky(k), z = TreeVoxels.kz(k);
            String blk = all.get(k);
            int[] c = col.containsKey(k) ? col.get(k) : colours(blk, g);
            boolean leaf = TreeVoxels.rank(blk) == 2 && !blk.startsWith("#");
            double jitter = leaf ? .9 + .18 * t.hash(x, y, z, 99) : .95 + .08 * t.hash(x, y, z, 98);
            // Leaves under other leaves get darker: a cheap stand-in for occlusion.
            double ao = 1;
            if (leaf) for (int i = 1; i <= 3; i++) if (all.containsKey(TreeVoxels.key(x, y + i, z)) && !"#ground".equals(all.get(TreeVoxels.key(x, y + i, z)))) ao -= .08;
            double thin = blk.startsWith("snow") ? .15 : 1;
            double yb = y, yt = y + thin;
            boolean strand = blk.startsWith("vine") || blk.startsWith("pale_hanging_moss") || blk.startsWith("mangrove_propagule") || blk.startsWith("cocoa");
            if (strand) {   // thin hanging things: a narrow post, not a cube
                double i0 = .3, i1 = .7, xa = x + i0, xb = x + i1, za = z + i0, zb = z + i1;
                quad(gfx, ou, ov, a, shade(c[1], .7 * jitter), xb, yb, za, xb, yt, za, xb, yt, zb, xb, yb, zb);
                quad(gfx, ou, ov, a, shade(c[2], .85 * jitter), xa, yb, zb, xb, yb, zb, xb, yt, zb, xa, yt, zb);
                continue;
            }
            boolean openTop = open(all, x, y + 1, z) || thin < 1;
            boolean openX = open(all, x + 1, y, z);
            boolean openZ = open(all, x, y, z + 1);
            if (openTop) quad(gfx, ou, ov, a, shade(c[0], 1.0 * jitter * ao),
                x, yt, z, x + 1, yt, z, x + 1, yt, z + 1, x, yt, z + 1);
            if (openX) quad(gfx, ou, ov, a, shade(c[1], .64 * jitter * ao),
                x + 1, yb, z, x + 1, yt, z, x + 1, yt, z + 1, x + 1, yb, z + 1);
            if (openZ) quad(gfx, ou, ov, a, shade(c[2], .8 * jitter * ao),
                x, yb, z + 1, x + 1, yb, z + 1, x + 1, yt, z + 1, x, yt, z + 1);
        }
        gfx.dispose();
        return crop(im);
    }

    static boolean open(Map<Long, String> all, int x, int y, int z) {
        String b = all.get(TreeVoxels.key(x, y, z));
        return b == null || b.startsWith("vine") || b.startsWith("pale_hanging_moss") || b.startsWith("mangrove_propagule") || b.startsWith("cocoa") || b.startsWith("snow");
    }

    static Color shade(int c, double f) {
        int r = (int) Math.min(255, ((c >> 16) & 255) * f), g = (int) Math.min(255, ((c >> 8) & 255) * f), b = (int) Math.min(255, (c & 255) * f);
        return new Color(r, g, b);
    }

    static void quad(Graphics2D g, double ou, double ov, double a, Color c, double... p) {
        Path2D.Double path = new Path2D.Double();
        for (int i = 0; i < 4; i++) {
            double x = p[i * 3], y = p[i * 3 + 1], z = p[i * 3 + 2];
            double u = (x - z) * a + ou, v = (x + z) * a / 2 - y * a * VERT + ov;
            if (i == 0) path.moveTo(u, v); else path.lineTo(u, v);
        }
        path.closePath();
        g.setColor(c);
        g.fill(path);
        g.draw(path);
    }

    static BufferedImage crop(BufferedImage im) {
        int x0 = im.getWidth(), y0 = im.getHeight(), x1 = 0, y1 = 0;
        for (int y = 0; y < im.getHeight(); y++) for (int x = 0; x < im.getWidth(); x++)
            if ((im.getRGB(x, y) >>> 24) != 0) { x0 = Math.min(x0, x); y0 = Math.min(y0, y); x1 = Math.max(x1, x); y1 = Math.max(y1, y); }
        if (x1 < x0) return im;
        return im.getSubimage(Math.max(0, x0 - 2), Math.max(0, y0 - 2), Math.min(im.getWidth(), x1 + 3) - Math.max(0, x0 - 2), Math.min(im.getHeight(), y1 + 3) - Math.max(0, y0 - 2));
    }
}
