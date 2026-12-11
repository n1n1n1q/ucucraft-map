import sea.*; import sea.MapClimate.LandBiome; import java.awt.*; import java.awt.image.BufferedImage; import javax.imageio.ImageIO; import java.io.File; import java.util.*;
public class Overview { public static void main(String[] a)throws Exception{
  int div=4,W=1100,H=W*TerrainMap.HEIGHT/TerrainMap.WIDTH; boolean mega=true; double step=(TerrainMap.WIDTH*16.0/div)/W; int x0=TerrainMap.X0/div,z0=TerrainMap.Z0/div;
  var map=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB); Map<String,Long> n=new HashMap<>(); long land=0;
  for(int iz=0;iz<H;iz++)for(int ix=0;ix<W;ix++){int x=(int)(x0+ix*step+step/2)&~3,z=(int)(z0+iz*step+step/2)&~3;
    float h=MapLayout.height(x,z,mega,div), b=MapLayout.baseHeight(x,z,mega,div); int rgb;
    if(b<62.5) rgb=Colors.ocean(TerrainMap.ocean(MapLayout.mapX(x,z,div),MapLayout.mapZ(x,z,div)),h);
    else { String id=MapLayout.landBiome(x,z,mega,div,b).id.substring(10); n.merge(id,1L,Long::sum); land++;
      rgb=Colors.shade(Colors.C.get(id),Math.clamp(.9+(MapLayout.height(x,z-(int)step,mega,div)-h)*.05,.6,1.15)); }
    map.setRGB(ix,iz,rgb);}
  // "map <out>" writes only the hill-shaded map, used as the "before" panel of a later overview.
  if(a[0].equals("map")){ ImageIO.write(map,"png",new File(a[1])); return; }
  var old=ImageIO.read(new File(a[0]));
  int ow=old.getWidth(),oh=old.getHeight(),LW=330,TW=W+LW+ow+60, TH=Math.max(H, oh+300)+120;
  var img=new BufferedImage(TW,TH,BufferedImage.TYPE_INT_RGB); var g=img.createGraphics();
  g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
  g.setColor(new Color(18,22,28)); g.fillRect(0,0,TW,TH);
  g.setColor(Color.WHITE); g.setFont(new Font("SansSerif",Font.BOLD,24)); g.drawString("Sundered Sea 0.9.3 — dry Dunesea, a real Mirewood, fertile Kharadun lowlands, geysers (Quarter Mega, 10,240 × 6,144)",20,34);
  g.setFont(new Font("SansSerif",Font.PLAIN,14)); g.setColor(new Color(190,200,210));
  g.drawString("Biome-source sample every "+(int)step+" blocks, hill-shaded. North (top) is cold, south (bottom) is hot; altitude cools further. Oceans show water temperature.",20,56);
  int top=80; g.drawImage(map,20,top,null);
  // Latitude bands at sea level (heat thresholds; noise shifts them by about ±5%).
  double[] th={.12,.22,.32,.42,.58,.68,.80}; String[] names={"polar","subarctic","boreal","cool temperate (autumn)","temperate","warm temperate","subtropical","tropical"};
  g.setFont(new Font("SansSerif",Font.PLAIN,11));
  for(int i=0;i<=th.length;i++){ double lo=i==0?0:th[i-1]; int y=top+(int)(lo*H);
    if(i>0){ g.setColor(new Color(255,255,255,70)); g.setStroke(new BasicStroke(1,BasicStroke.CAP_BUTT,BasicStroke.JOIN_MITER,1,new float[]{6,6},0)); g.drawLine(20,y,20+W,y);}
    g.setColor(new Color(255,255,255,200)); g.drawString(names[i],26,y+14); }
  int lx=20+W+20, ly=top+12; g.setFont(new Font("SansSerif",Font.BOLD,14)); g.setColor(Color.WHITE); g.drawString("Land biomes, % of land",lx,ly); ly+=8;
  g.setFont(new Font("SansSerif",Font.PLAIN,12));
  for(var b:LandBiome.values()){ String id=b.id.substring(10); ly+=15.5; g.setColor(new Color(Colors.C.get(id))); g.fillRect(lx,ly-10,12,11);
    g.setColor(id.equals("dappled_forest")?new Color(255,180,120):Color.WHITE); g.drawString(String.format("%s  %.1f%%",id.replace('_',' '),100.0*n.getOrDefault(id,0L)/land),lx+18,ly); }
  int ox=lx+LW-20; g.setFont(new Font("SansSerif",Font.BOLD,14)); g.setColor(Color.WHITE); g.drawString("Before: 0.9.2 (installed worlds)",ox,top+12);
  g.drawImage(old,ox,top+22,null);
  g.setFont(new Font("SansSerif",Font.PLAIN,12)); g.setColor(new Color(190,200,210)); int ty=top+40+oh;
  String[] notes={"0.9.3 changes:",
    "• Dunesea is mostly desert: savanna only on its wetter","   fringe and as plateau on uplands; no jungle.",
    "• Small streams in dry country are dry washes of sand,","   gravel and coarse dirt; great rivers keep a green bank.",
    "• Sunward and Longreach meet in a lake instead of an X;","   so do Northway × Stormgate and Heartwater × Meridian.",
    "• Mirewood is swamp, mangrove and sparse jungle.",
    "• Kharadun lowlands follow the climate; bare stone","   only above the tree line and in its hot-spring valley.",
    "• Pyre: no river trenches on the cone; cooled lava flows","   (magma, basalt, obsidian at the sea), black beaches.",
    "• Geysers: vanilla potent sulfur over magma or lava in","   pools on Pyre and in Kharadun's valley; dry vents on","   Pyre's crater rim give off noxious gas.",
    "","All 41 land biomes still reachable in every preset."};
  for(String s:notes){ g.drawString(s,ox,ty); ty+=17; }
  g.dispose(); ImageIO.write(img,"png",new File(a[1]));
  System.out.println("dappled share "+100.0*n.getOrDefault("dappled_forest",0L)/land);
}}
