import sea.trees.TreeVoxels;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.ZipFile;

/**
 * Exports every tree (17 groups x regular/big/huge x 3 variants) for the 3D catalogue:
 * one JSON per tree with its visible blocks, plus a small isometric thumbnail.
 * Usage: java TreeExport <game.jar> <outdir>
 *
 * Tree file: {"p":[[top,sideX,sideZ,kind],...], "g":[radius, top, side], "b":"<base64>"}
 * where b holds little-endian int16 x, y, z and uint8 palette index per block, and kind is
 * 0 solid, 1 leaves, 2 hanging strand, 3 snow layer, 4 ground cover.
 */
public final class TreeExport {
    public static void main(String[] a) throws Exception {
        TreePreview.jar = new ZipFile(a[0]);
        TreePreview.foliageMap = TreePreview.img("colormap/foliage");
        TreePreview.grassMap = TreePreview.img("colormap/grass");
        File out = new File(a[1]);
        new File(out, "data").mkdirs();
        new File(out, "img").mkdirs();
        StringBuilder man = new StringBuilder("[\n");
        long total = 0;
        for (TreePreview.Group g : TreePreview.groups()) for (int tier = 0; tier < 3; tier++) for (int v = 0; v < 3; v++) {
            TreeVoxels t = TreePreview.grow(g, tier, v);
            String id = g.id() + "-" + tier + "abc".charAt(v);
            byte[] json = export(t, g).getBytes("UTF-8");
            Files.write(new File(out, "data/" + id + ".json").toPath(), json);
            total += json.length;
            BufferedImage im = TreePreview.render(t, g, new double[]{4.5, 3, 1.2}[tier], false);
            ImageIO.write(shrink(im, 320), "png", new File(out, "img/" + id + ".png"));
            int[] b = t.bounds();
            man.append(String.format("{\"id\":\"%s\",\"group\":\"%s\",\"tier\":%d,\"variant\":%d,\"height\":%d,\"width\":%d,\"blocks\":%d,\"bytes\":%d},\n",
                id, g.id(), tier, v, b[4] + 1, Math.max(b[3] - b[0], b[5] - b[2]) + 1, t.blocks.size(), json.length));
        }
        man.setLength(man.length() - 2);
        Files.writeString(new File(out, "manifest.json").toPath(), man.append("\n]\n").toString());
        System.out.println("exported, data bytes " + total);
    }

    static int kind(String b) {
        if (b.startsWith("vine") || b.startsWith("pale_hanging_moss") || b.startsWith("mangrove_propagule") || b.startsWith("cocoa")) return 2;
        if (b.startsWith("snow")) return 3;
        return TreeVoxels.rank(b) == 2 ? 1 : 0;
    }

    static boolean opaque(Map<Long, String> all, int x, int y, int z) {
        String b = all.get(TreeVoxels.key(x, y, z));
        return b != null && kind(b) < 2;
    }

    static String export(TreeVoxels t, TreePreview.Group g) {
        Map<String, Integer> pal = new LinkedHashMap<>();
        List<int[]> colours = new ArrayList<>();
        List<int[]> blocks = new ArrayList<>();
        for (var e : t.blocks.entrySet()) {
            long k = e.getKey();
            int x = TreeVoxels.kx(k), y = TreeVoxels.ky(k), z = TreeVoxels.kz(k);
            if (y < 0) continue;                                    // roots below ground stay hidden
            String b = e.getValue();
            int kd = kind(b);
            if (kd < 2 && opaque(t.blocks, x + 1, y, z) && opaque(t.blocks, x - 1, y, z) && opaque(t.blocks, x, y + 1, z)
                && opaque(t.blocks, x, y - 1, z) && opaque(t.blocks, x, y, z + 1) && opaque(t.blocks, x, y, z - 1)) continue;
            String key = b.replaceAll(",?(distance|persistent|waterlogged|age|facing|segment_amount|flower_amount|east|west|north|south|up|hanging|stage|tip)=[a-z0-9]+", "")
                .replace("[]", "").replace("[,", "[");
            Integer p = pal.get(key);
            if (p == null) {
                p = pal.size();
                pal.put(key, p);
                int[] c = TreePreview.colours(b, g);
                colours.add(new int[]{c[0], c[1], c[2], kd});
            }
            blocks.add(new int[]{x, y, z, p});
        }
        for (var e : t.ground.entrySet()) {                         // litter, petals, moss carpets
            long k = e.getKey();
            String key = "#cover:" + e.getValue();
            Integer p = pal.get(key);
            if (p == null) {
                p = pal.size();
                pal.put(key, p);
                int c = TreePreview.groundColour(g, e.getValue());
                colours.add(new int[]{c, c, c, 4});
            }
            blocks.add(new int[]{TreeVoxels.kx(k), 0, TreeVoxels.kz(k), p});
        }
        ByteBuffer buf = ByteBuffer.allocate(blocks.size() * 7).order(ByteOrder.LITTLE_ENDIAN);
        for (int[] b : blocks) { buf.putShort((short) b[0]); buf.putShort((short) b[1]); buf.putShort((short) b[2]); buf.put((byte) b[3]); }
        int[] bd = t.bounds();
        int reach = Math.max(4, Math.max(Math.max(-bd[0], bd[3]), Math.max(-bd[2], bd[5])) + 2);
        int ground = TreePreview.groundColour(g, null);
        int side = TreePreview.avg(g.ground().equals("mud") ? "mud" : "dirt");
        StringBuilder sb = new StringBuilder("{\"p\":[");
        for (int i = 0; i < colours.size(); i++) {
            int[] c = colours.get(i);
            sb.append(i == 0 ? "" : ",").append('[').append(c[0]).append(',').append(c[1]).append(',').append(c[2]).append(',').append(c[3]).append(']');
        }
        sb.append("],\"g\":[").append(Math.min(reach, 56)).append(',').append(ground).append(',').append(side).append("],\"b\":\"")
            .append(Base64.getEncoder().encodeToString(buf.array())).append("\"}");
        return sb.toString();
    }

    static BufferedImage shrink(BufferedImage im, int max) {
        double f = Math.min(1, (double) max / Math.max(im.getWidth(), im.getHeight()));
        if (f >= 1) return im;
        int w = Math.max(1, (int) (im.getWidth() * f)), h = Math.max(1, (int) (im.getHeight() * f));
        BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var gr = o.createGraphics();
        gr.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        gr.drawImage(im, 0, 0, w, h, null);
        gr.dispose();
        return o;
    }
}
