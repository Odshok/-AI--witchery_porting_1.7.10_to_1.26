package com.witcheryport.werewolf;

import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class WolfFormSelfTest {
    private WolfFormSelfTest() {}

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 28);
        if (!level.isLoaded(at) || !level.isEmptyBlock(at) || !level.isEmptyBlock(at.below())
                || !level.isEmptyBlock(at.above()) || !level.isEmptyBlock(at.above(2))) {
            source.sendFailure(Component.literal("Wolf forms self-test needs empty, loaded sky at " + at.toShortString()));
            return 0;
        }

        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "WolfFormTest"));
        player.snapTo(Vec3.atBottomCenterOf(at));
        float humanHeight = player.getBbHeight();
        float humanEye = player.getEyeHeight();
        WerewolfPlayer.setLevel(player, 5);
        player.getInventory().setItem(0, new ItemStack(WitcheryItems.ALL.get("mooncharm").get()));
        try {
            level.setBlockAndUpdate(at.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(at.above(), Blocks.STONE.defaultBlockState());
            check(!level.noCollision(player, player.getBoundingBox()), "a standing human cannot fit below the ceiling");

            check(WerewolfEvents.shiftWithCharm(player), "the charm transforms a standing werewolf");
            check(WerewolfPlayer.form(player) == WerewolfPlayer.FORM_WOLF
                    && close(player.getBbWidth(), 0.6F) && close(player.getBbHeight(), 0.8F)
                    && close(player.getEyeY() - player.getY(), 0.736F),
                    "the wolf has its legacy collision box and eye position");
            check(level.noCollision(player, player.getBoundingBox()), "the wolf fits below the one-block ceiling");

            check(WerewolfEvents.shiftWithCharm(player), "the charm restores human form inside the passage");
            check(WerewolfPlayer.form(player) == WerewolfPlayer.FORM_NONE
                    && level.noCollision(player, player.getBoundingBox()), "the restored player fits using the crawl pose");

            level.removeBlock(at.above(), false);
            player.setPose(net.minecraft.world.entity.Pose.STANDING);
            player.setShiftKeyDown(true);
            check(WerewolfEvents.shiftWithCharm(player), "the sneaking user can transform into a wolfman");
            check(WerewolfPlayer.form(player) == WerewolfPlayer.FORM_WOLFMAN
                    && close(player.getBbHeight(), humanHeight) && close(player.getEyeHeight(), humanEye),
                    "standing wolfman has the legacy human dimensions");
            WerewolfPlayer.setForm(player, WerewolfPlayer.FORM_WOLF);
            WerewolfPlayer.setLevel(player, 0);
            check(WerewolfPlayer.form(player) == WerewolfPlayer.FORM_NONE
                    && close(player.getBbHeight(), humanHeight) && close(player.getEyeHeight(), humanEye),
                    "curing a wolf restores the human collision box and eye position immediately");
            source.sendSuccess(() -> Component.literal("Wolf forms self-test passed"), false);
            return 1;
        } catch (IllegalStateException failure) {
            source.sendFailure(Component.literal("Wolf forms self-test failed: " + failure.getMessage()));
            return 0;
        } finally {
            level.removeBlock(at.above(), false);
            level.removeBlock(at.below(), false);
        }
    }

    private static boolean close(double actual, float expected) {
        return Math.abs(actual - expected) < 0.001;
    }

    private static void check(boolean passed, String behavior) {
        if (!passed) {
            throw new IllegalStateException(behavior);
        }
    }
}
