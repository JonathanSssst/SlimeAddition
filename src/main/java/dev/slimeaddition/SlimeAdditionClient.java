package dev.slimeaddition;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.enums.ChestType;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import java.util.HashMap;
import java.util.regex.Pattern;
import static dev.slimeaddition.ProfileStore.SourceType;
import net.minecraft.component.type.LoreComponent;

public final class SlimeAdditionClient implements ClientModInitializer {
    record Item(String id, String name, long count, String base) {}
    static final class Capture {
        final String scope, key, name;
        final SourceType type;
        final List<Item> items;
        final long observed;
        private boolean pending = true;

        Capture(String scope, String key, String name, SourceType type, List<Item> items) {
            this.scope = scope;
            this.key = key;
            this.name = name;
            this.type = type;
            this.items = List.copyOf(items);
            observed = System.currentTimeMillis();
        }

        boolean pending() { return pending; }
        void dismiss() { pending = false; }

        boolean automatic(ProfileStore.Profile profile) {
            if (type == SourceType.GRID) return NetworkStock.SOURCE.equals(key);
            var old = profile.sources().get(key);
            return !key.isBlank() && old != null && old.type() == type;
        }

        ProfileStore.Profile apply(ProfileStore.Profile profile, String target, String label, boolean linked, boolean reset) {
            var old = profile.sources().get(target);
            Map<String,Long> values = new LinkedHashMap<>();
            Map<String,String> names = new HashMap<>(profile.labels());
            for (Item item : items) {
                if (type == SourceType.GRID) values.put(item.id(), item.count());
                else values.merge(item.id(), item.count(), Math::addExact);
                names.putIfAbsent(item.id(), item.name());
            }
            var stock = ProfileStore.Stock.scan(old, type, label, linked, values, observed, reset);
            var updated = profile.withStock(target, stock, names);
            updated.stockIncluding(Map.of(), observed);
            return updated;
        }

        ProfileStore.Profile autoSave(ProfileStore store, boolean reset) throws IOException {
            var profile = store.load();
            if (!automatic(profile)) return null;
            var old = profile.sources().get(key);
            var next = apply(profile, key, old == null ? name : old.title(key), old != null && old.linked(), reset);
            store.save(next);
            dismiss();
            return next;
        }
    }

    private record Chest(String key, String name, int rows, long timestamp) {}
    private Chest lastChest;
    private static final Pattern DRAWER_ID = Pattern.compile("容器\\s*ID\\s*[:：]\\s*([0-9]+)", Pattern.CASE_INSENSITIVE);

    private static final Pattern EMPTY_DRAWER = Pattern.compile("物品种类\\s*[:：]\\s*0\\s*/\\s*[0-9]+");

