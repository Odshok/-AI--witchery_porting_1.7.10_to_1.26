package com.witcheryport.entity;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.witcheryport.coven.Coven;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryComponents.BoundEntity;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A witch who wants to join a coven. Talk to her (right-click) and she offers a quest; finish it by handing her the
 * items (or the trophy of the creature she sets on you) and she joins your coven. Once in a coven she is called to the
 * circle during rituals. She is not interested in anyone who has no familiar out in the world.
 */
public class CovenWitch extends PathfinderMob {
    private static final EntityDataAccessor<Integer> SKIN = SynchedEntityData.defineId(CovenWitch.class, EntityDataSerializers.INT);

    private static final String[] FIRST_NAMES = {"Abigail", "Agatha", "Alcina", "Amelia", "Anastasia", "Arachne", "Aradia", "Astrid", "Aurora", "Beatrix",
            "Belladonna", "Bianca", "Calliope", "Carmilla", "Cassandra", "Cecelia", "Circe", "Cordelia", "Daphne", "Delilah", "Desdemona", "Drusilla",
            "Ebony", "Elvira", "Esmerelda", "Evangeline", "Granny", "Hecate", "Hepzibah", "Isolde", "Ivy", "Jinx", "Lavinia", "Lilith", "Luna", "Lydia",
            "Magdalena", "Medea", "Minerva", "Morgana", "Morticia", "Nyx", "Ophelia", "Pandora", "Persephone", "Raven", "Rowena", "Sabrina", "Selene",
            "Tabitha", "Tempest", "Umbra", "Verona", "Violet", "Willow", "Zinnia"};
    private static final String[] SURNAMES = {"Addams", "Ashwood", "Bathory", "Black", "Blackthorn", "Blackwood", "Bloodmoore", "Bonehart", "Broomwood",
            "Cackler", "Coffin", "Crowley", "Darkmoore", "Deadwood", "DeWinter", "Dracul", "Drake", "Eldritch", "Fang", "Frost", "Graves", "Grimm",
            "Harker", "Hemlock", "Hex", "Hollow", "LeFay", "Mandrake", "Moonie", "Nightwalker", "Owl", "Poe", "Ravencraft", "Redgrave", "Shade",
            "Shadow", "Spellman", "Stormwind", "Thornwood", "Valentine", "Webb", "Winterwood", "Witchey", "Wolfstone"};

    /** A quest: what she says, how many items she needs, which item, and whether she sets a creature on the player. */
    private enum Quest {
        FIGHT_SPIDER("witchery.witch.quest.fightspider", 1),
        FIGHT_ZOMBIE("witchery.witch.quest.fightzombie", 1),
        DEMON_HEART("witchery.witch.quest.getdemonheart", 1),
        CRYSTAL_BALL("witchery.witch.quest.makecrystalball", 1),
        BONES("witchery.witch.quest.getbones", 30),
        GROTESQUE("witchery.witch.quest.makegrotesquebrew", 5),
        NECROSTONE("witchery.witch.quest.makenecrostone", 1);

        final String text;
        final int items;

        Quest(String text, int items) {
            this.text = text;
            this.items = items;
        }

        boolean accepts(ItemStack stack, CovenWitch witch) {
            return switch (this) {
                case FIGHT_SPIDER, FIGHT_ZOMBIE -> {
                    BoundEntity trophy = stack.get(WitcheryComponents.BOUND_ENTITY.get());
                    yield trophy != null && trophy.id().equals(witch.getUUID());
                }
                case DEMON_HEART -> stack.is(WitcheryItems.ALL.get("ingredient_demonheart").get());
                case CRYSTAL_BALL -> stack.is(WitcheryItems.ALL.get("crystalball").get());
                case BONES -> stack.is(Items.BONE);
                case GROTESQUE -> stack.is(WitcheryItems.ALL.get("ingredient_brewgrotesque").get());
                case NECROSTONE -> stack.is(WitcheryItems.ALL.get("ingredient_necrostone").get());
            };
        }
    }

    private @Nullable UUID owner;
    private @Nullable UUID questOfferedTo;
    private boolean questAccepted;
    private int questType;
    private int questItemsNeeded;
    private int timeToLive = -1;

