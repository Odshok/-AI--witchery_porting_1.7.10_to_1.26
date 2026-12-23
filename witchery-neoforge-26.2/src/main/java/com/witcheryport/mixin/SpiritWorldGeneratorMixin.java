package com.witcheryport.mixin;

import com.witcheryport.registry.WitcheryDimensions;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.dimension.LevelStem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(MinecraftServer.class)
abstract class SpiritWorldGeneratorMixin {
    // A dimension JSON cannot refer to the save's selected generator (flat, amplified, etc.).
    // Match WorldProviderDreamWorld while keeping separate chunk storage and generation state.
    @ModifyArgs(method = "createLevels", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerLevel;<init>(Lnet/minecraft/server/MinecraftServer;Ljava/util/concurrent/Executor;"
            + "Lnet/minecraft/world/level/storage/LevelStorageSource$LevelStorageAccess;Lnet/minecraft/world/level/storage/ServerLevelData;"
            + "Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/world/level/dimension/LevelStem;ZJLjava/util/List;Z)V"))
    private void witchery$spiritGenerator(Args args) {
        if (args.get(4) != WitcheryDimensions.SPIRIT_WORLD) return;
        MinecraftServer server = args.get(0);
        LevelStem overworld = server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM).getValue(LevelStem.OVERWORLD);
        LevelStem spirit = args.get(5);
        args.set(5, new LevelStem(spirit.type(), overworld.generator(), overworld.seedOverride()));
    }
}
