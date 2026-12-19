package dev.slimeaddition;



import net.minecraft.client.gui.DrawContext;

import net.minecraft.client.gui.screen.Screen;

import net.minecraft.client.option.KeyBinding;

import net.minecraft.client.util.InputUtil;

import net.minecraft.client.gui.widget.ButtonWidget;

import net.minecraft.client.gui.widget.TextFieldWidget;

import net.minecraft.text.Text;

import net.minecraft.registry.Registries;

import net.minecraft.util.Identifier;



import java.io.IOException;

import java.util.Set;

import java.util.Comparator;

import java.util.Locale;

import java.time.Instant;

import java.time.ZoneId;

import java.time.format.DateTimeFormatter;

import java.util.HashSet;

import net.minecraft.client.gui.Click;

import net.minecraft.client.input.KeyInput;

import net.minecraft.client.gui.tooltip.Tooltip;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;

import java.util.HashMap;

import java.util.LinkedHashMap;

import java.util.List;

import java.util.Map;



final class PlannerScreen extends Screen {

    private AnalyzerPanel analyzer;

    private AnalyzerLink network;

    private KeyBinding workbenchKey;

    private boolean useLive;

    private boolean sidebar;

    private int frameLeft, frameWidth;

    private Tab searchFrom = Tab.ORDER;



    void connect(AnalyzerLink link, KeyBinding key) {

        network = link;

        workbenchKey = key;

        if (link.session() != null) {

            analyzer = new AnalyzerPanel(link.session(), link.locator());

            if (tab == Tab.ORDER) tab = Tab.NETWORK;

        }

    }

    net.minecraft.client.font.TextRenderer renderer() { return textRenderer; }

    ItemIcons icons() { return icons; }

    <T extends net.minecraft.client.gui.widget.ClickableWidget> T widget(T widget) {

        return addDrawableChild(widget);

    }



    boolean usingNetworkStock() { return useLive && analyzer != null && analyzer.session.stock() != null; }



    void toggleNetworkStock() {

        if (analyzer == null || analyzer.session.stock() == null) return;

        useLive = !useLive;

        if (useLive) {

            show(Tab.ORDER);

            status = "实时网络库存已用于备货";

        } else init();

    }



    private void syncNetwork() {

        if (network == null) return;

        var session = network.session();

        if (analyzer != null && analyzer.session == session || analyzer == null && session == null) return;

        analyzer = session == null ? null : new AnalyzerPanel(session, network.locator());

        if (useLive && (analyzer == null || analyzer.session.stock() == null)) {

            useLive = false;

            status = "实时库存已撤销 · 使用本地库存";

        }

        if (tab == Tab.NETWORK) init();

        else if (tab == Tab.FIND) refreshGlobalSearch();

        else if (tab == Tab.ORDER && foldButton != null) refreshPlan();

        else if (tab == Tab.STOCK && stocks.viewing()) stocks.refresh();

    }





    private Map<String,Long> lastLive;

    private static final int WHITE = GuiStyle.TEXT;

    private static final int MUTED = GuiStyle.MUTED;

    private static final int GREEN = GuiStyle.GREEN;

    private static final int AMBER = GuiStyle.WARN;

    private static final int GAP = 5;



    private enum Tab {

        ORDER("备货计划", "slimefun:enhanced_crafting_table"),

        CATALOG("配方库", "minecraft:knowledge_book"),

        STOCK("库存总览", "minecraft:chest"),

        NETWORK("网络分析", "slimefun:ntw_grid"),

        RECIPE("编辑配方", "minecraft:writable_book"),

        FIND("全局搜索", "minecraft:compass");



        final String title, icon;

        Tab(String title, String icon) { this.title = title; this.icon = icon; }

    }

    private static final List<Tab> MODULES = List.of(Tab.ORDER, Tab.CATALOG, Tab.STOCK, Tab.NETWORK);

    private final Map<ButtonWidget, Tab> navigationIcons = new HashMap<>();

    private static final int BLUE = GuiStyle.ACCENT;

    private static final int SURFACE = GuiStyle.SURFACE;

    private static final int ROW_TOP = 83;

    private static final int FOOTER = 22;

    private static final int NAV_Y = 6;

    private static final int TOOLS_Y = 51;

    private int tableWidth;

    private boolean editing;

    private List<MaterialTree.Row> shortages = List.of();

    private Planner.Step nextStep;

    private long remaining;

    private boolean invalidPlan;

    private ButtonWidget previous, next;

    private int hoverIndex = -1;

    private long hoverSince;

    private static final int ROW_HEIGHT = 15;

    private final Set<String> folded = new HashSet<>();

    private final List<ButtonWidget> views = new ArrayList<>();

    private MaterialTree.View view = MaterialTree.View.TREE;

    private MaterialTree tree = new MaterialTree(new Planner.Result(0, List.of()));

    private List<MaterialTree.Row> rows = List.of();

    private String summary = "", empty = "";

    private int offset;

    private ButtonWidget foldButton;

    private String focusItem = "";

    private boolean dirty, failed;

    private ItemIcons icons;

    private final Map<ButtonWidget, String> catalogIcons = new HashMap<>();

    private String recipeIcon = "";

    private String catalogSelection = "";

    private String hoveredRecipe = "";

    private long recipeHoverSince;

    private ButtonWidget previewEdit, previewOrder;

    private int catalogWidth;



    private final ProfileStore store;

    private final SlimeAdditionClient.Capture capture;

    private ProfileStore.Profile profile;

    private boolean enabled;

    private String origin = "";

    private RecipeCatalog.Import catalog = RecipeCatalog.Import.EMPTY;

    private Map<String, Planner.Recipe> recipes;

    private Map<String, String> labels;

    private Map<String, String> simulations = Map.of();

    private List<String> results = List.of();

    private final List<ButtonWidget> resultRows = new ArrayList<>();

    private Tab tab = Tab.ORDER;

    private String status = "";

    private int left;

    private int panel;

    private int page;

    private final StockPanel stocks = new StockPanel();

    private boolean picking, pickOutput;

    private String[] recipeDraft;

    private boolean editingRecipe;

    private String uses = "";

    private Map<String,String> pickerNames = Map.of();

    private boolean makeMore;

    private TextFieldWidget item, amount, ingredients, station, source, produced;

    private ButtonWidget mode, search;

    private final Map<String, SlimeAdditionClient.Item> backpack = new LinkedHashMap<>();



    PlannerScreen(ProfileStore store, ProfileStore.Profile profile, SlimeAdditionClient.Capture capture, boolean mfha) {

        super(Text.literal("SlimeAddition 2"));

        this.store = store;

        this.profile = profile;

        this.capture = capture;

        enabled = profile.useCatalog() == null ? mfha : profile.useCatalog();

        reloadCatalog();

        if (capture != null && capture.pending()) {

            tab = Tab.STOCK;

            stocks.view = StockView.CONFIRM;

        }

    }



    private void reloadCatalog() {

        catalog = RecipeCatalog.Import.EMPTY;

        origin = "已关闭";

        if (enabled) {

            try {

                catalog = SlimeAdditionClient.catalog();

                origin = SlimeAdditionClient.isBundled(catalog) ? "内置" : "文件";

            } catch (IOException badFile) {

                status = "配方文件读取失败，回退到内置库 · " + badFile.getMessage();

                try {

                    catalog = SlimeAdditionClient.bundledCatalog();

                    origin = "内置";

                } catch (IOException missing) {

                    status = missing.getMessage();

                }

            }

        }

        try {

            simulations = RecipeCatalog.simulations(catalog);

        } catch (IOException missing) {

            simulations = Map.of();

            status = missing.getMessage();

        }

        refreshIndex();

    }



    private void refreshIndex() {

        recipes = catalog.withManual(profile.recipes());

        var names = new HashMap<>(catalog.labels());

        simulations.keySet().forEach(id -> names.putIfAbsent(id, id));

        names.replaceAll((id, label) -> id.startsWith("minecraft:")

                ? Registries.ITEM.getOptionalValue(Identifier.of(id)).map(i -> i.getName().getString()).orElse(label)

                : label);

        profile.labels().forEach(names::putIfAbsent);

        labels = Map.copyOf(names);

    }



    @Override

    protected void init() {

        if (tab == Tab.RECIPE && editingRecipe && !picking && recipeDraft == null) {

            recipeDraft = new String[] {item.getText(), amount.getText(), ingredients.getText(), station.getText(), recipeIcon};

        }

        editingRecipe = tab == Tab.RECIPE && !picking;

        if (icons == null) icons = new ItemIcons(client.getResourceManager());

        if (capture != null) capture.items.forEach(icons::observe);

        boolean keepDraft = tab == Tab.ORDER && editing && dirty && item != null;

        String draftItem = keepDraft ? item.getText() : "";

        String draftAmount = keepDraft ? amount.getText() : "";

        String draftDone = keepDraft ? produced.getText() : "";

        boolean draftMode = makeMore;

        catalogIcons.clear();

        hoveredRecipe = "";

        hoverIndex = -1;

        recipeIcon = "";

        panel = Math.max(1, width - 20);

        sidebar = panel >= 550 && height >= 210;

        frameWidth = Math.min(928, panel);

        frameLeft = (width - frameWidth) / 2;

        left = frameLeft + (sidebar ? 90 : 0);

        panel = frameLeft + frameWidth - left;

        tableWidth = panel >= 500 ? panel - Math.clamp(panel / 4, 138, 190) - GAP : panel;

        clearChildren();

        setFocused(null);

        navigationIcons.clear();

        int third = (panel - 2 * GAP) / 3;

        initNavigation();

        refreshBackpack();

        int split = panel * 2 / 3;

        int right = left + split + GAP;

        int rest = panel - split - GAP;

        Map<String, String> names = labels;

        switch (tab) {

            case ORDER -> {

                Planner.Order order = profile.order();

                int end = left + panel;

                editing = editing || order == null;

                if (editing) {

                    orderForm(order, end);

                    if (keepDraft) {

                        makeMore = draftMode;

                        mode.setMessage(Text.literal(modeLabel()));

                        produced.visible = makeMore;

                        search.visible = !makeMore;

                        item.setText(draftItem);

                        amount.setText(draftAmount);

                        produced.setText(draftDone);

                    }

                } else {

                    button("修改目标", end - 94, 28, 50, () -> {

                        editing = true;

                        status = "";

                        init();

                        setFocused(amount);

                        amount.setSelectionStart(0);

                    });

                    button("重算", end - 41, 28, 41, () -> {

                        refreshBackpack();

                        refreshPlan();

                        status = "已重新统计背包和仓库";

                    });

                }

                dirty = keepDraft;

                views.clear();

                String[] titles = {"材料树", "只看缺料", "全部工序"};

                int w = Math.clamp((tableWidth - 150) / 3, 47, 58);

                for (var value : MaterialTree.View.values()) {

                    views.add(button(titles[value.ordinal()], left + value.ordinal() * (w + 2), TOOLS_Y, w, () -> {

                        view = value;

                        offset = 0;

                        focusItem = "";

                        updateRows();

                    }));

                }

                foldButton = button("全部收起", left + tableWidth - 50, TOOLS_Y, 50, () -> {

                    if (folded.isEmpty()) {

                        for (var row : rows) if (row.expandable() && row.depth() > 0) folded.add(row.step().item());

                        if (folded.isEmpty() && !rows.isEmpty()) folded.add(rows.getFirst().step().item());

                    } else folded.clear();

                    offset = 0;

                    updateRows();

                });

                previous = button("上一页", left, height - FOOTER, 36, () -> scroll(-visibleRows()));

                next = button("下一页", left + 38, height - FOOTER, 36, () -> scroll(visibleRows()));

                refreshPlan();

            }

            case CATALOG -> {

                catalogWidth = panel >= 480 ? panel * 56 / 100 : panel;

                previewEdit = previewOrder = null;

                item = field("搜中文名或 ID，如 铜线 / ntw_grid", left, 30, split, "");

                button(enabled ? "关闭 MFHA 库" : "启用 MFHA 库", right, 30, rest, () -> act(() -> {

                    save(profile.withCatalog(!enabled), enabled ? "已关闭，本档案保留手填配方" : "已启用 MFHA 配方库");

                    enabled = !enabled;

                    reloadCatalog();

                    init();

                }));

                if (!uses.isEmpty()) button("全部配方", left + panel - 136, height - 49, 60, () -> show(Tab.CATALOG));

                resultRows.clear();

                int rows = Math.max(1, (height - 114) / 22);

                for (int i = 0; i < rows; i++) {

                    int position = i;

                    resultRows.add(button("", left, 66 + i * 22, catalogWidth, () -> {

                        String id = results.get(page * resultRows.size() + position);

                        if (catalogWidth == panel) openRecipe(id);

                        else { catalogSelection = id; refreshResults(); }

                    }));

                }

                if (catalogWidth < panel) {

                    int x = left + catalogWidth + GAP;

                    previewEdit = button("查看与编辑", x, height - 75, 66, () -> openRecipe(catalogSelection));

                    previewOrder = button("新建备货", x + 70, height - 75, 60, () -> {

                        String id = catalogSelection;

                        show(Tab.ORDER, true);

                        item.setText(id);

                        amount.setText("1");

                    });

                }

                item.setChangedListener(query -> {

                    page = 0;

                    refreshResults();

                });

                setInitialFocus(item);

                navigation();

                button("刷新文件", left + panel - 72, height - 49, 72, () -> {

                    status = enabled ? "已刷新" : "请先启用 MFHA 库";

                    reloadCatalog();

                    refreshResults();

                });

                refreshResults();

            }

            case RECIPE -> {

                if (picking) {

                    initPicker();

                    break;

                }

                item = field("成品名称 / ID", left + 24, 62, split - 24, "");

                item.setChangedListener(value -> recipeIcon = "");

                amount = field("每批产出", right, 62, rest, "");

                ingredients = field("材料*数量，材料*数量", left, 87, panel, "");

                station = field("工作站（可选）", left, 112, panel, "");

                button("读取配方", left, 137, third, () -> act(this::readRecipe));

                button("保存配方", left + third + GAP, 137, third, () -> act(this::saveRecipe));

                button("用此物品建单", left + 2 * (third + GAP), 137, panel - 2 * (third + GAP), () -> {

                    String target = item.getText();

                    show(Tab.ORDER, true);

                    item.setText(labels.containsKey(target) ? token(target, labels) : target);

                    amount.setText("1");

                    produced.setText("");

                });

                button("返回配方库", left, 26, 66, () -> show(Tab.CATALOG));

                button("搜索成品", left, 180, third, () -> startPicker(true));

                button("添加材料", left + third + GAP, 180, third, () -> startPicker(false));

                if (recipeDraft != null) {

                    item.setText(recipeDraft[0]);

                    amount.setText(recipeDraft[1]);

                    ingredients.setText(recipeDraft[2]);

                    station.setText(recipeDraft[3]);

                    recipeIcon = recipeDraft[4];

                    recipeDraft = null;

                }

            }

            case STOCK -> stocks.initPanel();

            case NETWORK -> {

                if (analyzer != null) analyzer.init(this, left, panel);

            }

            case FIND -> initGlobalSearch();



        }

    }