    private void trackChests() {
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!world.isClient()) return ActionResult.PASS;
            lastChest = null;
            BlockPos pos = hit.getBlockPos();
            var state = world.getBlockState(pos);
            if (state.getBlock() instanceof ChestBlock) {
                boolean large = state.get(ChestBlock.CHEST_TYPE) != ChestType.SINGLE;
                if (large) {
                    var other = pos.offset(ChestBlock.getFacing(state));
                    if (pos.compareTo(other) > 0) pos = other;
                }
                String dimension = world.getRegistryKey().getValue().toString();
                String coords = pos.getX() + "," + pos.getY() + "," + pos.getZ();
                lastChest = new Chest("box:" + dimension + ":" + coords,
                        (large ? "大箱子 " : "箱子 ") + coords + " · " + dimension.replace("minecraft:", ""),
                        large ? 6 : 3, System.nanoTime());
            }
            return ActionResult.PASS;
        });
    }

    static String drawerKey(List<Text> lines) {
        for (Text line : lines) {
            var match = DRAWER_ID.matcher(NetworkStock.clean(line.getString()));
            if (match.matches()) return "drawer:" + match.group(1);
        }
        return "";
    }
    private Capture capture;
    private KeyBinding workbenchKey;
    private final AnalyzerLink analyzer = new AnalyzerLink();

    @Override
    public void onInitializeClient() {
        analyzer.register();
        trackChests();
        workbenchKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.slimeaddition2.planner",
                GLFW.GLFW_KEY_F8, KeyBinding.Category.create(Identifier.of("slimeaddition2", "general"))));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) {
                capture = null;
                lastChest = null;
            }
            while (workbenchKey.wasPressed()) {
                if (client.player != null && client.currentScreen == null) {
                    open(client);
                }
            }
        });
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof HandledScreen<?> handled) {
                Chest hit = lastChest;
                lastChest = null;
                Chest chest = hit != null && System.nanoTime() - hit.timestamp() < 2_000_000_000L
                        && handled.getScreenHandler() instanceof GenericContainerScreenHandler container
                        && container.getRows() == hit.rows() ? hit : null;
                ScreenKeyboardEvents.allowKeyPress(screen).register((ignored, input) -> {
                    if (client.player == null || !workbenchKey.matchesKey(input)) return true;
                    try {
                        String message = collect(client, handled, chest, (input.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0);
                        client.player.sendMessage(Text.literal(message), true);
                    } catch (IOException | IllegalArgumentException | ArithmeticException error) {
                        client.player.sendMessage(Text.literal("采集未保存 · " + error.getMessage()), false);
                    }
                    return false;
                });
            }
        });
    }

    private String collect(MinecraftClient client, HandledScreen<?> menu, Chest chest, boolean reset) throws IOException {
        String scope = scope(client);
        String title = menu.getTitle().getString();
        var kind = NetworkStock.kind(title);
        if (kind == NetworkStock.Kind.MANAGER) return "请打开网格或具体抽屉，管理器仅显示整柜总数";
        if (kind == NetworkStock.Kind.OTHER && !(menu.getScreenHandler() instanceof GenericContainerScreenHandler))
            return "请在网格、网络抽屉或箱子里按 F8";
        if (kind == NetworkStock.Kind.OTHER && (title.contains("指南") || title.contains("配方")))
            return "请在库存容器中采集，编辑配方可直接搜索物品";
        var page = new ArrayList<Item>();
        String drawer = "";
        boolean emptyDrawer = false;
        int unknown = 0;
        for (var slot : menu.getScreenHandler().slots) {
            if (slot.inventory instanceof PlayerInventory || slot.getStack().isEmpty()) continue;
            var stack = slot.getStack();
            if (kind == NetworkStock.Kind.OTHER) {
                page.add(describe(stack));
            } else if (NetworkStock.displaySlot(kind, title, slot.getIndex())) {
                var lines = stack.getOrDefault(DataComponentTypes.LORE, LoreComponent.DEFAULT).lines();
                if (kind == NetworkStock.Kind.DRAWER && drawer.isEmpty()) {
                    drawer = drawerKey(lines);
                    emptyDrawer = !drawer.isEmpty() && lines.stream().anyMatch(line ->
                            EMPTY_DRAWER.matcher(NetworkStock.clean(line.getString())).matches());
                }
                Item row = networkItem(stack, kind);
                if (row != null) page.add(row);
                else if (lines.stream().anyMatch(line -> NetworkStock.clean(line.getString())
                        .startsWith(kind == NetworkStock.Kind.GRID ? "数量" : "存储数量"))) unknown++;
            }
        }
        if (unknown > 0) return "有 " + unknown + " 项数量无法确认，本次未覆盖原库存";
        if (page.isEmpty() && !emptyDrawer && (kind != NetworkStock.Kind.OTHER || chest == null))
            return "未读到库存数量，请等加载完成后重试";
        Capture scan = switch (kind) {
            case GRID -> new Capture(scope, NetworkStock.SOURCE, "主网络", SourceType.GRID, page);
            case DRAWER -> new Capture(scope, drawer, drawer.isEmpty() ? "网络抽屉" : "抽屉 " + drawer.substring(7),
                    SourceType.DRAWER, page);
            default -> new Capture(scope, chest == null ? "" : chest.key(), chest == null ? title : chest.name(),
                    SourceType.CHEST, page);
        };
        var updated = scan.autoSave(store(scope), reset);
        if (updated == null) {
            if (page.isEmpty()) return "此容器为空，未建立新来源";
            if (capture != null && capture.pending() && scope.equals(capture.scope)
                    && (!capture.key.equals(scan.key) || scan.key.isBlank()))
                return "有待确认仓库，请先关闭菜单按 F8 处理，再采集新仓库";
            capture = scan;
            return "已读取「" + scan.name + "」· 关闭菜单后按 F8 确认来源和归属";
        }
        if (capture == null || !capture.pending() || !scope.equals(capture.scope)) capture = scan;
        var stock = updated.sources().get(scan.key);
        return "已更新「" + stock.title(scan.key) + "」· " + stock.items().size() + " 种"
                + (stock.disabled() ? " · 已停用" : "")
                + (kind == NetworkStock.Kind.GRID ? " · 仅已读范围，翻页继续 F8" : stock.linked() ? " · 属主网，不重复计入" : "");
    }

    private ProfileStore store(String scope) {
        return new ProfileStore(FabricLoader.getInstance().getConfigDir().resolve("slimeaddition2"), scope);
    }

    static Item networkItem(ItemStack stack, NetworkStock.Kind kind) {
        var lines = stack.getOrDefault(DataComponentTypes.LORE, LoreComponent.DEFAULT).lines();
        var parsed = NetworkStock.read(kind, lines.stream().map(Text::getString).toList());
        if (parsed.isEmpty()) return null;
        int end = parsed.get().line();
        if (end > 0 && NetworkStock.clean(lines.get(end - 1).getString()).isEmpty()) end--;
        // Remove only the display suffix on a copy, preserving original custom lore and Slimefun PDC.
        ItemStack identity = stack.copy();
        if (end == 0) identity.remove(DataComponentTypes.LORE);
        else identity.set(DataComponentTypes.LORE, new LoreComponent(lines.subList(0, end)));
        var item = describe(identity);
        return new Item(item.id(), item.name(), parsed.get().value(), item.base());
    }

    private void open(MinecraftClient client) {
        try {
            client.setScreen(planner(client));
        } catch (IOException error) {
            client.player.sendMessage(Text.literal("SlimeAddition 2 · " + error.getMessage()), false);
        }
    }

    PlannerScreen planner(MinecraftClient client) throws IOException {
        String scope = scope(client);
        ProfileStore store = store(scope);
        Capture currentCapture = capture != null && scope.equals(capture.scope) ? capture : null;
        var server = client.getCurrentServerEntry();
        boolean mfha = server != null && (server.address + " " + server.name).toLowerCase(Locale.ROOT).contains("mfha");
        var screen = new PlannerScreen(store, store.load(), currentCapture, mfha);
        screen.connect(analyzer, workbenchKey);
        return screen;
    }

    private static RecipeCatalog.Import bundled;

    static RecipeCatalog.Import catalog() throws IOException {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("slimeaddition2/import/recipes.json");
        if (java.nio.file.Files.exists(file)) return RecipeCatalog.read(file);
        return bundledCatalog();
    }

    static boolean isBundled(RecipeCatalog.Import book) {
        return book == bundled;
    }

    static RecipeCatalog.Import bundledCatalog() throws IOException {
        if (bundled == null) bundled = RecipeCatalog.bundled();
        return bundled;
    }

    private String scope(MinecraftClient client) {
        String world = client.getCurrentServerEntry() != null
                ? "server:" + client.getCurrentServerEntry().address.strip().toLowerCase(Locale.ROOT)
                : client.getServer() != null
                    ? "world:" + client.getServer().getSavePath(WorldSavePath.ROOT).toAbsolutePath().normalize()
                    : "connection:" + client.player.networkHandler.getConnection().getAddress();
        return world + "|" + client.player.getUuidAsString();
    }

    static Item describe(ItemStack stack) {
        String base = Registries.ITEM.getId(stack.getItem()).toString();
        String label = stack.getName().getString();
        var custom = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (custom != null) {
            var values = custom.copyNbt().getCompoundOrEmpty("PublicBukkitValues");
            var slimefun = values.getString("slimefun:slimefun_item");
            if (slimefun.isPresent() && slimefun.get().strip().matches("[A-Za-z0-9_./-]+")) {
                return new Item("slimefun:" + slimefun.get().strip().toLowerCase(Locale.ROOT), label, stack.getCount(), base);
            }
        }
        String id = base;
        if (custom != null || stack.contains(DataComponentTypes.CUSTOM_NAME) || stack.contains(DataComponentTypes.LORE)) {
            String lore = stack.contains(DataComponentTypes.LORE)
                    ? stack.get(DataComponentTypes.LORE).lines().stream().map(Text::getString).toList().toString() : "";
            id = "custom:" + ProfileStore.digest(base + "\n" + label + "\n" + lore).substring(0, 24);
        }
        return new Item(id, label, stack.getCount(), base);
    }

}
