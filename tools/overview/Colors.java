import java.util.*;
public class Colors {
  public static final LinkedHashMap<String,Integer> C=new LinkedHashMap<>();
  static void c(String n,int rgb){C.put(n,rgb);}
  static {
    c("ice_spikes",0xB4E1FF);c("snowy_plains",0xF2F6FA);c("snowy_beach",0xE8E2C8);c("snowy_taiga",0x9FB8B0);c("grove",0xC5D9CF);
    c("snowy_slopes",0xD8E2EE);c("frozen_peaks",0xA8C0E0);c("jagged_peaks",0x7F90B5);
    c("taiga",0x2F6B55);c("old_growth_spruce_taiga",0x1E4A3A);c("old_growth_pine_taiga",0x5B6A3A);
    c("dappled_forest",0xE8782A);c("forest",0x2E8B2E);c("birch_forest",0x7DBA5A);c("old_growth_birch_forest",0xA5D17A);
    c("flower_forest",0xD27BC8);c("dark_forest",0x1F4A1A);c("pale_garden",0xB7B9B0);
    c("plains",0x9CCB5A);c("sunflower_plains",0xE6D84A);c("meadow",0x6FD6A8);c("cherry_grove",0xF4A8C8);
    c("swamp",0x52703C);c("mangrove_swamp",0x2A5A4A);
    c("windswept_hills",0x7A8A7A);c("windswept_forest",0x4E6E5A);c("windswept_gravelly_hills",0x8E8A86);c("stony_peaks",0x9C948A);c("stony_shore",0x666666);
    c("savanna",0xBDB25F);c("savanna_plateau",0xA79D4A);c("windswept_savanna",0xC9A86A);c("desert",0xF0DC9A);
    c("badlands",0xA0402A);c("wooded_badlands",0x8E6A3A);c("eroded_badlands",0xFF3A2A);
    c("sparse_jungle",0x5EB43E);c("jungle",0x1E9A1E);c("bamboo_jungle",0x86D23A);c("beach",0xF5EBB0);c("mushroom_fields",0xB06AC8);
  }
  public static int ocean(int cls,float h){ int rgb= cls==5? 0x3A7BD5 : new int[]{0x6A8FB8,0x3D6699,0x2B5C99,0x2A7AAA,0x1E9AB0}[Math.min(cls,4)]; return h<38?(rgb>>1)&0x7F7F7F:rgb; }
  public static int shade(int rgb,double s){ return ((int)Math.min(255,((rgb>>16)&255)*s)<<16)|((int)Math.min(255,((rgb>>8)&255)*s)<<8)|(int)Math.min(255,(rgb&255)*s); }
}