    private void startPicker(boolean output) {

        pickOutput = output;

        picking = true;

        recipeDraft = new String[] {item.getText(), amount.getText(), ingredients.getText(), station.getText(), recipeIcon};

        var names = new HashMap<>(labels);

        backpack.forEach((key, entry) -> names.putIfAbsent(key, entry.name()));

        Registries.ITEM.forEach(value -> names.putIfAbsent(Registries.ITEM.getId(value).toString(), value.getName().getString()));

        names.remove("minecraft:air");

        pickerNames = Map.copyOf(names);

        page = 0;

        status = "";

        init();

    }



    private void initPicker() {

        item = field("搜索中文名或物品 ID", left, 30, panel - 122, "");

        amount = field("数量", left + panel - 118, 30, 55, "1");

        button("取消", left + panel - 59, 30, 59, () -> { picking = false; init(); });

        resultRows.clear();

        for (int i = 0; i < Math.max(1, (height - 114) / 22); i++) {

            int pos = i;

            resultRows.add(button("", left, 66 + i * 22, panel, () -> act(() -> {

                String id = results.get(page * resultRows.size() + pos);

                long count = number(amount.getText(), false);

                String value = labels.containsKey(id) ? token(id, labels) : id;

                if (pickOutput) {

                    recipeDraft[0] = value;

                    recipeDraft[1] = Long.toString(count);

                    recipeDraft[4] = id;

                } else {

                    String line = recipeDraft[2].strip();

                    recipeDraft[2] = line + (line.isBlank() ? "" : "，") + value + "*" + count;

                }

                picking = false;

                status = "已选择 " + pickerNames.get(id) + " ×" + count;

                init();

            })));

        }

        navigation();

        item.setChangedListener(q -> { page = 0; refreshResults(); });

        setInitialFocus(item);

        refreshResults();

    }



    private void initNavigation() {

        List<Tab> modules = new ArrayList<>(MODULES);

        modules.add(Tab.FIND);

        int compactWidth = Math.min(71, (panel - 39) / modules.size());

        int navX = sidebar ? frameLeft : left + panel - modules.size() * compactWidth;

        for (int i = 0; i < modules.size(); i++) {

            Tab module = modules.get(i);

            String title = sidebar || compactWidth >= 49 ? module.title :

                    switch (module) {

                        case ORDER -> "备货";

                        case CATALOG -> "配方";

                        case STOCK -> "库存";

                        case NETWORK -> "网络";

                        default -> "搜索";

                    };

            var nav = button(title, sidebar ? navX : navX + i * compactWidth,

                    sidebar ? 30 + i * 23 : NAV_Y, sidebar ? 80 : compactWidth - 3,

                    () -> {

                        if (module == Tab.FIND) openSearch();

                        else show(module);

                    });

            navigationIcons.put(nav, module);

            nav.active = tab != module && !(tab == Tab.RECIPE && module == Tab.CATALOG);

            nav.setTooltip(Tooltip.of(Text.literal(module == Tab.FIND ? "全局搜索 · Ctrl+F" : module.title)));

        }

    }



    private void renderRecipePreview(DrawContext c, int mx, int my) {

        int x = left + catalogWidth + GAP, w = panel - catalogWidth - GAP;

        box(c, x, 66, w, height - 121, SURFACE);

        if (catalogSelection.isEmpty()) return;

        String id = catalogSelection;

        var recipe = recipes.get(id);

        icons.draw(c, id, x + 7, 72, 20);

        fit(c, labels.getOrDefault(id, id), x + 32, 78, w - 38, WHITE);

        fit(c, id, x + 7, 97, w - 14, MUTED);

        fit(c, recipe == null ? simulationText(id) : recipe.station() + " · 每批 " + recipe.yield(),

                x + 7, 113, w - 14, GREEN);

        if (recipe == null) return;

        int room = height - 205;

        if (room < 35) return; // The row tooltip also fits short windows.

        var grid = recipeGrid(id, w - 12, room);

        if (grid.getHeight(textRenderer) > room || grid.getWidth(textRenderer) > w - 12) return;

        fit(c, grid.title(), x + 7, 128, w - 14, MUTED);

        grid.draw(textRenderer, c, x + 7, 141);

        var ingredient = grid.hovered(x + 7, 141, mx, my);

        if (ingredient != null) c.drawTooltip(

                textRenderer.wrapLines(Text.literal(labels.getOrDefault(ingredient.item(), ingredient.item())

                        + " ×" + ingredient.count()), 180), mx, my);

    }



    private RecipeGrid recipeGrid(String id, int availableWidth, int availableHeight) {

        var layout = profile.recipes().containsKey(id) ? null : catalog.layouts().get(id);

        return new RecipeGrid(id, recipes.get(id), layout, icons, availableWidth, availableHeight);

    }



    private void drawRecipeTooltip(DrawContext c, String id, List<Text> info, int x, int y) {

        var recipe = recipes.get(id);

        if (recipe == null) {

            c.drawTooltip(info.stream().flatMap(t -> textRenderer.wrapLines(t, Math.min(260, width - 44)).stream())

                    .toList(), x, y);

            return;

        }

        int maxWidth = Math.max(90, Math.min(246, width - 30));

        var grid = recipeGrid(id, maxWidth, Math.max(104, height - 112));

        var parts = new ArrayList<net.minecraft.client.gui.tooltip.TooltipComponent>();

        for (Text line : info) {

            for (var wrapped : textRenderer.wrapLines(line, maxWidth))

                parts.add(net.minecraft.client.gui.tooltip.TooltipComponent.of(wrapped));

        }

        parts.add(net.minecraft.client.gui.tooltip.TooltipComponent.of(Text.literal(grid.title())

                .withColor(BLUE & 0xffffff).asOrderedText()));

        parts.add(grid);

        c.drawTooltipImmediately(textRenderer, parts, x, y,

                net.minecraft.client.gui.tooltip.HoveredTooltipPositioner.INSTANCE, null);

    }



    private void renderCatalogHover(DrawContext c, int mx, int my) {

        String id = "";

        for (var row : resultRows) {

            if (row.visible && mx >= row.getX() && mx < row.getRight() && my >= row.getY() && my < row.getBottom()) {

                id = catalogIcons.getOrDefault(row, "");

                break;

            }

        }

        long now = System.nanoTime();

        if (!hoveredRecipe.equals(id)) {

            hoveredRecipe = id;

            recipeHoverSince = now;

        }

        if (id.isEmpty() || now - recipeHoverSince < 320_000_000L) return;

        var recipe = recipes.get(id);

        var title = Text.literal(labels.getOrDefault(id, id)).withColor(GREEN & 0xffffff);

        String method = recipe == null ? simulationText(id) : recipe.station() + " · 每批产出 " + recipe.yield();

        drawRecipeTooltip(c, id, List.of(title, Text.literal(method)), mx, my);

    }



    private void renderFrame(DrawContext c) {

        c.fill(0, 0, width, height, GuiStyle.SCRIM);

        box(c, frameLeft - 6, 2, frameWidth + 12, height - 4, GuiStyle.BORDER);

        box(c, frameLeft - 5, 3, frameWidth + 10, height - 6, GuiStyle.BACKGROUND);

        if (sidebar) {

            c.fill(frameLeft - 4, 4, left - 5, height - 4, GuiStyle.SIDEBAR);

            c.fill(left - 5, 4, left - 4, height - 4, GuiStyle.BORDER);

        }

        if (sidebar) {

            fit(c, "SlimeAddition 2", frameLeft + 4, 11, 83, WHITE);

            fit(c, tab.title, left + 2, 11, panel - 4, WHITE);

        } else {

            drawSlime(c, frameLeft, 6);

            if (panel >= 470) fit(c, "SlimeAddition 2", frameLeft + 21, 11, 87, WHITE);

        }

        if (sidebar) {

            String status = analyzer == null ? "网络待绑定" : analyzer.session.stock() == null ? "读取网络" : "实时网络";

            fit(c, status, frameLeft + 5, height - 31, 76, analyzer == null ? MUTED : GREEN);

            fit(c, useLive ? "用于备货" : "F8 工作台", frameLeft + 5, height - 17, 76, MUTED);

        }

    }



    private void renderNetworkEmpty(DrawContext c) {

        box(c, left, 29, panel, Math.min(height - 56, 110), SURFACE);

        icons.draw(c, Tab.NETWORK.icon, left + 9, 38, 18);

        draw(c, "网络分析", left + 35, 43, WHITE);

        draw(c, network == null ? "等待网络绑定" : network.status(), left + 10, 68, AMBER);

        draw(c, "在有权限的控制器旁空手右键，按 F8 回到这里。", left + 10, 87, MUTED);

        draw(c, "库存、支路和产线来自已绑定网络的桥接快照。", left + 10, 103, MUTED);

    }



    private record SearchHit(Tab destination, String id, String icon, String title) {}

    private List<SearchHit> found = List.of();

