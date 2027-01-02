package acceptance;

import java.nio.file.Files;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.ClientCommandHandler;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

final class PairProbe {
    private static final BlockPos DISTILLERY = new BlockPos(134, 232, 131);
    private static final BlockPos KETTLE = new BlockPos(136, 232, 131);
    private final boolean jei = ModList.get().isLoaded("jei");
    private int age;
    private int stage;
    private int delay;
    private int stock;
    private AbstractContainerScreen<?> machine;

    void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (marker(client, "pair-abort")) {
            client.stop();
            return;
        }
        var player = client.player;
        if (player == null || stage < 0 || !marker(client, "pair-ready")) return;
        require(++age < 4800, "paired client timed out at stage " + stage);
        if (++delay < 8) return;
        delay = 0;
        switch (stage) {
            case 0 -> {
                if (player.distanceToSqr(Vec3.atCenterOf(DISTILLERY)) > 20 || client.gui.screen() != null) return;
                use(client, DISTILLERY);
            }
            case 1 -> {
                if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
                require(screen.getMenu().slots.size() == 43, "distillery did not open");
                machine = screen;
                if (jei) {
                    try {
                        require(ClientCommandHandler.getDispatcher().execute("witcheryjei check distillery",
                                ClientCommandHandler.getSource()) == 1, "distillery recipe check");
                    } catch (CommandSyntaxException failure) {
                        throw new IllegalStateException("Could not check the distillery", failure);
                    }
                    clickIndicator(screen, 85, 30);
                }
            }
            case 2 -> {
                if (jei) {
                    require(client.gui.screen() != machine && client.gui.screen() != null, "indicator did not open its recipe screen");
                    LogUtils.getLogger().info("Packed paired client viewing distillery recipes: {}", player.getGameProfile().name());
                } else {
                    if (!marker(client, "pair-collect")) return;
                    var menu = machine.getMenu();
                    var output = menu.getSlot(3).getItem();
                    require(output.is(BuiltInRegistries.ITEM.getValue(Identifier.parse("witchery:ingredient_enderdew"))),
                            "expected Ender Dew in the first output");
                    stock = output.getCount();
                    client.gameMode.handleContainerInput(menu.containerId, 3, 0, ContainerInput.QUICK_MOVE, player);
                }
            }
            case 3 -> {
                if (jei) {
                    if (!marker(client, "pair-release")) return;
                    client.gui.screen().onClose();
                    player.closeContainer();
                } else {
                    require(machine.getMenu().getSlot(3).getItem().isEmpty(), "distillery output slot stayed filled");
                    int count = 0;
                    for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                        var stack = player.getInventory().getItem(slot);
                        if (stack.is(BuiltInRegistries.ITEM.getValue(Identifier.parse("witchery:ingredient_enderdew")))) {
                            count += stack.getCount();
                        }
                    }
                    require(count == stock, "distillery product was not collected exactly once");
                    player.closeContainer();
                    LogUtils.getLogger().info("Packed paired client collected {} Ender Dew: {}", stock, player.getGameProfile().name());
                }
            }
            case 4 -> {
                if (marker(client, "pair-finish")) {
                    stage = -1;
                    client.stop();
                    return;
                }
                if (player.distanceToSqr(Vec3.atCenterOf(KETTLE)) > 20 || !player.getMainHandItem().is(Items.GLASS_BOTTLE)) return;
                use(client, KETTLE);
            }
            case 5 -> {
                if (!player.getMainHandItem().is(BuiltInRegistries.ITEM.getValue(Identifier.parse("witchery:ingredient_brewlove")))) return;
                require(player.getMainHandItem().getCount() == 1, "kettle produced more than one portion");
                LogUtils.getLogger().info("Packed paired client bottled one brew: {} JEI={}", player.getGameProfile().name(), jei);
                stage = -1;
                client.stop();
                return;
            }
            default -> throw new IllegalStateException("Unexpected paired stage " + stage);
        }
        stage++;
    }

    private static boolean marker(Minecraft client, String name) {
        return Files.isRegularFile(client.gameDirectory.toPath().resolve(name));
    }

    private static void use(Minecraft client, BlockPos pos) {
        client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos).add(0, .5, 0), Direction.UP, pos, false));
    }

    static void clickIndicator(AbstractContainerScreen<?> screen, int x, int y) {
        var click = new MouseButtonEvent(screen.getLeftPos() + x, screen.getTopPos() + y,
                new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT, 0));
        if (!NeoForge.EVENT_BUS.post(new ScreenEvent.MouseButtonPressed.Pre(screen, click, false)).isCanceled()) {
            screen.mouseClicked(click, false);
        }
        var current = Minecraft.getInstance().gui.screen();
        if (current != null && !NeoForge.EVENT_BUS.post(new ScreenEvent.MouseButtonReleased.Pre(current, click)).isCanceled()) {
            current.mouseReleased(click);
        }
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
