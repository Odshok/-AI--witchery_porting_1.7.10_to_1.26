package com.witcheryport.block;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Config;
import com.witcheryport.Witchery;
import com.witcheryport.curse.Curses;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.vampire.Vampirism;
import com.witcheryport.werewolf.WerewolfPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundRecipeBookAddPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.NameAndId;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.attachment.AttachmentSync;
import net.neoforged.neoforge.network.payload.SyncAttachmentsPayload;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

public final class GoddessSelfTest {
    private static final UUID VISITOR = new UUID(0x1206, 1);
    private static final List<Holder<MobEffect>> REMOVED = List.of(MobEffects.POISON, MobEffects.WEAKNESS,
            MobEffects.BLINDNESS, MobEffects.MINING_FATIGUE, MobEffects.SLOWNESS);
    private static final String[] EFFECTS = {null, "insane", "sinking", "overheating", "wakingnightmare"};
    private static final List<String> MESSAGES = List.of("tile.witcheryStatusGoddess.curemisfortune",
            "tile.witcheryStatusGoddess.cureinsanity", "tile.witcheryStatusGoddess.curesinking",
            "tile.witcheryStatusGoddess.cureoverheating", "tile.witcheryStatusGoddess.curenightmare");

    private GoddessSelfTest() {}

    public static int run(CommandSourceStack source, String mode) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 25);
        if (!level.hasChunksAt(at.offset(-2, 0, -2), at.offset(2, 0, 3))
                || !level.isEmptyBlock(at) || !level.isEmptyBlock(at.above())) {
            source.sendFailure(Component.literal("Goddess selftest needs loaded empty sky at " + at));
            return 0;
        }
        var storage = level.getServer().getPlayerList().getPlayerIo();
        var file = storage.getPlayerDir().toPath().resolve(VISITOR + ".dat");
        boolean resume = mode.equals("resume");
        if (Files.exists(file) != resume) {
            source.sendFailure(Component.literal("Goddess selftest player save already exists or resume has no fixture"));
            return 0;
        }
        var visitor = new Visitor(level, VISITOR, "GoddessVisitor");
        var owner = new Visitor(level, UUID.randomUUID(), "GoddessOwner");
        visitor.snapTo(Vec3.atBottomCenterOf(at.south(2)));
        owner.snapTo(Vec3.atBottomCenterOf(at.south(3)));
        var statue = WitcheryBlocks.ALL.get("statuegoddess").get();
        List<String> sounds = new ArrayList<>();
        Consumer<PlayLevelSoundEvent.AtPosition> listener = event -> {
            if (event.getLevel() == level && event.getSound() != null) {
                if (event.getSound().value() == SoundEvents.FIRE_EXTINGUISH) sounds.add("fizz");
                if (event.getSound().value() == SoundEvents.NOTE_BLOCK_SNARE.value()) sounds.add("snare");
            }
        };
        NeoForge.EVENT_BUS.addListener(listener);
        try {
            level.addNewPlayer(visitor);
            level.addNewPlayer(owner);
            level.setBlockAndUpdate(at, statue.defaultBlockState());
            statue.setPlacedBy(level, at, level.getBlockState(at), owner, new ItemStack(statue));
            if (resume) {
                var data = storage.load(new NameAndId(VISITOR, "GoddessVisitor")).orElseThrow();
                visitor.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data));
                cured(visitor);
                check(!Curses.hasAny(visitor), "curses remain removed after player reload");
                check(Vampirism.level(visitor) == 3 && WerewolfPlayer.level(visitor) == 5, "supernatural levels persisted");
            } else {
                Curses.set(owner, Curses.CURSED, 4);
                effects(owner);
                for (int i = 0; i < Curses.ALL.length; i++) {
                    effects(visitor);
                    Curses.set(visitor, Curses.ALL[i], i + 1);
                    click(visitor, at, false, InteractionHand.MAIN_HAND);
                    cured(visitor);
                    check(visitor.messages.equals(List.of(MESSAGES.get(i))), "one message for curse " + Curses.ALL[i]);
                    check(sounds.equals(List.of("fizz")) && visitor.spellParticles == 8, "one success sound and eight particles");
                    visitor.messages.clear();
                    sounds.clear();
                    visitor.spellParticles = 0;
                }
                for (int i = 1; i < EFFECTS.length; i++) {
                    effects(visitor);
                    visitor.addEffect(new MobEffectInstance(WitcheryEffects.ALL.get(EFFECTS[i]), 600, i));
                    click(visitor, at, false, InteractionHand.OFF_HAND);
                    cured(visitor);
                    check(visitor.messages.equals(List.of(MESSAGES.get(i))), "effect-only curse " + EFFECTS[i]);
                    check(sounds.equals(List.of("fizz")) && visitor.spellParticles == 8, "one effect cure sound and eight particles");
                    visitor.messages.clear();
                    sounds.clear();
                    visitor.spellParticles = 0;
                }
                effects(visitor);
                for (int i = 0; i < Curses.ALL.length; i++) Curses.set(visitor, Curses.ALL[i], i + 2);
                visitor.addEffect(new MobEffectInstance(WitcheryEffects.ALL.get("sinking"), 600, 6));
                Vampirism.setLevel(visitor, 3);
                WerewolfPlayer.setLevel(visitor, 5);
                var vampire = Vampirism.get(visitor);
                var wolf = WerewolfPlayer.get(visitor);
                visitor.messages.clear();
                visitor.setItemSlot(EquipmentSlot.FEET, new ItemStack(WitcheryItems.ALL.get("deathsfeet").get()));
                check(!visitor.canStandOnFluid(Fluids.WATER.defaultFluidState()), "sinking disables water walking");
                check(Curses.level(visitor.clientMirror, Curses.SINKING) == 4, "sinking attachment sent to client");
                visitor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK, 2));
                packet(visitor, at, Vec3.atBottomCenterOf(at).add(0, 2.1, 0), InteractionHand.MAIN_HAND);
                packet(visitor, at, Vec3.atBottomCenterOf(at).add(0.7, 1.9, 0), InteractionHand.MAIN_HAND);
                check(Curses.hasAny(visitor) && visitor.messages.isEmpty() && sounds.isEmpty(), "invalid upper hits rejected");
                click(visitor, at, true, InteractionHand.MAIN_HAND);
                cured(visitor);
                check(visitor.canStandOnFluid(Fluids.WATER.defaultFluidState()), "sinking cure restores water walking");
                check(!Curses.has(visitor.clientMirror, Curses.SINKING), "sinking clearance reaches client attachment decoder");
                check(visitor.messages.equals(MESSAGES), "five messages when all five curses are present");
                check(sounds.equals(List.of("fizz")) && visitor.spellParticles == 8, "one sound and particle burst for five cures");
                check(vampire.equals(Vampirism.get(visitor)) && wolf.equals(WerewolfPlayer.get(visitor)), "supernatural states preserved");
                check(visitor.getMainHandItem().is(Items.STICK) && visitor.getMainHandItem().getCount() == 2, "held item untouched");
                check(Curses.level(owner, Curses.CURSED) == 4 && owner.hasEffect(MobEffects.POISON)
                        && owner.messages.isEmpty(), "nearby owner untouched");
                visitor.messages.clear();
                sounds.clear();
                visitor.spellParticles = 0;
                effects(visitor);
                click(visitor, at, false, InteractionHand.MAIN_HAND);
                check(REMOVED.stream().allMatch(visitor::hasEffect) && visitor.hasEffect(MobEffects.SPEED), "healthy click preserves effects");
                check(visitor.messages.isEmpty() && sounds.equals(List.of("snare")) && visitor.spellParticles == 0,
                        "healthy click gives only snare");
                if (mode.equals("save")) {
                    Curses.set(visitor, Curses.CURSED, 2);
                    click(visitor, at, false, InteractionHand.MAIN_HAND);
                    cured(visitor);
                }
            }
            boolean recipeEnabled = switch (mode) {
                case "enabled" -> true;
                case "disabled" -> false;
                default -> Config.ALLOW_STATUE_GODDESS_RECIPE.get();
            };
            recipe(level, at, statue.asItem(), recipeEnabled);
            if (mode.equals("save")) {
                storage.save(visitor);
                check(Files.isRegularFile(file), "saved cured player");
            } else if (resume) {
                Files.delete(file);
            }
            Witchery.LOGGER.info("Goddess {} selftest passed at {}", mode, at);
            source.sendSuccess(() -> Component.literal("Goddess " + mode + " selftest passed"), false);
            return 1;
        } catch (Exception error) {
            Witchery.LOGGER.error("Goddess {} selftest failed", mode, error);
            source.sendFailure(Component.literal("Goddess " + mode + " failed: " + error.getMessage()));
            return 0;
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
            level.removePlayerImmediately(visitor, Entity.RemovalReason.DISCARDED);
            level.removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
            level.removeBlock(at, false);
        }
    }

    private static void effects(Visitor visitor) {
        REMOVED.forEach(effect -> visitor.addEffect(new MobEffectInstance(effect, 600, 1)));
        visitor.addEffect(new MobEffectInstance(MobEffects.SPEED, 600, 1));
        visitor.addEffect(new MobEffectInstance(MobEffects.WITHER, 600, 0));
    }

    private static void cured(Visitor visitor) {
        check(!Curses.hasAny(visitor), "all curse levels cleared");
        check(REMOVED.stream().noneMatch(visitor::hasEffect), "five harmful effects removed");
        check(visitor.hasEffect(MobEffects.SPEED) && visitor.hasEffect(MobEffects.WITHER), "other effects preserved");
    }

    private static void click(Visitor player, BlockPos pos, boolean head, InteractionHand hand) {
        Vec3 hit = Vec3.atBottomCenterOf(pos).add(0, head ? 1.9 : 0.5, 0.4);
        packet(player, pos, hit, hand);
    }

    private static void packet(Visitor player, BlockPos pos, Vec3 hit, InteractionHand hand) {
        player.connection.handleUseItemOn(new ServerboundUseItemOnPacket(hand,
                new BlockHitResult(hit, Direction.SOUTH, pos, false), ++player.sequence));
    }

    private static void recipe(ServerLevel level, BlockPos at, Item statue, boolean enabled) {
        var star = new ItemStack(Items.NETHER_STAR);
        var stone = new ItemStack(Items.STONE);
        var heart = new ItemStack(WitcheryItems.ALL.get("ingredient_demonheart").get());
        var bench = at.east();
        var original = level.getBlockState(bench);
        check(original.isAir(), "crafting table test needs an empty block next to the statue");
        level.setBlockAndUpdate(bench, Blocks.CRAFTING_TABLE.defaultBlockState());
        try {
            var crafter = new Visitor(level, UUID.randomUUID(), "GoddessCrafter");
            crafter.snapTo(Vec3.atBottomCenterOf(at.south(2)));
            var key = ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath(Witchery.MODID, "craft_statuegoddess_1"));
            var recipe = level.getServer().getRecipeManager().byKey(key);
            check(recipe.isPresent() == enabled, "crafting availability is " + enabled);
            recipe.ifPresent(holder -> crafter.awardRecipes(List.of(holder)));
            check(crafter.getRecipeBook().contains(key) == enabled && crafter.recipeBookEntries == (enabled ? 1 : 0),
                    "vanilla recipe book unlock and display packet follow configuration");

            var menu = new CraftingMenu(1, crafter.getInventory(), ContainerLevelAccess.create(level, bench));
            check(menu.stillValid(crafter), "crafting table is reachable");
            var slots = menu.getInputGridSlots();
            var ingredients = List.of(star, stone, star, star, heart, star, stone, stone, stone);
            for (int i = 0; i < ingredients.size(); i++) slots.get(i).set(ingredients.get(i).copy());

            var stack = menu.getSlot(CraftingMenu.RESULT_SLOT).getItem();
            check(enabled ? stack.is(statue) && stack.getCount() == 1 : stack.isEmpty(),
                    "crafting table result follows configuration");
            slots.get(4).set(ItemStack.EMPTY);
            check(menu.getSlot(CraftingMenu.RESULT_SLOT).getItem().isEmpty(), "requires demon heart");
        } finally {
            level.setBlockAndUpdate(bench, original);
        }
    }

    private static void check(boolean passed, String label) {
        if (!passed) throw new IllegalStateException(label);
    }

    private static final class Visitor extends FakePlayer {
        private final List<String> messages = new ArrayList<>();
        private final FakePlayer clientMirror;
        private int sequence;
        private int spellParticles;
        private int recipeBookEntries;

        Visitor(ServerLevel level, UUID id, String name) {
            super(level, new GameProfile(id, name));
            setInvulnerable(false);
            clientMirror = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "GoddessMirror"));
            connection = new ServerGamePacketListenerImpl(level.getServer(), new net.minecraft.network.Connection(PacketFlow.SERVERBOUND), this,
                    CommonListenerCookie.createInitial(getGameProfile(), false)) {
                @Override public void send(Packet<?> packet) {
                    if (packet instanceof ClientboundRecipeBookAddPacket recipes && !recipes.replace()) {
                        recipeBookEntries += recipes.entries().size();
                    }
                    if (packet instanceof ClientboundLevelParticlesPacket particles
                            && particles.getParticle().getType() == ParticleTypes.INSTANT_EFFECT) {
                        spellParticles += particles.getCount();
                    }
                    if (packet instanceof ClientboundCustomPayloadPacket custom
                            && custom.payload() instanceof SyncAttachmentsPayload sync
                            && sync.target() instanceof SyncAttachmentsPayload.EntityTarget target
                            && target.entity() == Visitor.this.getId() && sync.types().contains(Curses.LEVELS.get())) {
                        AttachmentSync.receiveSyncedDataAttachments(clientMirror, level.registryAccess(), sync.types(), sync.syncPayload());
                    }
                }
                @Override public void send(Packet<?> packet, io.netty.channel.ChannelFutureListener listener) { send(packet); }
                @Override public boolean hasChannel(Identifier channel) { return channel.equals(SyncAttachmentsPayload.TYPE.id()); }
            };
            connection.markClientLoaded();
            gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        }

        @Override
        public void sendSystemMessage(Component text, boolean actionBar) {
            if (text.getContents() instanceof TranslatableContents translated) messages.add(translated.getKey());
        }
    }
}
