package com.witcheryport;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryCreativeTabs;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryFluids;
import com.witcheryport.registry.WitcheryMenus;
import com.witcheryport.registry.WitcheryItems;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

@Mod(Witchery.MODID)
public class Witchery {
    public static final String MODID = "witchery";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Witchery(IEventBus modEventBus, ModContainer modContainer) {
        WitcheryBlocks.BLOCKS.register(modEventBus);
        WitcheryItems.ITEMS.register(modEventBus);
        WitcheryCreativeTabs.TABS.register(modEventBus);
        WitcheryEffects.EFFECTS.register(modEventBus);
        WitcheryFluids.FLUID_TYPES.register(modEventBus);
        WitcheryFluids.FLUIDS.register(modEventBus);
        WitcheryBlockEntities.TYPES.register(modEventBus);
        WitcheryMenus.MENUS.register(modEventBus);
        WitcheryComponents.COMPONENTS.register(modEventBus);
        com.witcheryport.worldgen.WitcheryStructures.register(modEventBus);
        com.witcheryport.registry.WitcheryVillagers.register(modEventBus);
        com.witcheryport.registry.WitcheryRecipes.SERIALIZERS.register(modEventBus);
        com.witcheryport.registry.WitcheryRecipes.CONDITIONS.register(modEventBus);
        com.witcheryport.curse.Curses.ATTACHMENTS.register(modEventBus);
        com.witcheryport.coven.Coven.ATTACHMENTS.register(modEventBus);
        com.witcheryport.brew.BrewSkill.ATTACHMENTS.register(modEventBus);
        com.witcheryport.familiar.Familiar.ATTACHMENTS.register(modEventBus);
        com.witcheryport.infusion.Infusions.ATTACHMENTS.register(modEventBus);
        com.witcheryport.infusion.SpellKnowledge.ATTACHMENTS.register(modEventBus);
        com.witcheryport.infusion.OtherwherePowers.ATTACHMENTS.register(modEventBus);
        com.witcheryport.infusion.InfernalPowers.ATTACHMENTS.register(modEventBus);
        com.witcheryport.dimension.Dreaming.ATTACHMENTS.register(modEventBus);
        com.witcheryport.dimension.Torment.ATTACHMENTS.register(modEventBus);
        com.witcheryport.dimension.TormentGenerator.GENERATORS.register(modEventBus);
        com.witcheryport.dimension.MirrorGenerator.GENERATORS.register(modEventBus);
        com.witcheryport.dimension.MirrorWorld.ATTACHMENTS.register(modEventBus);
        com.witcheryport.ritual.RiteState.ATTACHMENTS.register(modEventBus);
        com.witcheryport.ritual.DroppedStoneRites.ATTACHMENTS.register(modEventBus);
        com.witcheryport.vampire.Vampirism.ATTACHMENTS.register(modEventBus);
        com.witcheryport.werewolf.WerewolfPlayer.ATTACHMENTS.register(modEventBus);
        com.witcheryport.entity.WitchHunter.ATTACHMENTS.register(modEventBus);
        com.witcheryport.item.GoblinClothesEvents.ATTACHMENTS.register(modEventBus);
        com.witcheryport.item.RubySlippers.ATTACHMENTS.register(modEventBus);
        com.witcheryport.item.MysticBranchItem.ATTACHMENTS.register(modEventBus);
        com.witcheryport.trade.CreatureMerchant.ATTACHMENTS.register(modEventBus);
        com.witcheryport.prediction.Predictions.ATTACHMENTS.register(modEventBus);
        WitcheryEntities.ENTITIES.register(modEventBus);
        modEventBus.addListener(this::registerDispenserBehavior);
        modEventBus.addListener(WitcheryBlockEntities::registerAutomation);

        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    private void registerDispenserBehavior(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            net.minecraft.world.level.block.DispenserBlock.registerProjectileBehavior(WitcheryItems.ALL.get("dupgrenade").get());
            com.witcheryport.item.BrewBottleItem.registerDispenserBehavior();
        });
    }
}
