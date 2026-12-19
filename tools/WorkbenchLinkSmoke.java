package dev.slimeaddition;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.io.File;

public final class WorkbenchLinkSmoke implements ClientModInitializer {
    private boolean connecting;
    private int ticks, joinedTicks;
    private PlannerScreen workbench;

    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            try {
                if (++ticks > 1800) throw new AssertionError("test timed out");
                if (!connecting && client.currentScreen instanceof TitleScreen && client.getOverlay() == null) {
                    connecting = true;
                    String address = "127.0.0.1:25871";
                    ConnectScreen.connect(client.currentScreen, client, ServerAddress.parse(address),
                            new ServerInfo("MFHA disposable lab", address, ServerInfo.ServerType.OTHER), false, null);
                }
                if (client.player == null) return;
                switch (++joinedTicks) {
                    case 100 -> {
                        var pos = new BlockPos(7, 65, 8);
                        client.interactionManager.interactBlock(client.player, Hand.MAIN_HAND,
                                new BlockHitResult(Vec3d.ofCenter(pos).add(0, 0, .5), Direction.SOUTH, pos, false));
                    }
                    case 137 -> {
                        require(client.currentScreen == null, "right-click unexpectedly opened a screen");
                        openWithF8();
                    }
                    case 147 -> {
                        workbench = (PlannerScreen) client.currentScreen;
                        click("节点分类");
                        click("等距地图");
                        GLFW.glfwSetWindowSize(client.getWindow().getHandle(), 1280, 720);
                    }
                    case 174 -> ScreenshotRecorder.saveScreenshot(new File("."), "live-network.png",
                            client.getFramebuffer(), 1, result -> System.out.println(result.getString()));
                    case 181 -> {
                        click("用于备货");
                        require(workbench.usingNetworkStock() && client.currentScreen == workbench, "live planning transition");
                        click("库存总览");
                        click("网络分析");
                        require(client.currentScreen == workbench && workbench.usingNetworkStock(), "session across modules");
                        workbench.close();
                        require(client.currentScreen == null, "close");
                    }
                    case 209 -> openWithF8();
                    case 221 -> {
                        workbench = (PlannerScreen) client.currentScreen;
                        click("用于备货");
                        require(workbench.usingNetworkStock(), "binding retained across close");
                        System.out.println("WORKBENCH LINK PASSED");
                        client.scheduleStop();
                    }
                }
            } catch (Throwable error) {
                error.printStackTrace();
                System.out.println("WORKBENCH LINK FAILED at " + joinedTicks);
                client.scheduleStop();
            }
        });
    }

    private void click(String title) {
        workbench.children().stream().filter(ButtonWidget.class::isInstance).map(ButtonWidget.class::cast)
                .filter(b -> b.active && b.visible && b.getMessage().getString().equals(title))
                .findFirst().orElseThrow(() -> new AssertionError(title)).onPress(null);
    }

    private static void openWithF8() {
        KeyBinding.onKeyPressed(InputUtil.Type.KEYSYM.createFromCode(GLFW.GLFW_KEY_F8));
    }

    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
