package dev.slimeaddition;

import dev.slimeaddition.protocol.AnalyzerWire.Device;
import dev.slimeaddition.protocol.AnalyzerWire.Role;
import dev.slimeaddition.protocol.AnalyzerWire.Route;
import dev.slimeaddition.protocol.AnalyzerWire.Row;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.*;

final class AnalyzerPanel {
    private static final int WHITE = GuiStyle.TEXT,
            MUTED = GuiStyle.MUTED,
            MINT = GuiStyle.GREEN,
            BLUE = GuiStyle.ACCENT,
            GOLD = GuiStyle.WARN;
    private static final int TOP = 108, STEP = 16;
    private static final int TAB_Y = 68, TAB_GAP = 3, TAB_WIDTH = 60;
    private static final Map<String, String> TYPES =
            Map.ofEntries(
                    Map.entry("CONTROLLER", "控制器"),
                    Map.entry("BRIDGE", "网桥"),
                    Map.entry("GRID", "网格"),
                    Map.entry("CELL", "存储单元"),
                    Map.entry("STORAGE_MONITOR", "存储监控器"),
                    Map.entry("INPUT_ONLY_MONITOR", "仅输入监控器"),
                    Map.entry("OUTPUT_ONLY_MONITOR", "仅输出监控器"),
                    Map.entry("POWER_NODE", "电力节点"),
                    Map.entry("POWER_DISPLAY", "电力显示器"),
                    Map.entry("POWER_OUTLET", "电力输出端"),
                    Map.entry("FLOW_VIEWER", "物品流量查看器"),
                    Map.entry("IMPORT", "导入器"),
                    Map.entry("EXPORT", "导出器"),
                    Map.entry("CRAFTER", "自动合成机"),
                    Map.entry("PUSHER", "推送器"),
                    Map.entry("GRABBER", "抓取器"),
                    Map.entry("VACUUM", "吸入器"),
                    Map.entry("WIRELESS_TRANSMITTER", "无线发射器"),
                    Map.entry("WIRELESS_RECEIVER", "无线接收器"));
    final AnalyzerSession session;
    private final AnalyzerLocator locator;
    private final AnalyzerTopology topology = new AnalyzerTopology();
    private PlannerScreen host;
    private TextRenderer textRenderer;
    private int width, height;
    private ItemIcons icons;

    private enum View {
        STOCK("可取库存"),
        NODES("节点分类"),
        LINES("产线流向"),
        FLOW("进出记录");

        final String title;

        View(String title) {
            this.title = title;
        }
    }

    private int left, panel, table, listTop, offset, nodeOffset;
    private View view = View.STOCK;
    private final Map<View, ButtonWidget> tabs = new EnumMap<>(View.class);
    private ButtonWidget use, prev, next;
    private ButtonWidget topologyMode, typeFilter, lowerLayer, upperLayer, locate, layerMode;
    private TextFieldWidget search;
    private String query = "", routeQuery = "", deviceQuery = "";

    private record Direction(String kind, String path, String detail, String tip, int color) {}

    private List<Direction> directions = List.of();
    private List<Row> visible = List.of();
    private List<Map.Entry<String, Integer>> categories = List.of();
    private final Map<String, String> names = new HashMap<>();
    private List<Row> previousRows;
    private String previousIssue;
    private long previousSequence = -1;

    AnalyzerPanel(AnalyzerSession session, AnalyzerLocator locator) {
        this.session = session;
        this.locator = locator;
    }

    static String typeName(String type) {
        return TYPES.getOrDefault(type, type);
    }

    String label(Row row) {
        return names.computeIfAbsent(
                row.id(),
                key -> {
                    if (!row.name().isBlank()) return row.name();
                    if (!key.startsWith("minecraft:"))
                        return key.startsWith("custom:") ? "自定义物品 · " + key.substring(7, 15) : key;
                    return Registries.ITEM
                            .getOptionalValue(Identifier.of(key))
                            .map(item -> item.getName().getString())
                            .orElse(key);
                });
    }

    private int capacity() {
        if (showTopology()) return Math.max(1, (deviceBottom() - deviceTop()) / STEP);
        return Math.max(1, (height - 41 - listTop) / STEP);
    }

    private int size() {
        return switch (view) {
            case NODES -> showTopology() ? topology.size() : categories.size();
            case LINES -> directions.size();
            case STOCK, FLOW -> visible.size();
        };
    }

