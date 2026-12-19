package dev.slimeaddition;

import dev.slimeaddition.protocol.AnalyzerWire.Role;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.input.MouseInput;
import net.minecraft.client.network.*;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.*;

import java.io.File;

public class LinkSmoke implements ClientModInitializer {
    int t, wait;
    boolean connecting;
    MinecraftClient mc;
    String mode = System.getProperty("labMode", "m0");
    java.util.Map<String, Long> grid = new java.util.HashMap<>();

    void grid() {
        var handler = ((HandledScreen<?>) mc.currentScreen).getScreenHandler();
        for (int i = 0; i < 54; i++) {
            var row =
                    SlimeAdditionClient.networkItem(
                            handler.getSlot(i).getStack(), NetworkStock.Kind.GRID);
            if (row != null) grid.put(row.id(), row.count());
        }
        System.out.println(
                "LAB real grid read " + grid.size() + " star=" + grid.get("minecraft:nether_star"));
    }

    void click(int x, int z) {
        var pos = new BlockPos(x, 65, z);
        mc.interactionManager.interactBlock(
                mc.player,
                Hand.MAIN_HAND,
                new BlockHitResult(Vec3d.ofCenter(pos).add(0, 0, .5), Direction.SOUTH, pos, false));
    }

    void shot(String name) {
        System.out.println("LAB shot " + name + " " + mc.currentScreen);
        ScreenshotRecorder.saveScreenshot(
                new File("."),
                mode + "-" + name + ".png",
                mc.getFramebuffer(),
                1,
                text -> System.out.println(text.getString()));
    }

