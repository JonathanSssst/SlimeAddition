package dev.slimeaddition;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.util.ScreenshotRecorder;
import java.io.File;
import java.util.List;
import java.util.Map;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.nbt.NbtCompound;
import java.nio.file.Path;

public class UiSmoke implements ClientModInitializer {
    int ticks;
    PlannerScreen screen;
    ProfileStore store = new ProfileStore(Path.of("test-data"), "smoke" + System.nanoTime());

    void press(String text) {
        screen.children().stream().filter(b -> b instanceof ButtonWidget)
                .map(b -> (ButtonWidget)b).filter(b -> b.visible && b.active && b.getMessage().getString().startsWith(text))
                .findFirst().orElseThrow(() -> new IllegalStateException("Button " + text)).onPress(null);
    }

    TextFieldWidget field(int i) {
        return screen.children().stream().filter(b -> b instanceof TextFieldWidget)
                .map(b -> (TextFieldWidget)b).skip(i).findFirst().orElseThrow();
    }

    private SlimeAdditionClient.Capture networkSample() throws java.io.IOException {
        var grid = NetworkStock.Kind.GRID;
        var drawer = NetworkStock.Kind.DRAWER;
        var star = new ItemStack(Items.NETHER_STAR);
        star.set(DataComponentTypes.LORE, new LoreComponent(List.of(Text.empty(), Text.literal("数量: 3,456,789,012"))));
        var original = SlimeAdditionClient.networkItem(star, grid);
        if (!original.id().equals("minecraft:nether_star") || original.count() != 3456789012L
                || !star.contains(DataComponentTypes.LORE)) throw new AssertionError("grid count or identity");
        var copper = new ItemStack(Items.GOLD_INGOT);
        var data = new NbtCompound();
        var pdc = new NbtCompound();
        pdc.putString("slimefun:slimefun_item", "COPPER_INGOT");
        data.put("PublicBukkitValues", pdc);
        copper.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(data));
        copper.set(DataComponentTypes.LORE, new LoreComponent(List.of(Text.empty(), Text.literal("存储数量: 63 / 10,000"))));
        var row = SlimeAdditionClient.networkItem(copper, drawer);
        if (!row.id().equals("slimefun:copper_ingot") || row.count() != 63 ||
                SlimeAdditionClient.networkItem(copper, grid) != null) throw new AssertionError("drawer count or identity");
        copper.set(DataComponentTypes.LORE, new LoreComponent(List.of(Text.empty(), Text.literal("数量: 63"))));
        var type = ProfileStore.SourceType.GRID;
        var first = new SlimeAdditionClient.Capture("test","Networks","主网络",type,List.of(original,SlimeAdditionClient.networkItem(copper,grid)));
        first.autoSave(store,false);
        star.set(DataComponentTypes.LORE, new LoreComponent(List.of(Text.empty(), Text.literal("数量: 3"))));
        var latest = SlimeAdditionClient.networkItem(star,grid);
        var page = new SlimeAdditionClient.Capture("test","Networks","主网络",type,List.of(latest));
        var stored = page.autoSave(store,false).sources().get("Networks");
        if (stored.items().size() != 2 || stored.items().get(latest.id()) != 3 || page.pending())
            throw new AssertionError("automatic save and merge");
        if (!SlimeAdditionClient.drawerKey(List.of(Text.literal("容器ID: 888"))).equals("drawer:888"))
            throw new AssertionError("drawer identity");
        System.out.println("SA2 NETWORK ITEM TEST PASSED");
        return page;
    }

    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (ticks == 0 && (!(client.currentScreen instanceof TitleScreen) || client.getOverlay() != null)) return;
            try {
                switch (++ticks) {
                    case 10 -> {
                        screen = new PlannerScreen(store, store.load(), null, false);
                        client.setScreen(screen);
                        var icons = new ItemIcons(client.getResourceManager());
                        var catalog = RecipeCatalog.bundled();
                        int decoded = 0;
                        for (var id : catalog.labels().keySet()) {
                            var texture = icons.texture(id);
                            if (texture == null) continue;
                            var res = client.getResourceManager().getResource(texture).orElseThrow();
                            try (var stream = res.getInputStream();
                                 var image = net.minecraft.client.texture.NativeImage.read(stream)) {
                                if (image.getWidth() > 0) decoded++;
                            }
                        }
                        System.out.println("SA2 icons decoded " + decoded + ", recipe outputs " +
                                catalog.recipes().keySet().stream().filter(id -> icons.texture(id) != null).count());
                        System.out.println("SA2 motor texture " + icons.texture("slimefun:electric_motor"));
                        for (var entry : java.util.Map.of("ntw_bridge","white_stained_glass",
                                "ntw_grid","note_block","ntw_optic_cable","string").entrySet()) {
                            if (!("minecraft:" + entry.getValue()).equals(icons.material("slimefun:" + entry.getKey())))
                                throw new AssertionError(entry.getKey());
                        }
                        var missing = catalog.labels().keySet().stream().filter(id -> {
                            var base = icons.material(id);
                            return base == null || net.minecraft.registry.Registries.ITEM
                                    .getOptionalValue(net.minecraft.util.Identifier.of(base)).isEmpty();
                        }).sorted().toList();
                        System.out.println("SA2 unresolved vanilla IDs " + missing);
                        press("配方库");
                        press("启用 MFHA");
                        press("下一页");
                        press("上一页");
                        field(0).setText("电动马达");
                    }
                    case 20,40,60,65,75,102,115,128,140,155,170,185,202,215,230,254,270,286,302,318,333,347,365,382,397,415,430,445 -> ScreenshotRecorder.saveScreenshot(new File("."), "panel-"+ticks+".png",
                            client.getFramebuffer(), 1, text -> System.out.println(text.getString()));
                    case 30 -> {
                        press("电动马达");
                        if (!field(2).getText().contains("铜线*6")) throw new IllegalStateException("wire");
                    }
                    case 50 -> {
                        press("用此物品建单");
                        field(1).setText("3");
                        press("保存 / 重算");
                        if (!store.load().order().target().equals("slimefun:electric_motor") || store.load().order().amount()!=3
                                || !store.load().recipes().isEmpty()) throw new IllegalStateException("order");
                        screen = new PlannerScreen(store, store.load(), null, false);
                        client.setScreen(screen);
                        press("修改目标");
                        if (!field(0).getText().equals("电动马达")) throw new IllegalStateException("reopen");
                        field(0).setText("取消测试");
                        press("取消");
                        press("重算");
                    }
                    case 62 -> {
                        if (!screen.mouseClicked(new net.minecraft.client.gui.Click(screen.width / 2.0, 105,
                                new net.minecraft.client.input.MouseInput(0,0)), false)) throw new AssertionError("fold row");
                    }
                    case 68 -> {
                        press("全部展开");
                        press("收至首层");
                        press("全部展开");
                        screen.mouseScrolled(100, 140, 0, -1);
                        press("下一页");
                        press("上一页");
                        press("只看缺料");
                    }
                    case 83 -> {
                        press("全部工序");
                        press("库存总览");
                        press("管理来源");
                        press("新增手填仓");
                        field(0).setText("测试仓库");
                        field(1).setText("电磁铁*3，slimefun:copper_ingot*2");
                        press("保存来源");
                        press("备货计划");
                        press("只看缺料");
                        if (!store.load().sources().values().iterator().next().items().containsKey("slimefun:electro_magnet"))
                            throw new IllegalStateException("stock");
                    }
                    case 95 -> ScreenshotRecorder.saveScreenshot(new File("."), "stock.png",
                            client.getFramebuffer(), 1, text -> System.out.println(text.getString()));
                    case 98 -> press("材料树");
                    case 107 -> {
                        press("修改目标");
                        field(0).setText("slimefun:ntw_grid");
                        field(1).setText("4");
                        press("保存 / 重算");
                    }
                    case 120 -> {
                        press("收至首层");
                    }
                    case 132 -> {
                        press("全部展开");
                        org.lwjgl.glfw.GLFW.glfwSetWindowSize(client.getWindow().getHandle(), 1280, 720);
                    }
                    case 145 -> {
                        if (screen.width < 580) throw new AssertionError("Expected wide layout " + screen.width);
                        press("修改目标");
                        field(1).setText("8");
                        press("补到目标");
                        field(2).setText("2");
                    }
                    case 160 -> {
                        org.lwjgl.glfw.GLFW.glfwSetWindowSize(client.getWindow().getHandle(), 640, 480);
                    }
                    case 174 -> {
                        if (!field(1).getText().equals("8") || !field(2).getText().equals("2") || !field(2).visible)
                            throw new AssertionError("lost draft");
                        field(1).setText("0");
                        press("保存 / 重算");
                        if (store.load().order().amount() != 4) throw new AssertionError("invalid amount saved");
                    }
                    case 190 -> {
                        field(1).setText("2");
                        press("保存 / 重算");
                        var saved = store.load().order();
                        if (!saved.makeMore() || saved.produced() != 2 || saved.amount() != 2)
                            throw new AssertionError("completed");
                    }
                    case 205 -> {
                        press("修改目标");
                        field(2).setText("0");
                        press("保存 / 重算");
                    }
                    case 220 -> {
                        store = new ProfileStore(Path.of("test-data"), "empty" + System.nanoTime());
                        screen = new PlannerScreen(store, store.load(), null, true);
                        client.setScreen(screen);
                    }
                    case 235 -> {
                        org.lwjgl.glfw.GLFW.glfwSetWindowSize(client.getWindow().getHandle(), 854, 480);
                    }
                    case 245 -> {
                        var page = networkSample();
                        screen = new PlannerScreen(store, store.load(), page, true);
                        client.setScreen(screen);
                        field(0).setText("网格");
                        field(1).setText("4");
                        press("保存 / 重算");
                        press("收至首层");
                    }
                    case 260 -> press("库存总览");
                    case 275 -> {
                        if (store.load().sources().get("Networks").items().get("minecraft:nether_star") != 3)
                            throw new AssertionError("save capture");
                        press("配方库");
                        field(0).setText("下界之星");
                    }
                    case 292 -> press("下界之星");
                    case 310 -> {
                        var stock = store.load();
                        long now = System.currentTimeMillis();
                        var grid = Map.of("minecraft:iron_ingot",10000L,"minecraft:diamond",1000L,
                                "slimefun:electric_motor",256L,"slimefun:ntw_bridge",1024L,"slimefun:ntw_optic_cable",3072L,
                                "minecraft:redstone",512L,"slimefun:copper_dust",8750L,"slimefun:compressed_carbon",6400L);
                        stock = stock.withStock("Networks",ProfileStore.Stock.scan(stock.sources().get("Networks"),
                                ProfileStore.SourceType.GRID,"主网络",false,grid,now,false),stock.labels())
                                .withStock("主仓库",new ProfileStore.Stock(now,Map.of("minecraft:iron_ingot",500L,
                                        "slimefun:electric_motor",64L)),stock.labels())
                                .withStock("旧仓库",new ProfileStore.Stock(now-86400001L,Map.of("minecraft:redstone",74L)),stock.labels());
                        store.save(stock);
                        var drawer = new SlimeAdditionClient.Capture("test","drawer:888","铁锭抽屉",ProfileStore.SourceType.DRAWER,
                                List.of(new SlimeAdditionClient.Item("minecraft:iron_ingot","铁锭",8000,"minecraft:iron_ingot")));
                        if (drawer.autoSave(store,false)!=null) throw new AssertionError("unknown drawer saved");
                        screen = new PlannerScreen(store,store.load(),drawer,true);
                        client.setScreen(screen);
                    }
                    case 325 -> {
                        press("确认来源");
                        var drawer = new SlimeAdditionClient.Capture("test","drawer:888","铁锭抽屉",ProfileStore.SourceType.DRAWER,
                                List.of(new SlimeAdditionClient.Item("minecraft:iron_ingot","铁锭",8100,"minecraft:iron_ingot")));
                        var profile = drawer.autoSave(store,false);
                        if (profile.stockIncluding(Map.of(),System.currentTimeMillis()).get("minecraft:iron_ingot") != 10500)
                            throw new AssertionError("double count");
                        screen = new PlannerScreen(store,profile,null,true);
                        client.setScreen(screen);
                        press("库存总览");
                    }
                    case 340 -> {
                        if (!screen.mouseClicked(new net.minecraft.client.gui.Click(70,90,
                                new net.minecraft.client.input.MouseInput(0,0)),false)) throw new AssertionError("stock detail");
                    }
                    case 354 -> {
                        press("返回列表");
                        press("数量降序"); press("数量升序"); press("名称排序");
                        screen.mouseScrolled(100,150,0,-1);
                        screen.mouseScrolled(100,150,0,1);
                        org.lwjgl.glfw.GLFW.glfwSetWindowSize(client.getWindow().getHandle(),1280,720);
                    }
                    case 370 -> {
                        field(0).setText("铁锭");
                        press("查看用途");
                        press("全部配方");
                        press("库存总览");
                        press("管理来源");
                    }
                    case 388 -> {
                        press("铁锭抽屉");
                        press("状态 · 启用");
                        press("保存来源");
                        if (!store.load().sources().get("drawer:888").disabled()) throw new AssertionError("source disabled");
                        press("编辑配方");
                        press("搜索成品");
                        field(0).setText("电动马达");
                        press("电动马达");
                        press("添加材料");
                        field(0).setText("铜线");
                        field(1).setText("6");
                    }
                    case 404 -> {
                        press("铜线");
                        if (!field(2).getText().contains("铜线*6") || !field(0).getText().equals("电动马达"))
                            throw new AssertionError("recipe picker");
                        org.lwjgl.glfw.GLFW.glfwSetWindowSize(client.getWindow().getHandle(),640,480);
                        press("库存总览");
                    }
                    case 422 -> {
                        press("管理来源");
                        press("主仓库");
                    }
                    case 438 -> press("查看明细");
                    case 449 -> {
                        press("返回来源");
                        field(0).setText("改名仓库");
                        press("保存来源");
                        if (!store.load().sources().get("主仓库").name().equals("改名仓库")) throw new AssertionError("rename");
                        press("管理来源");
                        press("改名仓库");
                        press("删除来源");
                        if (!store.load().sources().containsKey("主仓库")) throw new AssertionError("premature deletion");
                        press("删除来源");
                        if (store.load().sources().containsKey("主仓库")) throw new AssertionError("delete");
                        press("返回总览");
                        press("全部来源");
                        press("背包");
                        field(0).setText("下界之星");
                        if (!screen.mouseClicked(new net.minecraft.client.gui.Click(60,90,
                                new net.minecraft.client.input.MouseInput(0,0)),false)) throw new AssertionError("filtered click");
                        press("新建备货");
                        if (!field(0).getText().equals("下界之星")) throw new AssertionError("stock to order");
                        var box = new SlimeAdditionClient.Capture("test","box:test","测试箱",ProfileStore.SourceType.CHEST,List.of(
                                new SlimeAdditionClient.Item("minecraft:iron_ingot","铁锭",64,"minecraft:iron_ingot"),
                                new SlimeAdditionClient.Item("minecraft:iron_ingot","铁锭",32,"minecraft:iron_ingot")));
                        if (box.autoSave(store,false)!=null) throw new AssertionError("unknown chest");
                        store.save(box.apply(store.load(),box.key,box.name,false,false));
                        if (box.autoSave(store,false).sources().get(box.key).items().get("minecraft:iron_ingot")!=96)
                            throw new AssertionError("chest stack sum");
                        System.out.println("SA2 LEDGER UI PASSED");
                    }
                    case 452 -> {
                        org.lwjgl.glfw.GLFW.glfwSetWindowSize(client.getWindow().getHandle(),854,480);
                    }
                    case 460 -> {
                        System.out.println("SA2 UI SMOKE PASSED");
                        client.scheduleStop();
                    }
                }
            } catch (Throwable error) {
                error.printStackTrace();
                System.out.println("SA2 UI SMOKE FAILED");
                client.scheduleStop();
            }
        });
    }
}