    private boolean wide() {
        return table < panel;
    }

    void init(PlannerScreen host, int contentLeft, int width) {
        this.host = host;
        this.textRenderer = host.renderer();
        this.width = host.width;
        this.height = host.height;
        tabs.clear();
        icons = host.icons();
        left = contentLeft;
        panel = width;
        table = panel >= 480 ? panel - 149 : panel;
        int end = left + panel;
        use = button("用于备货", end - 78, height - 26, 78, host::toggleNetworkStock);
        prev = button("上一页", left, height - 26, 45, () -> scroll(-capacity()));
        next = button("下一页", left + 48, height - 26, 45, () -> scroll(capacity()));
        var views = View.values();
        int tabWidth = Math.min(TAB_WIDTH, (table + TAB_GAP) / views.length - TAB_GAP);
        int x = left;
        for (var tab : views) {
            tabs.put(tab, button(tab.title, x, TAB_Y, tabWidth, () -> select(tab)));
            x += tabWidth + TAB_GAP;
        }
        boolean stackedSearch = left + table - x < 94;
        int searchX = stackedSearch ? left : x + 2;
        int searchY = stackedSearch ? TAB_Y + 20 : TAB_Y;
        listTop = stackedSearch ? TOP + 20 : TOP;
        topologyMode =
                button(
                        "等距地图",
                        left,
                        listTop - 17,
                        61,
                        () -> {
                            topology.map = !topology.map;
                            if (topology.map) topology.centerSelection();
                            update();
                        });
        typeFilter =
                button(
                        "全部类型",
                        left + 64,
                        listTop - 17,
                        83,
                        () -> {
                            offset = 0;
                            topology.nextType();
                            update();
                        });
        lowerLayer = button("低层", left + 151, listTop - 17, 36, () -> topology.stepLayer(-1));
        upperLayer = button("高层", left + 190, listTop - 17, 36, () -> topology.stepLayer(1));
        layerMode = button("全部高度", left + 229, listTop - 17, 53, () -> {
            topology.toggleLayers();
            update();
        });
        locate = button("游戏内定位", end - 80, height - 60, 80, this::markDevice);
        search = host.field("搜索", searchX, searchY - 1, left + table - searchX, "");
        search.setMaxLength(96);
        updateSearch();
        search.setChangedListener(
                s -> {
                    if (s.equals(searchQuery())) return;
                    switch (view) {
                        case LINES -> routeQuery = s;
                        case NODES -> deviceQuery = s;
                        case STOCK, FLOW -> query = s;
                    }
                    offset = 0;
                    update();
                });
        update();
    }

    private void select(View tab) {
        if (view == tab) return;
        view = tab;
        offset = 0;
        updateSearch();
        update();
    }

    private void updateSearch() {
        search.setPlaceholder(
                Text.literal(
                        switch (view) {
                            case LINES -> "搜索机器、模板或方向";
                            case NODES -> "搜索设备、类型或坐标";
                            case STOCK, FLOW -> "搜索名称或 ID";
                        }));
        search.setText(searchQuery());
    }

    private String searchQuery() {
        return switch (view) {
            case LINES -> routeQuery;
            case NODES -> deviceQuery;
            case STOCK, FLOW -> query;
        };
    }

    private boolean showTopology() {
        return view == View.NODES && topology.available();
    }

    private int deviceTop() {
        return listTop + 3;
    }

    private int deviceBottom() {
        return height - 79;
    }

    private void markDevice() {
        Device device = topology.selected();
        var client = MinecraftClient.getInstance();
        if (device == null || session.ended() || session.stale(System.nanoTime())
                || client.world == null || client.player == null) return;
        locator.set(client.world, device);
        host.close();
    }

