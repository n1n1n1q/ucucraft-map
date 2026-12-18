package sea;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

public final class SunderedSea implements ModInitializer {
    @Override public void onInitialize() {
        Registry.register(BuiltInRegistries.DENSITY_FUNCTION_TYPE, Identifier.parse("sundered_sea:map"), MapDensity.CODEC);
        Registry.register(BuiltInRegistries.MATERIAL_RULE_TYPE, Identifier.parse("sundered_sea:regional"), RegionalSurface.CODEC);
        Registry.register(BuiltInRegistries.BIOME_SOURCE, Identifier.parse("sundered_sea:map"), MapBiomes.CODEC);
        Registry.register(BuiltInRegistries.MATERIAL_RULE_TYPE, Identifier.parse("sundered_sea:vein_gate"), VeinGate.CODEC);
        Registry.register(BuiltInRegistries.PLACEMENT_MODIFIER_TYPE, Identifier.parse("sundered_sea:ore_province"), OrePlacement.CODEC);
        Registry.register(BuiltInRegistries.FEATURE_TYPE, Identifier.parse("sundered_sea:monument_base"), MonumentBaseFeature.CODEC);
        VentFeature.register();
        TreeFeature.register();
        GiantTreeFeature.register(); PalmFeature.register(); WinterShoreFeature.register();
        Quicksand.register();
    }
}
