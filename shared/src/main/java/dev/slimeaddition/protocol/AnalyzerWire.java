package dev.slimeaddition.protocol;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** One play channel. Only Hello, Alive and Close are valid from a client. */
public final class AnalyzerWire {
    private AnalyzerWire() {}

    public static final String CHANNEL = "slimeaddition2:analyzer";
    public static final int VERSION = 1, READ = 1, LINES = 2, TOPOLOGY = 4;
    public static final int MAX_BYTES = 24 * 1024, MAX_ROWS = 4096, PAGE_SIZE = 32;

    public sealed interface Message
            permits Hello, Open, Alive, Close, Header, Page, Routes, Topology, Devices, End {}

    public record Hello(int version, int capabilities) implements Message {}

    public record Open(long session, String world, int x, int y, int z) implements Message {}

    public record Alive(long session) implements Message {}

    public record Close(long session, String reason) implements Message {}

    /** A non-empty stockIssue blocks the whole source. No partial count can pay for an order. */
    public record Header(
            long session,
            long sequence,
            long sampledAt,
            int nodes,
            int limit,
            boolean overloaded,
            long joules,
            Map<String, Integer> types,
            String stockIssue,
            String flowStatus,
            int rows)
            implements Message {
        public Header {
            types = Map.copyOf(types);
        }
    }

    public record Row(String id, String name, String base, long count, long in, long out) {}

    public record Page(long session, long sequence, int offset, List<Row> rows) implements Message {
        public Page {
            rows = List.copyOf(rows);
        }
    }

    /** Configured direction only. Coordinates always belong to the authorized network port. */
    public enum Role {
        FEED,
        RETURN,
        IMPORT,
        EXPORT,
        ISSUE
    }

    public record Route(Role role, int x, int y, int z, String device, String detail) {}

    /** Optional capability. Never included in the spendable inventory. */
    public record Routes(long session, long sequence, int offset, int total, List<Route> entries)
            implements Message {
        public Routes {
            entries = List.copyOf(entries);
        }
    }

    public record End(long session, long sequence) implements Message {}

    public record Topology(long session, long sequence, long revision, int total, String issue)
            implements Message {}

    // Parent is an index in the same snapshot. Only the controller has parent -1.
    public record Device(int x, int y, int z, int parent, String type, String id, String name) {}

    public record Devices(long session, long sequence, int offset, List<Device> entries)
            implements Message {
        public Devices {
            entries = List.copyOf(entries);
        }
    }