    private void update() {
        var h = session.header();
        previousRows = session.rows();
        previousIssue = session.issue();
        if (session.ended()) {
            view = View.STOCK;
            names.clear();
        }
        previousSequence = h == null ? -1 : h.sequence();
        boolean hasFlow = session.rows().stream().anyMatch(r -> r.in() != 0 || r.out() != 0);
        if (!hasFlow && view == View.FLOW) {
            view = View.STOCK;
            offset = 0;
        }
        topology.update(session.devices(), deviceQuery);
        categories =
                h == null
                        ? List.of()
                        : h.types().entrySet().stream().sorted(Map.Entry.comparingByKey()).toList();
        boolean lines = view == View.LINES;
        boolean flow = view == View.FLOW;
        String needle = (lines ? routeQuery : query).strip().toLowerCase(Locale.ROOT);
        directions =
                !lines
                        ? List.of()
                        : session.routes().stream()
                                .map(this::direction)
                                .filter(d -> d.tip().toLowerCase(Locale.ROOT).contains(needle))
                                .toList();
        for (var row : session.rows())
            icons.observe(
                    new SlimeAdditionClient.Item(row.id(), label(row), row.count(), row.base()));
        visible =
                lines || view == View.NODES
                        ? List.of()
                        : session.rows().stream()
                                .filter(r -> flow ? r.in() != 0 || r.out() != 0 : r.count() > 0)
                                .filter(
                                        r ->
                                                r.id().contains(needle)
                                                        || label(r).toLowerCase(Locale.ROOT)
                                                                .contains(needle))
                                .sorted(
                                        Comparator.comparingLong(Row::count)
                                                .reversed()
                                                .thenComparing(this::label))
                                .toList();
        for (var tab : tabs.values()) tab.visible = !session.ended();
        tabs.get(View.FLOW).active = hasFlow;
        search.visible = (view != View.NODES || showTopology()) && !session.ended();
        if (!search.visible && host.getFocused() == search) host.setFocused(null);
        topologyMode.visible = typeFilter.visible = showTopology();
        topologyMode.setMessage(Text.literal(topology.map ? "支路树" : "等距地图"));
        typeFilter.setMessage(
                Text.literal(
                        topology.filterType().isEmpty()
                                ? "全部类型"
                                : typeName(topology.filterType())));
        layerMode.visible = showTopology() && topology.map;
        layerMode.setMessage(Text.literal(topology.singleLayer() ? "单层 Y" : "全部高度"));
        lowerLayer.visible = upperLayer.visible = layerMode.visible && topology.singleLayer();
        locate.visible = showTopology() && topology.selected() != null;
        use.active = session.stock() != null;
        use.setMessage(Text.literal(host.usingNetworkStock() ? "停用实时库存" : "用于备货"));
        scroll(0);
    }

    public void tick() {
        var h = session.header();
        if (session.rows() != previousRows
                || !session.issue().equals(previousIssue)
                || (h == null ? -1 : h.sequence()) != previousSequence) update();
    }

