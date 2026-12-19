package dev.slimeaddition;

import dev.slimeaddition.protocol.AnalyzerWire.Device;

import net.minecraft.client.gui.DrawContext;

import java.util.*;

final class AnalyzerTopology {
    private record Position(int x, int y, int z) {
        Position(Device d) {
            this(d.x(), d.y(), d.z());
        }
    }

    private record Entry(int index, int depth) {}

    private List<Device> devices = List.of();
    private List<List<Integer>> children = List.of();
    private Map<Position, Integer> positions = Map.of();
    private final Set<Position> collapsed = new HashSet<>();
    private List<Entry> rows = List.of();
    private BitSet matches = new BitSet();
    private List<Integer> layers = List.of();
    private String query = "", type = "";
    private int layer, originX, originY, originZ;
    private List<Integer> depthOrder = List.of();
    private boolean singleLayer;
    private static final double DEFAULT_SCALE = 23;
    private double panX, panZ, scale = DEFAULT_SCALE;
    private Position selection;
    boolean map;

    static String coordinates(Device d) {
        return d.x() + ", " + d.y() + ", " + d.z();
    }

    void update(List<Device> latest, String search) {
        boolean changed = latest != devices;
        if (!changed && search.equals(query)) return;
        query = search;
        if (changed) {
            boolean first = devices.isEmpty();
            devices = latest;
            positions = new HashMap<>();
            children = new ArrayList<>(devices.size());
            var heights = new TreeSet<Integer>();
            for (int i = 0; i < devices.size(); i++) {
                var d = devices.get(i);
                children.add(new ArrayList<>());
                positions.put(new Position(d), i);
                if (d.parent() >= 0) children.get(d.parent()).add(i);
                heights.add(d.y());
            }
            layers = List.copyOf(heights);
            depthOrder = java.util.stream.IntStream.range(0, devices.size()).boxed()
                    .sorted(Comparator.<Integer>comparingLong(i -> (long) devices.get(i).x() + devices.get(i).z())
                            .thenComparingInt(i -> devices.get(i).y())).toList();
            collapsed.retainAll(positions.keySet());
            if (!positions.containsKey(selection)) selection = null;
            if (!devices.isEmpty() && first) {
                var root = devices.getFirst();
                originX = root.x();
                originY = root.y();
                originZ = root.z();
                layer = root.y();
                panX = panZ = 0;
            }
            if (!layers.isEmpty() && !heights.contains(layer)) layer = layers.getFirst();
        }
        filter();
    }

    private void filter() {
        String needle = query.strip().toLowerCase(Locale.ROOT);
        matches = new BitSet(devices.size());
        for (int i = 0; i < devices.size(); i++) {
            var d = devices.get(i);
            if (!type.isEmpty() && !type.equals(d.type())) continue;
            String label =
                    d.name()
                            + " "
                            + d.id()
                            + " "
                            + d.type()
                            + " "
                            + AnalyzerPanel.typeName(d.type())
                            + " "
                            + coordinates(d);
            if (label.toLowerCase(Locale.ROOT).contains(needle)) matches.set(i);
        }
        if (!needle.isEmpty() || !type.isEmpty()) {
            rows = matches.stream().mapToObj(i -> new Entry(i, 0)).toList();
            return;
        }
        var entries = new ArrayList<Entry>();
        var stack = new ArrayDeque<Entry>();
        if (!devices.isEmpty()) stack.push(new Entry(0, 0));
        while (!stack.isEmpty()) {
            var entry = stack.pop();
            entries.add(entry);
            if (collapsed.contains(new Position(devices.get(entry.index())))) continue;
            for (var child : children.get(entry.index()).reversed())
                stack.push(new Entry(child, entry.depth() + 1));
        }
        rows = entries;
    }

    String filterType() {
        return type;
    }

    void nextType() {
        var types = devices.stream().map(Device::type).distinct().sorted().toList();
        int i = types.indexOf(type) + 1;
        type = i < types.size() ? types.get(i) : "";
        filter();
    }

    void stepLayer(int step) {
        if (!layers.isEmpty())
            layer = layers.get(Math.clamp(layers.indexOf(layer) + step, 0, layers.size() - 1));
    }

    int layer() {
        return layer;
    }

    int size() {
        return rows.size();
    }

    boolean available() {
        return !devices.isEmpty();
    }

