import sea.*;
import sea.OreProvinces.Ore;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * Resource layout sheets for the Third Mega preset (in-game coordinates).
 * resource-ores.png: ore provinces from sea.OreProvinces, the same code the game uses.
 * resource-living.png: proposed native crops, woods and animals per region (design only).
 * Usage: java ResourceMap <out-dir>
 */
public class ResourceMap {
  static final String[] NAMES={"Heartland","Westwood","Stormcrown","Blackmere","Silverbirch","Glacier","Snowpine","Shiverfjord","Sunscar","Dunesea","Emberleaf","Deepeye","Rustreach","Marblehold","Beryl","Verdigris","Wreckers","Whisperdeep","Lanternport","Kharadun","Breezespire","Aurum","Pyre","Verdhollow","Coralmere","Pale Hollow","Geodehaven","Mirewood","Mooshroom","Starfall","Floes","Skerry"};
  static final int[] ORE_RGB={0x2E2E2E,0xD8AF86,0xE0773A,0xF5C842,0xD8262A,0x2E5FD8,0x55E6DC,0x22C25A,0xA060E0};
  static final String[] ORE_LABEL={"coal","iron","copper","gold","redstone","lapis","diamond","emerald","amethyst"};
  /** Richness at which an ore defines a province colour (rare ores need less). */
  static final double[] SIGNATURE={1.45,1.45,1.45,1.0,1.0,1.0,.5,1.0,2.0};

  // Living resources: proposed native-growth categories (design, not yet in the game).
  record Cat(String name,int rgb){}
  static final Map<String,Cat> CATS=new LinkedHashMap<>();
  static void cat(String k,String n,int rgb){CATS.put(k,new Cat(n,rgb));}
  static {
    cat("grain","Grain & pasture",0xE3C24C); cat("orchard","Orchards & honey",0x74B23E); cat("blossom","Birch, cherry & dyes",0xF0A6C8);
    cat("taiga","Spruce & berries",0x2F6A50); cat("alpine","Alpine herds",0xA0AEBF); cat("fen","Fen reeds & frogs",0x5B8A5C);
    cat("mangrove","Mangrove & mud",0x3B6D61); cat("jungle","Jungle: cocoa, bamboo",0x1FA040); cat("savanna","Acacia & melons",0xBBA43E);
    cat("desert","Desert: cactus, camels",0xEAD9A2); cat("badlands","Badlands: dead bush, armadillos",0xC56A3E); cat("dark","Dark oak & glow berries",0x34503A);
    cat("pale","Pale oak & eyeblossoms",0xD8D8CE); cat("lush","Lush: azalea, moss",0x86C46E); cat("mushroom","Mushrooms",0xA672C6);
    cat("ancient","Ancient seeds (sniffers)",0xDDA640); cat("volsoil","Volcanic soil",0x93704C); cat("volcanic","Fire: sulfur, obsidian",0x6A2C22);
    cat("stone","Stone: calcite, tuff",0xBEB9AC); cat("coast","Sea: kelp, fish",0x7EAABA); cat("reef","Reef: coral, turtles",0xF08C6C); cat("ice","Ice & polar bears",0xD3E8F6);
  }
  static final String[][] LIVING={
    {"grain","wheat, potatoes, beetroot; cattle, horses"},{"orchard","oak, apples, pumpkins, honey"},{"alpine","goats, sheep, spruce"},
    {"fen","sugar cane, lily pads, frogs, slime"},{"blossom","birch, cherry, flowers (dyes), honey"},{"ice","packed & blue ice, polar bears"},
    {"taiga","spruce, sweet berries, foxes, wolves"},{"taiga","spruce, salmon, kelp"},{"badlands","dead bush, terracotta, armadillos"},
    {"desert","cactus, camels, sand & glass, fossils"},{"savanna","acacia, melons, llamas, armadillos"},{"alpine","goats, rabbits, lichen"},
    {"badlands","dead bush, red sand, terracotta"},{"stone","calcite, goats"},{"alpine","goats, spruce, edelweiss (allium)"},
    {"taiga","spruce, mushrooms, moss"},{"coast","kelp, cod, shipwreck salvage"},{"dark","dark oak, glow berries, sculk, echo shards"},
    {"grain","pumpkins, carrots, fish; lanterns"},{"volsoil","beetroot, sunflowers, sulfur springs"},{"stone","tuff, goats, breeze rods"},
    {"desert","cactus, dead bush, river gold"},{"volcanic","sulfur, obsidian, magma, basalt"},{"jungle","jungle wood, cocoa, bamboo, melons, parrots"},
    {"reef","coral, sea pickles, turtles, sponge"},{"pale","pale oak, eyeblossoms, resin"},{"lush","azalea, moss, glow berries, amethyst"},
    {"mangrove","mangrove, mud, frogs, bamboo"},{"mushroom","mushrooms, mooshrooms"},{"ancient","torchflowers, pitcher plants, sniffers"},
    {"ice","ice, polar bears, fish"},{"coast","kelp, seagrass, cod"}};

