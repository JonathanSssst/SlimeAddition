package dev.slimeaddition;

import static dev.slimeaddition.protocol.AnalyzerWire.*;

import java.util.*;

/** Client-thread state. Only End publishes a complete set of rows. */
final class AnalyzerSession {
    final Open open;
    private Header header;
    private Header receiving;
    private final Map<String, Row> pending = new LinkedHashMap<>();
    private final boolean lines;
    private final boolean topology;
    private Topology receivingTopology;
    private final List<Device> pendingDevices = new ArrayList<>();
    private boolean badDevices;
    private long topologyRevision;
    private List<Device> devices = List.of();
    private String topologyIssue;
    private final List<Route> pendingRoutes = new ArrayList<>();
    private List<Route> routes = List.of();
    private int expectedRoutes;
    private String routeIssue = "正在读取产线";
    private List<Row> rows = List.of();
    private Map<String, Long> stock;
    private String issue = "正在读取网络";
    private long received;
    private boolean collecting, ended;

    AnalyzerSession(Open open, long now) {
        this(open, now, false);
    }

    AnalyzerSession(Open open, long now, boolean lines) {
        this(open, now, lines, false);
    }

    AnalyzerSession(Open open, long now, boolean lines, boolean topology) {
        this.open = open;
        this.lines = lines;
        this.topology = topology;
        topologyIssue = topology ? "正在读取设备" : "当前桥接未提供设备和拓扑数据";
        received = now;
    }

    List<Device> devices() {
        return devices;
    }

    String topologyIssue() {
        return topologyIssue;
    }

    List<Route> routes() {
        return routes;
    }

    String routeIssue() {
        return routeIssue;
    }

    Header header() {
        return header != null ? header : receiving;
    }

    String issue() {
        return issue;
    }

    List<Row> rows() {
        return rows;
    }

    Map<String, Long> stock() {
        return stock;
    }

    boolean ended() {
        return ended;
    }

    long seconds(long now) {
        return Math.max(0, (now - received) / 1_000_000_000L);
    }

    boolean stale(long now) {
        return now - received > 6_000_000_000L;
    }

    void end(String reason) {
        ended = true;
        header = null;
        receiving = null;
        clear(reason);
    }

    private void clear(String reason) {
        clearRows(reason);
        devices = List.of();
        topologyRevision = 0;
        topologyIssue = reason;
        receivingTopology = null;
        pendingDevices.clear();
    }

    private void clearRows(String reason) {
        issue = reason;
        collecting = false;
        stock = null;
        rows = List.of();
        routes = List.of();
        routeIssue = reason;
        pendingRoutes.clear();
        pending.clear();
    }

    private boolean matches(long session, long sequence) {
        return collecting && session == open.session() && sequence == receiving.sequence();
    }

    void accept(Message message, long now) {
        if (ended) return;
        switch (message) {
            case Header h
                    when h.session() == open.session()
                            && h.sequence() > 0
                            && (receiving == null || h.sequence() > receiving.sequence()) -> {
                // Retain the previous complete sample through an in-flight refresh, never past its
                // TTL.
                if (header == null || !h.stockIssue().isEmpty()) {
                    header = null;
                    clearRows(h.stockIssue().isEmpty() ? "正在接收库存" : h.stockIssue());
                }
                pending.clear();
                pendingRoutes.clear();
                expectedRoutes = -1;
                receivingTopology = null;
                pendingDevices.clear();
                badDevices = false;
                receiving = h;
                collecting = true;
            }
            case Routes page when lines && matches(page.session(), page.sequence()) -> {
                if (expectedRoutes == -1) expectedRoutes = page.total();
                else if (expectedRoutes == 0) expectedRoutes = -2;
                if (page.total() != expectedRoutes || page.offset() != pendingRoutes.size()) {
                    expectedRoutes = -2;
                    pendingRoutes.clear();
                } else pendingRoutes.addAll(page.entries());
            }
            case Topology t when topology && matches(t.session(), t.sequence()) -> {
                if (receivingTopology != null) badDevices = true;
                receivingTopology = t;
            }
            case Devices page when topology && matches(page.session(), page.sequence()) -> {
                if (receivingTopology == null
                        || page.offset() != pendingDevices.size()
                        || page.entries().size()
                                > receivingTopology.total() - pendingDevices.size()) {
                    badDevices = true;
                } else pendingDevices.addAll(page.entries());
            }
            case Page page when matches(page.session(), page.sequence()) -> {
                if (page.offset() != pending.size()
                        || pending.size() + page.rows().size() > receiving.rows()) {
                    clear("库存分页不完整，等待下一轮");
                    return;
                }
                for (var row : page.rows()) {
                    if (pending.put(row.id(), row) != null) {
                        clear("库存条目重复，等待下一轮");
                        return;
                    }
                }
            }
            case End end when matches(end.session(), end.sequence()) -> {
                if (pending.size() != receiving.rows()) {
                    clear("库存缺页，等待下一轮");
                    return;
                }
                collecting = false;
                header = receiving;
                received = now;
                issue = header.stockIssue();
                publishTopology();
                routes = List.of();
                if (!issue.isEmpty()) routeIssue = issue;
                else if (!lines) routeIssue = "当前桥接不支持产线流向，请更新服务端桥接";
                else if (expectedRoutes != pendingRoutes.size()) routeIssue = "产线分页不完整，等待下一轮";
                else {
                    routes = List.copyOf(pendingRoutes);
                    routeIssue = routes.isEmpty() ? "本轮未识别到支持的产线接口" : "";
                }
                pendingRoutes.clear();
                if (issue.isEmpty()) {
                    var counts = new HashMap<String, Long>();
                    pending.forEach(
                            (id, r) -> {
                                if (r.count() > 0) counts.put(id, r.count());
                            });
                    stock = Map.copyOf(counts);
                    rows = List.copyOf(pending.values());
                }
                pending.clear();
            }
            case Close close when close.session() == open.session() -> end(close.reason());
            default -> {}
        }
    }

    private void publishTopology() {
        if (!topology) {
            topologyIssue = "当前桥接未提供设备和拓扑数据";
            return;
        }
        var t = receivingTopology;
        if (!badDevices && t != null && (t.total() == 0 || t.total() == header.nodes())) {
            if (pendingDevices.isEmpty()
                    && topologyRevision == t.revision()
                    && devices.size() == t.total()) {
                topologyIssue = t.issue();
                return;
            }
            if (pendingDevices.size() == t.total() && validDevices()) {
                devices = List.copyOf(pendingDevices);
                topologyRevision = t.revision();
                topologyIssue = t.issue();
                return;
            }
        }
        devices = List.of();
        topologyRevision = 0;
        topologyIssue = "设备快照不完整，等待重新同步";
    }

    private record Position(int x, int y, int z) {}

    private boolean validDevices() {
        var positions = new HashSet<Position>();
        for (int i = 0; i < pendingDevices.size(); i++) {
            var d = pendingDevices.get(i);
            if (!positions.add(new Position(d.x(), d.y(), d.z()))) return false;
            if (i == 0) {
                if (d.parent() != -1
                        || !d.type().equals("CONTROLLER")
                        || d.x() != open.x()
                        || d.y() != open.y()
                        || d.z() != open.z()) return false;
            } else if (d.parent() < 0 || d.parent() >= i) return false;
        }
        return true;
    }
}
