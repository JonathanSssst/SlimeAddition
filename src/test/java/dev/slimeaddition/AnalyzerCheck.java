package dev.slimeaddition;

import static dev.slimeaddition.protocol.AnalyzerWire.*;

import java.io.IOException;
import java.util.*;

final class AnalyzerCheck {
    static void run() throws IOException {
        checkRoutes();
        checkTopology();
        long now = System.currentTimeMillis();
        var open = new Open(42, "测试世界", -20, 65, 19);
        var session = new AnalyzerSession(open, 0);
        var header =
                new Header(
                        42,
                        1,
                        now,
                        1,
                        8000,
                        false,
                        0,
                        Map.of("CONTROLLER", 1),
                        "",
                        "记录关闭",
                        MAX_ROWS);
        check(
                roundTrip(open).equals(open)
                        && roundTrip(new Hello(VERSION, READ)).equals(new Hello(VERSION, READ)),
                "negotiation");
        session.accept(roundTrip(header), 1);
        int bytes = 0;
        for (int i = 0; i < MAX_ROWS; i += PAGE_SIZE) {
            List<Row> rows = new ArrayList<>();
            for (int j = 0; j < PAGE_SIZE; j++)
                rows.add(
                        new Row(
                                "custom:row_" + (i + j),
                                "物品 " + (i + j),
                                "minecraft:stone",
                                3_456_789_012L,
                                100,
                                40));
            var page = new Page(42, 1, i, rows);
            bytes += encode(page).length;
            session.accept(roundTrip(page), 2);
            check(session.stock() == null, "partial inventory must not be spendable");
        }
        session.accept(roundTrip(new End(42, 1)), 3);
        check(
                session.stock().size() == MAX_ROWS
                        && session.stock().get("custom:row_4095") == 3456789012L,
                "all rows, 64-bit");
        System.out.println("Analyzer sample " + MAX_ROWS + " rows, " + bytes + " page bytes");
        session.accept(new Close(41, "wrong network"), 4);
        session.accept(new Header(41, 200, now, 2, 100, false, 0, Map.of("GRID", 2), "", "", 0), 5);
        session.accept(header, 6);
        check(
                session.stock() != null && session.header().sequence() == 1,
                "previous session and replay");
        var row = new Row("minecraft:nether_star", "下界之星", "minecraft:nether_star", 3, 0, 0);
        session.accept(head(2, 2, ""), 7);
        session.accept(new Page(42, 2, 1, List.of(row)), 7);
        session.accept(new End(42, 2), 8);
        check(session.stock() == null && !session.issue().isEmpty(), "out of order");
        session.accept(head(3, 2, ""), 9);
        session.accept(new Page(42, 3, 0, List.of(row)), 9);
        session.accept(new End(42, 3), 10);
        check(session.stock() == null, "missing page");
        session.accept(head(4, 2, ""), 10);
        session.accept(new Page(42, 4, 0, List.of(row, row)), 11);
        session.accept(new End(42, 4), 11);
        check(session.stock() == null, "duplicate item");
        session.accept(head(5, 0, "区块未加载"), 12);
        session.accept(new End(42, 5), 12);
        check(session.stock() == null && session.issue().equals("区块未加载"), "unknown is not zero");
        session.accept(head(6, 0, ""), 13);
        session.accept(new End(42, 6), 13);
        check(session.stock() != null && session.stock().isEmpty(), "known empty");
        session.accept(head(7, 1, ""), 14);
        session.accept(roundTrip(new Page(42, 7, 0, List.of(row))), 14);
        session.accept(new End(42, 7), 15);
        check(session.stale(6_000_000_020L) && !session.stale(500L), "timeout");
        var profile =
                ProfileStore.Profile.empty()
                        .withStock(
                                "Networks",
                                new ProfileStore.Stock(now, Map.of(row.id(), 3L, "old", 90L)),
                                Map.of())
                        .withStock(
                                "drawer",
                                new ProfileStore.Stock(
                                        now,
                                        Map.of(row.id(), 3L),
                                        "",
                                        ProfileStore.SourceType.DRAWER,
                                        false,
                                        true,
                                        Map.of()),
                                Map.of())
                        .withStock(
                                "manual",
                                new ProfileStore.Stock(now, Map.of("other", 2L)),
                                Map.of());
        var ledger = InventoryLedger.build(profile, Map.of("other", 1L), now, session.stock());
        check(
                ledger.total("other") == 3 && ledger.total("old") == 0,
                "independent warehouse and bag");
        var order = new Planner.Order("slimefun:ntw_grid", 4, false, 0);
        var step =
                Planner.calculate(order, RecipeCatalog.bundled().recipes(), ledger.totals())
                        .steps()
                        .stream()
                        .filter(s -> s.item().equals(row.id()))
                        .findFirst()
                        .orElseThrow();
        check(step.demand() == 4 && step.available() == 3 && step.missing() == 1, "A4");
        session.accept(roundTrip(new Close(42, "无权访问")), 16);
        session.accept(head(8, 0, ""), 17);
        check(
                session.ended()
                        && session.stock() == null
                        && session.header() == null
                        && InventoryLedger.build(profile, Map.of(), now).total("old") == 90,
                "revocation and restoration");
        for (byte[] bad :
                List.of(
                        new byte[0],
                        new byte[MAX_BYTES + 1],
                        new byte[9],
                        Arrays.copyOf(encode(header), 12),
                        Arrays.copyOf(encode(open), encode(open).length + 1))) {
            try {
                decode(bad);
                throw new AssertionError("invalid input accepted");
            } catch (IOException expected) {
            }
        }
        System.out.println("Analyzer transport, expiry, A2/A4 and source isolation passed");
    }

