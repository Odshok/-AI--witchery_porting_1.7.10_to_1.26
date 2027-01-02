package acceptance;

import java.util.List;
import java.util.Objects;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.ClientCommandHandler;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod("witchery_solo_probe")
public final class SoloProbe {
    private static final List<String> MACHINES = List.of("witchesovenidle", "distilleryidle", "spinningwheel", "kettle", "cauldron");
    private static final int[] SLOTS = {5, 7, 5};
    private static final int[] GRID = {1, 3, 4, 5, 6, 7, 8};
    private volatile BlockPos base;
    private boolean setup;
    private int age;
    private int delay;
    private int step;
    private int openAttempts;

    public SoloProbe() {
        if (Boolean.getBoolean("witchery.pairedProbe")) {
            NeoForge.EVENT_BUS.addListener(new PairProbe()::tick);
        } else {
            NeoForge.EVENT_BUS.addListener(this::tick);
        }
    }

    private void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        var server = client.getSingleplayerServer();
        var player = client.player;
        if (server == null || player == null || step < 0) return;
        require(++age < 1600, "singleplayer probe timed out at step " + step);
        if (!setup) {
            setup = true;
            var id = player.getUUID();
            server.execute(() -> prepare(Objects.requireNonNull(server.getPlayerList().getPlayer(id))));
            return;
        }
        var site = base;
        if (site == null || ++delay < 8 || player.distanceToSqr(Vec3.atCenterOf(site)) > 16) return;
        delay = 0;
        if (step < 6) {
            int index = step / 2;
            var target = site.north().east(index - 1);
            if (step % 2 == 0) {
                if (!client.level.getBlockState(target).is(block(MACHINES.get(index)))) return;
                use(client, target);
            } else {
                if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)
                        || screen.getMenu().slots.size() != SLOTS[index] + 36) {
                    if (client.gui.screen() != null) client.gui.screen().onClose();
                    require(++openAttempts <= 5, "could not open " + MACHINES.get(index));
                    use(client, target);
                    return;
                }
                if (ModList.get().isLoaded("jei")) {
                    if (ClientCommandHandler.getDispatcher().getRoot().getChild("witcheryjei") == null) return;
                    PairProbe.clickIndicator(screen, index == 1 ? 85 : 91, index == 1 ? 30 : 28);
                    var recipes = client.gui.screen();
                    require(recipes != null && recipes != screen, "indicator did not open recipes for " + MACHINES.get(index));
                    recipes.onClose();
                    require(client.gui.screen() == screen, "JEI did not return to " + MACHINES.get(index));
                }
                player.closeContainer();
                openAttempts = 0;
                if (index == 2) {
                    server.execute(() -> setHand(server.getPlayerList().getPlayer(player.getUUID()), new ItemStack(Items.WATER_BUCKET)));
                }
            }
        } else if (step < 10) {
            int index = (step - 6) / 2;
            if (step % 2 == 0) {
                if (!player.getMainHandItem().is(Items.WATER_BUCKET)) return;
                use(client, site.south().east(index));
            } else {
                if (!player.getMainHandItem().is(Items.BUCKET)) return;
                server.execute(() -> setHand(server.getPlayerList().getPlayer(player.getUUID()), index == 0
                        ? new ItemStack(Items.WATER_BUCKET) : ItemStack.EMPTY));
            }
        } else if (step == 10) {
            if (!player.getMainHandItem().isEmpty()) return;
            use(client, site.west());
        } else if (step < 20) {
            if (!(player.containerMenu instanceof CraftingMenu menu)) return;
            if (step <= 17) {
                int ingredient = step - 11;
                client.gameMode.handleContainerInput(menu.containerId, menu.getInputGridSlots().get(GRID[ingredient]).index,
                        ingredient + 1, ContainerInput.SWAP, player);
            } else if (step == 18) {
                require(menu.getSlot(0).getItem().is(block("witchesovenidle").asItem()), "witches oven craft result");
                client.gameMode.handleContainerInput(menu.containerId, 0, 0, ContainerInput.SWAP, player);
            } else {
                require(player.getMainHandItem().is(block("witchesovenidle").asItem())
                        && menu.getInputGridSlots().stream().allMatch(slot -> slot.getItem().isEmpty()), "craft consumption");
                player.closeContainer();
                server.execute(() -> setHand(server.getPlayerList().getPlayer(player.getUUID()),
                        new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse("witchery:ingredient_bookoven")))));
            }
        } else if (step == 20) {
            if (!player.getMainHandItem().is(BuiltInRegistries.ITEM.getValue(Identifier.parse("witchery:ingredient_bookoven")))) return;
            client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
        } else {
            if (client.gui.screen() == null) return;
            require(!(client.gui.screen() instanceof AbstractContainerScreen<?>), "book did not open a reading screen");
            boolean jei = ModList.get().isLoaded("jei");
            if (jei) {
                var commands = ClientCommandHandler.getDispatcher();
                try {
                    require(commands.execute("witcheryjei check navigation", ClientCommandHandler.getSource()) == 1, "JEI navigation");
                } catch (CommandSyntaxException failure) {
                    throw new IllegalStateException("Could not run the JEI navigation check", failure);
                }
            }
            LogUtils.getLogger().info("Packed singleplayer passed: {}, JEI={}, three menus, both pots, oven craft and book",
                    server.getWorldData().getLevelName(), jei);
            step = -1;
            client.stop();
            return;
        }
        step++;
    }

    private void prepare(ServerPlayer player) {
        var level = player.level();
        var site = player.blockPosition().above(16);
        for (var pos : BlockPos.betweenClosed(site.offset(-2, -1, -2), site.offset(2, -1, 2))) {
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        }
        for (int i = 0; i < 3; i++) level.setBlockAndUpdate(site.north().east(i - 1), block(MACHINES.get(i)).defaultBlockState());
        for (int i = 0; i < 2; i++) level.setBlockAndUpdate(site.south().east(i), block(MACHINES.get(i + 3)).defaultBlockState());
        level.setBlockAndUpdate(site.west(), Blocks.CRAFTING_TABLE.defaultBlockState());
        setHand(player, ItemStack.EMPTY);
        for (int i = 0; i < GRID.length; i++) {
            player.getInventory().setItem(i + 1, new ItemStack(i == 0 || i == 5 ? Items.IRON_BARS : Items.IRON_INGOT));
        }
        player.teleportTo(site.getX() + .5, site.getY(), site.getZ() + .5);
        base = site;
    }

    private static void setHand(ServerPlayer player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
    }

    private static net.minecraft.world.level.block.Block block(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("witchery", id));
    }

    private static void use(Minecraft client, BlockPos pos) {
        client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos).add(0, .5, 0), Direction.UP, pos, false));
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
