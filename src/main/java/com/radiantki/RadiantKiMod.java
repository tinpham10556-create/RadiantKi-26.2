package com.radiantki;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
public class RadiantKiMod implements ModInitializer {
    public static final String MOD_ID = "radiantki";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final Item GOD_WAND = registerItem("god_wand", -1);
    public static final Item SKILL_AWAKENING = registerItem("skill_awakening", 0);
    public static final Item SKILL_KIBLAST = registerItem("skill_kiblast", 1);
    public static final Item SKILL_FLIGHT = registerItem("skill_flight", 2);
    public static final Item SKILL_SPIRITBOMB = registerItem("skill_spiritbomb", 3);
    public static final Item VFX_AURA_FLAME = registerVfxItem("vfx_aura_flame");
    public static final Item VFX_GROUND_CRATER = registerVfxItem("vfx_ground_crater");
    public static final Item VFX_PILLAR_BEAM = registerVfxItem("vfx_pillar_beam");
    public static final Item VFX_KAME_BEAM = registerVfxItem("vfx_kame_beam");
    public static final Item VFX_FLIGHT_TRAIL = registerVfxItem("vfx_flight_trail");
    public static final Item VFX_SHOCKWAVE_RING = registerVfxItem("vfx_shockwave_ring");
    public static final Item VFX_SPIRIT_ORB = registerVfxItem("vfx_spirit_orb");
    public static final Item VFX_LIGHTNING_ARC = registerVfxItem("vfx_lightning_arc");
    private static Item registerItem(String name, int fixedSkillId) {
        Identifier id = Identifier.fromNamespaceAndPath(MOD_ID, name);
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
        Item.Properties props = new Item.Properties().setId(key).stacksTo(1);
        Item item = (fixedSkillId < 0) ? new GodWandItem(props, true, 0) : new GodWandItem(props, false, fixedSkillId);
        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }
    private static Item registerVfxItem(String name) {
        Identifier id = Identifier.fromNamespaceAndPath(MOD_ID, name);
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
        Item.Properties props = new Item.Properties().setId(key).stacksTo(1);
        return Registry.register(BuiltInRegistries.ITEM, key, new Item(props));
    }
    @Override
    public void onInitialize() {
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(output -> {
            output.accept(GOD_WAND); output.accept(SKILL_AWAKENING); output.accept(SKILL_KIBLAST); output.accept(SKILL_FLIGHT); output.accept(SKILL_SPIRITBOMB);
        });
        ServerTickEvents.END_SERVER_TICK.register(SkillManager::onServerTick);
        LOGGER.info("Radiant Ki v1.3.0 (Volumetric 3D VFX - Fabric 0.20.1 / MC 26.2) loaded!");
    }
}
