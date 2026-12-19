package dev.slimeaddition;

import static dev.slimeaddition.protocol.AnalyzerWire.*;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.MouseInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.util.ScreenshotRecorder;
import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

public final class WorkbenchSmoke implements ClientModInitializer {
    private PlannerScreen screen;
    private AnalyzerSession session;
    private int tick;

    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            try {
                if (screen == null) {
                    if (!(client.currentScreen instanceof TitleScreen) || client.getOverlay() != null) return;
                    setup(client);
                    return;
                }
                switch (++tick) {
                    case 3 -> click("网络分析");
                    case 8 -> shot(client, "unbound");
                    case 12 -> { attachSnapshot(); click("备货计划"); click("网络分析"); }
                    case 20 -> shot(client, "network-compact");
                    case 25 -> click("用于备货");
                    case 30 -> {
                        require(client.currentScreen == screen && screen.usingNetworkStock(), "same screen and live stock");
                        shot(client, "prep-compact");
                    }
                    case 36 -> { click("库存总览"); search().setText("下界之星"); }
                    case 44 -> shot(client, "stock-compact");
                    case 48 -> GLFW.glfwSetWindowSize(client.getWindow().getHandle(), 1280, 720);
                    case 59 -> { click("配方库"); search().setText("电动马达"); }
                    case 65 -> shot(client, "recipe");
                    case 67 -> click("查看与编辑");
                    case 75 -> shot(client, "edit");
                    case 80 -> { click("添加材料"); search().setText("铜线"); }
                    case 86 -> shot(client, "picker");
                    case 90 -> click("铜线");
                    case 93 -> { click("全局搜索"); search().setText("网桥"); }
                    case 100 -> shot(client, "search");
                    case 103 -> click("设备 · 网桥");
                    case 108 -> { require(client.currentScreen == screen, "search stayed in workbench"); click("等距地图"); }
                    case 112 -> { click("全部高度"); click("单层 Y"); }
                    case 115 -> search().setText("");
                    case 119 -> shot(client, "network-iso");
                    case 124 -> click("产线流向");
                    case 128 -> shot(client, "routes");
                    case 132 -> { click("备货计划"); shot(client, "prep-wide"); }
                    case 135 -> session.end("测试撤权");
                    case 141 -> {
                        require(!screen.usingNetworkStock() && client.currentScreen == screen, "revocation stayed in workbench");
                        click("库存总览");
                    }
                    case 148 -> shot(client, "stock");
                    case 152 -> GLFW.glfwSetWindowSize(client.getWindow().getHandle(), 640, 480);
                    case 163 -> click("网络");
                    case 169 -> shot(client, "revoked");
                    case 175 -> {
                        click("配方库"); search().setText("电动马达");
                        hover(client, 70, 74);
                    }
                    case 190 -> shot(client, "recipe-placement-hover");
                    case 195 -> {
                        click("备货计划");
                        hover(client, 135, 90);
                    }
                    case 210 -> shot(client, "prep-compact-tooltip");
                    case 216 -> {
                        GLFW.glfwSetWindowSize(client.getWindow().getHandle(), 1280, 720);
                        click("配方库");
                        search().setText("电动马达");
                    }
                    case 230 -> shot(client, "recipe-placement-preview");
                    case 235 -> {
                        String sixBySix = RecipeCatalog.bundled().layouts().entrySet().stream()
                                .filter(entry -> entry.getValue().columns() == 6).map(Map.Entry::getKey)
                                .sorted().findFirst().orElseThrow();
                        search().setText(sixBySix);
                        hover(client, 145, 74);
                    }
                    case 251 -> shot(client, "recipe-placement-6x6");
                    case 254 -> {
                        var field = search();
                        screen.setFocused(field);
                        var e = new KeyInput(GLFW.GLFW_KEY_E, 0, 0);
                        screen.keyPressed(e);
                        require(client.currentScreen == screen, "E closed a focused search");
                        field.setText("");
                        screen.charTyped(new CharInput('e', 0));
                        require(field.getText().equals("e"), "E cannot be typed");
                        require(screen.keyPressed(new KeyInput(GLFW.GLFW_KEY_F8, 0, 0))
                                && client.currentScreen != screen, "F8 failed to close while editing");
                        client.setScreen(screen);
                        screen.setFocused(null);
                        require(screen.keyPressed(e) && client.currentScreen != screen, "E failed to close");
                        client.setScreen(screen);
                        require(screen.keyPressed(new KeyInput(GLFW.GLFW_KEY_ESCAPE, 0, 0))
                                && client.currentScreen != screen, "Esc failed to close");
                    }
                    case 258 -> { System.out.println("WORKBENCH SMOKE PASSED"); client.scheduleStop(); }
                }
            } catch (Throwable failure) {
                failure.printStackTrace();
                System.out.println("WORKBENCH SMOKE FAILED");
                client.scheduleStop();
            }
        });
    }

    private void attachSnapshot() throws ReflectiveOperationException {
        var field = PlannerScreen.class.getDeclaredField("analyzer");
        field.setAccessible(true);
        field.set(screen, new AnalyzerPanel(session, new AnalyzerLocator()));
    }

    private void setup(MinecraftClient client) throws Exception {
        var store = new ProfileStore(Path.of("test-data"), "workbench-" + System.nanoTime());
        long now = System.currentTimeMillis();
        var profile = store.load().withStock("Networks", new ProfileStore.Stock(now, Map.of(
                        "minecraft:nether_star", 1L, "minecraft:iron_ingot", 128L, "slimefun:copper_dust", 24L)), Map.of())
                .withOrder(new Planner.Order("slimefun:ntw_grid", 4, false, 0), Map.of());
        store.save(profile);
        screen = new PlannerScreen(store, profile, null, true);
        long time = System.nanoTime();
        session = new AnalyzerSession(new Open(1, "minecraft:overworld", 0, 65, 0), time, true, true);
        var devices = List.of(new Device(0, 65, 0, -1, "CONTROLLER", "NTW_CONTROLLER", "网络控制器"),
                new Device(1, 65, 0, 0, "BRIDGE", "NTW_BRIDGE", "网桥"),
                new Device(2, 65, 0, 1, "GRID", "NTW_GRID", "网格"),
                new Device(1, 65, 1, 1, "PUSHER", "NTW_PUSHER", "推送器"),
                new Device(1, 66, 1, 3, "GRABBER", "NTW_GRABBER", "抓取器"),
                new Device(2, 66, 1, 4, "GRID", "NTW_GRID", "上层网格"));
        session.accept(new Header(1, 1, now, devices.size(), 50, false, 120,
                Map.of("CONTROLLER", 1, "GRID", 2, "BRIDGE", 1, "PUSHER", 1, "GRABBER", 1), "", "示例", 2), time);
        session.accept(new Page(1, 1, 0, List.of(
                new Row("minecraft:nether_star", "下界之星", "minecraft:nether_star", 3, 1, 0),
                new Row("slimefun:electric_motor", "电动马达", "minecraft:furnace", 12, 0, 0))), time);
        session.accept(new Topology(1, 1, 1, devices.size(), ""), time);
        session.accept(new Devices(1, 1, 0, devices), time);
        session.accept(new Routes(1, 1, 0, 2, List.of(
                new Route(Role.FEED, 1, 65, 1, "测试电炉", "minecraft:cobblestone"),
                new Route(Role.RETURN, 1, 66, 1, "测试电炉", "输出回流"))), time);
        session.accept(new End(1, 1), time);
        require(session.devices().size() == devices.size(), session.topologyIssue());
        client.setScreen(screen);
    }

    private void click(String title) {
        List<ButtonWidget> buttons = screen.children().stream().filter(ButtonWidget.class::isInstance)
                .map(ButtonWidget.class::cast).filter(b -> b.active && b.visible && b.getMessage().getString().startsWith(title)).toList();
        if (buttons.isEmpty() && title.equals("网络")) { click("网络分析"); return; }
        var button = buttons.getFirst();
        require(screen.mouseClicked(new Click(button.getX() + button.getWidth() / 2.0,
                button.getY() + 8, new MouseInput(0, 0)), false), "click " + title);
    }

    private TextFieldWidget search() {
        return screen.children().stream().filter(TextFieldWidget.class::isInstance)
                .map(TextFieldWidget.class::cast).filter(f -> f.visible).findFirst().orElseThrow();
    }

    private static void hover(MinecraftClient client, int x, int y) {
        var window = client.getWindow();
        GLFW.glfwSetCursorPos(window.getHandle(), x * window.getWidth() / (double) window.getScaledWidth(),
                y * window.getHeight() / (double) window.getScaledHeight());
    }

    private static void shot(MinecraftClient client, String name) {
        ScreenshotRecorder.saveScreenshot(new File("."), name + ".png", client.getFramebuffer(),
                1, text -> System.out.println(text.getString()));
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