    private void scroll(int by) {
        offset = Math.clamp(offset + by, 0, Math.max(0, size() - capacity()));
        prev.active = offset > 0;
        next.active = offset + capacity() < size();
        if (showTopology() && topology.map) prev.active = next.active = false;
    }

    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        int by = dy > 0 ? -2 : 2;
        if (inMap(x, y)) topology.zoom(dy);
        else if (wide() && view != View.NODES && x >= left + table)
            nodeOffset =
                    Math.clamp(nodeOffset + by, 0, Math.max(0, categories.size() - capacity() - 1));
        else scroll(by);
        return true;
    }

    private boolean inMap(double x, double y) {
        return showTopology()
                && topology.map
                && x >= left
                && x < left + panel
                && y >= deviceTop()
                && y < deviceBottom();
    }

    boolean mouseClicked(Click click) {
        if (click.button() == 0
                && showTopology()
                && click.x() >= left
                && click.x() < left + panel
                && click.y() >= deviceTop()
                && click.y() < deviceBottom()) {
            host.setFocused(null);
            if (topology.map) {
                topology.clickMap(
                        click.x(),
                        click.y(),
                        left + panel / 2,
                        deviceTop() + (deviceBottom() - deviceTop()) / 2);
            } else {
                topology.clickTree(
                        offset + (int) (click.y() - deviceTop()) / STEP,
                        (int) (click.x() - left),
                        panel);
            }
            update();
            return true;
        }
        return false;
    }

    public boolean mouseDragged(Click click, double dx, double dy) {
        if (click.button() == 0 && inMap(click.x(), click.y())) {
            topology.pan(dx, dy);
            return true;
        }
        return false;
    }

    private ButtonWidget button(String text, int x, int y, int w, Runnable click) {
        return host.widget(
                new ButtonWidget(x, y, w, 17, Text.literal(text), b -> click.run(), s -> s.get()) {
                                    @Override
                    protected void drawIcon(DrawContext c, int mx, int my, float delta) {
                        boolean primary = this == use && active;
                        boolean selected = this == tabs.get(view);
                        boolean hot = active && (isHovered() || isFocused());
                        int background = selected || hot ? GuiStyle.HOVER : GuiStyle.CONTROL;
                        if (primary) background = hot ? 0xffb6ffdf : MINT;
                        c.fill(x, y, x + w, y + 17, background);
                        if (selected) c.fill(x, y + 15, x + w, y + 17, MINT);
                        String s =
                                textRenderer.trimToWidth(
                                        getMessage().getString(), Math.max(0, w - 4));
                        line(
                                c,
                                s,
                                x + (w - textRenderer.getWidth(s)) / 2,
                                y + 5,
                                w,
                                primary ? 0xff0d2b25 : active ? WHITE : 0xff829ba4);
                    }
                });
    }

    void line(DrawContext c, String s, int x, int y, int w, int color) {
        if (w <= 0) return;
        String clipped =
                textRenderer.getWidth(s) > w
                        ? textRenderer.trimToWidth(s, Math.max(0, w - 9)) + "…"
                        : s;
        c.drawText(textRenderer, clipped, x, y, color, false);
    }

    private void right(DrawContext c, String s, int end, int y, int width, int color) {
        line(c, s, end - Math.min(width, textRenderer.getWidth(s)), y, width, color);
    }

    private String number(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    public void render(DrawContext c, int mx, int my, float delta) {
        var h = session.header();
        var pos = session.open;
        int end = left + panel;
        String location = session.ended() ? "绑定已结束" :
                pos.world() + "  (" + pos.x() + ", " + pos.y() + ", " + pos.z() + ")";
        line(c, location, left, 56, panel - 90, WHITE);
        right(c, h == null ? "等待读取" : session.seconds(System.nanoTime()) + " 秒前更新",
                end, 56, 88, MUTED);
        int part = panel / 3;
        for (int i = 0; i < 3; i++) {
            int x = left + i * part;
            c.fill(x, 29, (i == 2 ? end : x + part - 3), 53, GuiStyle.HEADER);
        }
        line(
                c,
                h == null ? "节点 —" : "节点 " + h.nodes() + " / " + h.limit(),
                left + 5,
                37,
                part - 10,
                WHITE);
        line(
                c,
                session.stock() == null ? "可取 —" : "可取 " + session.stock().size() + " 种",
                left + part + 5,
                37,
                part - 10,
                MINT);
        line(
                c,
                h == null ? "储能 —" : "储能 " + number(h.joules()) + " J",
                left + 2 * part + 5,
                37,
                part - 6,
                BLUE);
        String state =
                h == null
                        ? (session.ended() ? "已停止读取 · 临时库存已撤销" : "等待完整快照")
                        : (h.overloaded() ? "已超载" : "未超载")
                                + " · 电力节点 "
                                + h.types().getOrDefault("POWER_NODE", 0)
                                + " · 进出明细 "
                                + h.flowStatus();

        if (my >= 28 && my < 54 && h != null && mx >= left && mx < end)
            c.drawTooltip(
                    textRenderer.wrapLines(
                            Text.literal(
                                    location
                                            + " · "
                                            + state
                                            + " · 储能 "
                                            + number(h.joules())
                                            + " J"),
                            Math.min(260, panel - 20)),
                    mx,
                    my);
        if (wide() && view != View.NODES) {
            c.fill(left + table + 6, 72, end, height - 41, GuiStyle.SURFACE);
            line(c, "节点分类", left + table + 12, 82, 135, MINT);
            drawNodes(c, left + table + 8, 96, panel - table - 10, nodeOffset, capacity() + 1);
        }
        switch (view) {
            case NODES -> drawTopology(c, mx, my);
            case LINES -> drawLines(c, mx, my);
            case STOCK, FLOW -> drawItems(c, mx, my);
        }
        String note =
                session.ended()
                                ? session.issue() + " · 靠近控制器空手右键可重新绑定"
                                : view == View.LINES
                                        ? "箭头表示配置方向 · 不代表正在搬运或实际产量"
                                        : view == View.NODES
                                                ? topologyNote()
                                                : session.stock() == null
                                                        ? "当前库存未用于备货"
                                                        : host.usingNetworkStock() ? "实时库存已用于备货 · 替代主网快照" : state;
        line(
                c,
                note,
                left,
                height - 38,
                panel,
                session.stock() == null ? GOLD : MUTED);
        String range =
                showTopology() && topology.map
                        ? topology.singleLayer() ? "Y " + topology.layer() : "全部高度"
                        : size() == 0
                                ? "—"
                                : (offset + 1)
                                        + "–"
                                        + Math.min(size(), offset + capacity())
                                        + " / "
                                        + size();
        line(c, range, left + 103, height - 21, panel - 187, WHITE);

    }

    boolean mapKey(int key) {
        if (!showTopology() || !topology.map) return false;
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_F) topology.centerSelection();
        else if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_R) { topology.resetView(); update(); }
        else return false;
        return true;
    }

    static String deviceId(String id) {
        return RecipeCatalog.key(id.contains(":") ? id : "slimefun:" + id);
    }

    void deviceIcon(DrawContext c, Device d, int x, int y, int size) {
        icons.draw(c, deviceId(d.id()), x, y, size);
    }

    void findDevice(String query) {
        view = View.NODES;
        deviceQuery = query;
        topology.map = false;
        offset = 0;
    }

    private String topologyNote() {
        if (!session.topologyIssue().isEmpty()) return session.topologyIssue();
        return topology.map ? "实线 支路 · 虚线 未核实邻接 · 拖动 / 滚轮 · F 聚焦 / R 重置" : "支路按本轮发现顺序组织 · 点符号折叠，点设备查看详情";
    }

    private void drawTopology(DrawContext c, int mouseX, int mouseY) {
        if (!showTopology()) {
            line(c, "已识别节点分类", left + 4, listTop - 15, panel, MUTED);
            drawNodes(c, left, listTop, panel, offset, capacity());
            return;
        }
        if (topology.map)
            topology.renderMap(this, c, left, deviceTop(), panel, deviceBottom() - deviceTop());
        else
            topology.renderTree(
                    this, c, left, deviceTop(), panel, offset, capacity(), mouseX, mouseY);
        var d = topology.selected();
        if (d != null) {
            line(c, d.name() + " · " + d.id(), left + 4, height - 74, panel - 8, MINT);
            String detail = AnalyzerTopology.coordinates(d) + " · " + topology.connection(d);
            line(c, detail, left + 4, height - 56, panel - 87, MUTED);
            if (mouseX >= left
                    && mouseX < left + panel - 84
                    && mouseY >= height - 61
                    && mouseY <= height - 40)
                c.drawTooltip(
                        textRenderer.wrapLines(Text.literal(detail), Math.min(280, panel - 20)),
                        mouseX,
                        mouseY);
        }
    }

    private void drawNodes(DrawContext c, int x, int top, int w, int start, int count) {
        start = Math.clamp(start, 0, Math.max(0, categories.size() - count));
        for (int i = start; i < Math.min(categories.size(), start + count); i++) {
            var e = categories.get(i);
            int y = top + (i - start) * STEP;
            line(c, typeName(e.getKey()), x + 5, y + 4, w - 40, WHITE);
            right(c, number(e.getValue()), x + w - 6, y + 4, 36, MINT);
        }
    }

    private Direction direction(Route r) {
        String kind =
                switch (r.role()) {
                    case FEED -> "供料";
                    case RETURN -> "回流";
                    case IMPORT -> "导入";
                    case EXPORT -> "导出";
                    case ISSUE -> "待查";
                };
        String path =
                switch (r.role()) {
                    case FEED, EXPORT -> "网络 → " + r.device();
                    case RETURN, IMPORT -> r.device() + " → 网络";
                    case ISSUE -> r.device();
                };
        String detail = r.detail();
        if (detail.startsWith("minecraft:")) {
            var id = Identifier.tryParse(detail);
            if (id != null)
                detail =
                        Registries.ITEM
                                .getOptionalValue(id)
                                .map(i -> i.getName().getString())
                                .orElse(detail);
        }
        if (r.role() == Role.FEED || r.role() == Role.EXPORT) detail = "模板 · " + detail;
        String tip = kind + " · " + path + " · " + detail;
        if (r.detail().startsWith("minecraft:")) tip += " · " + r.detail();
        if (r.role() == Role.FEED || r.role() == Role.RETURN)
            tip +=
                    (r.role() == Role.FEED ? " · 推送器 " : " · 抓取器 ")
                            + "("
                            + r.x()
                            + ", "
                            + r.y()
                            + ", "
                            + r.z()
                            + ")";
        int color =
                switch (r.role()) {
                    case FEED, EXPORT -> BLUE;
                    case RETURN, IMPORT -> MINT;
                    case ISSUE -> GOLD;
                };
        return new Direction(kind, path, detail, tip, color);
    }

    private void drawLines(DrawContext c, int mx, int my) {
        int col = table * 2 / 3;
        int heading = listTop - 15;
        line(c, "产线", left + 5, heading, 32, MUTED);
        line(c, "配置方向", left + 41, heading, col - 45, MUTED);
        line(c, "物料 / 接口状态", left + col, heading, table - col, MUTED);
        if (directions.isEmpty()) {
            String issue = session.routeIssue();
            line(
                    c,
                    issue.isEmpty() ? "未找到匹配的产线接口" : "— " + issue,
                    left + 5,
                    listTop + 6,
                    table - 10,
                    GOLD);
        }
        for (int i = offset; i < Math.min(directions.size(), offset + capacity()); i++) {
            var d = directions.get(i);
            int y = listTop + (i - offset) * STEP;
            boolean hot = mx >= left && mx < left + table && my >= y && my < y + STEP;
            c.fill(
                    left,
                    y,
                    left + table,
                    y + STEP - 1,
                    hot ? GuiStyle.HOVER : i % 2 == 0 ? GuiStyle.SURFACE : GuiStyle.STRIPE);
            c.fill(left, y, left + 2, y + STEP - 1, d.color());
            line(c, d.kind(), left + 7, y + 4, 32, d.color());
            line(c, d.path(), left + 41, y + 4, col - 45, WHITE);
            line(c, d.detail(), left + col, y + 4, table - col - 5, d.color());
            if (hot)
                c.drawTooltip(
                        textRenderer.wrapLines(Text.literal(d.tip()), Math.min(260, width - 36)),
                        mx,
                        my);
        }
    }

    private void drawItems(DrawContext c, int mx, int my) {
        boolean flow = view == View.FLOW;
        int heading = listTop - 15;
        int end = left + table, col = flow ? table / 5 : Math.min(120, table / 3);
        line(c, flow ? "近期物流" : "可取库存", left + 5, heading, 85, MUTED);
        if (flow) {
            right(c, "存入", end - 2 * col - 6, heading, col, MINT);
            right(c, "取出", end - col - 6, heading, col, GOLD);
        } else if (table > 365) line(c, "物品 ID", left + table / 3, heading, 88, MUTED);
        right(c, flow ? "净量" : "数量", end - 6, heading, col, MUTED);
        if (session.stock() == null) {
            line(c, "— " + session.issue(), left + 5, listTop + 6, table - 10, GOLD);
            return;
        }
        if (visible.isEmpty())
            line(
                    c,
                    query.isBlank() ? "当前没有可取物品" : "未找到匹配物品",
                    left + 5,
                    listTop + 6,
                    table - 10,
                    GOLD);
        for (int i = offset; i < Math.min(visible.size(), offset + capacity()); i++) {
            var r = visible.get(i);
            int y = listTop + (i - offset) * STEP;
            boolean hot = mx >= left && mx < end && my >= y && my < y + STEP;
            c.fill(
                    left,
                    y,
                    end,
                    y + STEP - 1,
                    hot ? GuiStyle.HOVER : i % 2 == 0 ? GuiStyle.SURFACE : GuiStyle.STRIPE);
            icons.draw(c, r.id(), left + 3, y + 1, 14);
            int nameWidth = flow ? table - 3 * col : table > 365 ? table / 3 : table - col;
            line(c, label(r), left + 22, y + 4, nameWidth - 24, WHITE);
            if (flow) {
                right(c, number(r.in()), end - 2 * col - 6, y + 4, col - 5, MINT);
                right(c, number(r.out()), end - col - 6, y + 4, col - 5, GOLD);
            } else if (table > 365)
                line(c, r.id(), left + table / 3, y + 4, table - col - table / 3 - 4, MUTED);
            right(c, number(flow ? r.in() - r.out() : r.count()), end - 6, y + 4, col - 5, MINT);
            if (hot) {
                String tip = label(r) + " · " + r.id() + " · 可取 " + number(r.count());
                if (r.in() != 0 || r.out() != 0)
                    tip +=
                            " · 存入 "
                                    + number(r.in())
                                    + " · 取出 "
                                    + number(r.out())
                                    + " · 净量 "
                                    + number(r.in() - r.out());
                c.drawTooltip(
                        textRenderer.wrapLines(Text.literal(tip), Math.min(260, width - 36)),
                        mx,
                        my);
            }
        }
    }

}