    Device selected() {
        if (selection == null) return null;
        Integer index = positions.get(selection);
        return index == null ? null : devices.get(index);
    }

    String connection(Device device) {
        int neighbors = nearby(device);
        String summary =
                device.parent() < 0 ? "网络控制器" : "发现自 " + coordinates(devices.get(device.parent()));
        if (neighbors > 0) summary += " · " + neighbors + " 个未核实邻接";
        if (device.type().contains("WIRELESS")) summary += " · 无线配对未核实";
        return summary;
    }

    private int nearby(Device d) {
        int index = positions.get(new Position(d));
        int count = 0;
        for (var candidate :
                List.of(
                        new Position(d.x() + 1, d.y(), d.z()),
                                new Position(d.x() - 1, d.y(), d.z()),
                        new Position(d.x(), d.y() + 1, d.z()),
                                new Position(d.x(), d.y() - 1, d.z()),
                        new Position(d.x(), d.y(), d.z() + 1),
                                new Position(d.x(), d.y(), d.z() - 1))) {
            Integer other = positions.get(candidate);
            if (other != null && !linked(index, other)) count++;
        }
        return count;
    }

    private boolean linked(int a, int b) {
        return devices.get(a).parent() == b || devices.get(b).parent() == a;
    }

    void renderTree(
            AnalyzerPanel screen,
            DrawContext c,
            int x,
            int y,
            int width,
            int offset,
            int capacity,
            int mouseX,
            int mouseY) {
        if (rows.isEmpty()) screen.line(c, "未找到匹配的设备", x + 5, y + 4, width - 10, GuiStyle.WARN);
        for (int i = offset; i < Math.min(size(), offset + capacity); i++) {
            var entry = rows.get(i);
            var d = devices.get(entry.index());
            int rowY = y + (i - offset) * 16;
            int indent = indent(entry, width);
            boolean selected = new Position(d).equals(selection);
            boolean hot = mouseX >= x && mouseX < x + width && mouseY >= rowY && mouseY < rowY + 16;
            c.fill(
                    x,
                    rowY,
                    x + width,
                    rowY + 15,
                    selected || hot ? GuiStyle.HOVER : i % 2 == 0 ? GuiStyle.SURFACE : GuiStyle.STRIPE);
            String mark =
                    children.get(entry.index()).isEmpty() || searching()
                            ? "·"
                            : collapsed.contains(new Position(d)) ? "+" : "−";
            screen.line(c, mark, x + 5 + indent, rowY + 4, 12, GuiStyle.GREEN);
            screen.deviceIcon(c, d, x + 18 + indent, rowY, 14);
            screen.line(c, d.name(), x + 35 + indent, rowY + 4, width - 137 - indent, GuiStyle.TEXT);
            screen.line(c, coordinates(d), x + width - 99, rowY + 4, 95, GuiStyle.MUTED);
        }
    }

    private int indent(Entry entry, int width) {
        return Math.min(entry.depth() * 10, width / 4);
    }

    private boolean searching() {
        return !query.isBlank() || !type.isEmpty();
    }

    void clickTree(int row, int x, int width) {
        if (row < 0 || row >= rows.size()) return;
        var entry = rows.get(row);
        var d = devices.get(entry.index());
        selection = new Position(d);
        int left = indent(entry, width);
        if (!searching() && !children.get(entry.index()).isEmpty() && x >= left && x < left + 20) {
            if (!collapsed.add(selection)) collapsed.remove(selection);
            filter();
        }
    }

    void centerSelection() {
        Device d = selected();
        if (d == null) return;
        layer = d.y();
        panX = panZ = 0;
        panX = -mapX(d, 0);
        panZ = -mapY(d, 0);
    }

    void resetView() {
        scale = DEFAULT_SCALE;
        panX = panZ = 0;
        layer = originY;
        singleLayer = false;
    }

    void toggleLayers() { singleLayer = !singleLayer; }
    boolean singleLayer() { return singleLayer; }

    void zoom(double by) {
        double next = Math.clamp(scale * Math.pow(1.2, by), 4, 56);
        panX *= next / scale;
        panZ *= next / scale;
        scale = next;
    }

    void pan(double dx, double dy) {
        panX += dx;
        panZ += dy;
    }

    private double mapX(Device d, int center) {
        return center + panX + (((double) d.x() - originX) - ((double) d.z() - originZ)) * scale;
    }

