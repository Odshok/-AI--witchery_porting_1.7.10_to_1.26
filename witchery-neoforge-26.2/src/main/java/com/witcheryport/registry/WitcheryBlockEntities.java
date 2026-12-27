package com.witcheryport.registry;

import com.witcheryport.Witchery;
import com.witcheryport.block.entity.AltarBlockEntity;
import com.witcheryport.block.entity.BarrierBlockEntity;
import com.witcheryport.block.entity.CircleBlockEntity;
import com.witcheryport.block.entity.DistilleryBlockEntity;
import com.witcheryport.block.entity.FetishBlockEntity;
import com.witcheryport.block.entity.KettleBlockEntity;
import com.witcheryport.block.entity.PlacedItemBlockEntity;
import com.witcheryport.block.entity.SpinningWheelBlockEntity;
import com.witcheryport.block.entity.StatueBlockEntity;
import com.witcheryport.block.entity.AreaMarkerBlockEntity;
import com.witcheryport.block.entity.TrapBlockEntity;
import com.witcheryport.block.entity.WitchesOvenBlockEntity;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.item.WorldlyContainerWrapper;

public final class WitcheryBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Witchery.MODID);

    static {
        for (String id : java.util.List.of("decursedirected", "decurseteleport")) {
            TYPES.register(id, () -> new BlockEntityType<>(AreaMarkerBlockEntity::new, WitcheryBlocks.ALL.get(id).get()));
        }
        TYPES.register("statuegoddess", () -> new BlockEntityType<>(StatueBlockEntity::new, WitcheryBlocks.ALL.get("statuegoddess").get()));
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AltarBlockEntity>> ALTAR = TYPES.register("altar",
            () -> new BlockEntityType<>(AltarBlockEntity::new, WitcheryBlocks.ALL.get("altar").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TrapBlockEntity>> TRAP = TYPES.register("trap",
            () -> new BlockEntityType<>(TrapBlockEntity::new, WitcheryBlocks.ALL.get("beartrap").get(), WitcheryBlocks.ALL.get("wolftrap").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.witcheryport.block.entity.SilverVatBlockEntity>> SILVER_VAT = TYPES.register("silvervat",
            () -> new BlockEntityType<>(com.witcheryport.block.entity.SilverVatBlockEntity::new, WitcheryBlocks.ALL.get("silvervat").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PlacedItemBlockEntity>> PLACED_ITEM = TYPES.register("placeditem",
            () -> new BlockEntityType<>(PlacedItemBlockEntity::new, WitcheryBlocks.ALL.get("placeditem").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.witcheryport.block.entity.CauldronBlockEntity>> CAULDRON = TYPES.register("cauldron",
            () -> new BlockEntityType<>(com.witcheryport.block.entity.CauldronBlockEntity::new, WitcheryBlocks.ALL.get("cauldron").get()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.witcheryport.block.entity.BrazierBlockEntity>> BRAZIER = TYPES.register("brazier",
            () -> new BlockEntityType<>(com.witcheryport.block.entity.BrazierBlockEntity::new, WitcheryBlocks.ALL.get("brazier").get()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.witcheryport.block.SlurpBlock.Entity>> SLURP = TYPES.register("slurp",
            () -> new BlockEntityType<>(com.witcheryport.block.SlurpBlock.Entity::new, WitcheryBlocks.ALL.get("slurp").get()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.witcheryport.block.BrewCloudBlock.Entity>> BREW_CLOUD = TYPES.register("brewgas",
            () -> new BlockEntityType<>(com.witcheryport.block.BrewCloudBlock.Entity::new, WitcheryBlocks.ALL.get("brewgas").get(), WitcheryBlocks.ALL.get("brewliquid").get()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.witcheryport.block.CursedBlocks.Curse>> CURSED_BLOCK = TYPES.register("clever",
            () -> new BlockEntityType<>(com.witcheryport.block.CursedBlocks.Curse::new, java.util.stream.Stream.of("cbuttonwood", "cbuttonstone", "clever", "cwoodpressureplate",
                    "cstonepressureplate", "csnowpressureplate", "cwoodendoor").map(n -> WitcheryBlocks.ALL.get(n).get()).toArray(net.minecraft.world.level.block.Block[]::new)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<KettleBlockEntity>> KETTLE = TYPES.register("kettle",
            () -> new BlockEntityType<>(KettleBlockEntity::new, WitcheryBlocks.ALL.get("kettle").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DistilleryBlockEntity>> DISTILLERY = TYPES.register("distillery",
            () -> new BlockEntityType<>(DistilleryBlockEntity::new, WitcheryBlocks.ALL.get("distilleryidle").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SpinningWheelBlockEntity>> SPINNING_WHEEL = TYPES.register("spinning_wheel",
            () -> new BlockEntityType<>(SpinningWheelBlockEntity::new, WitcheryBlocks.ALL.get("spinningwheel").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WitchesOvenBlockEntity>> WITCHES_OVEN = TYPES.register("witches_oven",
            () -> new BlockEntityType<>(WitchesOvenBlockEntity::new, WitcheryBlocks.ALL.get("witchesovenidle").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CircleBlockEntity>> CIRCLE = TYPES.register("circle",
            () -> new BlockEntityType<>(CircleBlockEntity::new, WitcheryBlocks.ALL.get("circle").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BarrierBlockEntity>> BARRIER = TYPES.register("barrier",
            () -> new BlockEntityType<>(BarrierBlockEntity::new, WitcheryBlocks.ALL.get("barrier").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.witcheryport.block.RefillingChestBlock.Chest>> REFILLING_CHEST =
            TYPES.register("refillingchest", () -> new BlockEntityType<>(com.witcheryport.block.RefillingChestBlock.Chest::new,
                    WitcheryBlocks.ALL.get("refillingchest").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.witcheryport.block.entity.LeechChestBlockEntity>> LEECH_CHEST =
            TYPES.register("leechchest", () -> new BlockEntityType<>(com.witcheryport.block.entity.LeechChestBlockEntity::new, WitcheryBlocks.ALL.get("leechchest").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FetishBlockEntity>> FETISH = TYPES.register("fetish",
            () -> new BlockEntityType<>(FetishBlockEntity::new, WitcheryBlocks.ALL.get("scarecrow").get(),
                    WitcheryBlocks.ALL.get("trent").get(), WitcheryBlocks.ALL.get("witchsladder").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.witcheryport.block.entity.GrassperBlockEntity>> GRASSPER = TYPES.register("grassper",
            () -> new BlockEntityType<>(com.witcheryport.block.entity.GrassperBlockEntity::new, WitcheryBlocks.ALL.get("grassper").get()));

    /** The planter of a void bramble, the last player who brushed a blood rose. */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.witcheryport.block.entity.OwnedBlockEntity>> OWNED = TYPES.register("owned",
            () -> new BlockEntityType<>(com.witcheryport.block.entity.OwnedBlockEntity::new, WitcheryBlocks.ALL.get("voidbramble").get(),
                    WitcheryBlocks.ALL.get("bloodrose").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.witcheryport.block.DemonHeartBlock.HeartBlockEntity>> DEMON_HEART = TYPES.register("demonheart",
            () -> new BlockEntityType<>(com.witcheryport.block.DemonHeartBlock.HeartBlockEntity::new, WitcheryBlocks.ALL.get("demonheart").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.witcheryport.block.entity.PoppetShelfBlockEntity>> POPPET_SHELF = TYPES.register("poppetshelf",
            () -> new BlockEntityType<>(com.witcheryport.block.entity.PoppetShelfBlockEntity::new, WitcheryBlocks.ALL.get("poppetshelf").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.witcheryport.block.entity.CrystalBallBlockEntity>> CRYSTAL_BALL = TYPES.register("crystalball",
            () -> new BlockEntityType<>(com.witcheryport.block.entity.CrystalBallBlockEntity::new, WitcheryBlocks.ALL.get("crystalball").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.witcheryport.block.entity.DreamCatcherBlockEntity>> DREAM_CATCHER = TYPES.register("dreamcatcher",
            () -> new BlockEntityType<>(com.witcheryport.block.entity.DreamCatcherBlockEntity::new, WitcheryBlocks.ALL.get("dreamcatcher").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.witcheryport.block.entity.MirrorBlockEntity>> MIRROR =
            TYPES.register("mirror", () -> new BlockEntityType<>(com.witcheryport.block.entity.MirrorBlockEntity::new,
                    WitcheryBlocks.ALL.get("mirrorblock").get(), WitcheryBlocks.ALL.get("mirrorblock2").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.witcheryport.block.entity.WorshipStatueBlockEntity>> WORSHIP_STATUE =
            TYPES.register("statueofworship", () -> new BlockEntityType<>(com.witcheryport.block.entity.WorshipStatueBlockEntity::new,
                    WitcheryBlocks.ALL.get("statueofworship").get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.witcheryport.block.entity.WallGeneratorBlockEntity>> WALL_GENERATOR =
            TYPES.register("wallgen", () -> new BlockEntityType<>(com.witcheryport.block.entity.WallGeneratorBlockEntity::new, WitcheryBlocks.ALL.get("wallgen").get()));

    public static void registerAutomation(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Item.BLOCK, LEECH_CHEST.get(), WitcheryBlockEntities::machineInventory);
        event.registerBlockEntity(Capabilities.Item.BLOCK, WITCHES_OVEN.get(), WitcheryBlockEntities::machineInventory);
        event.registerBlockEntity(Capabilities.Item.BLOCK, SPINNING_WHEEL.get(), WitcheryBlockEntities::machineInventory);
        event.registerBlockEntity(Capabilities.Item.BLOCK, DISTILLERY.get(), WitcheryBlockEntities::machineInventory);
        event.registerBlockEntity(Capabilities.Item.BLOCK, BRAZIER.get(), WitcheryBlockEntities::machineInventory);
        event.registerBlockEntity(Capabilities.Item.BLOCK, SILVER_VAT.get(), WitcheryBlockEntities::machineInventory);
        event.registerBlockEntity(Capabilities.Item.BLOCK, KETTLE.get(), (kettle, side) -> kettle.itemHandler());
    }

    private static WorldlyContainerWrapper machineInventory(WorldlyContainer machine, Direction side) {
        return new WorldlyContainerWrapper(machine, side == null ? Direction.UP : side);
    }

    private WitcheryBlockEntities() {
    }
}