    private static void checkRoutes() throws IOException {
        var open = new Open(42, "测试世界", 0, 65, 0);
        var s = new AnalyzerSession(open, 0, true);
        var feed = new Route(Role.FEED, 1, 65, 0, "电炉 (2, 65, 0)", "minecraft:cobblestone");
        var back = new Route(Role.RETURN, 3, 65, 0, feed.device(), "输出槽");
        var first = new Routes(42, 1, 0, 2, List.of(feed));
        s.accept(head(1, 0, ""), 1);
        s.accept(roundTrip(first), 1);
        s.accept(roundTrip(new Routes(41, 1, 1, 2, List.of(feed))), 1);
        s.accept(roundTrip(new Routes(42, 1, 1, 2, List.of(back))), 1);
        check(s.routes().isEmpty(), "routes must wait for End");
        s.accept(new End(42, 1), 2);
        check(
                s.routes().equals(List.of(feed, back)) && s.stock().isEmpty(),
                "templates aren't stock");
        s.accept(head(2, 0, ""), 3);
        s.accept(first, 3);
        s.accept(new Routes(42, 2, 1, 2, List.of(back)), 3);
        s.accept(new End(42, 2), 4);
        check(
                s.routes().isEmpty() && s.routeIssue().contains("分页") && s.stock() != null,
                "route gap must clear old paths independently");
        s.accept(head(3, 0, ""), 5);
        s.accept(roundTrip(new Routes(42, 3, 0, 0, List.of())), 5);
        s.accept(new End(42, 3), 6);
        check(s.routeIssue().contains("未识别"), "explicit empty routes");
        s.accept(head(4, 0, ""), 7);
        s.accept(new Routes(42, 4, 0, 1, List.of(feed)), 7);
        s.accept(new End(42, 4), 7);
        s.end("撤权");
        check(s.routes().isEmpty() && s.routeIssue().equals("撤权"), "clear routes on revocation");
        var legacy = new AnalyzerSession(open, 0);
        legacy.accept(head(1, 0, ""), 1);
        legacy.accept(new End(42, 1), 2);
        check(legacy.routeIssue().contains("桥接") && legacy.stock() != null, "legacy compatibility");
        byte[] corrupt = encode(first);
        corrupt[26] = (byte) 255;
        try {
            decode(corrupt);
            throw new AssertionError("invalid role accepted");
        } catch (IOException expected) {
        }
        System.out.println("Analyzer routes: paging, isolation, legacy and revocation passed");
    }

    private static void checkTopology() throws IOException {
        var session = new AnalyzerSession(new Open(42, "测试世界", 0, 65, 0), 0, false, true);
        var root = new Device(0, 65, 0, -1, "CONTROLLER", "NTW_CONTROLLER", "控制器");
        var branch = new Device(1, 65, 0, 0, "BRIDGE", "NTW_BRIDGE", "网桥");
        for (int seq = 1; seq <= 5; seq++) {
            session.accept(
                    new Header(
                            42,
                            seq,
                            200,
                            2,
                            8000,
                            false,
                            0,
                            Map.of("CONTROLLER", 1, "BRIDGE", 1),
                            "",
                            "记录关闭",
                            0),
                    seq);
            long revision = seq <= 2 ? 1 : 2;
            session.accept(roundTrip(new Topology(42, seq, revision, 2, "")), seq);
            if (seq == 1 || seq == 4) {
                session.accept(roundTrip(new Devices(42, seq, 0, List.of(root, branch))), seq);
            } else if (seq == 3) {
                session.accept(roundTrip(new Devices(42, seq, 0, List.of(root))), seq);
                session.accept(roundTrip(new Devices(41, seq, 1, List.of(branch))), seq);
            } else if (seq == 5) {
                var duplicate = new Device(0, 65, 0, 0, "BRIDGE", "NTW_BRIDGE", "网桥");
                session.accept(roundTrip(new Devices(42, seq, 0, List.of(root, duplicate))), seq);
            }
            session.accept(new End(42, seq), seq);
            if (seq == 3 || seq == 5) {
                check(
                        session.devices().isEmpty() && !session.topologyIssue().isEmpty(),
                        "discard incomplete or duplicate topology");
            } else {
                check(
                        session.devices().equals(List.of(root, branch))
                                && session.topologyIssue().isEmpty(),
                        "publish or reuse complete topology");
            }
            check(session.stock() != null, "topology errors must not invalidate inventory");
        }
        session.accept(new Close(42, "撤权"), 6);
        check(
                session.devices().isEmpty() && session.topologyIssue().equals("撤权"),
                "topology revocation");
        System.out.println(
                "Analyzer topology: revision reuse, paging, isolation and revocation passed");
    }

    static Header head(long seq, int count, String issue) {
        return new Header(
                42, seq, 200, 1, 8000, false, 0, Map.of("CONTROLLER", 1), issue, "记录关闭", count);
    }

    static Message roundTrip(Message message) throws IOException {
        var result = decode(encode(message));
        check(result.equals(message), "wire round trip");
        return result;
    }

    static void check(boolean test, String label) {
        if (!test) throw new AssertionError(label);
    }
}
