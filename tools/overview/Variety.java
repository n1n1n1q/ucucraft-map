import sea.*; import sea.MapClimate.LandBiome; import java.awt.Color; import java.awt.Font; import java.awt.image.BufferedImage; import javax.imageio.ImageIO; import java.io.File; import java.util.*;
/** Landform variety sheet: several patterns per landform type, found by the same selectors Landforms uses. */
public class Variety {
  static final int DIV=3; static final boolean MEGA=true; static final double VS=Math.sqrt(1.0/DIV)*1.6;
  static final int X0=-16384*1/DIV+200, X1=24576/DIV-200, Z0=-12288/DIV+200, Z1=12288/DIV-200;
  // Copies of Landforms' private hash helpers, so variant choices match the generator.
  static long hash(long x,long z,long salt){ long h=x*0x9E3779B97F4A7C15L^z*0xC2B2AE3D27D4EB4FL^salt*0x165667B19E3779F9L; h^=h>>>31; h*=0xBF58476D1CE4E5B9L; h^=h>>>29; return h; }
  static double unit(long hash,int i){ long h=hash+i*0x9E3779B97F4A7C15L; h^=h>>>33; h*=0xFF51AFD7ED558CCDL; h^=h>>>33; h*=0xC4CEB9FE1A85EC53L; h^=h>>>33; return (h>>>11)*0x1.0p-53; }
  static double n(double x,double z,long s){ return TerrainDetail.noise(x,z,s); }
  static int mx(int x,int z){ return MapLayout.mapX(x,z,DIV); } static int mz(int x,int z){ return MapLayout.mapZ(x,z,DIV); }
  static LandBiome biome(int x,int z){ return MapLayout.landBiome(x,z,MEGA,DIV); }
  static boolean canyonCountry(int x,int z){ LandBiome b=biome(x,z); if(Landforms.onCone(mx(x,z),mz(x,z)))return false; return b.badlands()||b==LandBiome.DESERT||b==LandBiome.SAVANNA_PLATEAU||b==LandBiome.SAVANNA||b==LandBiome.WINDSWEPT_SAVANNA||(Landforms.dryCountry(b)); }
  record Site(String title,int x,int z,int size){}

  static BufferedImage panel(Site s,int S){
    var img=new BufferedImage(S,S+20,BufferedImage.TYPE_INT_RGB); var g=img.createGraphics();
    g.setColor(new Color(18,22,28)); g.fillRect(0,0,S,S+20);
    double step=s.size/(double)S, e=Math.max(1,step);
    for(int iz=0;iz<S;iz++)for(int ix=0;ix<S;ix++){ int x=(int)Math.round(s.x-s.size/2.+ix*step), z=(int)Math.round(s.z-s.size/2.+iz*step);
      float h=MapLayout.height(x,z,MEGA,DIV), b=MapLayout.baseHeight(x,z,MEGA,DIV);
      double dx=(MapLayout.height((int)(x+e),z,MEGA,DIV)-h)/e, dz=(MapLayout.height(x,(int)(z+e),MEGA,DIV)-h)/e;
      double shade=Math.clamp(.9+(-dx-dz)*.22,.3,1.3);
      int rgb;
      if(h<62.5) rgb= b<62.5? 0x2B5C99 : 0x3A86D0;
      else { Integer c=Colors.C.get(biome(x,z).id.substring(10)); rgb=c==null?0x888888:c; double lift=Math.clamp((h-64)/400.,0,.35); rgb=Colors.shade(rgb,1+lift*.5); rgb=Colors.shade(rgb,shade); }
      img.setRGB(ix,iz+20,rgb);}
    g.setColor(Color.WHITE); g.setFont(new Font("SansSerif",Font.BOLD,12)); g.drawString(s.title,5,14);
    g.setColor(new Color(255,255,255,150)); g.setFont(new Font("SansSerif",Font.PLAIN,10)); g.drawString(s.x+", "+s.z+"  ("+s.size+" blocks)",5,S+16); g.dispose(); return img; }