    private String globalQuery = "";



    private void openSearch() {

        if (tab == Tab.FIND) { setFocused(item); return; }

        searchFrom = tab;

        show(Tab.FIND);

    }



    private void initGlobalSearch() {

        item = field("搜索物品、配方、设备或坐标", left, 30, panel, globalQuery);

        resultRows.clear();

        for (int i = 0; i < Math.max(1, (height - 114) / 22); i++) {

            int pos = i;

            resultRows.add(button("", left, 66 + i * 22, panel, () -> openHit(found.get(page * resultRows.size() + pos))));

        }

        item.setChangedListener(q -> { globalQuery = q; page = 0; refreshGlobalSearch(); });

        setInitialFocus(item);

        navigation();

        refreshGlobalSearch();

    }



    private void refreshGlobalSearch() {

        String needle = globalQuery.strip().toLowerCase(Locale.ROOT);

        var hits = new ArrayList<SearchHit>();

        if (!needle.isBlank()) {

            var recipeIds = new HashSet<>(recipes.keySet());

            recipeIds.addAll(simulations.keySet());

            for (String id : RecipeCatalog.search(needle, recipeIds, labels))

                hits.add(new SearchHit(Tab.RECIPE, id, id, labels.getOrDefault(id, id)));

            var inventory = new HashMap<>(labels);

            backpack.forEach((id, entry) -> inventory.putIfAbsent(id, entry.name()));

            if (usingNetworkStock()) analyzer.session.rows().forEach(row -> inventory.putIfAbsent(row.id(), analyzer.label(row)));

            try {

                for (String id : RecipeCatalog.search(needle, ledger(System.currentTimeMillis()).details().keySet(), inventory))

                    hits.add(new SearchHit(Tab.STOCK, id, id, inventory.getOrDefault(id, id)));

            } catch (ArithmeticException ignored) { /* Source management reports the invalid total. */ }

            if (analyzer != null) for (var device : analyzer.session.devices()) {

                String coords = AnalyzerTopology.coordinates(device);

                String title = device.name() + " · " + coords;

                if (Pinyin.matches(needle, title + " " + device.id() + " " + AnalyzerPanel.typeName(device.type())))

                    hits.add(new SearchHit(Tab.NETWORK, coords, AnalyzerPanel.deviceId(device.id()), title));

            }

        }

        hits.sort(Comparator.comparingInt(hit -> {

            String title = hit.title().toLowerCase(Locale.ROOT);

            if (hit.id().equalsIgnoreCase(needle) || title.equals(needle)) return 0;

            if (Pinyin.matches(needle, title)) return title.startsWith(needle) ? 1 : 2;
            return 3;

        }));

        found = hits;

        page = Math.min(page, pageCount() - 1);

        for (int i = 0; i < resultRows.size(); i++) {

            var row = resultRows.get(i);

            int at = page * resultRows.size() + i;

            row.visible = at < found.size();

            if (row.visible) {

                var hit = found.get(at);

                String category = switch (hit.destination()) {

                    case NETWORK -> "设备";

                    case STOCK -> "库存";

                    default -> "配方";

                };

                row.setMessage(Text.literal(category + " · " + hit.title()));

                row.setTooltip(Tooltip.of(Text.literal(hit.title() + " · " + hit.id())));

                catalogIcons.put(row, hit.icon());

            }

        }

    }



    private void openHit(SearchHit hit) {

        switch (hit.destination()) {

            case RECIPE -> openRecipe(hit.id());

            case STOCK -> {

                show(Tab.STOCK);

                stocks.query = hit.id();

                stocks.selected = hit.id();

                stocks.go(stocks.wide() ? StockView.LIST : StockView.DETAIL);

            }

            case NETWORK -> {

                if (analyzer != null) analyzer.findDevice(hit.id());

                show(Tab.NETWORK);

            }

            default -> { }

        }

    }



    private void openRecipe(String id) {

        show(Tab.RECIPE);

        item.setText(id);

        act(this::readRecipe);

    }



    private void orderForm(Planner.Order order, int end) {

        makeMore = order != null && order.makeMore();

        int countWidth = Math.clamp(panel / 8, 38, 70);

        int extra = order == null ? 0 : 34;

        int targetWidth = panel - countWidth * 2 - 121 - extra;

        item = field("目标物品 / ID", left, 28, targetWidth, order == null ? "" : token(order.target(), labels));

        amount = field("数量", left + targetWidth + 10, 28, countWidth, order == null ? "1" : Long.toString(order.amount()));

        int x = end - extra - 108 - countWidth;

        mode = button(modeLabel(), x, 28, 46, () -> {

            makeMore = !makeMore;

            mode.setMessage(Text.literal(modeLabel()));

            produced.visible = makeMore;

            search.visible = !makeMore;

            produced.setText("");

            dirty = true;

        });

        mode.setTooltip(Tooltip.of(Text.literal("切换补到目标数量 / 额外制作。额外制作时填写累计产量。")));

        produced = field("已做", x + 49, 28, countWidth, makeMore ? Long.toString(order.produced()) : "");

        produced.visible = makeMore;

        search = button("查配方", x + 49, 28, countWidth, () -> {

            String query = item.getText();

            show(Tab.CATALOG);

            item.setText(query);

        });

        search.visible = !makeMore;

        button("保存 / 重算", end - extra - 56, 28, 56, () -> act(this::saveOrder));

        if (order != null) button("取消", end - 31, 28, 31, () -> {

            editing = false;

            failed = false;

            status = "";

            init();

        });

        item.setChangedListener(v -> dirty = true);

        amount.setChangedListener(v -> dirty = true);

        produced.setChangedListener(v -> dirty = true);

    }



    private void refreshResults() {

        var ids = new HashSet<>(recipes.keySet());

        ids.addAll(simulations.keySet());

        if (!uses.isEmpty()) ids.removeIf(id -> !recipes.containsKey(id) || !recipes.get(id).ingredients().containsKey(uses));

        results = picking ? RecipeCatalog.search(item.getText(), pickerNames.keySet(), pickerNames)

                : RecipeCatalog.search(item.getText(), ids, labels);

        if (!picking && tab == Tab.CATALOG) {

            if (!results.contains(catalogSelection)) catalogSelection = results.isEmpty() ? "" : results.getFirst();

            if (previewEdit != null) previewEdit.visible = previewOrder.visible = !catalogSelection.isEmpty();

        }

        page = Math.min(page, pageCount() - 1);

        for (int i = 0; i < resultRows.size(); i++) {

            ButtonWidget row = resultRows.get(i);

            int at = page * resultRows.size() + i;

            row.visible = at < results.size();

            if (row.visible) {

                String id = results.get(at);

                var recipe = recipes.get(id);

                String title = picking ? pickerNames.get(id) + "  ·  " + id : labels.getOrDefault(id, id)

                        + (recipe == null ? "" : " ×" + recipe.yield() + "  ·  " + recipe.station())

                        + (simulations.containsKey(id) ? "  ·  " + simulationText(id) : "") + "  ·  " + id;

                catalogIcons.put(row, id);

                row.setMessage(Text.literal(textRenderer.trimToWidth(title, (picking ? panel : catalogWidth) - 42)));

                row.setTooltip(picking ? Tooltip.of(Text.literal(title)) : null);

            }

        }

    }



    private void show(Tab next) {

        show(next, false);

    }



    private void show(Tab next, boolean edit) {

        picking = false;

        recipeDraft = null;

        uses = "";

        if (next == Tab.STOCK) stocks.reset();

        editingRecipe = false;

        editing = edit;

        dirty = false;

        failed = false;

        tab = next;

        view = MaterialTree.View.TREE;

        offset = 0;

        focusItem = "";

        page = 0;

        status = "";

        init();

    }



    private String modeLabel() { return makeMore ? "再制作" : "补到目标"; }



    private void refreshBackpack() {

        backpack.clear();

        if (client == null || client.player == null) {

            return;

        }

        for (var stack : client.player.getInventory().getMainStacks()) {

            if (!stack.isEmpty()) {

                var item = SlimeAdditionClient.describe(stack);

                icons.observe(item);

                backpack.merge(item.id(), item, (first, next) -> new SlimeAdditionClient.Item(first.id(),

                        first.name(), first.count() + next.count(), first.base()));

            }

        }

    }



    private InventoryLedger ledger(long now) {

        var names = labels;

        Map<String, Long> held = new HashMap<>();

        for (var entry : backpack.values()) {

            String key = entry.id();

            if (!names.containsKey(key) && backpack.values().stream().filter(candidate -> candidate.name().equals(entry.name())).count() == 1) {

                String manual = manualId(entry.name());

                if (names.containsKey(manual) && names.values().stream().filter(entry.name()::equals).count() == 1) {

                    key = manual;

                }

            }

            held.merge(key, entry.count(), Math::addExact);

        }

        if (!usingNetworkStock()) return InventoryLedger.build(profile, held, now);

        lastLive = analyzer.session.stock();

        return InventoryLedger.build(profile, held, now, lastLive);

    }



    private void refreshPlan() {

        summary = "";

        shortages = List.of();

        nextStep = null;

        invalidPlan = false;

        remaining = 0;

        tree = new MaterialTree(new Planner.Result(0, List.of()));

        if (profile.order() == null) {

            empty = "补到目标会扣除已有成品，再制作只统计本单产量。";

            updateRows();

            return;

        }

        try {

            long now = System.currentTimeMillis();

            var inventory = ledger(now);

            var result = Planner.calculate(profile.order(), recipes, inventory.totals());

            tree = new MaterialTree(result);

            remaining = result.remaining();

            shortages = tree.rows(MaterialTree.View.SHORTAGES, Set.of());

            nextStep = shortages.isEmpty() ? result.steps().stream().filter(step -> step.batches() > 0).findFirst().orElse(null)

                    : shortages.getFirst().step();

            empty = result.remaining() == 0 ? "目标已达成" : "原料已备齐，可查看全部工序";

            summary = "背包 + " + inventory.active() + " 仓" + (inventory.stale() > 0 ? " · 有过期" : "");

            if (usingNetworkStock()) summary = "实时网络 · 已替代 F8 主网";

        } catch (ArithmeticException overflow) {

            invalidPlan = true;

            empty = "数量超出计算范围，请减少数量或拆单";

        } catch (IllegalArgumentException invalid) {

            invalidPlan = true;

            empty = invalid.getMessage();

        }

        updateRows();

    }



    private int visibleRows() { return Math.max(1, (height - FOOTER - ROW_TOP) / ROW_HEIGHT); }



    private void scroll(int delta) {

        offset = Math.clamp(offset + delta, 0, Math.max(0, rows.size() - visibleRows()));

        previous.visible = next.visible = rows.size() > visibleRows();

        hoverIndex = -1;

    }



    private void updateRows() {

        rows = tree.rows(view, folded);

        for (int i = 0; i < views.size(); i++) {

            views.get(i).active = i != view.ordinal();

            views.get(i).visible = remaining > 0;

        }

        foldButton.visible = view == MaterialTree.View.TREE && rows.stream().anyMatch(MaterialTree.Row::expandable);

        foldButton.setMessage(Text.literal(folded.isEmpty() ? "收至首层" : "全部展开"));

        scroll(0);

    }



    @Override

    public boolean mouseScrolled(double x, double y, double dx, double dy) {

        if (dy != 0 && tab == Tab.NETWORK && analyzer != null && x >= left)

            return analyzer.mouseScrolled(x, y, dx, dy);

        if (dy != 0 && tab == Tab.FIND) { changePage(dy > 0 ? -1 : 1); return true; }

        if (dy != 0 && tab == Tab.STOCK && stocks.viewing() && stocks.wide() && x >= left + tableWidth) {

            stocks.scrollParts(dy < 0 ? 1 : -1);

            return true;

        }

        if (dy != 0 && tab == Tab.STOCK && stocks.scroll(dy < 0 ? 1 : -1)) return true;

        if (dy != 0 && (tab == Tab.ORDER || tab == Tab.CATALOG || picking)) {

            int direction = dy < 0 ? 1 : -1;

            if (tab == Tab.ORDER) scroll(direction * 2);

            else changePage(direction);

            return true;

        }

        return super.mouseScrolled(x, y, dx, dy);

    }



