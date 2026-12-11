package sea.trees;

import java.util.Map;

/**
 * Which trees grow where: each wooded biome belongs to a group, and the group says which
 * species makes its regular and big trees, how often a tree is big, and how often a giant
 * stands in it. Pure Java, shared by the worldgen features and the preview tools.
 */
public final class TreeGroups {
    private TreeGroups() {}

    /**
     * @param big     share of trees that are the big tier
     * @param giants  giants per chunk (0 = none in this biome)
     * @param mix     a second species mixed in among the regular trees, and its share
     * @param wet     trees may stand in shallow water
     */
    public record Group(String id, TreeSpecies.Species species, double big, double giants,
                        TreeSpecies.Species mix, double mixShare, boolean wet) {}

    static Group g(String id, TreeSpecies.Species sp, double big, double giants) { return new Group(id, sp, big, giants, null, 0, false); }

    /** Biome id (without namespace) to its group. */
    public static final Map<String, Group> BY_BIOME = Map.ofEntries(
        Map.entry("forest", new Group("forest", TreeSpecies.Species.OAK, .2, 1 / 12.0, TreeSpecies.Species.BIRCH, .2, false)),
        Map.entry("flower_forest", new Group("forest", TreeSpecies.Species.OAK, .2, 1 / 12.0, TreeSpecies.Species.BIRCH, .15, false)),
        Map.entry("plains", g("plains", TreeSpecies.Species.OAK, .6, 1 / 40.0)),
        Map.entry("sunflower_plains", g("plains", TreeSpecies.Species.OAK, .6, 1 / 40.0)),
        Map.entry("meadow", new Group("plains", TreeSpecies.Species.OAK, .4, 1 / 40.0, TreeSpecies.Species.BIRCH, .3, false)),
        Map.entry("birch_forest", g("birch", TreeSpecies.Species.BIRCH, .25, 0)),
        Map.entry("old_growth_birch_forest", g("birch", TreeSpecies.Species.BIRCH, .6, 1 / 8.0)),
        Map.entry("dappled_forest", g("dappled", TreeSpecies.Species.POPLAR, .25, 1 / 10.0)),
        Map.entry("dark_forest", new Group("dark", TreeSpecies.Species.DARK_OAK, .33, 1 / 8.0, TreeSpecies.Species.MUSHROOM, .06, false)),
        Map.entry("pale_garden", g("pale", TreeSpecies.Species.PALE_OAK, .33, 1 / 8.0)),
        Map.entry("cherry_grove", g("cherry", TreeSpecies.Species.CHERRY, .25, 1 / 10.0)),
        Map.entry("swamp", new Group("swamp", TreeSpecies.Species.SWAMP_OAK, .25, 1 / 10.0, null, 0, true)),
        Map.entry("mangrove_swamp", new Group("mangrove", TreeSpecies.Species.MANGROVE, .25, 1 / 8.0, null, 0, true)),
        Map.entry("taiga", g("taiga", TreeSpecies.Species.SPRUCE, .17, 0)),
        Map.entry("old_growth_spruce_taiga", g("taiga", TreeSpecies.Species.SPRUCE, .5, 1 / 5.0)),
        Map.entry("old_growth_pine_taiga", new Group("pine", TreeSpecies.Species.PINE, .6, 1 / 6.0, TreeSpecies.Species.SPRUCE, .3, false)),
        Map.entry("snowy_taiga", g("snowy", TreeSpecies.Species.SPRUCE, .15, 0)),
        Map.entry("grove", g("snowy", TreeSpecies.Species.SPRUCE, .25, 1 / 12.0)),
        Map.entry("snowy_plains", g("snowy", TreeSpecies.Species.SPRUCE, .1, 0)),
        Map.entry("windswept_hills", g("windswept", TreeSpecies.Species.WINDSWEPT, .15, 1 / 16.0)),
        Map.entry("windswept_forest", g("windswept", TreeSpecies.Species.WINDSWEPT, .25, 1 / 16.0)),
        Map.entry("windswept_gravelly_hills", g("windswept", TreeSpecies.Species.WINDSWEPT, .1, 0)),
        Map.entry("savanna", g("savanna", TreeSpecies.Species.ACACIA, .25, 1 / 14.0)),
        Map.entry("savanna_plateau", g("savanna", TreeSpecies.Species.ACACIA, .25, 1 / 14.0)),
        Map.entry("windswept_savanna", g("savanna", TreeSpecies.Species.ACACIA, .2, 1 / 20.0)),
        Map.entry("wooded_badlands", g("badlands", TreeSpecies.Species.DRY_OAK, .2, 1 / 20.0)),
        Map.entry("jungle", g("jungle", TreeSpecies.Species.JUNGLE, .3, 1 / 6.0)),
        Map.entry("sparse_jungle", g("jungle", TreeSpecies.Species.JUNGLE, .2, 0)),
        Map.entry("bamboo_jungle", g("jungle", TreeSpecies.Species.JUNGLE, .2, 0)),
        Map.entry("mushroom_fields", g("mushroom", TreeSpecies.Species.MUSHROOM, .33, 1 / 10.0))
    );

    /** Vanilla placed features whose trees these groups replace. */
    public static final String[] REPLACED = {
        "trees_birch_and_oak_leaf_litter", "trees_birch", "birch_tall", "trees_flower_forest", "dark_forest_vegetation",
        "pale_garden_vegetation", "trees_plains", "trees_meadow", "trees_cherry", "trees_swamp", "trees_mangrove",
        "trees_windswept_forest", "trees_windswept_hills", "trees_taiga", "trees_old_growth_spruce_taiga",
        "trees_old_growth_pine_taiga", "trees_snowy", "trees_grove", "trees_dappled_forest", "trees_jungle",
        "trees_sparse_jungle", "bamboo_vegetation", "trees_savanna", "trees_windswept_savanna", "trees_badlands",
        "mushroom_island_vegetation"};

    public static Group of(String biomeId) {
        int colon = biomeId.indexOf(':');
        return BY_BIOME.get(colon < 0 ? biomeId : biomeId.substring(colon + 1));
    }

    /** Snowy groups whose regular trees get no snow of their own (the game adds it later). */
    public static boolean snowy(String group) { return group.equals("snowy"); }
}