  interface Test { boolean ok(int x,int z,float h,float b); }
  /** First grid point matching the test, skipping points near already-chosen sites. */
  static Site scan(String title,int size,int stride,Test t,List<Site> taken){
    for(int z=Z0;z<Z1;z+=stride)for(int x=X0;x<X1;x+=stride){ float b=MapLayout.baseHeight(x,z,MEGA,DIV); if(b<62.5)continue;
      boolean near=false; for(Site o:taken)if(Math.hypot(o.x-x,o.z-z)<450)near=true; if(near)continue;
      float h=MapLayout.height(x,z,MEGA,DIV); if(t.ok(x,z,h,b)){ Site s=new Site(title,x,z,size); taken.add(s); return s; } }
    return new Site(title+" (not found)",0,0,size); }

  /** Dune scans may sit closer together: desert is scarce. */
  static Site scanD(String t,int size,int stride,Test test,List<Site> taken){ var sub=new ArrayList<Site>(); for(Site o:taken)if(!o.title.startsWith("Dunes"))sub.add(o); Site s=scan(t,size,stride,(x,z,h,b)->{ for(Site o:taken)if(o.title.startsWith("Dunes")&&Math.hypot(o.x-x,o.z-z)<420)return false; return test.ok(x,z,h,b);},sub); if(!s.title.endsWith("(not found)"))taken.add(s); return s; }
  public static void main(String[] a)throws Exception{
    var rows=new ArrayList<List<Site>>(); var taken=new ArrayList<Site>();
    // Buttes: five shapes, chosen per 150-block cell.
    String[] bk={"Butte: two-tier caprock","Butte: long mesa","Butte: hoodoo spire","Butte: ragged","Butte: three-tier"};
    Site[] butte=new Site[5];
    for(int cz=Z0/150;cz<Z1/150;cz++)for(int cx=X0/150;cx<X1/150;cx++){ long hs=hash(cx,cz,941); if(unit(hs,0)>.38)continue;
      double k=unit(hs,5); int i=k<.3?0:k<.5?1:k<.65?2:k<.82?3:4; if(butte[i]!=null)continue;
      int px=(int)(cx*150+30+unit(hs,1)*90), pz=(int)(cz*150+30+unit(hs,2)*90);
      if(MapLayout.baseHeight(px,pz,MEGA,DIV)<70 || !Landforms.dryCountry(biome(px,pz)) || TerrainMap.height(mx(px,pz),mz(px,pz))<84)continue;
      if(MapLayout.height(px,pz,MEGA,DIV)-MapLayout.height(px+70,pz+70,MEGA,DIV)<14)continue;
      butte[i]=new Site(bk[i],px,pz,220); }
    rows.add(Arrays.asList(butte));
    // Jungle pillars: four kinds, chosen per 52-block cell.
    String[] pk={"Pillar: single tower","Pillar: spire cluster","Pillar: rock fin","Pillar: stepped tower"};
    Site[] pil=new Site[4];
    for(int cz=Z0/52;cz<Z1/52;cz++)for(int cx=X0/52;cx<X1/52;cx++){ long hs=hash(cx,cz,980); if(unit(hs,0)>.5)continue;
      double k=unit(hs,6); int i=k<.4?0:k<.65?1:k<.82?2:3; if(pil[i]!=null)continue;
      int px=(int)(cx*52+10+unit(hs,1)*32), pz=(int)(cz*52+10+unit(hs,2)*32);
      float b=MapLayout.baseHeight(px,pz,MEGA,DIV); if(b<64)continue;
      LandBiome pb=biome(px,pz); if(pb!=LandBiome.JUNGLE && pb!=LandBiome.BAMBOO_JUNGLE && pb!=LandBiome.SPARSE_JUNGLE)continue;
      float top=0; for(int d=-8;d<=8;d+=2)for(int e=-8;e<=8;e+=2)top=Math.max(top,MapLayout.height(px+d,pz+e,MEGA,DIV));
      if(top-b<45)continue;
      pil[i]=new Site(pk[i],px,pz,128); }
    rows.add(Arrays.asList(pil));
    // Dune fields.
    Test desert=(x,z,h,b)->biome(x,z)==LandBiome.DESERT && TerrainMap.height(mx(x,z),mz(x,z))>74;
    var duneRow=List.of(
      scanD("Dunes: transverse ridges",420,37,(x,z,h,b)->desert.ok(x,z,h,b) && java.lang.Math.abs(n(mx(x,z)/1500.,mz(x,z)/1500.,964))<.15 && n(mx(x,z)/1500.,mz(x,z)/1500.,965)<.15,taken),
      scanD("Dunes: seif (linear)",420,37,(x,z,h,b)->desert.ok(x,z,h,b) && n(mx(x,z)/1500.,mz(x,z)/1500.,964)>.38,taken),
      scanD("Dunes: barchan crescents",420,37,(x,z,h,b)->desert.ok(x,z,h,b) && n(mx(x,z)/1500.,mz(x,z)/1500.,964)<-.3 && n(mx(x,z)/1500.,mz(x,z)/1500.,965)<.15,taken),
      scanD("Dunes: star dunes",420,37,(x,z,h,b)->desert.ok(x,z,h,b) && n(mx(x,z)/1500.,mz(x,z)/1500.,965)>.38 && n(mx(x,z)/1500.,mz(x,z)/1500.,964)<.12,taken));
    // Canyons: style noise decides stepped, slot, box or V-shaped walls.
    rows.add(List.of(
      scan("Canyon: stepped",420,13,(x,z,h,b)->canyonCountry(x,z) && b-h>16 && java.lang.Math.abs(n(mx(x,z)/2400.,mz(x,z)/2400.,954))<.22 && n(mx(x,z)/1800.,mz(x,z)/1800.,955)<.18,taken),
      scan("Canyon: slot",420,13,(x,z,h,b)->canyonCountry(x,z) && b-h>18 && n(mx(x,z)/2400.,mz(x,z)/2400.,954)>.4,taken),
      scan("Canyon: box",420,13,(x,z,h,b)->canyonCountry(x,z) && b-h>16 && n(mx(x,z)/2400.,mz(x,z)/2400.,954)<-.33,taken),
      scan("Canyon: V gorge",420,19,(x,z,h,b)->canyonCountry(x,z) && b-h>22 && java.lang.Math.abs(n(mx(x,z)/2400.,mz(x,z)/2400.,954))<.2 && n(mx(x,z)/1800.,mz(x,z)/1800.,955)>.42,taken)));
    rows.add(duneRow);
    // Plateaus, wetlands, highlands, rivers and coast.
    int gx=(int)((TerrainMap.X0+1100*16)/DIV), gz=(int)((TerrainMap.Z0+628*16)/DIV);
    rows.add(List.of(
      scan("Cuesta: tilted plateau tiers",700,41,(x,z,h,b)->h-b>18 && Landforms.dryCountry(biome(x,z)) && n(mx(x,z)/3000.,mz(x,z)/3000.,928)>.48,taken),
      scan("Wetland sloughs",260,17,(x,z,h,b)->h<60.5 && b>63.5 && TerrainMap.height(mx(x,z)+400,mz(x,z))>63 && TerrainMap.height(mx(x,z)-400,mz(x,z))>63 && TerrainMap.height(mx(x,z),mz(x,z)+400)>63 && TerrainMap.height(mx(x,z),mz(x,z)-400)>63 && n(mx(x,z)/1500.,mz(x,z)/1500.,973)>.3,taken),
      new Site("Mega highland tableland (Kharadun)",4192,-149,1500),
      new Site("Great river: Heartwater",gx,gz,1100),
      scan("Stony shore stretch",500,29,(x,z,h,b)->biome(x,z)==LandBiome.STONY_SHORE && Math.abs(z)<1600 && java.lang.Math.abs(h-64)<4 && TerrainMap.height(mx(x,z),mz(x,z))<70,taken)));
    int cols=5, S=300, gap=8; var out=new BufferedImage(cols*(S+gap)+gap,rows.size()*(S+20+gap)+gap+34,BufferedImage.TYPE_INT_RGB); var g=out.createGraphics();
    g.setColor(new Color(18,22,28)); g.fillRect(0,0,out.getWidth(),out.getHeight());
    g.setColor(Color.WHITE); g.setFont(new Font("SansSerif",Font.BOLD,17)); g.drawString("Sundered Sea 0.9.2 landform variety — Third Mega, top-down height samples, hill-shaded",gap,24);
    for(int r=0;r<rows.size();r++)for(int c=0;c<rows.get(r).size();c++){ Site s=rows.get(r).get(c); if(s==null)continue; System.out.println(s);
      g.drawImage(panel(s,S),gap+c*(S+gap),34+gap+r*(S+20+gap),null); }
    g.dispose(); ImageIO.write(out,"png",new File(a[0])); }}
