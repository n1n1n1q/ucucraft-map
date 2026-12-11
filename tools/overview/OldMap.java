import sea.*; import java.awt.image.BufferedImage; import javax.imageio.ImageIO; import java.io.File;
public class OldMap { public static void main(String[] a)throws Exception{
  String[] land={"plains","forest","windswept_hills","swamp","birch_forest","frozen_peaks","snowy_taiga","taiga","eroded_badlands","desert","savanna","windswept_gravelly_hills","badlands","stony_peaks","jagged_peaks","windswept_forest","stony_shore","dark_forest","plains","badlands","windswept_hills","badlands","windswept_gravelly_hills","jungle","beach","pale_garden","windswept_hills","mangrove_swamp","mushroom_fields","windswept_hills","ice_spikes","stony_shore"};
  int div=4,W=Integer.parseInt(a[1]),H=W*3/4; boolean mega=true; double step=(TerrainMap.WIDTH*16.0/div)/W; int x0=TerrainMap.X0/div,z0=TerrainMap.Z0/div;
  var img=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB);
  for(int iz=0;iz<H;iz++)for(int ix=0;ix<W;ix++){int x=(int)(x0+ix*step+step/2),z=(int)(z0+iz*step+step/2);
    float h=MapLayout.height(x,z,mega,div); int mx=MapLayout.mapX(x,z,div),mz=MapLayout.mapZ(x,z,div); int rgb;
    if(h<62.5) rgb=Colors.ocean(TerrainMap.ocean(mx,mz),h);
    else { rgb=Colors.C.get(land[MapLayout.climateBiome(mx,mz,h)]); rgb=Colors.shade(rgb,Math.clamp(.9+(MapLayout.height(x,z-(int)step,mega,div)-h)*.05,.6,1.15)); }
    img.setRGB(ix,iz,rgb);}
  ImageIO.write(img,"png",new File(a[0])); }}