    private double mapY(Device d, int center) {
        return center + panZ + ((((double) d.x() - originX) + ((double) d.z() - originZ)) * 0.5
                - ((double) d.y() - originY)) * scale;
    }

    private boolean shown(int index) {
        return matches.get(index) && (!singleLayer || devices.get(index).y() == layer);
    }

    private int radius() { return (int) Math.clamp(scale * 0.36, 3, 9); }

    void clickMap(double x, double y, int centerX, int centerY) {
        int radius = radius() + 2;
        for (int i : depthOrder.reversed()) {
            if (!shown(i)) continue;
            var d = devices.get(i);
            if (Math.abs(x - mapX(d, centerX)) <= radius && Math.abs(y - mapY(d, centerY)) <= radius) {
                selection = new Position(d);
                return;
            }
        }
    }

    void renderMap(AnalyzerPanel screen, DrawContext c, int x, int y, int width, int height) {
        if (height < 4) return;
        int cx = x + width / 2, cy = y + height / 2;
        int right = x + width, bottom = y + height;
        c.fill(x, y, right, bottom, GuiStyle.STRIPE);
        c.enableScissor(x, y, right, bottom);
        for (int i : depthOrder) {
            if (!shown(i)) continue;
            var d = devices.get(i);
            if (d.parent() >= 0 && shown(d.parent()))
                drawEdge(c, d, devices.get(d.parent()), cx, cy, x, y, right, bottom, false);
            nearbyEdge(c, i, d, new Position(d.x() + 1, d.y(), d.z()), cx, cy, x, y, right, bottom);
            nearbyEdge(c, i, d, new Position(d.x(), d.y(), d.z() + 1), cx, cy, x, y, right, bottom);
        }
        int r = radius();
        for (int i : depthOrder) {
            if (!shown(i)) continue;
            var d = devices.get(i);
            double px = mapX(d, cx), py = mapY(d, cy);
            if (px < x - r || px > right + r || py < y - r || py > bottom + r) continue;
            int sx = (int) px, sy = (int) py;
            boolean selected = new Position(d).equals(selection);
            int color = selected || d.parent() < 0 ? GuiStyle.GREEN :
                    d.type().contains("WIRELESS") ? GuiStyle.WARN : GuiStyle.ACCENT;
            c.fill(sx - r, sy - r, sx + r + 1, sy + r + 1, selected ? GuiStyle.SELECTED : GuiStyle.BACKGROUND);
            c.fill(sx - r, sy + r, sx + r + 1, sy + r + 1, color);
            int size = r * 2;
            screen.deviceIcon(c, d, sx - r, sy - r, size);
        }
        c.disableScissor();
    }

    private void nearbyEdge(DrawContext c, int index, Device from, Position pos,
                            int cx, int cy, int x, int y, int right, int bottom) {
        Integer to = positions.get(pos);
        if (to != null && shown(to) && !linked(index, to))
            drawEdge(c, from, devices.get(to), cx, cy, x, y, right, bottom, true);
    }

    private void drawEdge(DrawContext c, Device from, Device to, int cx, int cy,
                          int left, int top, int right, int bottom, boolean dashed) {
        double sx = mapX(from, cx), sy = mapY(from, cy);
        double dx = mapX(to, cx) - sx, dy = mapY(to, cy) - sy;
        double tx = sx + dx, ty = sy + dy;
        if (Math.max(sx, tx) < left || Math.min(sx, tx) >= right
                || Math.max(sy, ty) < top || Math.min(sy, ty) >= bottom) return;
        boolean horizontal = Math.abs(dx) >= Math.abs(dy);
        double span = horizontal ? dx : dy;
        if (span == 0) return;
        double start = horizontal ? sx : sy;
        double end = start + span;
        int first = Math.max((int)Math.ceil(Math.min(start, end)), horizontal ? left : top);
        int last = Math.min((int)Math.floor(Math.max(start, end)), (horizontal ? right : bottom) - 1);
        for (int i = first; i <= last; i++) {
            if (dashed && Math.floorMod(i, 5) >= 2) continue;
            double fraction = (i - start) / span;
            int px = horizontal ? i : (int)Math.round(sx + dx * fraction);
            int py = horizontal ? (int)Math.round(sy + dy * fraction) : i;
            if (px >= left && px < right && py >= top && py < bottom)
                c.fill(px, py, px + 1, py + 1, dashed ? GuiStyle.WARN : GuiStyle.ACCENT);
        }
    }
}