  static int W=1600, H, div=3; static boolean mega=true;
  static float[] h; static boolean[] land; static int[] region; static double[][] rich; static double[] suture, pipe;
  static double step; static int X0,Z0;

  public static void main(String[] a) throws Exception {
    File out=new File(a.length>0?a[0]:"dist");
    int worldW=TerrainMap.WIDTH*16/div, worldH=TerrainMap.HEIGHT*16/div; X0=TerrainMap.X0/div; Z0=TerrainMap.Z0/div;
    step=(double)worldW/W; H=(int)(worldH/step);
    int n=W*H; h=new float[n]; land=new boolean[n]; region=new int[n]; rich=new double[9][n]; suture=new double[n]; pipe=new double[n];
    java.util.stream.IntStream.range(0,H).parallel().forEach(iz->{ for(int ix=0;ix<W;ix++){ int i=iz*W+ix;
      int x=X0+(int)(ix*step), z=Z0+(int)(iz*step);
      float b=MapLayout.baseHeight(x,z,mega,div); h[i]=MapLayout.height(x,z,mega,div); land[i]=b>=62.5f;
      int mx=MapLayout.mapX(x,z,div), mz=MapLayout.mapZ(x,z,div);
      region[i]=land[i]?TerrainMap.biome(mx,mz):-1;
      for(Ore o:Ore.values()) rich[o.ordinal()][i]=OreProvinces.richness(o,x,z,mega,div);
      if(land[i]){ suture[i]=OreProvinces.suture(mx,mz); pipe[i]=region[i]==11?OreProvinces.pipe(mx,mz):0; }
    }});
    stats();
    ImageIO.write(oreSheet(),"png",new File(out,"resource-ores.png"));
    ImageIO.write(livingSheet(),"png",new File(out,"resource-living.png"));
  }

  static void stats(){
    System.out.println("ore        land>0.05  mean(land)  rich(>=1.5)  regions with >=1.5 (table)");
    long landN=0; for(boolean l:land) if(l) landN++;
    for(Ore o:Ore.values()){ int k=o.ordinal(); double sum=0; long any=0, rich15=0;
      for(int i=0;i<land.length;i++) if(land[i]){ double r=rich[k][i]; sum+=r; if(r>.05)any++; if(r>=1.5)rich15++; }
      StringBuilder rs=new StringBuilder(); for(int r=0;r<32;r++) if(OreProvinces.richnessTable(r,o)>=1.5) rs.append(NAMES[r]).append(' ');
      System.out.printf(Locale.ROOT,"%-9s  %6.0f%%     %5.2f      %5.1f%%     %s%n",o.id,100.0*any/landN,sum/landN,100.0*rich15/landN,rs);
    }
  }

  static int shade(int rgb,int i){ int ix=i%W, iz=i/W; float up=iz>0?h[i-W]:h[i], left=ix>0?h[i-1]:h[i];
    double s=Math.clamp(.92+((up-h[i])+(left-h[i]))*.045,.62,1.18); return Colors.shade(rgb,s); }
  static int seaRGB(int i){ return h[i]<40?0x1E3A5C:0x2C5580; }
  static boolean border(int i){ int ix=i%W; if(!land[i])return false;
    return (ix+1<W&&land[i+1]&&region[i+1]!=region[i])||(i+W<land.length&&land[i+W]&&region[i+W]!=region[i]); }