    private static void string(DataOutputStream out, String s) throws IOException {
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > 220) throw new IOException("字段过长");
        out.writeByte(bytes.length);
        out.write(bytes);
    }

    private static String string(DataInputStream in) throws IOException {
        int size = in.readUnsignedByte();
        if (size > 220) throw new IOException("字段过长");
        byte[] bytes = new byte[size];
        in.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    public static byte[] encode(Message message) throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(bytes);
        switch (message) {
            case Hello h -> {
                out.writeByte(1);
                out.writeInt(h.version);
                out.writeInt(h.capabilities);
            }
            case Open o -> {
                out.writeByte(2);
                out.writeLong(o.session);
                string(out, o.world);
                out.writeInt(o.x);
                out.writeInt(o.y);
                out.writeInt(o.z);
            }
            case Alive a -> {
                out.writeByte(3);
                out.writeLong(a.session);
            }
            case Close c -> {
                out.writeByte(4);
                out.writeLong(c.session);
                string(out, c.reason);
            }
            case Header h -> {
                out.writeByte(5);
                out.writeLong(h.session);
                out.writeLong(h.sequence);
                out.writeLong(h.sampledAt);
                out.writeInt(h.nodes);
                out.writeInt(h.limit);
                out.writeBoolean(h.overloaded);
                out.writeLong(h.joules);
                if (h.types.size() > 96 || h.rows < 0 || h.rows > MAX_ROWS)
                    throw new IOException("快照超出上限");
                out.writeByte(h.types.size());
                for (var e : h.types.entrySet()) {
                    string(out, e.getKey());
                    out.writeInt(e.getValue());
                }
                string(out, h.stockIssue);
                string(out, h.flowStatus);
                out.writeInt(h.rows);
            }
            case Page p -> {
                if (p.rows.isEmpty() || p.rows.size() > PAGE_SIZE) throw new IOException("分页长度错误");
                out.writeByte(6);
                out.writeLong(p.session);
                out.writeLong(p.sequence);
                out.writeInt(p.offset);
                out.writeByte(p.rows.size());
                for (var r : p.rows) {
                    string(out, r.id);
                    string(out, r.name);
                    string(out, r.base);
                    out.writeLong(r.count);
                    out.writeLong(r.in);
                    out.writeLong(r.out);
                }
            }
            case End e -> {
                out.writeByte(7);
                out.writeLong(e.session);
                out.writeLong(e.sequence);
            }
            case Routes r -> {
                checkRoutes(r.offset, r.total, r.entries.size());
                out.writeByte(8);
                out.writeLong(r.session);
                out.writeLong(r.sequence);
                out.writeInt(r.offset);
                out.writeInt(r.total);
                out.writeByte(r.entries.size());
                for (var route : r.entries) {
                    out.writeByte(route.role.ordinal());
                    out.writeInt(route.x);
                    out.writeInt(route.y);
                    out.writeInt(route.z);
                    string(out, route.device);
                    string(out, route.detail);
                }
            }
            case Topology t -> {
                checkTopology(t.revision, t.total);
                out.writeByte(9);
                out.writeLong(t.session);
                out.writeLong(t.sequence);
                out.writeLong(t.revision);
                out.writeInt(t.total);
                string(out, t.issue);
            }
            case Devices p -> {
                checkDevices(p.offset, p.entries.size());
                out.writeByte(10);
                out.writeLong(p.session);
                out.writeLong(p.sequence);
                out.writeInt(p.offset);
                out.writeByte(p.entries.size());
                for (var d : p.entries) {
                    out.writeInt(d.x);
                    out.writeInt(d.y);
                    out.writeInt(d.z);
                    out.writeInt(d.parent);
                    string(out, d.type);
                    string(out, d.id);
                    string(out, d.name);
                }
            }
        }
        if (bytes.size() > MAX_BYTES) throw new IOException("消息过大");
        return bytes.toByteArray();
    }

    private static void checkRoutes(int offset, int total, int size) throws IOException {
        if (total < 0
                || total > MAX_ROWS
                || offset < 0
                || size > PAGE_SIZE
                || offset > total - size
                || (size == 0 && total != 0)) throw new IOException("产线分页无效");
    }

    private static void checkTopology(long revision, int total) throws IOException {
        if (revision < 1 || total < 0 || total > MAX_ROWS) throw new IOException("拓扑概览无效");
    }

    private static void checkDevices(int offset, int count) throws IOException {
        if (count < 1 || count > PAGE_SIZE || offset < 0 || offset > MAX_ROWS - count)
            throw new IOException("设备分页无效");
    }

    public static Message decode(byte[] bytes) throws IOException {
        if (bytes.length > MAX_BYTES) throw new IOException("消息过大");
        var in = new DataInputStream(new ByteArrayInputStream(bytes));
        int tag = in.readUnsignedByte();
        long id = tag == 1 ? 0 : in.readLong();
        Message result =
                switch (tag) {
                    case 1 -> new Hello(in.readInt(), in.readInt());
                    case 2 -> new Open(id, string(in), in.readInt(), in.readInt(), in.readInt());
                    case 3 -> new Alive(id);
                    case 4 -> new Close(id, string(in));
                    case 5 -> {
                        long seq = in.readLong(), stamp = in.readLong();
                        int nodes = in.readInt(), limit = in.readInt();
                        boolean over = in.readBoolean();
                        long power = in.readLong();
                        var types = new TreeMap<String, Integer>();
                        int size = in.readUnsignedByte();
                        if (size > 96 || nodes < 1 || limit < 1 || power < 0 || stamp <= 0)
                            throw new IOException("概览无效");
                        long sum = 0;
                        for (int i = 0; i < size; i++) {
                            String type = string(in);
                            int count = in.readInt();
                            if (count <= 0 || types.put(type, count) != null)
                                throw new IOException("节点分类无效");
                            sum += count;
                        }
                        String issue = string(in), flow = string(in);
                        int rows = in.readInt();
                        if (sum != nodes || rows < 0 || rows > MAX_ROWS)
                            throw new IOException("快照长度错误");
                        yield new Header(
                                id, seq, stamp, nodes, limit, over, power, types, issue, flow,
                                rows);
                    }
                    case 6 -> {
                        long seq = in.readLong();
                        int offset = in.readInt(), size = in.readUnsignedByte();
                        if (size == 0 || size > PAGE_SIZE || offset < 0 || offset > MAX_ROWS - size)
                            throw new IOException("库存分页无效");
                        var rows = new ArrayList<Row>();
                        for (int i = 0; i < size; i++) {
                            String key = string(in), name = string(in), base = string(in);
                            long count = in.readLong(),
                                    added = in.readLong(),
                                    taken = in.readLong();
                            if (!key.matches("(minecraft|slimefun|custom):[a-z0-9_./-]+")
                                    || !base.matches("minecraft:[a-z0-9_./-]+")
                                    || count < 0
                                    || added < 0
                                    || taken < 0) throw new IOException("物品无效");
                            rows.add(new Row(key, name, base, count, added, taken));
                        }
                        yield new Page(id, seq, offset, rows);
                    }
                    case 7 -> new End(id, in.readLong());
                    case 8 -> {
                        long seq = in.readLong();
                        int offset = in.readInt(),
                                total = in.readInt(),
                                size = in.readUnsignedByte();
                        checkRoutes(offset, total, size);
                        var routes = new ArrayList<Route>();
                        for (int i = 0; i < size; i++) {
                            int role = in.readUnsignedByte();
                            if (role >= Role.values().length) throw new IOException("产线方向无效");
                            routes.add(
                                    new Route(
                                            Role.values()[role],
                                            in.readInt(),
                                            in.readInt(),
                                            in.readInt(),
                                            string(in),
                                            string(in)));
                        }
                        yield new Routes(id, seq, offset, total, routes);
                    }
                    case 9 -> {
                        long seq = in.readLong(), revision = in.readLong();
                        int total = in.readInt();
                        checkTopology(revision, total);
                        yield new Topology(id, seq, revision, total, string(in));
                    }
                    case 10 -> {
                        long seq = in.readLong();
                        int offset = in.readInt(), count = in.readUnsignedByte();
                        checkDevices(offset, count);
                        var devices = new ArrayList<Device>(count);
                        for (int i = 0; i < count; i++) {
                            int x = in.readInt(),
                                    y = in.readInt(),
                                    z = in.readInt(),
                                    parent = in.readInt();
                            String type = string(in), item = string(in), name = string(in);
                            if (parent < -1
                                    || parent >= offset + i
                                    || type.isBlank()
                                    || item.isBlank()) throw new IOException("设备或支路无效");
                            devices.add(new Device(x, y, z, parent, type, item, name));
                        }
                        yield new Devices(id, seq, offset, devices);
                    }
                    default -> throw new IOException("未知消息");
                };
        if (in.available() != 0) throw new IOException("消息有多余字段");
        return result;
    }
}
