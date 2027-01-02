package com.witcheryport;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import com.witcheryport.brew.BrewData;
import com.witcheryport.brew.Brewing;
import com.witcheryport.block.entity.CauldronBlockEntity;
import com.witcheryport.block.entity.DistilleryBlockEntity;
import com.witcheryport.block.entity.GrassperBlockEntity;
import com.witcheryport.block.entity.KettleBlockEntity;
import com.witcheryport.block.entity.LeechChestBlockEntity;
import com.witcheryport.block.entity.PlacedItemBlockEntity;
import com.witcheryport.block.entity.PoppetShelfBlockEntity;
import com.witcheryport.entity.CovenWitch;
import com.witcheryport.entity.Broom;
import com.witcheryport.entity.BoltProjectile;
import com.witcheryport.entity.Follower;
import com.witcheryport.entity.Goblin;
import com.witcheryport.entity.Owl;
import com.witcheryport.entity.Spectre;
import com.witcheryport.entity.Spirit;
import com.witcheryport.entity.Toad;
import com.witcheryport.entity.WingedMonkey;
import com.witcheryport.entity.WitchHunter;
import com.witcheryport.item.PlayerCompassItem;
import com.witcheryport.item.Taglocks;
import com.witcheryport.poppet.ShelfCompass;
import com.witcheryport.registry.WitcheryComponents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.state.FallingBlockRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.item.MissingItemModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Matrix3x2f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Opt-in render gallery. The Gradle fixture keeps it out of the regular mod build. */
@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class ModelAudit {
    private static final String MOD = Witchery.MODID;
    private static final int COLUMNS = 14;
    private static final int ROWS = 9;
    private static final int CELL = 44;
    private static final int PIECE = 36;
    private static final Set<String> PARTICLE_ENTITIES = Set.of("droplet", "splatter", "eye");
    private static final Set<String> TECHNICAL_BLOCKS = Set.of("force", "light", "slurp", "wallgen");
    private static final Set<String> TECHNICAL_ITEMS = Set.of("force", "placeditem");
    private static boolean started;

    private final Minecraft mc;
    private final List<Page> pages = new ArrayList<>();
    private final List<String> report = new ArrayList<>();
    private final List<String> index = new ArrayList<>();
    private final List<String> captures = new ArrayList<>();
    private final Map<Cell, BlockEntityRenderState> dynamicStates = new HashMap<>();
    private final Path folder;
    private int previewId = 1000000;

    @SubscribeEvent
    static void clientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (started || mc.player == null || mc.level == null) return;
        started = true;
        mc.options.guiScale().set(2);
        mc.reloadResourcePacks().thenRunAsync(() -> {
            try {
                new ModelAudit(mc).run();
            } catch (Exception ex) {
                Witchery.LOGGER.error("MODEL AUDIT failed", ex);
                throw new IllegalStateException(ex);
            }
        }, mc);
    }

    private ModelAudit(Minecraft mc) throws IOException {
        this.mc = mc;
        folder = mc.gameDirectory.toPath().resolve("coverage");
        Files.createDirectories(folder);
        report.add("group\tid\tvariant\tscene\texpected\tresult\timage or error");
        index.add("image\tindex\tgroup\tid\tvariant");
        captures.add("image\tresult");
    }

    private void run() throws ReflectiveOperationException, IOException {
        items();
        blocks();
        entities();
        equipment();
        fluids();
        blockEntities();
        effects();
        Files.write(folder.resolve("coverage.tsv"), report);
        Files.write(folder.resolve("gallery.tsv"), index);
        Files.write(folder.resolve("captures.tsv"), captures);
        mc.gui.setScreen(new Gallery());
        Witchery.LOGGER.info("MODEL AUDIT built {} pages and {} registry checks", pages.size(), report.size() - 1);
    }

    private void items() throws ReflectiveOperationException {
        ItemDisplayContext[] contexts = {ItemDisplayContext.GUI, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
                ItemDisplayContext.FIRST_PERSON_LEFT_HAND, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                ItemDisplayContext.THIRD_PERSON_LEFT_HAND, ItemDisplayContext.GROUND};
        Field layersField = field(ItemStackRenderState.class, "layers");
        Field countField = field(ItemStackRenderState.class, "activeLayerCount");
        Field quadsField = field(ItemStackRenderState.LayerRenderState.class, "quads");
        Field specialField = field(ItemStackRenderState.LayerRenderState.class, "specialRenderer");
        var variants = stackVariants();
        for (var context : contexts) {
            List<Cell> cells = new ArrayList<>();
            for (var variant : variants) {
                if (context == ItemDisplayContext.GROUND && (variant.shelfDistance() > 0 || variant.label().startsWith("frame-"))) {
                    row("item variant", variant.id().toString(), "ground/" + variant.label(), "item registry", "base compass face",
                            "grouped", "the ground model uses the default needle");
                    continue;
                }
                BlockPos stagedShelf = variant.shelfDistance() > 0 ? mc.player.blockPosition().east(variant.shelfDistance()) : null;
                if (stagedShelf != null) ShelfCompass.loaded(mc.level, stagedShelf);
                TrackingItemStackRenderState state;
                try {
                    state = itemState(variant.stack(), context, variant.seed());
                } finally {
                    if (stagedShelf != null) ShelfCompass.unloaded(mc.level, stagedShelf);
                }
                if (TECHNICAL_ITEMS.contains(variant.id().getPath())) {
                    row("item", variant.id().toString(), context.getSerializedName(), "item registry", "internal carrier",
                            "invisible", "force field or carrier for a placed item");
                    continue;
                }
                var modelId = variant.stack().get(DataComponents.ITEM_MODEL);
                String issue = null;
                if (state.isEmpty() || modelId == null || mc.getModelManager().getItemModel(modelId) instanceof MissingItemModel) {
                    issue = "missing item model";
                } else {
                    var layers = (ItemStackRenderState.LayerRenderState[]) layersField.get(state);
                    for (int layer = 0; layer < countField.getInt(state); layer++) {
                        @SuppressWarnings("unchecked")
                        var quads = (List<BakedQuad>) quadsField.get(layers[layer]);
                        if (quads.isEmpty() && specialField.get(layers[layer]) == null) issue = "empty item layer";
                        if (quads.stream().anyMatch(ModelAudit::missingTexture)) issue = "missing item texture";
                    }
                }
                var cell = new Cell(variant.id().toString(), context.getSerializedName() + "/" + variant.label(), state, null, null);
                if (issue != null) row("item", cell.id(), cell.variant(), "item gallery", "item layer", "error", issue);
                cells.add(cell);
            }
            addPages("item", context.getSerializedName(), cells);
        }
    }

    private TrackingItemStackRenderState itemState(ItemStack stack, ItemDisplayContext context, int seed) {
        var state = new TrackingItemStackRenderState();
        mc.getItemModelResolver().updateForTopItem(state, stack, context, mc.level,
                context == ItemDisplayContext.GROUND ? null : mc.player, seed);
        state.appendModelIdentityElement(context);
        return state;
    }

    private List<StackVariant> stackVariants() {
        List<StackVariant> variants = new ArrayList<>();
        for (var id : ids(BuiltInRegistries.ITEM)) {
            variants.add(new StackVariant(id, "default", BuiltInRegistries.ITEM.getValue(id).getDefaultInstance(), 0));
        }
        addStack(variants, "canesword", "drawn", stack -> stack.set(DataComponents.ITEM_MODEL, local("canesword_drawn")));
        addStack(variants, "taglockkit", "bound", stack -> stack.set(WitcheryComponents.BOUND_ENTITY.get(),
                new WitcheryComponents.BoundEntity(new UUID(0, 27), "Fixture")));
        addStack(variants, "brewbottle", "splash", stack -> Brewing.bottle(new BrewData(List.of("minecraft:gunpowder"), 0xD53C5B), stack));
        addStack(variants, "brewbottle", "drinkable", stack -> Brewing.bottle(new BrewData(List.of("minecraft:nether_wart"), 0x32A4EF), stack));
        for (int capacity = 2; capacity <= 4; capacity++) {
            int value = capacity;
            addStack(variants, "leonardsurn", "capacity-" + value, stack -> stack.set(WitcheryComponents.URN_CAPACITY.get(), value));
        }
        addBlockItemStates(variants, "bramble", "wild", "false");
        addBlockItemStates(variants, "crittersnare", "critter", "bat", "silverfish", "slime", "magmacube");
        addBlockItemStates(variants, "plantmine", "flower", "dandelion", "shrub");
        var compass = fixtureItem("playercompass");
        Taglocks.set(compass, 1, new WitcheryComponents.BoundEntity(new UUID(0, 83), "Fixture target"));
        Map<Integer, Integer> frames = new java.util.TreeMap<>();
        for (int seed = 0; seed < 2048 && frames.size() < 32; seed++) {
            int frame = PlayerCompassItem.frame(compass, mc.player.getX(), mc.player.getZ(),
                    mc.player.getYRot(), mc.level.getGameTime(), seed);
            frames.putIfAbsent(frame, seed);
        }
        frames.forEach((frame, seed) -> variants.add(new StackVariant(local("playercompass"), "frame-" + frame, compass, seed)));
        int[] distances = {96, 48, 24, 12, 4};
        for (int i = 0; i < distances.length; i++) {
            variants.add(new StackVariant(local("shelfcompass"), "stage-" + (i + 1), fixtureItem("shelfcompass"), 0, distances[i]));
        }
        return variants;
    }

    private static void addStack(List<StackVariant> variants, String name, String label, Consumer<ItemStack> prepare) {
        var id = local(name);
        var stack = BuiltInRegistries.ITEM.getValue(id).getDefaultInstance();
        prepare.accept(stack);
        variants.add(new StackVariant(id, label, stack, 0));
    }

    private static void addBlockItemStates(List<StackVariant> variants, String name, String property, String... values) {
        for (String value : values) {
            addStack(variants, name, property + "=" + value, stack ->
                    stack.set(DataComponents.BLOCK_STATE, new BlockItemStateProperties(Map.of(property, value))));
        }
    }

    private void blocks() {
        var lookup = mc.getModelManager().getBlockStateModelSet();
        List<Cell> cells = new ArrayList<>();
        List<Cell> dynamics = new ArrayList<>();
        for (var id : ids(BuiltInRegistries.BLOCK)) {
            var block = BuiltInRegistries.BLOCK.getValue(id);
            Map<Shape, Cell> unique = new LinkedHashMap<>();
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                String variant = describeState(state);
                if (TECHNICAL_BLOCKS.contains(id.getPath())) {
                    row("block", id.toString(), variant, "world", "technical block with no terrain mesh", "invisible", "no surface by design");
                    continue;
                }
                boolean dynamic = prepareDynamic(id, state, variant, dynamics, ModelAudit::prepareBlockContents);
                if (dynamic) addDynamicVariants(id, state, variant, dynamics);
                if (state.getRenderShape() != RenderShape.MODEL) {
                    if (dynamic) continue;
                    row("block", id.toString(), variant, "world", "fluid or renderer-only block", "pending", state.getRenderShape().toString());
                    continue;
                }
                var model = lookup.get(state);
                List<List<BakedQuad>> samples = new ArrayList<>();
                for (long seed : new long[]{0, 407, 1253, 2271}) {
                    List<BlockStateModelPart> parts = new ArrayList<>();
                    model.collectParts(RandomSource.create(seed), parts);
                    var quads = new ArrayList<BakedQuad>();
                    for (var part : parts) {
                        quads.addAll(part.getQuads(null));
                        for (var side : Direction.values()) quads.addAll(part.getQuads(side));
                    }
                    samples.add(quads);
                }
                if (model == lookup.missingModel() || samples.stream().flatMap(List::stream).anyMatch(ModelAudit::missingTexture)) {
                    row("block", id.toString(), variant, "block gallery", "world mesh", "error", "missing baked model or texture");
                } else if (samples.stream().allMatch(List::isEmpty)) {
                    if (dynamic) continue;
                    row("block", id.toString(), variant, "block gallery", "world mesh", "pending", "empty mesh needs a dynamic renderer check");
                    continue;
                }
                var colors = mc.getBlockColors().getTintSources(state).stream().map(tint -> tint.color(state)).toList();
                var cell = new Cell(id.toString(), variant, null, state, null);
                // A block entity can draw different layers on identical terrain geometry.
                var shape = new Shape(samples, colors, state.hasBlockEntity() ? state : null);
                Cell equivalent = unique.putIfAbsent(shape, cell);
                if (equivalent != null) {
                    row("block state", id.toString(), variant, "block gallery", "same baked geometry and tint", "grouped", equivalent.variant());
                }
            }
            cells.addAll(unique.values());
        }
        addPages("block", "baked", cells);
        addPages("block dynamic", "renderer", dynamics);
    }

    private boolean prepareDynamic(Identifier id, BlockState block, String variant, List<Cell> dynamics,
            Consumer<BlockEntity> prepare) {
        if (!(block.getBlock() instanceof EntityBlock factory)) return false;
        var entity = factory.newBlockEntity(mc.player.blockPosition(), block);
        if (entity == null) return false;
        var dispatcher = mc.getBlockEntityRenderDispatcher();
        var renderer = dispatcher.getRenderer(entity);
        if (renderer == null) return false;
        try {
            prepare.accept(entity);
            if (entity.getLevel() == null) entity.setLevel(mc.level);
            BlockEntityRenderState state = dispatcher.tryExtractRenderState(entity, 0, null,
                    renderer.shouldRenderOffScreen(), null);
            if (state == null) {
                row("block dynamic", id.toString(), variant, "renderer", "block-entity render state", "pending", "no render state");
                return false;
            }
            state.lightCoords = 15728880;
            var cell = new Cell(id.toString(), variant, null, block, null);
            dynamicStates.put(cell, state);
            dynamics.add(cell);
            return true;
        } catch (RuntimeException error) {
            row("block dynamic", id.toString(), variant, "renderer", "block-entity render state", "error", error.toString());
            return false;
        }
    }

    private void addDynamicVariants(Identifier id, BlockState state, String variant, List<Cell> cells) {
        switch (id.getPath()) {
            case "kettle" -> {
                prepareDynamic(id, state, variant + "/empty", cells, entity -> {});
                for (String phase : List.of("brewing", "ready", "ruined")) {
                    prepareDynamic(id, state, variant + "/" + phase, cells, entity -> {
                        var tag = new CompoundTag();
                        tag.putInt("Water", KettleBlockEntity.WATER_CAPACITY);
                        tag.putInt("LiquidColor", 0xD560B1);
                        tag.putBoolean("Ruined", phase.equals("ruined"));
                        entity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, mc.level.registryAccess(), tag));
                        var kettle = (KettleBlockEntity) entity;
                        if (phase.equals("brewing")) kettle.setItem(0, fixtureItem("ingredient_mandrakeroot"));
                        if (phase.equals("ready")) kettle.setItem(KettleBlockEntity.RESULT_SLOT, fixtureItem("ingredient_brewsoaring"));
                    });
                }
            }
            case "cauldron" -> prepareDynamic(id, state, variant + "/empty", cells, entity -> {});
            case "distilleryidle" -> {
                for (int jars = 0; jars < 4; jars++) {
                    int count = jars;
                    prepareDynamic(id, state, variant + "/jars=" + jars, cells, entity -> ((DistilleryBlockEntity) entity)
                            .setItem(DistilleryBlockEntity.SLOT_JARS, fixtureItem("ingredient_clayjar").copyWithCount(count)));
                }
            }
            case "grassper", "poppetshelf" -> prepareDynamic(id, state, variant + "/empty", cells, entity -> {});
            case "leechchest" -> prepareDynamic(id, state, variant + "/open", cells, entity -> {
                var chest = (LeechChestBlockEntity) entity;
                chest.setLevel(mc.level);
                chest.triggerEvent(1, 1);
                for (int tick = 0; tick < 12; tick++) LeechChestBlockEntity.tick(mc.level, chest.getBlockPos(), state, chest);
            });
            case "refillingchest" -> prepareDynamic(id, state, variant + "/open", cells, entity -> {
                var chest = (ChestBlockEntity) entity;
                chest.setLevel(mc.level);
                chest.triggerEvent(1, 1);
                for (int tick = 0; tick < 12; tick++) ChestBlockEntity.lidAnimateTick(mc.level, chest.getBlockPos(), state, chest);
            });
            default -> { }
        }
    }

    private static void prepareBlockContents(BlockEntity entity) {
        if (entity instanceof PlacedItemBlockEntity placed) placed.setStack(fixtureItem("arthana"));
        if (entity instanceof CauldronBlockEntity cauldron) cauldron.fill(3000);
        if (entity instanceof KettleBlockEntity kettle) kettle.fillWater();
        if (entity instanceof DistilleryBlockEntity distillery) {
            distillery.setItem(DistilleryBlockEntity.SLOT_JARS, fixtureItem("ingredient_clayjar").copyWithCount(4));
        }
        if (entity instanceof GrassperBlockEntity grassper) grassper.setStack(fixtureItem("ingredient_mandrakeroot"));
        if (entity instanceof PoppetShelfBlockEntity shelf) shelf.setItem(0, fixtureItem("poppet"));
    }

    private static ItemStack fixtureItem(String path) {
        return BuiltInRegistries.ITEM.getValue(local(path)).getDefaultInstance();
    }

    private void entities() {
        List<Cell> cells = new ArrayList<>();
        for (var id : ids(BuiltInRegistries.ENTITY_TYPE)) {
            try {
                var type = BuiltInRegistries.ENTITY_TYPE.getValue(id);
                Entity entity = type.create(mc.level, EntitySpawnReason.COMMAND);
                if (entity == null || mc.getEntityRenderDispatcher().getRenderer(entity) == null) {
                    row("entity", id.toString(), "default", "entity gallery", "registered renderer", "error", "entity or renderer missing");
                } else if (mc.getEntityRenderDispatcher().getRenderer(entity) instanceof NoopRenderer<?>) {
                    boolean expected = PARTICLE_ENTITIES.contains(id.getPath());
                    row("entity", id.toString(), "default", "entity gallery", "particle-driven body", expected ? "invisible" : "error", "NoopRenderer");
                } else {
                    entity.setPos(mc.player.position());
                    entity.setId(previewId++);
                    if (entity instanceof ItemEntity item) item.setItem(new ItemStack(net.minecraft.world.item.Items.STONE));
                    addEntity(cells, id, entity, "default");
                }
            } catch (RuntimeException error) {
                row("entity", id.toString(), "default", "entity gallery", "registered renderer", "error", error.toString());
            }
        }
        for (int color = 0; color < 16; color++) {
            int shade = color;
            entityVariant(cells, "owl", "color-" + color, entity -> ((Owl) entity).setFamiliarColor(shade));
            entityVariant(cells, "toad", "color-" + color, entity -> ((Toad) entity).setFamiliarColor(shade));
            entityVariant(cells, "wingedmonkey", "color-" + color, entity -> ((WingedMonkey) entity).setFeatherColor(shade));
        }
        for (int variant = 0; variant < 5; variant++) {
            int index = variant;
            entityVariant(cells, "goblin", "profession-" + index, entity -> ((Goblin) entity).setProfession(index));
            entityVariant(cells, "covenwitch", "skin-" + index, entity -> ((CovenWitch) entity).setSkin(index));
        }
        for (int variant = 0; variant < 3; variant++) {
            int index = variant;
            entityVariant(cells, "witchhunter", "skin-" + index, entity -> ((WitchHunter) entity).setHunterType(index));
        }
        for (int variant = 0; variant < 6; variant++) {
            int index = variant;
            entityVariant(cells, "follower", "appearance-" + index, entity -> ((Follower) entity).setFollowerType(index));
        }
        for (var kind : BoltProjectile.Kind.values()) {
            entityVariant(cells, "bolt", kind.name().toLowerCase(Locale.ROOT), entity -> {
                var tag = new CompoundTag();
                tag.putInt("boltType", kind.ordinal());
                entity.load(TagValueInput.create(ProblemReporter.DISCARDING, mc.level.registryAccess(), tag));
            });
        }
        entityVariant(cells, "familiar", "searching", entity -> {
            var tag = new CompoundTag();
            tag.putInt("ItemToFind", 0);
            entity.load(TagValueInput.create(ProblemReporter.DISCARDING, mc.level.registryAccess(), tag));
        });
        entityVariant(cells, "owl", "baby", entity -> ((Owl) entity).setBaby(true));
        entityVariant(cells, "owl", "perched-with-item", entity -> {
            var owl = (Owl) entity;
            owl.setOnGround(true);
            owl.setInSittingPose(true);
            owl.setFamiliarColor(14);
            owl.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.GOLD_INGOT));
        });
        entityVariant(cells, "wingedmonkey", "sitting", entity -> ((WingedMonkey) entity).setInSittingPose(true));
        entityVariant(cells, "toad", "baby", entity -> ((Toad) entity).setBaby(true));
        entityVariant(cells, "broom", "red-brush", entity -> ((Broom) entity).setBrushColor(0xB02E26));
        entityVariant(cells, "broom", "blue-brush", entity -> ((Broom) entity).setBrushColor(0x3C44AA));
        entityVariant(cells, "spirit", "blue", entity -> ((Spirit) entity).setFeatherColor(0x00AAFF));
        entityVariant(cells, "spirit", "red", entity -> ((Spirit) entity).setFeatherColor(0xFF4040));
        entityVariant(cells, "spectre", "obscured", entity -> ((Spectre) entity).setObscured(true));
        addPages("entity", "default", cells);
    }

    private void entityVariant(List<Cell> cells, String type, String variant, Consumer<Entity> prepare) {
        var id = local(type);
        Entity entity = BuiltInRegistries.ENTITY_TYPE.getValue(id).create(mc.level, EntitySpawnReason.COMMAND);
        entity.setPos(mc.player.position());
        entity.setId(previewId++);
        prepare.accept(entity);
        addEntity(cells, id, entity, variant);
    }

    private void addEntity(List<Cell> cells, Identifier id, Entity entity, String variant) {
        try {
            mc.getEntityRenderDispatcher().extractEntity(entity, 0);
            cells.add(new Cell(id.toString(), variant, null, null, entity));
        } catch (RuntimeException error) {
            row("entity", id.toString(), variant, "entity gallery", "entity render state", "error", error.toString());
        }
    }

    private void equipment() throws IOException {
        List<Cell> cells = new ArrayList<>();
        var control = EntityTypes.ARMOR_STAND.create(mc.level, EntitySpawnReason.COMMAND);
        control.setPos(mc.player.position());
        control.setId(previewId++);
        cells.add(new Cell("minecraft:armor_stand", "undressed control", null, null, control));
        for (var id : ids(BuiltInRegistries.ITEM)) {
            var stack = BuiltInRegistries.ITEM.getValue(id).getDefaultInstance();
            var equippable = stack.get(DataComponents.EQUIPPABLE);
            if (equippable == null || equippable.assetId().isEmpty()) continue;
            var asset = equippable.assetId().orElseThrow().identifier();
            var definition = mc.getResourceManager().getResource(Identifier.fromNamespaceAndPath(asset.getNamespace(),
                    "equipment/" + asset.getPath() + ".json"));
            if (definition.isEmpty()) {
                row("equipment", id.toString(), equippable.slot().getName(), "equipment gallery", "wearable model layers",
                        "error", "missing equipment asset " + asset);
                continue;
            }
            var stand = EntityTypes.ARMOR_STAND.create(mc.level, EntitySpawnReason.COMMAND);
            stand.setPos(mc.player.position());
            stand.setId(previewId++);
            stand.setItemSlot(equippable.slot(), stack);
            cells.add(new Cell(id.toString(), equippable.slot().getName(), null, null, stand));
            boolean dyeable;
            try (var reader = definition.orElseThrow().openAsReader()) {
                dyeable = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("layers")
                        .asMap().values().stream().flatMap(layers -> layers.getAsJsonArray().asList().stream())
                        .anyMatch(layer -> layer.getAsJsonObject().has("dyeable"));
            }
            if (dyeable) {
                var dyed = stack.copy();
                dyed.set(DataComponents.DYED_COLOR, new DyedItemColor(0x28A8BC));
                var dyedStand = EntityTypes.ARMOR_STAND.create(mc.level, EntitySpawnReason.COMMAND);
                dyedStand.setPos(mc.player.position());
                dyedStand.setId(previewId++);
                dyedStand.setItemSlot(equippable.slot(), dyed);
                cells.add(new Cell(id.toString(), equippable.slot().getName() + "/dyed", null, null, dyedStand));
            }
        }
        addPages("equipment", "worn", cells);
    }

    private void fluids() {
        for (var id : ids(BuiltInRegistries.FLUID)) {
            var fluid = BuiltInRegistries.FLUID.getValue(id);
            for (var state : fluid.getStateDefinition().getPossibleStates()) {
                var model = mc.getModelManager().getFluidStateModelSet().get(state);
                var still = model.stillMaterial().sprite().contents().name();
                var flow = model.flowingMaterial().sprite().contents().name();
                boolean valid = !still.equals(MissingTextureAtlasSprite.getLocation()) && !flow.equals(MissingTextureAtlasSprite.getLocation());
                row("fluid", id.toString(), describeState(state), "fluid model registry", "still and flowing sprites",
                        valid ? "loaded" : "error", still + " " + flow);
            }
        }
    }

    private void blockEntities() {
        for (var id : ids(BuiltInRegistries.BLOCK_ENTITY_TYPE)) {
            var type = BuiltInRegistries.BLOCK_ENTITY_TYPE.getValue(id);
            for (var block : type.getValidBlocks()) {
                var entity = type.create(BlockPos.ZERO, block.defaultBlockState());
                var renderer = entity == null ? null : mc.getBlockEntityRenderDispatcher().getRenderer(entity);
                row("block entity", id.toString(), block.toString(), "renderer registry", "dynamic renderer or terrain model",
                        entity == null ? "error" : "loaded", renderer == null ? "terrain or logic-only" : renderer.getClass().getSimpleName());
            }
        }
    }

    private void effects() {
        List<Cell> cells = ids(BuiltInRegistries.MOB_EFFECT).stream()
                .map(id -> new Cell(id.toString(), "status icon", null, null, null))
                .toList();
        addPages("effect", "icons", cells);
    }

    private void addPages(String group, String variant, List<Cell> cells) {
        int size = COLUMNS * ROWS;
        for (int offset = 0; offset < cells.size(); offset += size) {
            var batch = cells.subList(offset, Math.min(offset + size, cells.size()));
            String name = ("%s-%s-%03d").formatted(group.replace(' ', '-'), variant, offset / size + 1);
            pages.add(new Page(name, group, List.copyOf(batch)));
            for (int i = 0; i < batch.size(); i++) {
                Cell cell = batch.get(i);
                index.add(String.join("\t", name, String.valueOf(i), group, cell.id(), cell.variant()));
                row(group, cell.id(), cell.variant(), name, "visible gallery cell", "queued", name + ".png#" + i);
            }
        }
    }

    private void row(String group, String id, String variant, String scene, String expected, String result, String evidence) {
        report.add(String.join("\t", group, id, variant.replace('\t', ' '), scene, expected, result, evidence.replace('\n', ' ')));
    }

    private static List<Identifier> ids(Registry<?> registry) {
        return registry.keySet().stream().filter(id -> MOD.equals(id.getNamespace())).sorted().toList();
    }

    private static Identifier local(String path) {
        return Identifier.fromNamespaceAndPath(MOD, path);
    }

    private static String describeState(net.minecraft.world.level.block.state.StateHolder<?, ?> state) {
        String props = state.getValues().map(Object::toString).sorted().collect(java.util.stream.Collectors.joining(","));
        return props.isEmpty() ? "default" : props;
    }

    private static boolean missingTexture(BakedQuad quad) {
        return quad.materialInfo().sprite().contents().name().equals(MissingTextureAtlasSprite.getLocation());
    }

    private static Field field(Class<?> owner, String name) throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private record Shape(List<List<BakedQuad>> quads, List<Integer> colors, BlockState dynamicState) {}
    private record StackVariant(Identifier id, String label, ItemStack stack, int seed, int shelfDistance) {
        StackVariant(Identifier id, String label, ItemStack stack, int seed) {
            this(id, label, stack, seed, 0);
        }
    }
    private record Cell(String id, String variant, TrackingItemStackRenderState item, BlockState block, Entity entity) {}
    private record Page(String name, String group, List<Cell> cells) {}

    private final class Gallery extends Screen {
        private final Field guiState;
        private int current;
        private int ticks = -140;
        private boolean saving;

        Gallery() throws ReflectiveOperationException {
            super(Component.literal("Witchery model audit"));
            guiState = field(GuiGraphicsExtractor.class, "guiRenderState");
        }

        @Override public boolean isPauseScreen() { return false; }

        @Override
        public void tick() {
            if (saving || current >= pages.size() || mc.gui.overlay() != null || ++ticks < 5) return;
            saving = true;
            String name = pages.get(current).name();
            Screenshot.grab(mc.gameDirectory, name + ".png", mc.gameRenderer.mainRenderTarget(), 1, result -> mc.execute(() -> {
                captures.add(name + ".png\t" + result.getString().replace('\t', ' '));
                current++;
                ticks = 0;
                saving = false;
                try {
                    Files.write(folder.resolve("captures.tsv"), captures);
                } catch (IOException ex) {
                    throw new IllegalStateException(ex);
                }
                if (current == pages.size()) {
                    Witchery.LOGGER.info("MODEL AUDIT captured all {} gallery pages", pages.size());
                    mc.gui.setScreen(null);
                }
            }));
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            if (current >= pages.size()) return;
            var page = pages.get(current);
            graphics.fill(0, 0, width, height, 0xFF252731);
            graphics.text(font, page.name(), 8, 6, 0xFFE0E0E0, false);
            for (int i = 0; i < page.cells().size(); i++) {
                int x = 7 + i % COLUMNS * CELL, y = 20 + i / COLUMNS * CELL;
                graphics.fill(x, y, x + PIECE, y + PIECE, 0xFF515463);
                graphics.text(font, String.format(Locale.ROOT, "%03d", i), x, y + PIECE, 0xFFB4B7C7, false);
                draw(graphics, page.cells().get(i), x, y);
            }
        }

        private void draw(GuiGraphicsExtractor graphics, Cell cell, int x, int y) {
            if (cell.item() != null) {
                if (!cell.variant().startsWith("gui/")) {
                    graphics.submitPictureInPictureRenderState(new AuditItemPreview.State(
                            cell.item(), x, y, x + PIECE, y + PIECE, 1));
                    return;
                }
                try {
                    var state = (GuiRenderState) guiState.get(graphics);
                    state.addItem(new GuiItemRenderState(new Matrix3x2f(), cell.item(), x + 10, y + 10, null));
                } catch (IllegalAccessException ex) {
                    throw new IllegalStateException(ex);
                }
            } else if (cell.block() != null) {
                var dynamic = dynamicStates.get(cell);
                if (pageIsDynamic() && dynamic != null) {
                    var terrain = new MovingBlockRenderState();
                    terrain.blockState = cell.block();
                    terrain.biome = mc.level.getBiome(mc.player.blockPosition());
                    graphics.submitPictureInPictureRenderState(new AuditBlockPreview.State(terrain, dynamic, x, y, x + PIECE, y + PIECE, 14));
                    return;
                }
                var state = new FallingBlockRenderState();
                state.entityType = EntityTypes.FALLING_BLOCK;
                state.movingBlockRenderState.blockState = cell.block();
                state.movingBlockRenderState.biome = mc.level.getBiome(mc.player.blockPosition());
                graphics.entity(state, 20, new Vector3f(0, 0.5F, 0),
                        new Quaternionf().rotateZ((float) Math.PI).rotateX(-0.45F).rotateY(0.65F), null, x, y, x + PIECE, y + PIECE);
            } else if (cell.entity() != null) {
                var state = mc.getEntityRenderDispatcher().extractEntity(cell.entity(), 0);
                float height = Math.max(0.35F, cell.entity().getBbHeight());
                float scale = 23 / Math.max(height, cell.entity().getBbWidth());
                graphics.entity(state, scale, new Vector3f(0, height / 2, 0),
                        new Quaternionf().rotateZ((float) Math.PI).rotateX(0.2F).rotateY(0.35F), null, x, y, x + PIECE, y + PIECE);
            } else {
                var id = Identifier.parse(cell.id());
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(id.getNamespace(), "mob_effect/" + id.getPath()),
                        x + 9, y + 9, 18, 18);
            }
        }

        private boolean pageIsDynamic() {
            return pages.get(current).group().equals("block dynamic");
        }
    }
}