    void done() {
        System.out.println("LAB PASSED " + mode);
        mc.scheduleStop();
    }

    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(
                client -> {
                    mc = client;
                    try {
                        if (!connecting
                                && client.currentScreen instanceof TitleScreen
                                && client.getOverlay() == null) {
                            connecting = true;
                            var ip = "127.0.0.1:" + Integer.getInteger("labPort", 25847);
                            var info = new ServerInfo("MFHA lab", ip, ServerInfo.ServerType.OTHER);
                            ConnectScreen.connect(
                                    client.currentScreen,
                                    client,
                                    ServerAddress.parse(ip),
                                    info,
                                    false,
                                    null);
                        }
                        if (++wait > 1400)
                            throw new AssertionError("timeout " + client.currentScreen);
                        if (client.player == null || client.getOverlay() != null) return;
                        ++t;
                        if (t > 85 && t % 8 == 0) mc.getToastManager().clear();
                        if (t > 108 && t % 10 == 0 && mc.currentScreen != null) {
                            for (String field : java.util.List.of("x", "y")) {
                                var coordinate = mc.mouse.getClass().getDeclaredField(field);
                                coordinate.setAccessible(true);
                                coordinate.setDouble(mc.mouse, 5);
                            }
                        }
                        if (t == 100)
                            System.out.println(
                                    "LAB player "
                                            + client.player.getName().getString()
                                            + " at "
                                            + client.player.getBlockPos());
                        if (!mode.equals("m0")) {
                            runAnalyzer();
                            return;
                        }
                        switch (t) {
                            case 110 -> click(7, 8);
                            case 130 -> {
                                require(mc.currentScreen == null, "ordinary controller");
                                shot("normal");
                            }
                            case 150 -> click(6, 9);
                            case 182 -> {
                                grid();
                                shot("grid");
                            }
                            case 190 -> {
                                var h =
                                        ((HandledScreen<?>) client.currentScreen)
                                                .getScreenHandler();
                                client.interactionManager.clickSlot(
                                        h.syncId, 53, 0, SlotActionType.PICKUP, client.player);
                            }
                            case 216 -> {
                                grid();
                                shot("next");
                            }
                            case 224, 280 -> client.player.closeHandledScreen();
                            case 236 -> click(8, 7);
                            case 270 -> {
                                var h = ((HandledScreen<?>) mc.currentScreen).getScreenHandler();
                                System.out.println(
                                        "LAB display "
                                                + h.getSlot(4)
                                                        .getStack()
                                                        .get(
                                                                net.minecraft.component
                                                                        .DataComponentTypes.LORE));
                                shot("power");
                            }
                            case 310 -> click(7, 8);
                            case 324 -> shot("probe");
                            case 330 ->
                                    net.minecraft.client.option.KeyBinding.onKeyPressed(
                                            net.minecraft.client.util.InputUtil.fromTranslationKey(
                                                    "key.keyboard.f8"));
                            case 354 -> {
                                require(
                                        mc.currentScreen instanceof PlannerScreen,
                                        "F8 unavailable");
                                require(
                                        grid.size() == 49
                                                && grid.get("minecraft:nether_star") == 3L
                                                && !grid.containsKey("minecraft:diamond"),
                                        "native grid " + grid);
                                done();
                            }
                        }
                    } catch (Throwable ex) {
                        ex.printStackTrace();
                        System.out.println("LAB FAILED t=" + t);
                        client.scheduleStop();
                    }
                });
    }

    AnalyzerScreen screen;
    ProfileStore store;

    void require(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
    }

    void press(String text) {
        mc.currentScreen.children().stream()
                .filter(b -> b instanceof net.minecraft.client.gui.widget.ButtonWidget)
                .map(b -> (net.minecraft.client.gui.widget.ButtonWidget) b)
                .filter(b -> b.visible && b.active && b.getMessage().getString().startsWith(text))
                .findFirst()
                .orElseThrow(() -> new AssertionError(text))
                .onPress(null);
    }

    void runAnalyzer() throws Exception {
        if (mode.equals("chunk")) {
            if (t == 145) click(11, 11);
            if (t == 185) {
                screen = (AnalyzerScreen) mc.currentScreen;
                System.out.println("LAB before unload " + screen.session.header());
                require(screen.session.stock().get("minecraft:quartz") == 23L, "remote branch");
            }
            if (t == 625) {
                System.out.println(
                        "LAB after unload "
                                + screen.session.header()
                                + " reason="
                                + screen.session.issue());
                require(screen.session.stock() == null, "remote stock retained");
                shot("unloaded");
            }
            if (t == 650) done();
            return;
        }
        if (t == 100) {
            System.out.println(
                    "LAB channels "
                            + net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
                                    .getSendable());
            store =
                    new ProfileStore(
                            java.nio.file.Path.of("config/slimeaddition2"),
                            "server:"
                                    + mc.getCurrentServerEntry().address
                                    + "|"
                                    + mc.player.getUuidAsString());
            var names =
                    java.util.Map.of("slimefun:ntw_grid", "网格", "minecraft:nether_star", "下界之星");
            var original =
                    ProfileStore.Profile.empty()
                            .withCatalog(true)
                            .withOrder(new Planner.Order("slimefun:ntw_grid", 4, false, 0), names)
                            .withStock(
                                    "Networks",
                                    new ProfileStore.Stock(
                                            System.currentTimeMillis(),
                                            java.util.Map.of("minecraft:nether_star", 3L)),
                                    names);
            store.save(original);
            click(7, 8);
        }
        if (mode.equals("deny") || mode.equals("absent") || mode.equals("wrong")) {
            if (t == 170) {
                require(mc.currentScreen == null, "unexpected screen");
                net.minecraft.client.option.KeyBinding.onKeyPressed(
                        net.minecraft.client.util.InputUtil.fromTranslationKey("key.keyboard.f8"));
            }
            if (t == 190) {
                require(mc.currentScreen instanceof PlannerScreen, "F8 unavailable");
                done();
            }
            return;
        }
        if (mode.equals("line")) {
            line();
            return;
        }
        if (mode.equals("topology")) {
            topology();
            return;
        }
        if (mode.equals("singularity")) {
            if (t == 152) {
                screen = (AnalyzerScreen) mc.currentScreen;
                var routes = screen.session.routes();
                String machine = "瓜瓜版高级奇点构造机 (7, 65, 10)";
                require(
                        routes.stream()
                                .anyMatch(
                                        r ->
                                                r.role() == Role.FEED
                                                        && r.device().equals(machine)
                                                        && r.detail()
                                                                .equals("minecraft:iron_ingot")),
                        "singularity feed missing: " + routes);
                require(
                        routes.stream()
                                .anyMatch(
                                        r -> r.role() == Role.RETURN && r.device().equals(machine)),
                        "singularity return missing: " + routes);
                require(screen.session.stock() != null, "inventory lost");
                System.out.println(
                        "LAB singularity routes "
                                + routes.stream().filter(r -> r.device().equals(machine)).toList());
                press("产线流向");
                search("瓜瓜");
            }
            if (t == 175) shot("routes");
            if (t == 190) done();
            return;
        }
        if (mode.equals("legacy")) {
            if (t == 150) {
                screen = (AnalyzerScreen) mc.currentScreen;
                require(
                        screen.session.stock().get("minecraft:nether_star") == 3L
                                && screen.session.routeIssue().contains("桥接"),
                        "old server");
                press("产线流向");
            }
            if (t == 166) shot("fallback");
            if (t == 180) done();
            return;
        }
        if (mode.equals("limits")) {
            switch (t) {
                case 150 -> {
                    screen = (AnalyzerScreen) mc.currentScreen;
                    var s = screen.session;
                    System.out.println("LAB limit " + s.header() + " reason=" + s.issue());
                    require(
                            s.header().overloaded()
                                    && s.header().nodes() == 10
                                    && s.stock() == null,
                            "overload");
                    shot("overload");
                }
                case 160 -> mc.currentScreen.close();
                case 180, 300 -> click(10, 8);
                case 212, 332 -> {
                    screen = (AnalyzerScreen) mc.currentScreen;
                    require(
                            screen.session.stock().get("minecraft:emerald") == 17L,
                            "stock before leaving");
                }
                case 258, 396 -> {
                    System.out.println(
                            "LAB invalidation "
                                    + screen.session.issue()
                                    + " world="
                                    + mc.world.getRegistryKey());
                    require(
                            screen.session.ended() && screen.session.stock() == null,
                            "source persisted");
                    if (t == 258) shot("range");
                }
                case 272 -> mc.currentScreen.close();
                case 410 -> done();
            }
            return;
        }
        if (t == 142) {
            shot("summary");
            require(mc.currentScreen instanceof AnalyzerScreen, "no analyzer");
            screen = (AnalyzerScreen) mc.currentScreen;
            var s = screen.session;
            System.out.println(
                    "LAB header "
                            + s.header()
                            + " issue="
                            + s.issue()
                            + " rows="
                            + s.rows().size());
            var m = s.stock();
            require(
                    s.header().nodes() == 11
                            && m != null
                            && m.get("minecraft:nether_star") == 3L
                            && !m.containsKey("minecraft:diamond")
                            && m.get("minecraft:copper_ingot") == 8L
                            && m.get("slimefun:copper_ingot") == 5L,
                    "stock mismatch " + m);
        }
        if (mode.equals("flow") || mode.equals("break")) {
            if (t == 184 || t == 260) {
                shot("sample" + t);
                System.out.println(
                        "LAB sample "
                                + screen.session.header()
                                + " reason="
                                + screen.session.issue());
                if (mode.equals("flow")) {
                    var header = screen.session.header();
                    if (t == 184)
                        require(
                                header.joules() == 0 && header.flowStatus().contains("线程安全"),
                                "active flow");
                    else
                        require(
                                header.joules() == 750 && header.flowStatus().contains("记录关闭"),
                                "off flow");
                }
            }
            if (t == 320) {
                require(
                        screen.session.ended() && screen.session.stock() == null,
                        "source not revoked");
                shot("revoked");
            }
            if (t == 334) done();
            return;
        }
        if (mode.equals("watch")) {
            if (t == 300 || t == 390 || t == 480) mc.currentScreen.close();
            if (t == 318 || t == 408 || t == 498) click(7, 8);
            if (t == 552) {
                require(mc.currentScreen instanceof AnalyzerScreen, "reopen");
                done();
            }
            return;
        }
        if (mode.equals("safe")) {
            if (t == 150) press("进出记录");
            if (t == 156 || t == 200) {
                var item =
                        screen.session.rows().stream()
                                .filter(r -> r.id().equals("minecraft:iron_ingot"))
                                .findFirst()
                                .orElseThrow();
                require(
                        item.in() == 100 && item.out() == 40 && item.in() - item.out() == 60,
                        "flow totals");
                System.out.println("LAB fixture " + item);
                shot("safe" + t);
            }
            if (t == 290) {
                require(screen.session.header().flowStatus().contains("记录关闭"), "record close");
                done();
            }
            return;
        }
        switch (t) {
            case 152 -> press("节点分类");
            case 165 -> shot("nodes");
            case 174 -> {
                press("可取库存");
                mc.currentScreen.children().stream()
                        .filter(w -> w instanceof net.minecraft.client.gui.widget.TextFieldWidget)
                        .map(w -> (net.minecraft.client.gui.widget.TextFieldWidget) w)
                        .findFirst()
                        .orElseThrow()
                        .setText("下界之星");
            }
            case 190 -> shot("star");
            case 200 -> press("用于备货");
            case 214 -> {
                var field = PlannerScreen.class.getDeclaredField("rows");
                field.setAccessible(true);
                var rows = (java.util.List<MaterialTree.Row>) field.get(mc.currentScreen);
                var star =
                        rows.stream()
                                .map(MaterialTree.Row::step)
                                .filter(s -> s.item().equals("minecraft:nether_star"))
                                .findFirst()
                                .orElseThrow();
                require(
                        star.demand() == 4 && star.available() == 3 && star.missing() == 1,
                        "wrong order " + star);
                System.out.println("LAB A4 " + star);
                press("只看缺料");
            }
            case 228 -> shot("plan");
            case 238 -> press("返回分析");
            case 245 -> {
                var query =
                        mc.currentScreen.children().stream()
                                .filter(
                                        w ->
                                                w
                                                        instanceof
                                                        net.minecraft.client.gui.widget
                                                                .TextFieldWidget)
                                .map(w -> (net.minecraft.client.gui.widget.TextFieldWidget) w)
                                .findFirst()
                                .orElseThrow();
                require(query.getText().equals("下界之星"), "lost query");
                query.setText("");
                org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getHandle(), 1280, 720);
            }
            case 264 -> shot("wide");
            case 275 -> mc.currentScreen.close();
            case 290 -> {
                require(
                        screen.session.stock() == null
                                && store.load().sources().get("Networks").items().size() == 1,
                        "live data persisted");
                click(10, 8);
            }
            case 327 -> {
                var other = (AnalyzerScreen) mc.currentScreen;
                var m = other.session.stock();
                require(m.size() == 1 && m.get("minecraft:emerald") == 17L, "mixed networks");
                shot("second");
            }
            case 338 -> mc.currentScreen.close();
            case 350 -> click(9, 9);
            case 370 -> {
                require(mc.currentScreen instanceof HandledScreen<?>, "normal chest");
                mc.player.closeHandledScreen();
            }
            case 390 -> click(8, 12);
            case 430 -> {
                var large = (AnalyzerScreen) mc.currentScreen;
                require(
                        large.session.stock().get("minecraft:gold_ingot") == 3456789012L,
                        "long amount");
                shot("large");
            }
            case 450 -> done();
        }
    }

    int productTick;
    long productAfter;

    void line() {
        if (t == 135) {
            screen = (AnalyzerScreen) mc.currentScreen;
            var s = screen.session;
            System.out.println("LAB restricted " + s.routes());
            require(
                    s.stock() != null
                            && s.routes().stream()
                                            .filter(r -> r.detail().equals("无法确认机器访问权"))
                                            .count()
                                    == 4,
                    "restricted machines");
            require(
                    s.routes().stream()
                            .noneMatch(
                                    r ->
                                            r.device().contains("电炉")
                                                    || r.role() == Role.FEED
                                                    || r.role() == Role.RETURN),
                    "machine leak");
            press("产线流向");
        }
        if (t == 147) shot("restricted");
        if (t == 230) {
            var s = screen.session;
            System.out.println(
                    "LAB unpowered " + s.header() + " " + s.routeIssue() + " " + s.routes());
            require(s.header().flowStatus().contains("记录关闭"), "record enabled");
            var feeds = s.routes().stream().filter(r -> r.role() == Role.FEED).toList();
            var returns = s.routes().stream().filter(r -> r.role() == Role.RETURN).toList();
            require(feeds.size() == 2 && returns.size() == 2, "two pairs");
            for (var feed : feeds) {
                require(feed.device().contains("(3, 65, " + (feed.z() - 1) + ")"), "wrong target");
                require(
                        feed.detail()
                                .equals(
                                        feed.z() == 6
                                                ? "minecraft:cobblestone"
                                                : "minecraft:stone"),
                        "wrong template");
                require(returns.stream().anyMatch(r -> r.device().equals(feed.device())), "return");
            }
            require(s.routes().stream().anyMatch(r -> r.role() == Role.IMPORT), "missing import");
            for (String issue : java.util.List.of("方向未设置", "未放入模板", "相邻机器未就绪"))
                require(
                        s.routes().stream()
                                .anyMatch(r -> r.role() == Role.ISSUE && r.detail().equals(issue)),
                        issue);
            require(!s.stock().containsKey("minecraft:smooth_stone"), "unexpected product");
        }
        if (t == 242) shot("directions");
        if (t == 252) press("下一页");
        if (t == 264) shot("issues");
        if (t == 274) {
            press("上一页");
            org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getHandle(), 1280, 720);
        }
        if (t == 301) shot("wide");
        if (t == 312) search("圆石");
        if (t == 330) shot("filter");
        if (t == 340) {
            press("可取库存");
            search("smooth_stone");
            productAfter = screen.session.header().sequence();
        }
        if (t > 340 && productTick == 0) {
            var s = screen.session;
            require(
                    t < 820 && !s.ended(),
                    "timeout waiting for reconfiguration and two-stage output");
            if (s.header().sequence() <= productAfter
                    || s.stock() == null
                    || s.stock().getOrDefault("minecraft:smooth_stone", 0L) != 1L
                    || s.routes().stream().anyMatch(r -> r.role() == Role.FEED && r.z() == 6))
                return;
            productTick = t;
            System.out.println(
                    "LAB reroute "
                            + s.routes()
                            + " smooth_stone="
                            + s.stock().get("minecraft:smooth_stone")
                            + " sequence="
                            + s.header().sequence());
            require(
                    s.routes().stream().noneMatch(r -> r.role() == Role.FEED && r.z() == 6),
                    "old feed retained");
            require(
                    s.routes().stream()
                            .anyMatch(
                                    r ->
                                            r.role() == Role.ISSUE
                                                    && r.x() == 3
                                                    && r.z() == 6
                                                    && r.detail().equals("方向未设置")),
                    "missing reconfiguration");
            require(s.stock().getOrDefault("minecraft:smooth_stone", 0L) == 1L, "two-stage output");
        }
        if (productTick > 0 && t == productTick + 8) shot("product");
        if (productTick > 0 && t == productTick + 20) {
            press("产线流向");
            search("");
        }
        if (productTick > 0 && t == productTick + 30) shot("changed");
        if (t == 960) {
            require(
                    screen.session.ended()
                            && screen.session.stock() == null
                            && screen.session.routes().isEmpty(),
                    "routes retained after revocation");
            done();
        }
    }

    private void topology() throws Exception {
        switch (t) {
            case 142 -> {
                screen = (AnalyzerScreen) mc.currentScreen;
                var devices = screen.session.devices();
                require(devices.size() == 16, "wrong topology: " + devices);
                require(
                        devices.stream().filter(d -> d.type().contains("WIRELESS")).count() == 2,
                        "wireless endpoint count");
                require(devices.stream().anyMatch(d -> d.y() == 66), "second layer missing");
                require(
                        devices.stream()
                                        .map(d -> d.x() + "," + d.y() + "," + d.z())
                                        .distinct()
                                        .count()
                                == devices.size(),
                        "duplicate topology nodes");
                System.out.println("LAB topology devices=" + devices);
                press("节点分类");
            }
            case 151 -> shot("tree");
            case 155 -> {
                int left = intField("left");
                int firstRow = intField("listTop") + 5;
                clickScreen(left + 8, firstRow);
            }
            case 160 -> shot("collapsed");
            case 164 -> {
                int left = intField("left");
                clickScreen(left + 8, intField("listTop") + 5);
                search("5, 66, 9");
                clickScreen(left + 35, intField("listTop") + 5);
            }
            case 170 -> shot("search");
            case 178 -> {
                search("");
                press("分层地图");
            }
            case 186 -> shot("layer");
            case 194 -> press("低层");
            case 204 -> shot("map");
            case 215 -> {
                int mapX = mc.currentScreen.width / 2;
                int mapY = (intField("listTop") + 3 + mc.currentScreen.height - 79) / 2;
                screen.mouseScrolled(mapX, mapY, 0, 1);
                screen.mouseDragged(new Click(mapX, mapY, new MouseInput(0, 0)), 4, -2);
            }
            case 335 -> {
                var devices = screen.session.devices();
                require(
                        devices.size() == 14
                                && devices.stream()
                                        .noneMatch(d -> d.z() == 8 && (d.x() == 2 || d.x() == 3)),
                        "detached branch persisted: " + devices);
                require(screen.session.stock() != null, "stock lost after branch change");
                System.out.println("LAB topology after disconnect devices=" + devices.size());
                shot("detached");
                press("游戏内定位");
                require(mc.currentScreen == null, "locator did not return to world");
            }
            case 350 -> shot("marker");
            case 365 -> done();
        }
    }

    private int intField(String name) throws Exception {
        var field = AnalyzerScreen.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.getInt(screen);
    }

    private void clickScreen(int x, int y) {
        require(
                screen.mouseClicked(new Click(x, y, new MouseInput(0, 0)), false),
                "GUI click " + x + "," + y);
    }

    private void search(String query) {
        mc.currentScreen.children().stream()
                .filter(w -> w instanceof net.minecraft.client.gui.widget.TextFieldWidget)
                .map(w -> (net.minecraft.client.gui.widget.TextFieldWidget) w)
                .findFirst()
                .orElseThrow()
                .setText(query);
    }
}