    public CovenWitch(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 30.0).add(Attributes.MOVEMENT_SPEED, 0.25);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SKIN, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(10, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    public int getSkin() {
        return entityData.get(SKIN);
    }

    public void setSkin(int skin) {
        entityData.set(SKIN, skin);
    }

    public boolean isTamed() {
        return owner != null;
    }

    public @Nullable UUID getOwner() {
        return owner;
    }

    public void setOwner(@Nullable UUID owner) {
        this.owner = owner;
        setPersistenceRequired();
    }

    /** A coven member brought to a circle leaves again after this many ticks. */
    public void setTimeToLive(int ticks) {
        timeToLive = ticks;
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level, net.minecraft.world.DifficultyInstance difficulty,
            EntitySpawnReason reason, @Nullable SpawnGroupData data) {
        setSkin(random.nextInt(5));
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    public static String generateName(net.minecraft.util.RandomSource random) {
        return FIRST_NAMES[random.nextInt(FIRST_NAMES.length)] + " " + SURNAMES[random.nextInt(SURNAMES.length)];
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return !isTamed() && super.removeWhenFarAway(distanceToClosestPlayer);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level() instanceof ServerLevel level && timeToLive > 0 && --timeToLive == 0) {
            level.sendParticles(ParticleTypes.PORTAL, getX(), getY() + 1.0, getZ(), 30, 0.4, 1.0, 0.4, 0.1);
            discard();
        }
    }

    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel level && owner != null && hasCustomName()) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
            if (player != null) {
                Coven.remove(player, getCustomName().getString());
            }
        }
        super.die(source);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.WITCH_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WITCH_DEATH;
    }

    private void say(Player player, String text) {
        player.sendSystemMessage(Component.literal("<" + getName().getString() + "> ").append(Component.translatable(text)).withStyle(ChatFormatting.BLUE));
        playSound(SoundEvents.WITCH_CELEBRATE, 0.5F, 1.0F);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (level().isClientSide() || isTamed()) {
            return InteractionResult.SUCCESS;
        }
        if (!hasCustomName()) {
            setCustomName(Component.literal(generateName(random)));
            setPersistenceRequired();
        }
        if (questAccepted) {
            if (!player.getUUID().equals(questOfferedTo)) {
                say(player, "witchery.witch.say.begone");
            } else if (Coven.isFull(player)) {
                resetQuest();
                say(player, "witchery.witch.say.covenfull");
            } else {
                ItemStack held = player.getItemInHand(hand);
                Quest quest = Quest.values()[questType];
                if (!held.isEmpty() && quest.accepts(held, this)) {
                    held.shrink(1);
                    if (--questItemsNeeded <= 0) {
                        if (Coven.add(player, new Coven.Member(getName().getString(), getSkin()))) {
                            owner = player.getUUID();
                            setPersistenceRequired();
                            say(player, "witchery.witch.say.joinedcoven");
                        } else {
                            say(player, "witchery.witch.say.tricked");
                            setTarget(player);
                            resetQuest();
                        }
                    } else {
                        player.sendSystemMessage(Component.literal("<" + getName().getString() + "> ").append(Component.translatable("witchery.witch.say.questitemsremaining", questItemsNeeded))
                                .withStyle(ChatFormatting.BLUE));
                    }
                } else {
                    say(player, "witchery.witch.say.questnotfinished");
                }
            }
        } else if (!player.getUUID().equals(questOfferedTo)) {
            if (Coven.isFull(player)) {
                say(player, "witchery.witch.say.covenfull");
            } else if (!com.witcheryport.familiar.Familiar.hasActive(player)) {
                // she wants nothing to do with someone who has no familiar out beside them
                say(player, "witchery.witch.say.notinterested" + (1 + random.nextInt(3)));
            } else {
                questOfferedTo = player.getUUID();
                questType = random.nextInt(Quest.values().length);
                questItemsNeeded = Quest.values()[questType].items;
                say(player, Quest.values()[questType].text);
            }
        } else if (Coven.isFull(player)) {
            questOfferedTo = null;
            say(player, "witchery.witch.say.covenfull");
        } else {
            questAccepted = true;
            startQuest(player);
            say(player, "witchery.witch.say.questaccepted");
        }
        return InteractionResult.SUCCESS;
    }

    private void resetQuest() {
        questAccepted = false;
        questType = 0;
        questOfferedTo = null;
    }

    private void startQuest(Player player) {
        Quest quest = Quest.values()[questType];
        if (!(level() instanceof ServerLevel level) || quest != Quest.FIGHT_SPIDER && quest != Quest.FIGHT_ZOMBIE) {
            return;
        }
        Mob pet = quest == Quest.FIGHT_SPIDER ? (Mob) new Spider(net.minecraft.world.entity.EntityTypes.SPIDER, level) : new Zombie(level);
        pet.setPos(getX(), getY(), getZ());
        pet.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
        pet.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(5.0);
        pet.setHealth(100.0F);
        pet.setTarget(player);
        pet.setCustomName(Component.translatable("witchery.witch.pet", getName()));
        pet.addTag(QUEST_TAG_PREFIX + getUUID());
        level.addFreshEntity(pet);
        level.sendParticles(ParticleTypes.WITCH, pet.getX(), pet.getY() + 1.0, pet.getZ(), 20, 0.5, 1.0, 0.5, 0.05);
    }

    /** Tag put on a quest pet; its drop carries the witch so she recognises the trophy. */
    public static final String QUEST_TAG_PREFIX = "witchery_quest_";

    /** The trophy a quest pet drops: spider eye or rotten flesh bound to the witch who sent it. */
    public static ItemStack trophy(UUID witch, String witchName, boolean spider) {
        ItemStack stack = new ItemStack(spider ? Items.SPIDER_EYE : Items.ROTTEN_FLESH);
        stack.set(WitcheryComponents.BOUND_ENTITY.get(), new BoundEntity(witch, witchName));
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.translatable(spider ? "witchery.witch.peteye" : "witchery.witch.petflesh", witchName));
        return stack;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Skin", getSkin());
        output.putBoolean("QuestAccepted", questAccepted);
        output.putInt("QuestType", questType);
        output.putInt("QuestItemsNeeded", questItemsNeeded);
        output.putInt("SuicideIn", timeToLive);
        if (owner != null) {
            output.putString("Owner", owner.toString());
        }
        if (questOfferedTo != null) {
            output.putString("QuestOfferedTo", questOfferedTo.toString());
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setSkin(input.getIntOr("Skin", 0));
        questAccepted = input.getBooleanOr("QuestAccepted", false);
        questType = Math.min(Math.max(input.getIntOr("QuestType", 0), 0), Quest.values().length - 1);
        questItemsNeeded = input.getIntOr("QuestItemsNeeded", 0);
        timeToLive = input.getIntOr("SuicideIn", -1);
        String stored = input.getStringOr("Owner", "");
        owner = stored.isEmpty() ? null : UUID.fromString(stored);
        stored = input.getStringOr("QuestOfferedTo", "");
        questOfferedTo = stored.isEmpty() ? null : UUID.fromString(stored);
    }

}
