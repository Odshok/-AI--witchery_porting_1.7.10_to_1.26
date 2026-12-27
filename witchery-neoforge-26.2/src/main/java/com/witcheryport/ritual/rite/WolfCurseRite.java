package com.witcheryport.ritual.rite;

import java.util.List;

import com.witcheryport.entity.WerewolfVillager;
import com.witcheryport.entity.Werewolves;
import com.witcheryport.entity.Wolfman;
import com.witcheryport.familiar.Familiar;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryComponents.BoundEntity;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.Rite;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * The curse of the wolf and its cure, on the creature whose hair is in the sacrificed taglock kit. Both need a full moon,
 * a six-witch coven and a cat familiar that masters curses. The curse turns a villager into an infectious werevillager;
 * the cure turns a werevillager or a wolfman back into the plain villager. The curse alerts witch
 * hunters; hunter clothes or three anti-voodoo protections of the victim turn it away (the rite is refunded).
 */
public class WolfCurseRite implements Rite {
    /** Anti-voodoo protections a victim needs to turn the curse away (legacy 3). */
    public static final int VOODOO_STRENGTH = 3;

    private final boolean curse;

    public WolfCurseRite(boolean curse) {
        this.curse = curse;
    }

    @Override
    public void addSteps(List<RitualStep> steps) {
        steps.add(new RitualStep(false) {
            @Override
            protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                if (ticks % 20 != 0) {
                    return Result.STARTING;
                }
                ServerPlayer master = ritual.getInitiatingPlayer(level);
                if (!Werewolves.isFullMoon(level, net.minecraft.world.phys.Vec3.atCenterOf(pos))) {
                    ritual.sendMessage(level, "witchery.rite.wolfcurse.requiresfullmoon");
                    return Result.ABORTED_REFUND;
                }
                if (master == null || !Familiar.hasCurseMastery(master)) {
                    ritual.sendMessage(level, "witchery.rite.wolfcurse.requirescat");
                    return Result.ABORTED_REFUND;
                }
                if (ritual.covenSize() < 6) {
                    ritual.sendMessage(level, "witchery.rite.wolfcurse.requiresfullcoven");
                    return Result.ABORTED_REFUND;
                }
                for (RitualStep.SacrificedItem sacrificed : ritual.sacrificedItems()) {
                    BoundEntity bound = sacrificed.stack().get(WitcheryComponents.BOUND_ENTITY.get());
                    if (bound == null) {
                        continue;
                    }
                    LivingEntity victim = com.witcheryport.item.Taglocks.find(level.getServer(), bound.id());
                    if (victim == null) {
                        ritual.sendMessage(level, "witchery.rite.victimnotfound");
                        return Result.ABORTED_REFUND;
                    }
                    if (!apply(level, ritual, victim)) {
                        return Result.ABORTED_REFUND;
                    }
                    BlockPos at = BlockPos.containing(victim.position());
                    level.sendParticles(curse ? ParticleTypes.FLAME : ParticleTypes.HAPPY_VILLAGER, victim.getX(), victim.getY() + 1.0, victim.getZ(), 25, 0.4,
                            0.8, 0.4, 0.02);
                    level.playSound(null, at, curse ? SoundEvents.ENDER_DRAGON_GROWL : SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 1.0F, 1.0F);
                    return Result.COMPLETED;
                }
                return Result.ABORTED_REFUND;
            }
        });
    }

    private boolean apply(ServerLevel level, ActiveRitual ritual, LivingEntity victim) {
        if (curse) {
            net.minecraft.server.level.ServerPlayer master = ritual.getInitiatingPlayer(level);
            com.witcheryport.entity.WitchHunter.blackMagicPerformed(master);
            // The directed-marker rule is specific to CurseCreatureRite.
            if (com.witcheryport.poppet.Poppets.hunterCurseProtection(victim)) {
                ritual.sendMessage(level, "witchery.rite.blackmagicdampening");
                return false;
            }
            if (com.witcheryport.poppet.Poppets.voodooProtection(master, null, victim, VOODOO_STRENGTH)) {
                ritual.sendMessage(level, "witchery.rite.voodooprotectionactivated");
                return false;
            }
        }
        if (victim instanceof Player player) {
            if (curse) {
                if (com.witcheryport.vampire.Vampirism.isVampire(player)) {
                    ritual.sendMessage(level, "witchery.rite.wolfcurse.hybridsnotallow");
                    return false;
                }
                if (com.witcheryport.werewolf.WerewolfPlayer.isWerewolf(player)) {
                    ritual.sendMessage(level, "witchery.rite.wolfcurse.alreadyactive");
                    return false;
                }
                com.witcheryport.werewolf.WerewolfPlayer.setLevel(player, 1);
                player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("witchery.werewolf.infection").withStyle(net.minecraft.ChatFormatting.DARK_PURPLE));
                return true;
            }
            if (!com.witcheryport.werewolf.WerewolfPlayer.isWerewolf(player)) {
                ritual.sendMessage(level, "witchery.rite.wolfcurse.notactive");
                return false;
            }
            if (com.witcheryport.werewolf.WerewolfPlayer.level(player) != 1 && player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(ritual.getLocation())) > 64.0) {
                ritual.sendMessage(level, "witchery.rite.wolfcurse.toofar");
                return false;
            }
            if (level.getRandom().nextInt(4) != 0) {
                com.witcheryport.werewolf.WerewolfPlayer.setLevel(player, 0);
            }
            return true;
        }
        if (curse) {
            if (victim instanceof WerewolfVillager || victim instanceof Wolfman) {
                ritual.sendMessage(level, "witchery.rite.wolfcurse.alreadyactive");
                return false;
            }
            if (victim instanceof Villager villager) {
                return Wolfman.curse(level, villager, true) != null;
            }
            ritual.sendMessage(level, "witchery.rite.wolfcurse.nothuman");
            return false;
        }
        if (victim instanceof WerewolfVillager were) {
            return Wolfman.cure(level, were) != null;
        }
        if (victim instanceof Wolfman wolfman) {
            wolfman.turnBackIntoVillager(level, true);
            return true;
        }
        ritual.sendMessage(level, "witchery.rite.wolfcurse.notactive");
        return false;
    }
}