  static BufferedImage oreMap(int w){
    var img=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB);
    for(int i=0;i<land.length;i++){ int rgb;
      if(!land[i]) rgb=seaRGB(i);
      else { int best=-1; double bestV=1;
        for(int k=0;k<9;k++){ double v=rich[k][i]/SIGNATURE[k]; if(v>bestV){bestV=v;best=k;} }
        rgb=best<0?0x9C978A:ORE_RGB[best];
        if(best==0) rgb=0x55524E;
        rgb=shade(rgb,i);
        // Collision belts: diagonal hatching.
        if(suture[i]>.45 && (((i%W)+(i/W))%7)<2) rgb=0xFFE27A;
        if(pipe[i]>.5 && (((i%W)-(i/W))&3)==0) rgb=0x9FFFFA;
        if(border(i)) rgb=0x1A1A1A; }
      img.setRGB(i%W,i/W,rgb); }
    return img;
  }

  static BufferedImage heat(int k,int sub){
    int w=W/sub, hh=H/sub; var img=new BufferedImage(w,hh,BufferedImage.TYPE_INT_RGB);
    for(int y=0;y<hh;y++)for(int x=0;x<w;x++){ int i=(y*sub)*W+x*sub; int rgb;
      if(!land[i]) rgb=0x22324A;
      else { double r=rich[k][i];
        if(r<.05) rgb=0x3A3A3A;
        else if(r<1) rgb=mix(0x4A4A4A,0xB8B4A8,r);
        else rgb=mix(0xB8B4A8,ORE_RGB[k]==0x2E2E2E?0x111111:ORE_RGB[k],Math.min(1,(r-1)/1.6));
        rgb=shade(rgb,i); }
      img.setRGB(x,y,rgb); }
    return img;
  }
  static int mix(int a,int b,double t){ t=Math.clamp(t,0,1); int r=(int)(((a>>16)&255)*(1-t)+((b>>16)&255)*t), g=(int)(((a>>8)&255)*(1-t)+((b>>8)&255)*t), bl=(int)((a&255)*(1-t)+(b&255)*t); return (r<<16)|(g<<8)|bl; }

  static BufferedImage livingMap(){
    var img=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB);
    for(int i=0;i<land.length;i++){ int rgb;
      if(!land[i]) rgb=seaRGB(i);
      else { rgb=shade(CATS.get(LIVING[Math.min(region[i],31)][0]).rgb(),i); if(border(i)) rgb=0x1A1A1A; }
      img.setRGB(i%W,i/W,rgb); }
    return img;
  }

  /** Connected land pieces of one region, largest first: {region, size, labelX, labelY}. */
  static List<int[]> pieces(){
    int[] seen=new int[land.length]; List<int[]> out=new ArrayList<>(); int[] stack=new int[land.length];
    for(int s=0;s<land.length;s++){ if(!land[s]||seen[s]!=0) continue; int r=region[s], sp=0, size=0; long sx=0,sz=0;
      stack[sp++]=s; seen[s]=1; List<Integer> cells=new ArrayList<>();
      while(sp>0){ int i=stack[--sp]; size++; sx+=i%W; sz+=i/W; if(size%7==0)cells.add(i);
        int ix=i%W; int[] nb={ix>0?i-1:-1, ix<W-1?i+1:-1, i-W, i+W};
        for(int j:nb) if(j>=0&&j<land.length&&land[j]&&seen[j]==0&&region[j]==r){seen[j]=1;stack[sp++]=j;} }
      if(size<1800||r<0||r>31) continue;
      double cx=(double)sx/size, cz=(double)sz/size; int best=s; double bd=1e18;
      for(int i:cells){ double d=Math.pow(i%W-cx,2)+Math.pow(i/W-cz,2); if(d<bd){bd=d;best=i;} }
      out.add(new int[]{r,size,best%W,best/W}); }
    out.sort((p,q)->q[1]-p[1]); return out;
  }

  static String oreLine(int r){
    List<int[]> l=new ArrayList<>();
    for(Ore o:Ore.values()){ double v=OreProvinces.richnessTable(r,o); if(v>=1) l.add(new int[]{o.ordinal(),(int)Math.round(v*10)}); }
    l.sort((p,q)->q[1]-p[1]); StringBuilder s=new StringBuilder();
    for(int[] e:l){ if(s.length()>0)s.append(" · "); s.append(ORE_LABEL[e[0]]).append(e[1]>=25?" +++":e[1]>=15?" ++":" +"); }
    return s.length()==0?"lean ground":s.toString();
  }

  static void labels(Graphics2D g,int ox,int oy,boolean ores){
    List<Rectangle> used=new ArrayList<>(); Set<Integer> labelled=new HashSet<>(); Map<Integer,List<int[]>> at=new HashMap<>();
    Font bold=new Font("SansSerif",Font.BOLD,13), small=new Font("SansSerif",Font.PLAIN,11);
    for(int[] p:pieces()){ int r=p[0]; boolean first=labelled.add(r);
      String a=NAMES[r], b=ores?oreLine(r):LIVING[r][1]; if(!first) b=null;
      if(!first && (p[1]<6000 || at.get(r).stream().anyMatch(q->Math.hypot(q[0]-p[2],q[1]-p[3])<420))) continue;
      at.computeIfAbsent(r,k->new ArrayList<>()).add(new int[]{p[2],p[3]});
      g.setFont(bold); int wa=g.getFontMetrics().stringWidth(a); g.setFont(small); int wb=b==null?0:g.getFontMetrics().stringWidth(b);
      int bw=Math.max(wa,wb)+8, bh=b==null?17:31, x=ox+p[2]-bw/2, y=oy+p[3]-bh/2;
      Rectangle rect=new Rectangle(x,y,bw,bh); if(used.stream().anyMatch(q->q.intersects(rect))) continue; used.add(rect);
      g.setColor(new Color(15,18,24,185)); g.fillRoundRect(x,y,bw,bh,6,6);
      g.setColor(Color.WHITE); g.setFont(bold); g.drawString(a,x+4,y+13);
      if(b!=null){ g.setColor(new Color(225,225,200)); g.setFont(small); g.drawString(b,x+4,y+27); } }
  }

  static void axes(Graphics2D g,int ox,int oy){
    g.setFont(new Font("SansSerif",Font.PLAIN,10)); g.setColor(new Color(200,210,220,160));
    for(int x=-4000;x<=8000;x+=2000){ int px=ox+(int)((x-X0)/step); g.drawLine(px,oy+H,px,oy+H+5); g.drawString("X "+x,px-14,oy+H+16); }
    for(int z=-4000;z<=4000;z+=2000){ int pz=oy+(int)((z-Z0)/step); g.drawLine(ox-5,pz,ox,pz); g.drawString("Z "+z,ox-44,pz+4); }
  }

  static BufferedImage oreSheet(){
    int sub=3, tw=W/sub, th=H/sub, LW=300, TW=60+W+LW, TH=90+H+40+3*(th+30)+40;
    var img=new BufferedImage(TW,TH,BufferedImage.TYPE_INT_RGB); var g=img.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setColor(new Color(18,22,28)); g.fillRect(0,0,TW,TH);
    g.setColor(Color.WHITE); g.setFont(new Font("SansSerif",Font.BOLD,24));
    g.drawString("Sundered Sea — ore provinces (0.9.4, Third Mega, in-game X/Z)",50,36);
    g.setFont(new Font("SansSerif",Font.PLAIN,14)); g.setColor(new Color(190,200,210));
    g.drawString("Colour = the ore a district is known for (richness well above vanilla). Grey = only common ores. Hatching = collision belts (gold, copper, redstone). Cyan hatching = Deepeye kimberlite pipes.",50,58);
    g.drawImage(oreMap(W),50,80,null); axes(g,50,80); labels(g,50,80,true);
    int lx=50+W+20, ly=96; g.setFont(new Font("SansSerif",Font.BOLD,14)); g.setColor(Color.WHITE); g.drawString("Province colour",lx,ly); ly+=10;
    g.setFont(new Font("SansSerif",Font.PLAIN,13));
    String[] where={"Heartland, Lanternport, Blackmere","Rustreach, Starfall, Snowpine, Stormcrown","Verdigris, Sunscar, Breezespire, Kharadun",
      "Aurum, Kharadun, Stormcrown, Beryl, belts","Whisperdeep, Sunscar, Pale Hollow, Kharadun","Marblehold, Pale Hollow, Dunesea",
      "Deepeye pipes, Starfall, Whisperdeep","Beryl, Stormcrown, Shiverfjord (peaks)","Geodehaven"};
    for(int k=0;k<9;k++){ ly+=36; g.setColor(new Color(k==0?0x55524E:ORE_RGB[k])); g.fillRect(lx,ly-12,16,16);
      g.setColor(Color.WHITE); g.drawString(ORE_LABEL[k],lx+24,ly); g.setColor(new Color(170,180,190)); g.setFont(new Font("SansSerif",Font.PLAIN,11));
      g.drawString(where[k],lx+24,ly+14); g.setFont(new Font("SansSerif",Font.PLAIN,13)); }
    ly+=36; g.setColor(new Color(0x9C978A)); g.fillRect(lx,ly-12,16,16); g.setColor(Color.WHITE); g.drawString("common ores only",lx+24,ly);
    ly+=40; g.setColor(new Color(190,200,210)); g.setFont(new Font("SansSerif",Font.PLAIN,12));
    for(String s:new String[]{"Labels: + above vanilla, ++ about double,","+++ about triple. Richness also varies by","district (±45%), rises toward summits for","gold, emerald and redstone, and follows","the collision belts across regions.","","Large copper and iron veins only form","where that metal is at least 1.4×.","","Rare ores elsewhere are absent:","diamonds only in Deepeye, Starfall,","Whisperdeep, Geodehaven and Pyre."}){ g.drawString(s,lx,ly); ly+=16; }
    int y0=80+H+50; g.setFont(new Font("SansSerif",Font.BOLD,16)); g.setColor(Color.WHITE);
    g.drawString("Each ore: dark = absent, light grey = below vanilla, colour = richer than vanilla",50,y0-12);
    for(int k=0;k<9;k++){ int x=50+(k%3)*(tw+10), y=y0+(k/3)*(th+30);
      g.drawImage(heat(k,sub),x,y+8,null); g.setFont(new Font("SansSerif",Font.BOLD,13)); g.setColor(Color.WHITE); g.drawString(ORE_LABEL[k],x,y+4); }
    g.dispose(); return img;
  }

  static BufferedImage livingSheet(){
    int LW=320, TW=60+W+LW, TH=90+H+60;
    var img=new BufferedImage(TW,TH,BufferedImage.TYPE_INT_RGB); var g=img.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setColor(new Color(18,22,28)); g.fillRect(0,0,TW,TH);
    g.setColor(Color.WHITE); g.setFont(new Font("SansSerif",Font.BOLD,24));
    g.drawString("Sundered Sea — living resources by region (proposal, not in the game yet)",50,36);
    g.setFont(new Font("SansSerif",Font.PLAIN,14)); g.setColor(new Color(190,200,210));
    g.drawString("What would grow, breed or be harvested natively in each region. Outside its home a crop or sapling would not grow.",50,58);
    g.drawImage(livingMap(),50,80,null); axes(g,50,80); labels(g,50,80,false);
    int lx=50+W+20, ly=96; g.setFont(new Font("SansSerif",Font.BOLD,14)); g.setColor(Color.WHITE); g.drawString("Native category",lx,ly); ly+=8;
    g.setFont(new Font("SansSerif",Font.PLAIN,13));
    for(Cat c:CATS.values()){ ly+=24; g.setColor(new Color(c.rgb())); g.fillRect(lx,ly-12,16,16); g.setColor(Color.WHITE); g.drawString(c.name(),lx+24,ly); }
    g.dispose(); return img;
  }
}
