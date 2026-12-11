import sea.*; import sea.MapClimate.LandBiome; import java.awt.*; import java.awt.image.BufferedImage; import javax.imageio.ImageIO; import java.io.File; import java.util.*;
public class Zoom {
  static final int DIV=4; static final boolean MEGA=true;
  interface Pred { boolean ok(int x,int z,float h,float b); }
  static int[] find(Pred p,int skip){ int n=0; for(int z=-2900;z<2900;z+=23)for(int x=-3900;x<6000;x+=23){ float b=MapLayout.baseHeight(x,z,MEGA,DIV); if(b<62.5)continue; float h=MapLayout.height(x,z,MEGA,DIV); if(p.ok(x,z,h,b) && n++==skip) return new int[]{x,z}; } return null; }
  static BufferedImage panel(int cx,int cz,int size,String title){
    int S=360; double step=size/(double)S; var img=new BufferedImage(S,S+22,BufferedImage.TYPE_INT_RGB); var g=img.createGraphics();
    g.setColor(new Color(18,22,28)); g.fillRect(0,0,S,S+22);
    for(int iz=0;iz<S;iz++)for(int ix=0;ix<S;ix++){ int x=(int)(cx-size/2+ix*step), z=(int)(cz-size/2+iz*step);
      float h=MapLayout.height(x,z,MEGA,DIV), b=MapLayout.baseHeight(x,z,MEGA,DIV);
      double dx=MapLayout.height(x+1,z,MEGA,DIV)-MapLayout.height(x-1,z,MEGA,DIV), dz=MapLayout.height(x,z+1,MEGA,DIV)-MapLayout.height(x,z-1,MEGA,DIV);
      double shade=Math.clamp(.85+(-dx-dz)*.09,.35,1.25);
      int rgb;
      if(h<62.5) rgb= b<62.5? 0x2B5C99 : 0x3A86D0;
      else { rgb=Colors.C.get(MapLayout.landBiome(x,z,MEGA,DIV).id.substring(10)); double lift=Math.clamp((h-64)/300.,0,.35); rgb=Colors.shade(rgb,1-lift*.5+lift); rgb=Colors.shade(rgb,shade); }
      if(h>=62.5 && MapLayout.tunnel(x,z,MEGA,DIV)<1) rgb=(rgb&0xFEFEFE)/2+0x40007F;
      img.setRGB(ix,iz+22,rgb);}
    g.setColor(Color.WHITE); g.setFont(new Font("SansSerif",Font.BOLD,13)); g.drawString(title,6,15); g.dispose(); return img; }
  public static void main(String[] a)throws Exception{
    var sites=new LinkedHashMap<String,int[]>();
    sites.put("Jungle pillars", find((x,z,h,b)->h-b>60,3));
    sites.put("Canyon (badlands)", find((x,z,h,b)->b-h>14 && MapLayout.landBiome(x,z,MEGA,DIV).badlands(),2));
    sites.put("Dunes (desert)", find((x,z,h,b)->MapLayout.landBiome(x,z,MEGA,DIV)==LandBiome.DESERT && b>75,40));
    sites.put("Plateaus and buttes", find((x,z,h,b)->h-b>24 && h-b<50 && MapLayout.landBiome(x,z,MEGA,DIV).badlands(),5));
    sites.put("Wetland ponds", find((x,z,h,b)->h<60 && b>63.5,30));
    sites.put("Underground river (violet = tunnel)", find((x,z,h,b)->MapLayout.tunnel(x,z,MEGA,DIV)<.3 && h>120,6));
    sites.put("Mountain range and valleys", find((x,z,h,b)->h>420,0));
    sites.put("Eastreach spine (extension)", new int[]{(int)((TerrainMap.X0+2315*16)/DIV),(int)((TerrainMap.Z0+700*16)/DIV)});
    int cols=4, S=360, gap=8; var out=new BufferedImage(cols*(S+gap)+gap,2*(S+22+gap)+gap+30,BufferedImage.TYPE_INT_RGB); var g=out.createGraphics();
    g.setColor(new Color(18,22,28)); g.fillRect(0,0,out.getWidth(),out.getHeight());
    g.setColor(Color.WHITE); g.setFont(new Font("SansSerif",Font.BOLD,18)); g.drawString("Sundered Sea 0.9.0 landforms — Quarter Mega, top-down height samples, hill-shaded (panels 512 blocks; ponds 192; extension 1,536)",gap,22);
    int i=0; for(var e:sites.entrySet()){ int[] s=e.getValue(); String t=e.getKey()+(s==null?" (not found)":" @ "+s[0]+", "+s[1]);
      System.out.println(t); var p=s==null?new BufferedImage(S,S+22,1):panel(s[0],s[1],e.getKey().startsWith("Eastreach")?1536:e.getKey().startsWith("Wetland")?192:512,t);
      g.drawImage(p,gap+(i%cols)*(S+gap),30+gap+(i/cols)*(S+22+gap),null); i++; }
    g.dispose(); ImageIO.write(out,"png",new File(a[0])); }}