    @Override

    public boolean keyPressed(KeyInput key) {

        boolean editingText = getFocused() instanceof TextFieldWidget field && field.isActive();

        boolean inventoryShortcut = key.key() == GLFW.GLFW_KEY_E || client.options.inventoryKey.matchesKey(key);

        boolean workbenchShortcut = workbenchKey == null ? key.key() == GLFW.GLFW_KEY_F8 : workbenchKey.matchesKey(key);

        boolean functionKey = key.key() >= GLFW.GLFW_KEY_F1 && key.key() <= GLFW.GLFW_KEY_F25;

        if ((workbenchShortcut && (!editingText || functionKey))

                || (inventoryShortcut && !editingText && key.modifiers() == 0)) {

            close();

            return true;

        }

        if (key.key() == GLFW.GLFW_KEY_F && (key.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {

            openSearch();

            return true;

        }

        if (tab == Tab.NETWORK && analyzer != null && !(getFocused() instanceof TextFieldWidget)

                && analyzer.mapKey(key.key())) return true;

        if (key.key() == GLFW.GLFW_KEY_ESCAPE) {

            if (tab == Tab.FIND) { show(searchFrom); return true; }

            if (picking) { picking = false; init(); return true; }

            if (tab == Tab.STOCK && stocks.back()) return true;

        }

        if (tab == Tab.ORDER && getFocused() instanceof TextFieldWidget

                && (key.key() == GLFW.GLFW_KEY_ENTER || key.key() == GLFW.GLFW_KEY_KP_ENTER)) {

            act(this::saveOrder);

            return true;

        }

        return super.keyPressed(key);

    }



    private int hit(double x, double y) {

        if (x < left || x >= left + tableWidth || y < ROW_TOP || y >= ROW_TOP + visibleRows() * ROW_HEIGHT) return -1;

        int at = offset + (int)(y - ROW_TOP) / ROW_HEIGHT;

        return at < rows.size() ? at : -1;

    }



    @Override

    public boolean mouseClicked(Click click, boolean twice) {

        if (tab == Tab.NETWORK && analyzer != null && analyzer.mouseClicked(click)) return true;

        if (tab == Tab.STOCK && click.button() == 0 && stocks.click(click.x(), click.y())) return true;

        if (tab == Tab.ORDER && click.button() == 0) {

            int at = hit(click.x(), click.y());

            if (at >= 0) {

                var row = rows.get(at);

                String id = row.step().item();

                if (view == MaterialTree.View.TREE && row.reference()) {

                    for (int i = 0; i < at; i++) {

                        if (rows.get(i).step().item().equals(id)) {

                            offset = i;

                            scroll(0);

                            focusItem = id;

                            status = "已定位共享材料 · 数量为整单合计";

                            break;

                        }

                    }

                } else if (view == MaterialTree.View.TREE && row.expandable()) {

                    if (!folded.add(id)) folded.remove(id);

                    focusItem = "";

                    updateRows();

                } else {

                    status = labels.getOrDefault(id, id) + "  ·  " + MaterialTree.method(row.step(), catalog.hints());

                }

                return true;

            }

        }

        for (var child : children()) {

            if (child instanceof TextFieldWidget f && f.visible && click.button() == 0

                    && click.x() >= f.getX() - 5 && click.x() < f.getX() + f.getWidth() + 5

                    && click.y() >= f.getY() - 6 && click.y() < f.getY() + 14) {

                return super.mouseClicked(new Click(Math.clamp(click.x(), f.getX(), f.getX() + f.getWidth() - 1),

                        f.getY() + 4, click.buttonInfo()), twice);

            }

        }

        if (super.mouseClicked(click, twice)) return true;

        if (click.button() == 0 && getFocused() instanceof TextFieldWidget) {

            setFocused(null);

            return true;

        }

        return false;

    }



    @Override

    public boolean mouseDragged(Click click, double dx, double dy) {

        if (tab == Tab.NETWORK && analyzer != null && analyzer.mouseDragged(click, dx, dy)) return true;

        return super.mouseDragged(click, dx, dy);

    }



    private void saveOrder() throws IOException {

        Map<String, String> names = new HashMap<>(profile.labels());

        String target = resolve(item.getText(), names);

        long done = makeMore && !produced.getText().isBlank() ? number(produced.getText(), true) : 0;

        save(profile.withOrder(new Planner.Order(target, number(amount.getText(), false), makeMore, done), names),

                (recipes.containsKey(target) || simulations.containsKey(target)) ? "备货单已保存" : "已保存 · 此物品未匹配配方，请核对名称或查询配方库");

        editing = false;

        folded.clear();

        dirty = false;

        focusItem = "";

        offset = 0;

        page = 0;

        init();

    }



    private void readRecipe() {

        Map<String, String> names = new HashMap<>(profile.labels());

        String output = resolve(item.getText(), names);

        var recipe = recipes.get(output);

        if (recipe == null && simulations.containsKey(output)) {

            item.setText(token(output, labels));

            recipeIcon = output;

            amount.setText("");

            ingredients.setText("");

            station.setText("");

            status = "可直接建单 · 随机掉落不折算为固定批次";

            return;

        }

        if (recipe == null) {

            throw new IllegalArgumentException(catalog.hints().getOrDefault(output, "找不到该物品的已存配方"));

        }

        item.setText(token(output, labels));

        recipeIcon = output;

        amount.setText(Long.toString(recipe.yield()));

        ingredients.setText(format(recipe.ingredients(), labels));

        station.setText(recipe.station());

        status = "已读取 " + labels.getOrDefault(output, item.getText()) + " · 保存会优先使用手填路线";

    }



    private void saveRecipe() throws IOException {

        Map<String, String> names = new HashMap<>(profile.labels());

        String output = resolve(item.getText(), names);

        var recipe = new Planner.Recipe(number(amount.getText(), false), parse(ingredients.getText(), names, false), station.getText());

        save(profile.withRecipe(output, recipe, names), "已保存配方 · 同一成品使用最后保存的路线");

    }



    private void save(ProfileStore.Profile next, String message) throws IOException {

        store.save(next);

        profile = next;

        refreshIndex();

        status = message;

    }



    private String resolve(String raw, Map<String, String> names) {

        String value = raw.strip();

        if (value.isEmpty()) {

            throw new IllegalArgumentException("请填写物品名称或 ID");

        }

        String normalized = RecipeCatalog.key(value);

        if (labels.containsKey(normalized)) return normalized;

        if (pickerNames.containsKey(normalized)) {

            names.putIfAbsent(normalized, pickerNames.get(normalized));

            return normalized;

        }

        if (labels.containsKey("slimefun:" + normalized)) return "slimefun:" + normalized;

        if (names.containsKey(value)) {

            return value;

        }

        Map<String, String> known = new HashMap<>(labels);

        known.putAll(names);

        backpack.values().forEach(entry -> known.putIfAbsent(entry.id(), entry.name()));

        if (known.containsKey(value)) {

            if (!catalog.labels().containsKey(value)) names.put(value, known.get(value));

            return value;

        }

        String manual = manualId(value);

        List<String> matches = known.entrySet().stream().filter(entry -> entry.getValue().equals(value)).map(Map.Entry::getKey).toList();

        if (matches.size() > 1) {

            throw new IllegalArgumentException("有同名物品，请用物品 ID 区分");

        }

        String key = matches.isEmpty()

                ? value.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") ? value : manual

                : matches.getFirst();

        if (!catalog.labels().containsKey(key)) names.put(key, value);

        return key;

    }



    private String manualId(String label) {

        return "manual:" + ProfileStore.digest(label).substring(0, 24);

    }



    private Map<String, Long> parse(String text, Map<String, String> names, boolean allowZero) {

        Map<String, Long> values = new LinkedHashMap<>();

        if (text.isBlank()) {

            return values;

        }

        for (String entry : text.split("[,，\\n]+")) {

            int split = Math.max(entry.lastIndexOf('*'), entry.lastIndexOf('×'));

            if (split < 1) {

                throw new IllegalArgumentException("用「物品*数量」填写，例如 铜锭*16");

            }

            String key = resolve(entry.substring(0, split), names);

            values.merge(key, number(entry.substring(split + 1), allowZero), Math::addExact);

        }

        return values;

    }



    private long number(String input, boolean allowZero) {

        try {

            long parsed = Long.parseLong(input.strip());

            if (parsed >= (allowZero ? 0 : 1)) {

                return parsed;

            }

        } catch (NumberFormatException ignored) {

            // The input field remains open for correction.

        }

        throw new IllegalArgumentException(allowZero ? "请输入非负整数数量" : "请输入正整数数量");

    }



    private String token(String key, Map<String, String> names) {

        String name = names.getOrDefault(key, key);

        return names.values().stream().filter(name::equals).limit(2).count() > 1

                || name.matches(".*[,，*×].*") ? key : name;

    }



    private String format(Map<String, Long> values, Map<String, String> names) {

        return String.join("，", values.keySet().stream().sorted().map(key -> token(key, names) + "*" + values.get(key)).toList());

    }



    private void navigation() {

        button("上一页", left, height - 49, 60, () -> changePage(-1));

        button("下一页", left + 65, height - 49, 60, () -> changePage(1));

    }



    private void changePage(int delta) {

        page = Math.clamp(page + delta, 0, pageCount() - 1);

        if (tab == Tab.FIND) refreshGlobalSearch();

        else if (tab == Tab.CATALOG || picking) refreshResults();

    }



    private int pageCount() { return Math.max(1, Math.ceilDiv(tab == Tab.FIND ? found.size() : results.size(), Math.max(1, resultRows.size()))); }



    TextFieldWidget field(String label, int x, int y, int size, String value) {

        Text name = Text.literal(label);

        TextFieldWidget field = new TextFieldWidget(textRenderer, x + 5, y + 6, size - 10, 12, name);

        field.setDrawsBackground(false);

        field.setTextShadow(false);

        field.setEditableColor(WHITE);

        field.setMaxLength(8192);

        field.setPlaceholder(name);

        field.setText(value);

        field.setTooltip(Tooltip.of(name));

        return addDrawableChild(field);

    }



    private ButtonWidget button(String label, int x, int y, int size, Runnable action) {

        boolean nav = y == NAV_Y || sidebar && x == frameLeft;

        boolean selector = y == TOOLS_Y;

        int h = nav ? 18 : selector || (tab == Tab.ORDER && y == height - FOOTER) ? 16 : 20;

        return addDrawableChild(new ButtonWidget(x, y, size, h, Text.literal(label),

                ignored -> action.run(), supplier -> supplier.get()) {

            @Override

            protected void drawIcon(DrawContext c, int mx, int my, float delta) {

                boolean hot = isHovered() || isFocused();

                boolean primary = label.equals("确认来源") || label.equals("保存来源") || label.equals("新建备货") || label.equals("重算") || label.equals("保存 / 重算") || label.equals("用此物品建单");

                boolean danger = label.equals("删除来源");

                String caption = getMessage().getString();

                int color = primary ? 0xff102d27 : !active ? GREEN : danger ? 0xffffa9a4 : hot ? WHITE : 0xffc6dce1;

                int bg = primary ? (hot ? 0xffb3ffdc : GREEN) : !active ? GuiStyle.SELECTED :

                        hot ? GuiStyle.HOVER : nav || selector ? SURFACE : GuiStyle.CONTROL;

                box(c, x, y, size, h, bg);

                if (nav && !active) c.fill(x + 3, y + h - 2, x + size - 3, y + h, GREEN);

                Tab module = navigationIcons.get(this);

                if (module != null && sidebar) {

                    icons.draw(c, module.icon, x + 5, y + 2, 14);

                    fit(c, caption, x + 23, y + 5, size - 26, color);

                } else if (label.isEmpty()) {

                    c.fill(x + 1, y + 4, x + 3, y + 16, BLUE);

                    String id = catalogIcons.get(this);

                    if (id != null) icons.draw(c, id, x + 6, y + 2, 16);

                    fit(c, caption, x + 27, y + 6, size - 42, WHITE);

                    draw(c, ">", x + size - 12, y + 6, GREEN);

                } else {

                    String shown = textRenderer.trimToWidth(caption, size - 4);

                    draw(c, shown, x + (size - textRenderer.getWidth(shown)) / 2, y + (h - 8) / 2, color);

                }

            }

        });

    }



    private void box(DrawContext c, int x, int y, int w, int h, int color) {

        c.fill(x + 1, y, x + w - 1, y + h, color);

        c.fill(x, y + 1, x + 1, y + h - 1, color);

        c.fill(x + w - 1, y + 1, x + w, y + h - 1, color);

    }



    @Override

    public void render(DrawContext c, int mx, int my, float delta) {

        int end = left + panel;

        renderFrame(c);

        for (var child : children()) {

            if (child instanceof TextFieldWidget f && f.visible) {

                int x = f.getX() - 5, y = f.getY() - 6, w = f.getWidth() + 10;

                box(c, x, y, w, 20, f.isFocused() ? GREEN : GuiStyle.BORDER);

                box(c, x + 1, y + 1, w - 2, 18, GuiStyle.STRIPE);

            }

        }

        if (tab == Tab.FIND) {

            draw(c, found.size() + " 条结果 · 物品、配方和已绑定网络的设备", left, 55, MUTED);

            if (found.isEmpty()) draw(c, "输入名称、物品 ID 或设备坐标", left + 5, 78, MUTED);

            draw(c, (page + 1) + " / " + pageCount(), left + 136, height - 43, MUTED);

        } else if (tab == Tab.NETWORK) {

            if (analyzer != null) analyzer.render(c, mx, my, delta);

            else renderNetworkEmpty(c);

        } else if (tab == Tab.CATALOG || picking) {

            draw(c, (page + 1) + " / " + pageCount(), left + 136, height - 43, MUTED);

            draw(c, picking ? (pickOutput ? "选择成品" : "添加材料") + " · 先改数量，再点选物品" :

                    uses.isEmpty() ? results.size() + " 条 · 选择配方查看材料并建单" : "用途 · " + results.size() + " 条直接消耗配方", left, 55, MUTED);

            String badge = "MFHA · " + origin + (enabled ? " " + catalog.recipes().size() : "");

            if (!picking && uses.isEmpty()) draw(c, badge, end - textRenderer.getWidth(badge), 55, GREEN);

            if (tab == Tab.CATALOG && !picking && catalogWidth < panel) renderRecipePreview(c, mx, my);

            if (results.isEmpty()) draw(c, enabled ? "未找到配方，请换个关键词或手填" : "点击右上方按钮启用配方库", left, 111, GREEN);

        } else if (tab == Tab.ORDER) {

            renderPlan(c, mx, my);

        } else if (tab == Tab.STOCK) {

            stocks.render(c, mx, my);

        } else {

            if (tab == Tab.RECIPE) {

                draw(c, "成品名称 / ID", left, 47, GREEN);

                draw(c, "每批产出", left + panel * 2 / 3 + GAP, 47, GREEN);

                box(c, left, 62, 20, 20, SURFACE);

                icons.draw(c, recipeIcon, left + 2, 64, 16);

            }

            if (simulations.containsKey(recipeIcon)) draw(c, simulationText(recipeIcon), left, 165, AMBER);

            else draw(c, "点「添加材料」搜索物品，或手填 铜线*6，电磁铁*1", left, 165, MUTED);

        }

        if (tab == Tab.RECIPE || tab == Tab.CATALOG) draw(c, status, left, height - 20, failed ? AMBER : GREEN);

        super.render(c, mx, my, delta);

        if (tab == Tab.CATALOG && !picking) renderCatalogHover(c, mx, my);

        if (tab == Tab.ORDER) renderPlanHover(c, mx, my);

    }



    private enum StockView { LIST, DETAIL, SOURCES, EDIT, CONFIRM, CONTENTS }



    @Override

    public void tick() {

        super.tick();

        syncNetwork();

        if (tab == Tab.NETWORK && analyzer != null) analyzer.tick();

        if (useLive) {

            var live = analyzer == null ? null : analyzer.session.stock();

            if (live != lastLive || live == null) {

                lastLive = live;

                if (live == null) {

                    useLive = false;

                    status = "实时库存已撤销 · 使用本地库存";

                }

                refreshBackpack();

                if (tab == Tab.ORDER) refreshPlan();

                if (tab == Tab.STOCK && stocks.viewing()) stocks.refresh();

            }

        }

        if (tab == Tab.STOCK && ++stocks.ticks % 20 == 0 && stocks.viewing()) {

            refreshBackpack();

            stocks.refresh();

        }

    }



    private final class StockPanel {

        private static final int TOP = 84, ROW = 16;

        private final DateTimeFormatter date = DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.systemDefault());

        private StockView view = StockView.LIST;

        private InventoryLedger ledger;

        private List<String> ids = List.of(), keys = List.of();

        private Map<String,Long> demand = Map.of();

        private Map<String,String> names = Map.of();

        private String query = "", filter = "", selected = "", editingKey = "";

        private int sort, start, ticks, partStart, sourceStart;

        private boolean enabledSource, linked, deleteReady, checkedManual;

        private String originalText;

        private ButtonWidget prev, next, filterButton, sortButton, accept;

        private TextFieldWidget queryField;

        private long now;

        private String issue = "";



        private void reset() {

            view = StockView.LIST;

            query = filter = selected = editingKey = "";

            sourceStart = start = partStart = 0;

        }

        private boolean viewing() { return view == StockView.LIST || view == StockView.DETAIL; }

        private boolean wide() { return tableWidth < panel; }

        private int count() { return Math.max(1, (height - 27 - TOP) / ROW); }

        private int sourceCount() { return Math.max(1, (height - 95) / 22); }

        private int partCount() { return Math.max(1, (height - (wide() ? 186 : 162)) / ROW); }

        private String name(String id) { return names.getOrDefault(id, id); }

        private String quantity(long n) { return String.format(Locale.ROOT, "%,d", n); }

        private String title(String key) {

            if (usingNetworkStock() && key.equals(NetworkStock.SOURCE) && viewing()) return "实时网络";

            if (key.isEmpty()) return "全部来源";

            if (InventoryLedger.BAG.equals(key)) return "背包";

            var stock = profile.sources().get(key);

            return stock == null ? key : stock.title(key);

        }

        private void go(StockView target) {

            view = target;

            failed = deleteReady = false;

            status = "";

            init();

        }

        private boolean back() {

            switch (view) {

                case LIST -> { return false; }

                case DETAIL, SOURCES, CONFIRM -> go(StockView.LIST);

                case EDIT -> go(StockView.SOURCES);

                case CONTENTS -> go(StockView.EDIT);

            }

            return true;

        }



        private void refresh() {

            now = System.currentTimeMillis();

            var named = new HashMap<>(labels);

            backpack.forEach((id, entry) -> named.putIfAbsent(id, entry.name()));

            names = named;

            keys = profile.sources().keySet().stream().sorted(Comparator.comparing(this::title)).toList();

            if (!viewing()) return;

            if (usingNetworkStock()) {

                if (!keys.contains(NetworkStock.SOURCE)) {

                    keys = new ArrayList<>(keys);

                    keys.add(NetworkStock.SOURCE);

                }

                for (var row : analyzer.session.rows()) {

                    named.putIfAbsent(row.id(), analyzer.label(row));

                    icons.observe(new SlimeAdditionClient.Item(row.id(), analyzer.label(row), row.count(), row.base()));

                }

            }

            try {

                ledger = ledger(now);

                issue = "";

            } catch (ArithmeticException error) {

                ledger = InventoryLedger.build(ProfileStore.Profile.empty(), Map.of(), now);

                issue = "库存求和溢出，请在管理来源中核对";

            }

            demand = Map.of();

            if (profile.order() != null) {

                try {

                    var order = profile.order();

                    var plan = Planner.calculate(order, recipes, ledger.totals());

                    var need = new HashMap<String,Long>();

                    for (var step : plan.steps()) need.put(step.item(), step.demand());

                    need.put(order.target(), order.amount() - order.produced());

                    demand = need;

                } catch (ArithmeticException | IllegalArgumentException invalid) {

                    issue = "本单无法计算，请检查备货计划";

                }

            }

            filterRows();

        }



        private void filterRows() {

            String needle = query.strip().toLowerCase(Locale.ROOT);

            Comparator<String> byName = Comparator.comparing(this::name).thenComparing(Comparator.naturalOrder());

            Comparator<String> order = switch (sort) {

                case 1 -> Comparator.comparingLong(ledger::total).thenComparing(byName);

                case 2 -> byName;

                default -> Comparator.comparingLong(ledger::total).reversed().thenComparing(byName);

            };

            ids = ledger.details().keySet().stream()

                    .filter(id -> id.contains(needle) || name(id).toLowerCase(Locale.ROOT).contains(needle))

                    .filter(id -> filter.isEmpty() || ledger.details().get(id).stream().anyMatch(p -> p.key().equals(filter)))

                    .sorted(order).toList();

            start = Math.clamp(start, 0, Math.max(0, ids.size() - count()));

            if (!ids.contains(selected)) {

                selected = ids.isEmpty() ? "" : ids.getFirst();

                partStart = 0;

            }

            if (prev != null) prev.visible = next.visible = ids.size() > count();

            updateActions();

        }



        private void initPanel() {

            prev = next = accept = null;

            refresh();

            if (view == StockView.DETAIL && wide()) view = StockView.LIST;

            switch (view) {

                case LIST -> {

                    int end = left + panel;

                    int fw = Math.clamp(panel / 5, 64, 122);

                    queryField = field("搜索物品 / ID", left, 29, panel - fw - 121, query);

                    queryField.setChangedListener(value -> {

                        query = value;

                        start = 0;

                        filterRows();

                    });

                    filterButton = button(title(filter), end - fw - 118, 29, fw, () -> {

                        List<String> choices = new ArrayList<>(List.of("", InventoryLedger.BAG));

                        choices.addAll(keys);

                        filter = choices.get((choices.indexOf(filter) + 1) % choices.size());

                        filterButton.setMessage(Text.literal(title(filter)));

                        filterButton.setTooltip(Tooltip.of(Text.literal(title(filter) + " · 再点切换来源")));

                        start = 0;

                        filterRows();

                    });

                    filterButton.setTooltip(Tooltip.of(Text.literal("点击轮换来源，列表保留整单可用总数")));

                    String[] modes = {"数量降序", "数量升序", "名称排序"};

                    sortButton = button(modes[sort], end - 115, 29, 54, () -> {

                        sort = (sort + 1) % modes.length;

                        sortButton.setMessage(Text.literal(modes[sort]));

                        start = 0;

                        filterRows();

                    });

                    button("管理来源", end - 58, 29, 58, () -> go(StockView.SOURCES));

                    prev = button("上一页", left, height - 25, 37, () -> move(-count()));

                    next = button("下一页", left + 40, height - 25, 37, () -> move(count()));

                    prev.visible = next.visible = ids.size() > count();

                    button("刷新背包", end - 55, height - 25, 55, () -> {

                        refreshBackpack();

                        refresh();

                        updateActions();

                        status = "已刷新背包";

                    });

                    if (capture != null && capture.pending())

                        button("待确认", end - 105, height - 25, 46, () -> go(StockView.CONFIRM));

                    if (wide()) actions(left + tableWidth + GAP, panel - tableWidth - GAP);

                }

                case DETAIL -> {

                    button("返回列表", left + panel - 57, 29, 57, () -> go(StockView.LIST));

                    actions(left, panel);

                }

                case SOURCES -> initSources();

                case EDIT, CONFIRM -> initEditor();

                case CONTENTS -> initContents();

            }

        }



        private ButtonWidget useButton;

        private void updateActions() {

            if (accept != null) accept.visible = useButton.visible = !selected.isBlank();

        }

        private void actions(int x, int w) {

            int half = (w - 4) / 2;

            useButton = button("查看用途", x, height - 50, half, () -> {

                String id = selected;

                if (id.isEmpty()) return;

                show(Tab.CATALOG);

                uses = id;

                init();

                status = "消耗「" + name(id) + "」的配方";

            });

            accept = button("新建备货", x + half + 4, height - 50, half, () -> {

                if (selected.isEmpty()) return;

                String id = selected;

                show(Tab.ORDER, true);

                item.setText(labels.containsKey(id) ? token(id, labels) : id);

                amount.setText("1");

                produced.setText("");

            });

            updateActions();

        }



        private void move(int delta) {

            start = Math.clamp(start + delta, 0, Math.max(0, ids.size() - count()));

        }

        private boolean scroll(int direction) {

            if (view == StockView.LIST) move(direction * 2);

            else if (view == StockView.SOURCES || view == StockView.CONTENTS) turn(direction);

            else if (view == StockView.DETAIL) scrollParts(direction);

            else return false;

            return true;

        }

        private void scrollParts(int direction) {

            partStart = Math.clamp(partStart + direction, 0, Math.max(0, ledger.details().getOrDefault(selected, List.of()).size() - partCount()));

        }

        private boolean click(double x, double y) {

            if (view != StockView.LIST || y < TOP || y >= TOP + count() * ROW || x < left || x >= left + tableWidth) return false;

            int at = start + (int)(y - TOP) / ROW;

            if (at >= ids.size()) return false;

            selected = ids.get(at);

            partStart = 0;

            if (!wide()) go(StockView.DETAIL);

            return true;

        }



        private void turn(int direction) {

            int size = view == StockView.SOURCES ? keys.size() : profile.sources().get(editingKey).items().size();

            sourceStart = Math.clamp(sourceStart + direction * sourceCount(), 0, Math.max(0, size - sourceCount()));

            init();

        }

        private void pages(int size) {

            if (size <= sourceCount()) return;

            button("上一页", left, height - 26, 43, () -> turn(-1));

            button("下一页", left + 46, height - 26, 43, () -> turn(1));

        }



        private void initSources() {

            button("返回总览", left, 29, 57, () -> go(StockView.LIST));

            button("新增手填仓", left + panel - 76, 29, 76, () -> { editingKey = ""; go(StockView.EDIT); });

            if (capture != null && capture.pending())

                button("确认采集", left + panel - 138, 29, 58, () -> go(StockView.CONFIRM));

            sourceStart = Math.min(sourceStart, Math.max(0, keys.size() - sourceCount()));

            for (int i = sourceStart; i < Math.min(keys.size(), sourceStart + sourceCount()); i++) {

                String key = keys.get(i);

                var stock = profile.sources().get(key);

                String caption = title(key) + "  ·  " + stock.items().size() + " 种  ·  " + state(stock)

                        + "  ·  " + date.format(Instant.ofEpochMilli(stock.observed()));

                var row = button("", left, 66 + (i - sourceStart) * 22, panel, () -> {

                    editingKey = key;

                    go(StockView.EDIT);

                });

                row.setMessage(Text.literal(caption));

                row.setTooltip(Tooltip.of(Text.literal(caption + " · " + key)));

            }

            pages(keys.size());

        }

        private String state(ProfileStore.Stock stock) {

            String state = stock.disabled() ? "已停用" : stock.linked() ? "属主网 · 不计入" : "独立计入";

            if (!stock.fresh(now)) return "已过期";

            return state + (stock.hasExpired(now) ? " · 部分过期" : "");

        }



        private void initContents() {

            button("返回来源", left, 29, 57, () -> go(StockView.EDIT));

            var stock = profile.sources().get(editingKey);

            var list = stock.items().keySet().stream().sorted(Comparator.comparing(this::name)).toList();

            sourceStart = Math.min(sourceStart, Math.max(0, list.size() - sourceCount()));

            for (int i = sourceStart; i < Math.min(list.size(), sourceStart + sourceCount()); i++) {

                String id = list.get(i);

                var row = button("", left, 66 + (i - sourceStart) * 22, panel, () -> {

                    selected = id;

                    query = filter = "";

                    partStart = start = 0;

                    go(wide() ? StockView.LIST : StockView.DETAIL);

                });

                catalogIcons.put(row, id);

                row.setMessage(Text.literal(name(id) + "  ×" + quantity(stock.items().get(id)) + "  ·  "

                        + date.format(Instant.ofEpochMilli(stock.times().getOrDefault(id, stock.observed())))

                        + (stock.fresh(id, now) ? "" : "  ·  已过期")));

            }

            pages(list.size());

        }

        private boolean isManual(String key, ProfileStore.Stock old) {

            return !key.equals(NetworkStock.SOURCE) && (old == null || old.type() == ProfileStore.SourceType.MANUAL);

        }

        private void initEditor() {

            boolean confirm = view == StockView.CONFIRM;

            var old = confirm ? null : profile.sources().get(editingKey);

            boolean manual = !confirm && isManual(editingKey, old);

            checkedManual = false;

            enabledSource = old == null || !old.disabled();

            linked = confirm ? capture.type == ProfileStore.SourceType.DRAWER : old != null && old.linked();

            source = field("输入来源名称", left, 49, panel, confirm ? capture.name : old == null ? "" : title(editingKey));

            source.setChangedListener(v -> { deleteReady = false; status = ""; });

            if (manual) {

                String text = old == null ? "" : format(old.items(), names);

                originalText = text;

                ingredients = field("物品*数量，物品*数量", left, 76, panel, text);

                if (old != null) button("已复核数量", left + 68, 104, 74, () -> {

                    checkedManual = true;

                    status = "保存后按当前数量刷新时间";

                });

                if (text.length() > 8192) {

                    ingredients.setMaxLength(text.length() + 8192);

                    ingredients.setText(text);

                }

            }

            if (!confirm && old != null) {

                button("查看明细", left, manual ? 104 : 76, 62, () -> {

                    sourceStart = 0;

                    go(StockView.CONTENTS);

                });

                button("删除来源", left + panel - 68, manual ? 104 : 76, 68, () -> act(() -> {

                    if (!deleteReady) {

                        deleteReady = true;

                        status = "再次点击删除来源，确认移除本地记录";

                        return;

                    }

                    if (!profile.sources().containsKey(editingKey)) return;

                    save(profile.withStock(editingKey, null, profile.labels()), "");

                    filter = "";

                    go(StockView.SOURCES);

                }));

            }

            int y = 134;

            if (!confirm) {

                toggleEnabled = button(enabledSource ? "状态 · 启用" : "状态 · 停用", left, y, 73, () -> {

                    enabledSource = !enabledSource;

                    toggleEnabled.setMessage(Text.literal(enabledSource ? "状态 · 启用" : "状态 · 停用"));

                });

            }

            if (confirm || !editingKey.equals(NetworkStock.SOURCE)) {

                toggleLinked = button(linked ? "归属 · 主网络" : "归属 · 独立", left + (confirm ? 0 : 77), y, 90, () -> {

                    linked = !linked;

                    toggleLinked.setMessage(Text.literal(linked ? "归属 · 主网络" : "归属 · 独立"));

                });

            }

            button(confirm ? "确认来源" : "保存来源", left, 179, 83, () -> act(this::commit));

            button("取消", left + 87, 179, 52, () -> back());

            if (confirm) button("丢弃采集", left + panel - 64, 179, 64, () -> {

                capture.dismiss();

                go(StockView.LIST);

            });

        }

        private ButtonWidget toggleEnabled, toggleLinked;

        private void commit() throws IOException {

            String label = source.getText().strip();

            if (label.isBlank()) throw new IllegalArgumentException("请填写来源名称");

            boolean confirm = view == StockView.CONFIRM;

            String key = confirm ? capture.key : editingKey;

            if (key.isBlank()) key = (confirm ? "unbound:" : "manual:") + ProfileStore.digest(label);

            if (key.equals(InventoryLedger.BAG) || label.equals("背包")) throw new IllegalArgumentException("名称已保留给背包");

            for (String other : keys) {

                if (!other.equals(key) && title(other).equals(label))

                    throw new IllegalArgumentException("名称已存在，请更换名称或编辑原来源");

            }

            var old = profile.sources().get(key);

            ProfileStore.Profile updated;

            if (confirm) {

                if (System.currentTimeMillis() - capture.observed > ProfileStore.STOCK_MAX_AGE)

                    throw new IllegalArgumentException("采集已过期，请重新采集");

                if (old != null && !capture.key.isBlank())

                    throw new IllegalArgumentException("标识已存在，请先核对原来源");

                if (old != null && !deleteReady) {

                    status = "位置未知，再点确认来源将替换同名的手动确认记录";

                    deleteReady = true;

                    return;

                }

                updated = capture.apply(profile, key, label, linked, true);

            } else {

                if (editingKey.isEmpty() && old != null) throw new IllegalArgumentException("请修改已有来源或更换名称");

                var savedNames = new HashMap<>(profile.labels());

                ProfileStore.Stock stock = old;

                if (isManual(key, old) && (old == null || checkedManual || !originalText.equals(ingredients.getText()))) {

                    var values = parse(ingredients.getText(), savedNames, true);

                    if (values.isEmpty()) throw new IllegalArgumentException("请填写库存物品及数量");

                    if (old == null || checkedManual || !old.items().equals(values)) stock = new ProfileStore.Stock(System.currentTimeMillis(), values);

                }

                updated = profile.withStock(key, stock.settings(label, !enabledSource, linked), savedNames);

            }

            updated.stockIncluding(Map.of(), System.currentTimeMillis());

            save(updated, "");

            if (confirm) capture.dismiss();

            reset();

            go(StockView.LIST);

            status = "已保存「" + label + "」";

        }



        private void render(DrawContext c, int mx, int my) {

            if (viewing()) {

                if (view == StockView.LIST) renderTable(c, mx, my);

                if (wide() || view == StockView.DETAIL) renderParts(c, mx, my);

                int foot = left + (view == StockView.LIST && ids.size() > count() ? 82 : 0);

                int room = left + panel - foot - (view == StockView.DETAIL ? 0 : capture != null && capture.pending() ? 111 : 60);

                String message = !issue.isEmpty() ? issue : !status.isEmpty() ? status : view == StockView.DETAIL ?

                        "灰色来源不计入库存" : ids.isEmpty() ? "等待采集或新增手填仓" :

                        (start + 1) + "–" + Math.min(start + count(), ids.size()) + " / " + ids.size() + "   点击物品查看来源";

                fit(c, message, foot, height - 19, room, issue.isEmpty() ? MUTED : AMBER);

            } else if (view == StockView.SOURCES || view == StockView.CONTENTS) {

                String heading = view == StockView.SOURCES ? "选择来源管理 · 名称 / 种类 / 状态 / 最近采集" :

                        title(editingKey) + " · 原始记录（未扣除过期、停用及主网归属）";

                draw(c, heading, left, 54, MUTED);

                int size = view == StockView.SOURCES ? keys.size() : profile.sources().get(editingKey).items().size();

                if (size == 0) draw(c, "暂无记录，可在网格或箱子中按 F8", left + 4, 80, GREEN);

                draw(c, "共 " + size + " 条", left + panel - 73, height - 19, MUTED);

            } else {

                boolean confirm = view == StockView.CONFIRM;

                draw(c, confirm ? "首次采集 · 确认来源名称与归属" : "来源名称", left, 34, GREEN);

                if (confirm) {

                    draw(c, capture.key.isEmpty() ? "未取得可靠标识，每次采集需确认名称" : "确认后，再按 F8 将自动更新同一来源", left, 76, AMBER);

                    for (int i = 0; i < Math.min(2, capture.items.size()); i++) {

                        var it = capture.items.get(i);

                        icons.draw(c, it.id(), left, 90 + 17 * i, 15);

                        draw(c, it.name() + " ×" + quantity(it.count()), left + 20, 94 + 17 * i, WHITE);

                    }

                    draw(c, "共 " + capture.items.size() + " 条记录", left + 100, 140, GREEN);

                } else if (!editingKey.isEmpty()) {

                    var old = profile.sources().get(editingKey);

                    if (!isManual(editingKey, old)) {

                        draw(c, "最近采集  " + date.format(Instant.ofEpochMilli(old.observed())), left, 105, MUTED);

                        draw(c, editingKey, left, 118, MUTED);

                    }

                }

                draw(c, linked ? "已包含在主网络中，仅展示明细" : "独立来源 · 启用后参与库存合计", left, 162, linked ? AMBER : MUTED);

                draw(c, status, left, height - 21, failed || deleteReady ? AMBER : GREEN);

            }

        }



        private void renderTable(DrawContext c, int mx, int my) {

            int end = left + tableWidth;

            String stats = ledger.totals().size() + " 种可用    背包 + " + ledger.active() + " 仓"

                    + (ledger.stale() == 0 ? "" : "    " + ledger.stale() + " 仓有过期");

            fit(c, stats, left + 3, 56, tableWidth - 107, ledger.stale() == 0 ? GREEN : AMBER);

            draw(c, "主网仅统计已读页", end - 88, 56, MUTED);

            int total = left + tableWidth * 34 / 100;

            int bag = left + tableWidth * 53 / 100;

            int grid = left + tableWidth * 66 / 100;

            int other = left + tableWidth * 84 / 100;

            box(c, left, TOP - 15, tableWidth, 14, GuiStyle.HEADER);

            draw(c, "物品名称", left + 5, TOP - 12, MUTED);

            draw(c, "总库存", total, TOP - 12, GREEN);

            draw(c, "背包", bag, TOP - 12, MUTED);

            draw(c, usingNetworkStock() ? "实时网" : "主网络", grid, TOP - 12, BLUE);

            draw(c, "其他仓", other, TOP - 12, MUTED);

            if (ids.isEmpty()) fit(c, query.isEmpty() && filter.isEmpty() ? "在网格或箱子内按 F8，或点管理来源添加手填仓" :

                    "没有匹配的物品，请检查关键词或来源", left + 4, TOP + 12, tableWidth - 8, MUTED);

            for (int i = start; i < Math.min(ids.size(), start + count()); i++) {

                int y = TOP + (i - start) * ROW;

                String id = ids.get(i);

                boolean hot = mx >= left && mx < end && my >= y && my < y + ROW;

                boolean current = wide() && selected.equals(id);

                int bg = hot ? GuiStyle.HOVER : current ? GuiStyle.SELECTED : i % 2 == 0 ? SURFACE : GuiStyle.STRIPE;

                c.fill(left, y, end - 3, y + ROW - 1, bg);

                if (current) c.fill(left, y, left + 2, y + ROW - 1, GREEN);

                icons.draw(c, id, left + 4, y, 15);

                long all = ledger.total(id), held = ledger.in(id, InventoryLedger.BAG), net = ledger.in(id, NetworkStock.SOURCE);

                fit(c, name(id), left + 23, y + 4, total - left - 26, all > 0 ? WHITE : MUTED);

                cell(c, all, total, y, bag, GREEN);

                cell(c, held, bag, y, grid, WHITE);

                cell(c, net, grid, y, other, BLUE);

                cell(c, all - held - net, other, y, end - 3, WHITE);

                if (hot && !wide()) {

                    if (hoverIndex != i) { hoverSince = System.nanoTime(); hoverIndex = i; }

                    if (System.nanoTime() - hoverSince > 500_000_000L)

                        c.drawTooltip(textRenderer.wrapLines(Text.literal(name(id) + " ×" + quantity(all) + " · " + id), 200), mx, my);

                }

            }

            if (ids.size() > count()) {

                int h = count() * ROW, handle = Math.max(6, h * count() / ids.size());

                int y = TOP + start * (h - handle) / (ids.size() - count());

                c.fill(end - 2, TOP, end, TOP + h, 0xff233c47);

                c.fill(end - 2, y, end, y + handle, GREEN);

            }

        }

        private void cell(DrawContext c, long count, int x, int y, int end, int color) {

            String text = quantity(count);

            if (textRenderer.getWidth(text) > end - x - 3) text = Long.toString(count);

            fit(c, text, x, y + 4, end - x - 3, count == 0 ? MUTED : color);

        }

        private void renderParts(DrawContext c, int mx, int my) {

            int x = wide() ? left + tableWidth + GAP : left;

            int w = left + panel - x;

            int y = wide() ? 53 : 29;

            box(c, x, y, w, height - 53 - y, SURFACE);

            if (selected.isEmpty()) return;

            icons.draw(c, selected, x + 5, y + 3, 16);

            fit(c, name(selected), x + 25, y + 7, w - (wide() ? 30 : 89), GREEN);

            fit(c, selected, x + 6, y + 23, w - 12, MUTED);

            long total = ledger.total(selected);

            if (mx >= x && mx < x + w && my >= y && my < y + 49 && (wide() || mx < x + w - 60))

                c.drawTooltip(textRenderer.wrapLines(Text.literal(name(selected) + " ×" + quantity(total)

                        + " · " + selected), Math.min(230, width - 40)), mx, my);

            fit(c, "可用   " + quantity(total), x + 6, y + 37, w - 12, GREEN);

            long need = demand.getOrDefault(selected, 0L);

            if (profile.order() != null && profile.order().makeMore() && selected.equals(profile.order().target()))

                fit(c, "再制作 · 已有成品不抵扣", x + 6, y + 51, w - 12, AMBER);

            else fit(c, "本单需 " + quantity(need) + (need > total ? "   缺 " : "   余 ") + quantity(Math.abs(total - need)),

                    x + 6, y + 51, w - 12, need > total ? AMBER : BLUE);

            var parts = ledger.details().get(selected);

            int limit = partCount();

            partStart = Math.clamp(partStart, 0, Math.max(0, parts.size() - limit));

            box(c, x, y + 64, w, 14, GuiStyle.HEADER);

            draw(c, parts.size() > limit ? "来源明细 · 滚轮翻阅" : "来源明细", x + 6, y + 67, MUTED);

            for (int i = partStart; i < Math.min(parts.size(), partStart + limit); i++) {

                int line = y + 82 + (i - partStart) * ROW;

                var part = parts.get(i);

                String qty = quantity(part.count());

                int qx = Math.max(x + 60, x + w - textRenderer.getWidth(qty) - 6);

                int color = part.counted() ? WHITE : MUTED;

                fit(c, (part.counted() ? "" : part.exclusion() + " · ") + part.name(), x + 6, line, qx - x - 9, color);

                fit(c, qty, qx, line, x + w - qx - 4, color);

                if (mx >= x && mx < x + w && my >= line - 3 && my < line + 13) {

                    String stamp = InventoryLedger.BAG.equals(part.key()) ? "自动刷新" : date.format(Instant.ofEpochMilli(part.observed()));

                    String tooltip = part.name() + " ×" + qty + " · " + stamp

                            + (part.counted() ? "" : " · " + part.exclusion() + "，未计入");

                    c.drawTooltip(textRenderer.wrapLines(Text.literal(tooltip), Math.min(250, width - 42)), mx, my);

                }

            }

        }

    }



    private void drawSlime(DrawContext c, int x, int y) {

        // Pixel glyph is independent of resource-pack loading order.

        c.fill(x + 1, y + 15, x + 17, y + 17, 0xff30636a);

        box(c, x + 2, y + 4, 14, 11, 0xff49bd86);

        box(c, x + 2, y + 3, 14, 10, 0xff87f5ac);

        c.fill(x + 4, y + 4, x + 9, y + 5, 0xffddffbd);

        c.fill(x + 5, y + 7, x + 7, y + 10, 0xff164535);

        c.fill(x + 11, y + 7, x + 13, y + 10, 0xff164535);

        c.fill(x + 8, y + 10, x + 10, y + 12, 0xff257052);

        c.fill(x + 14, y, x + 16, y + 6, AMBER);

        c.fill(x + 12, y + 2, x + 18, y + 4, AMBER);

    }



    private void renderOrderTitle(DrawContext c) {

        if (editing) {

            draw(c, "×", amount.getX() - 14, 34, MUTED);

            return;

        }

        var order = profile.order();

        int right = left + panel - 98;

        box(c, left, 28, right - left, 20, GuiStyle.SELECTED);

        icons.draw(c, order.target(), left + 3, 30, 16);

        String state = invalidPlan ? "计算失败" : remaining == 0 ? "目标已达成" :

                shortages.isEmpty() ? "原料齐备" : "缺料 " + shortages.size() + " 种";

        int stateX = right - textRenderer.getWidth(state) - 6;

        draw(c, state, stateX, 34, invalidPlan || !shortages.isEmpty() ? AMBER : GREEN);

        String need = remaining > 0 ? "待备 " + remaining : "";

        int needX = Math.max(left + 110, stateX - 14 - textRenderer.getWidth(need));

        fit(c, need, needX, 34, stateX - needX - 4, BLUE);

        String qty = (order.makeMore() ? "  再做 " : "  × ") + order.amount();

        int qtyX = Math.max(left + 23, Math.min(needX - 8 - textRenderer.getWidth(qty),

                left + 23 + textRenderer.getWidth(labels.getOrDefault(order.target(), order.target()))));

        fit(c, labels.getOrDefault(order.target(), order.target()), left + 23, 34, qtyX - left - 23, WHITE);

        fit(c, qty, qtyX, 34, needX - qtyX - 4, GREEN);

    }



    private String simulationText(String id) {

        return "生物模拟室 · " + simulations.get(id) + "生物芯片 · 随机产出";

    }



    private String method(Planner.Step step) {

        if (step.missing() > 0 && step.batches() == 0 && !step.cycle() && simulations.containsKey(step.item()))

            return "生物模拟室 · " + simulations.get(step.item()) + "（随机）";

        return MaterialTree.method(step, catalog.hints());

    }



    private void renderPlan(DrawContext c, int mx, int my) {

        renderOrderTitle(c);

        boolean treeMode = view == MaterialTree.View.TREE;

        int end = left + tableWidth;

        int col = Math.clamp(tableWidth / 12, 26, 50);

        int method = end - Math.clamp(tableWidth * 29 / 100, 85, 168);

        int missing = method - col, allocated = missing - col, demand = allocated - col;

        int branch = treeMode ? demand - col : demand;

        int start = remaining > 0 ? views.getLast().getRight() + 6 : left + 6;

        int room = (foldButton.visible ? foldButton.getX() : end) - start - 3;

        if (dirty) {

            fit(c, profile.order() != null ? "下方为原计划" : "回车保存", start, TOOLS_Y + 4, room, AMBER);

        } else if (remaining == 0) {

            String message = profile.order() == null ? "从配方库选取物品，或填写目标名称和数量" :

                    invalidPlan ? "修改目标后重新计算" : "当前订单已完成，可以从配方库选择下一个目标";

            fit(c, message, start, TOOLS_Y + 4, room, MUTED);

        } else if (nextStep != null && room >= 58) {

            boolean craft = nextStep.batches() > 0;

            String title = (craft ? "先做 " : "先备 ") + labels.getOrDefault(nextStep.item(), nextStep.item());

            String count = " ×" + nextStep.missing();

            int split = Math.min(textRenderer.getWidth(title), Math.max(28, room - textRenderer.getWidth(count)));

            fit(c, title, start, TOOLS_Y + 4, split, craft ? BLUE : AMBER);

            fit(c, count, start + split, TOOLS_Y + 4, room - split, craft ? BLUE : AMBER);

        }

        box(c, left, ROW_TOP - 14, tableWidth, 14, GuiStyle.HEADER);

        int baseline = ROW_TOP - 11;

        if (profile.order() == null) {

            draw(c, "新建备货单", left + 6, baseline, GREEN);

            draw(c, empty, left + 7, ROW_TOP + 9, WHITE);

            draw(c, "例如  电动马达 × 3", left + 7, ROW_TOP + 27, MUTED);

        } else if (rows.isEmpty()) {

            draw(c, "备货进度", left + 6, baseline, MUTED);

            fit(c, empty, left + 7, ROW_TOP + 9, tableWidth - 12, invalidPlan ? AMBER : GREEN);

        } else {

            draw(c, treeMode ? "材料 / 分支" : "材料", left + 6, baseline, MUTED);

            if (treeMode) draw(c, "本支", branch, baseline, MUTED);

            draw(c, "总需", demand, baseline, WHITE);

            draw(c, "抵扣", allocated, baseline, GREEN);

            draw(c, "缺口", missing, baseline, AMBER);

            draw(c, "获取方式", method, baseline, MUTED);

        }

        int hot = hit(mx, my);

        for (int i = offset; i < Math.min(rows.size(), offset + visibleRows()); i++) {

            var row = rows.get(i);

            var step = row.step();

            int y = ROW_TOP + (i - offset) * ROW_HEIGHT;

            boolean root = treeMode && row.depth() == 0;

            int fg = step.missing() == 0 ? GREEN : step.batches() == 0 ? AMBER : BLUE;

            int bg = i == hot || (!row.reference() && focusItem.equals(step.item())) ? GuiStyle.HOVER :

                    root ? GuiStyle.SELECTED : i % 2 == 0 ? SURFACE : GuiStyle.STRIPE;

            c.fill(left, y, end - 3, y + ROW_HEIGHT - 1, bg);

            int unit = tableWidth < 360 ? 7 : 10;

            int maxDepth = Math.max(1, (branch - left - 85) / unit);

            int depth = Math.min(row.depth(), maxDepth);

            int node = left + 9 + depth * unit;

            for (int d = 0; d < depth; d++) {

                int x = left + 9 + d * unit;

                boolean more = row.branches().get(d + row.depth() - depth);

                if (more || d == depth - 1) c.fill(x, y, x + 1, y + (more ? ROW_HEIGHT : 8), 0xff52777e);

                if (d == depth - 1) c.fill(x, y + 7, x + unit - 2, y + 8, 0xff52777e);

            }

            if (treeMode && row.expandable()) {

                boolean closed = folded.contains(step.item());

                if (!closed) c.fill(node, y + 11, node + 1, y + ROW_HEIGHT, 0xff52777e);

                box(c, node - 4, y + 3, 9, 9, root ? GREEN : 0xff77b6ce);

                c.fill(node - 2, y + 7, node + 3, y + 8, 0xff0c222c);

                if (closed) c.fill(node, y + 5, node + 1, y + 10, 0xff0c222c);

            } else {

                c.fill(node - 2, y + 5, node + 3, y + 10, row.reference() ? MUTED : fg);

            }

            String name = labels.getOrDefault(step.item(), step.item());

            icons.draw(c, step.item(), node + 7, y, 14);

            fit(c, name, node + 24, y + 4, branch - node - 26, root ? GREEN : WHITE);

            if (treeMode) fit(c, root ? "-" : "" + row.edge(), branch, y + 4, col - 2, MUTED);

            if (row.reference()) {

                fit(c, "共享 · 定位合计", demand, y + 4, method - demand - 3, BLUE);

            } else {

                fit(c, "" + step.demand(), demand, y + 4, col - 2, WHITE);

                fit(c, "" + step.available(), allocated, y + 4, col - 2, step.available() == 0 ? MUTED : GREEN);

                fit(c, "" + step.missing(), missing, y + 4, col - 2, fg);

            }

            fit(c, row.reference() ? "已计入整单" : method(step),

                    method, y + 4, end - method - 6, row.reference() ? MUTED : fg);

        }

        if (rows.size() > visibleRows()) {

            int track = visibleRows() * ROW_HEIGHT;

            int handle = Math.max(6, track * visibleRows() / rows.size());

            int top = ROW_TOP + offset * (track - handle) / (rows.size() - visibleRows());

            c.fill(end - 2, ROW_TOP, end, ROW_TOP + track, 0xff233c47);

            c.fill(end - 2, top, end, top + handle, GREEN);

        }

        renderFooter(c);

        if (tableWidth < panel) renderSidebar(c, hot);

    }



    private void renderPlanHover(DrawContext c, int mx, int my) {

        boolean detailed = InputUtil.isKeyPressed(client.getWindow(), GLFW.GLFW_KEY_LEFT_SHIFT)

                || InputUtil.isKeyPressed(client.getWindow(), GLFW.GLFW_KEY_RIGHT_SHIFT);

        int hot = hit(mx, my);

        if (hot != hoverIndex) {

            hoverIndex = hot;

            hoverSince = System.nanoTime();

        }

        if (hot >= 0 && (detailed || System.nanoTime() - hoverSince > 350_000_000L)) {

            detail(c, rows.get(hot), mx, my, detailed);

            return;

        }

        var order = profile.order();

        if (order == null || editing || mx < left || mx >= left + panel - 98 || my < 28 || my >= 48) return;



        String id = order.target();

        var info = new ArrayList<Text>();

        info.add(Text.literal(labels.getOrDefault(id, id) + " ×" + order.amount()).withColor(GREEN & 0xffffff));

        if (invalidPlan) {

            info.add(Text.literal("暂时无法计算待备量").withColor(AMBER & 0xffffff));

        } else {

            info.add(Text.literal("待备 " + remaining));

            info.add(bundleLine(remaining));

        }

        if (!detailed) {

            drawCompactPlanTooltip(c, info, mx, my);

            return;

        }

        if (order.makeMore()) info.add(Text.literal("本单已做 " + order.produced()));

        var recipe = recipes.get(id);

        if (recipe != null) info.add(Text.literal(recipe.station() + " · 每批产出 " + recipe.yield()));

        drawRecipeTooltip(c, id, info, mx, my);

    }



    private Text bundleLine(long amount) {

        return Text.literal("按 64 个换算  " + MaterialTree.byStacksOf64(amount)).withColor(BLUE & 0xffffff);

    }



    private void drawCompactPlanTooltip(DrawContext c, List<Text> lines, int x, int y) {

        var info = new ArrayList<>(lines);

        info.add(Text.literal("按住 Shift 查看详情").withColor(MUTED & 0xffffff));

        c.drawTooltip(info.stream().flatMap(t -> textRenderer.wrapLines(t, Math.min(260, width - 44)).stream())

                .toList(), x, y);

    }



    private void renderFooter(DrawContext c) {

        int y = height - FOOTER + 4;

        int x = left;

        if (!rows.isEmpty()) {

            String range = (offset + 1) + "-" + Math.min(rows.size(), offset + visibleRows()) + " / " + rows.size();

            if (rows.size() > visibleRows()) x += 80;

            draw(c, range, x, y, MUTED);

            x += textRenderer.getWidth(range) + 10;

        }

        String helper = failed ? status : dirty ? "尚未保存 · 回车更新计划" :

                profile.order() == null && status.isBlank() ? "输入后按回车保存" : status.isBlank()

                ? "滚轮浏览 · 悬停查看明细" : status;

        int end = left + panel;

        if (!failed && !summary.isBlank()) {

            int badge = end - textRenderer.getWidth(summary);

            draw(c, summary, badge, y, summary.contains("过期") ? AMBER : GREEN);

            end = badge - 6;

        }

        fit(c, helper, x, y, end - x, dirty || failed ? AMBER : MUTED);

    }



    private void renderSidebar(DrawContext c, int hot) {

        int x = left + tableWidth + GAP, right = left + panel, w = right - x;

        int bottom = height - FOOTER - 2;

        box(c, x, TOOLS_Y, w, bottom - TOOLS_Y, SURFACE);

        if (hot >= 0) {

            var row = rows.get(hot);

            var step = row.step();

            icons.draw(c, step.item(), x + 5, 56, 16);

            fit(c, labels.getOrDefault(step.item(), step.item()), x + 25, 60, w - 30, WHITE);

            fit(c, "缺口 " + step.missing(), x + 6, 80, w - 12, step.missing() > 0 ? AMBER : GREEN);

            fit(c, "按 64 个换算", x + 6, 96, w - 12, MUTED);

            fit(c, MaterialTree.byStacksOf64(step.missing()), x + 6, 110, w - 12, BLUE);

            fit(c, "按住 Shift 查看详情", x + 6, 130, w - 12, MUTED);

            return;

        }

        draw(c, "缺料清单", x + 6, 57, AMBER);

        if (shortages.isEmpty()) {

            fit(c, profile.order() == null ? "保存目标后查看" : invalidPlan ? "请核对目标" :

                    remaining == 0 ? "目标已达成" : "原料已备齐", x + 6, 79, w - 12, GREEN);

            return;

        }

        int limit = Math.max(1, (bottom - 71) / 17);

        if (shortages.size() > limit) limit--;

        for (int i = 0; i < Math.min(limit, shortages.size()); i++) {

            var step = shortages.get(i).step();

            int y = 71 + i * 17;

            String count = "×" + step.missing();

            int countX = Math.max(x + 70, right - 6 - textRenderer.getWidth(count));

            icons.draw(c, step.item(), x + 5, y, 14);

            fit(c, labels.getOrDefault(step.item(), step.item()), x + 23, y + 4, countX - x - 27, WHITE);

            fit(c, count, countX, y + 4, right - countX - 4, AMBER);

        }

        if (shortages.size() > limit) draw(c, "另有 " + (shortages.size() - limit) + " 种 · 点只看缺料", x + 6, 74 + limit * 17, MUTED);

    }



    private void detail(DrawContext c, MaterialTree.Row row, int x, int y, boolean detailed) {

        var step = row.step();

        List<Text> info = new ArrayList<>();

        info.add(Text.literal(labels.getOrDefault(step.item(), step.item())).withColor(GREEN & 0xffffff));

        if (!detailed) {

            info.add(Text.literal("缺口 " + step.missing()).withColor((step.missing() > 0 ? AMBER : GREEN) & 0xffffff));

            info.add(bundleLine(step.missing()));

            drawCompactPlanTooltip(c, info, x, y);

            return;

        }

        if (!recipes.containsKey(step.item())) info.add(Text.literal(step.item()).withColor(MUTED & 0xffffff));

        if (!row.parent().isEmpty()) info.add(Text.literal(labels.getOrDefault(row.parent(), row.parent()) + " 这一支需要 " + row.edge() + " 个"));

        info.add(Text.literal("整单需求 " + step.demand() + "   抵扣 " + step.available() + "   缺口 " + step.missing()));

        info.add(bundleLine(step.missing()));

        info.add(Text.literal(MaterialTree.method(step, catalog.hints())).withColor(AMBER & 0xffffff));

        if (simulations.containsKey(step.item()))

            info.add(Text.literal(simulationText(step.item())).withColor(BLUE & 0xffffff));

        if (step.batches() > 0) {

            info.add(Text.literal("每批产出 " + recipes.get(step.item()).yield() + "   制作 " + step.batches() + " 批   余 " + step.surplus()));

        }

        if (row.shared()) info.add(Text.literal(row.reference() ? "已合并，点击跳到合计行" : "多处共用，仅计算一次"));

        if (step.batches() == 0 && recipes.containsKey(step.item()))

            info.add(Text.literal(recipes.get(step.item()).station() + " · 每批产出 " + recipes.get(step.item()).yield()));

        drawRecipeTooltip(c, step.item(), info, x, y);

    }



    private void fit(DrawContext c, String text, int x, int y, int max, int color) {

        if (max < 5) return;

        String visible = textRenderer.getWidth(text) <= max ? text : textRenderer.trimToWidth(text, Math.max(0, max - 9)) + "…";

        c.drawText(textRenderer, visible, x, y, color, false);

    }



    private void draw(DrawContext c, String text, int x, int y, int color) {

        fit(c, text, x, y, left + panel - x, color);

    }



    @Override

    public boolean shouldPause() { return false; }



    @FunctionalInterface

    private interface Action { void run() throws IOException; }



    private void act(Action action) {

        try {

            failed = false;

            action.run();

        } catch (IllegalArgumentException | IOException error) {

            failed = true;

            status = error.getMessage();

        } catch (ArithmeticException overflow) {

            failed = true;

            status = "数量超出范围";

        }

    }

}

