package dev.slimeaddition;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.nio.charset.StandardCharsets;

public final class PlannerCheck {
    private static final Map<String, Planner.Recipe> RECIPES = Map.of(
            "machine", new Planner.Recipe(1, Map.of("A", 2L, "B", 1L), "workbench"),
            "A", new Planner.Recipe(3, Map.of("X", 2L), "assembler"),
            "B", new Planner.Recipe(2, Map.of("X", 3L), "press"));

    public static void main(String[] args) throws IOException {
        verifyRecipeLayouts();
        verify(MaterialTree.byStacksOf64(0).equals("0 × 64 + 0"), "empty shortage");
        verify(MaterialTree.byStacksOf64(64).equals("1 × 64 + 0"), "complete stack");
        verify(MaterialTree.byStacksOf64(150).equals("2 × 64 + 22"), "stack and remainder");
        AnalyzerCheck.run();
        checkUpgradeFixture();
        var grid = NetworkStock.Kind.GRID;
        var drawer = NetworkStock.Kind.DRAWER;
        verify(NetworkStock.kind("§6网格") == grid && NetworkStock.kind("网络抽屉 XI") == drawer
                && NetworkStock.kind("抽屉管理器") == NetworkStock.Kind.MANAGER, "menu titles");
        verify(NetworkStock.read(grid, java.util.List.of("数量: 9", "", "§b数量: §73,456,789,012"))
                .orElseThrow().value() == 3456789012L, "64-bit count, ignore original lore");
        verify(NetworkStock.read(drawer, java.util.List.of("存储数量： 9,876 / 32,768")).orElseThrow().value() == 9876,
                "drawer quantity, not capacity");
        verify(NetworkStock.read(drawer, java.util.List.of("存储数量: 10 / 9")).isEmpty(), "bad capacity");
        for (String invalid : java.util.List.of("数量: 1.2K", "数量: 1,23", "当前数量: 1", "数量: -1",
                "数量: 9223372036854775808", "下一页"))
            verify(NetworkStock.read(grid, java.util.List.of(invalid)).isEmpty(), invalid);
        verify(NetworkStock.read(grid, java.util.List.of("数量: 0")).orElseThrow().value() == 0, "zero stock");
        verify(!NetworkStock.displaySlot(grid, "网格", 8) && !NetworkStock.displaySlot(grid, "网格(带合成)", 15)
                && NetworkStock.displaySlot(grid, "网格", 52), "exclude controls and crafting");
        var simulations = RecipeCatalog.simulations(RecipeCatalog.bundled());
        System.out.println("Simulation outputs " + simulations.size() + " " + simulations.get("minecraft:nether_star"));
        verify(simulations.size() == 42 && simulations.get("minecraft:nether_star").equals("凋灵")
                && simulations.get("minecraft:bone").contains("凋灵骷髅")
                && RecipeCatalog.simulations(RecipeCatalog.Import.EMPTY).isEmpty(), "simulation chips");
        Map<String, Long> stock = Map.of("machine", 1L, "A", 1L, "X", 5L);
        var fill = Planner.calculate(new Planner.Order("machine", 5, false, 0), RECIPES, stock);
        verify(fill.remaining() == 4 && step(fill, "A").surplus() == 2, "target and batch surplus");
        verify(step(fill, "X").demand() == 12 && step(fill, "X").missing() == 7, "shared input counted once");
        verify(fill.steps().getFirst().item().equals("X") && fill.steps().getLast().item().equals("machine"), "dependency order");
        var more = Planner.calculate(new Planner.Order("machine", 5, true, 0), RECIPES, stock);
        verify(more.remaining() == 5 && step(more, "X").missing() == 10, "make-more ignores existing output");
        var partial = Planner.calculate(new Planner.Order("machine", 5, true, 2), RECIPES, stock);
        verify(partial.remaining() == 3, "recorded production reduces the remaining order");
        var cycle = Planner.calculate(new Planner.Order("A", 3, false, 0),
                Map.of("A", new Planner.Recipe(1, Map.of("B", 1L), ""),
                        "B", new Planner.Recipe(1, Map.of("A", 1L), "")), Map.of());
        verify(step(cycle, "A").cycle() && step(cycle, "A").missing() == 3, "cycle is surfaced");
        var diamond = Planner.calculate(new Planner.Order("machine", 4, false, 0), RECIPES,
                Map.of("A", 8L, "B", 4L));
        verify(diamond.steps().stream().noneMatch(step -> step.item().equals("X")), "in-stock components skip inputs");
        try {
            Planner.calculate(new Planner.Order("machine", Long.MAX_VALUE, true, 0), RECIPES, Map.of());
            throw new AssertionError("overflow should be reported");
        } catch (ArithmeticException expected) {
            // Quantities must never wrap into negative inventory.
        }
        var tree = new MaterialTree(fill);
        var full = tree.rows(MaterialTree.View.TREE, java.util.Set.of());
        verify(full.size() == 5 && full.getFirst().step().item().equals("machine"), "tree root");
        verify(full.get(2).edge() == 6 && full.get(2).step().demand() == 12 && full.get(2).shared()
                && full.get(4).reference(), "shared row keeps edge and total separate");
        var folded = tree.rows(MaterialTree.View.TREE, java.util.Set.of("A"));
        verify(folded.size() == 4 && !folded.getLast().reference() && folded.getLast().step().missing() == 7,
                "folding moves primary row without affecting quantities");
        verify(tree.rows(MaterialTree.View.SHORTAGES, java.util.Set.of()).size() == 1, "one shortage");
        verify(new MaterialTree(cycle).rows(MaterialTree.View.TREE, java.util.Set.of()).size() == 1, "cycle leaf");
        checkStore();
        checkCatalog();
        checkMfha();
        System.out.println("SlimeAddition 2 planner and persistence checks passed");
    }

    private static void checkMfha() throws IOException {
        var book = RecipeCatalog.bundled();
        var recipes = book.recipes();
        System.out.println("MFHA fixed recipes = " + recipes.size() + ", hints = " + book.hints().size());
        var raw = Path.of("run/recipe-server/plugins/SlimeAdditionBridge/recipes.json");
        if (Files.isRegularFile(raw)) {
            var original = RecipeCatalog.read(raw);
            System.out.println("Local JSON fixed recipes = " + original.recipes().size());
            if (original.source().equals(book.source())) verify(original.equals(book), "full export and bundle agree");
        }
        verify(RecipeCatalog.search("铜线", recipes, book.labels()).getFirst().equals("slimefun:copper_wire"), "Chinese lookup");
        verify(RecipeCatalog.search("hongshi", recipes, book.labels()).stream()
                .anyMatch(id -> book.labels().get(id).contains("红石")), "pinyin lookup");
        verify(RecipeCatalog.search("hong sh i", recipes, book.labels()).stream()
                .anyMatch(id -> book.labels().get(id).contains("红石")), "spaced pinyin lookup");
        verify(RecipeCatalog.search("NTW_GRID", recipes, book.labels()).getFirst().equals("slimefun:ntw_grid"), "ID lookup");
        verify(book.labels().get("slimefun:ntw_grid").equals("网格"), "hex name cleanup");
        verify(recipes.containsKey("slimefun:basic_netherrack"), "whitespace in Slimefun key");
        verify(!recipes.containsKey("slimefun:basic_circuit_board") && !recipes.containsKey("slimefun:copper_dust")
                && !recipes.containsKey("slimefun:aluminum_singularity"), "exclude drop, chance and display-only amounts");
        var wire = recipes.get("slimefun:copper_wire");
        verify(wire.yield() == 8 && wire.ingredients().equals(Map.of("slimefun:copper_ingot", 3L))
                && wire.station().equals("增强型工作台"), "copper wire slots and batch");
        var motor = recipes.get("slimefun:electric_motor");
        verify(motor.ingredients().equals(Map.of("slimefun:copper_wire", 6L, "slimefun:electro_magnet", 1L)), "motor");
        verify(recipes.get("slimefun:ntw_grid").ingredients().equals(Map.of("slimefun:ntw_bridge", 4L,
                "slimefun:ntw_optic_cable", 4L, "minecraft:nether_star", 1L)), "Networks grid");
        verify(recipes.get("slimefun:electric_dust_washer").ingredients().equals(Map.of("minecraft:water_bucket", 1L,
                "slimefun:electro_magnet", 2L, "slimefun:electric_gold_pan", 1L, "slimefun:copper_ingot", 3L)), "washer");
        verify(recipes.get("slimefun:infinity_forge").station().equals("增强型工作台"), "Infinity forge");
        var plan = Planner.calculate(new Planner.Order("slimefun:electric_motor", 3, false, 0), recipes,
                Map.of("slimefun:electro_magnet", 3L, "slimefun:copper_ingot", 2L));
        verify(step(plan, "slimefun:copper_wire").surplus() == 6 && step(plan, "slimefun:copper_dust").missing() == 7,
                "18 wires need 3 batches and 9 ingots, 2 stocked");
        var profile = ProfileStore.Profile.empty().withCatalog(true)
                .withRecipe("slimefun:copper_wire", motor, Map.of());
        verify(book.withManual(profile.recipes()).get("slimefun:copper_wire").equals(motor)
                && profile.recipes().size() == 1 && book.recipes().get("slimefun:copper_wire").equals(wire),
                "manual override is separate from imported data");
        long cycles = 0;
        for (var key : recipes.keySet()) {
            var result = Planner.calculate(new Planner.Order(key, 1, false, 0), recipes, Map.of());
            if (result.steps().stream().anyMatch(Planner.Step::cycle)) cycles++;
            var rows = new MaterialTree(result).rows(MaterialTree.View.TREE, java.util.Set.of());
            verify(rows.stream().filter(r -> !r.reference()).count() == result.steps().size(), "one total per material");
            verify(rows.size() == 1 + result.steps().stream().mapToInt(step -> step.inputs().size()).sum(), "all edges shown");
            verify(rows.stream().allMatch(r -> !MaterialTree.method(r.step(), book.hints()).isBlank()), "acquisition label");
        }
        System.out.println("All catalog targets planned. Targets reaching a cycle = " + cycles);
    }

    private static void checkCatalog() throws IOException {
        Path file = Files.createTempFile(Path.of("build"), "catalog-", ".json");
        try {
            Files.writeString(file, "{\"schema\":1,\"generatedAt\":\"test\",\"recipes\":["
                    + "{\"output\":\"slimefun:test_machine\",\"outputName\":\"测试机\",\"outputAmount\":2,"
                    + "\"workstation\":\"slimefun:enhanced_crafting_table\",\"ingredients\":["
                    + "{\"item\":\"minecraft:iron_ingot\",\"name\":\"铁锭\",\"amount\":4}]}]}", StandardCharsets.UTF_8);
            RecipeCatalog.Import catalog = RecipeCatalog.read(file);
            verify(catalog.recipes().get("slimefun:test_machine").yield() == 2, "catalog output amount");
            verify(catalog.recipes().get("slimefun:test_machine").ingredients().get("minecraft:iron_ingot") == 4,
                    "catalog ingredient amount");
            verify(catalog.labels().get("slimefun:test_machine").equals("测试机"), "catalog labels");
            String valid = Files.readString(file);
            for (String broken : new String[] {valid.replace("Amount\":2", "Amount\":2.5"),
                    valid.replace("amount\":4", "amount\":0"), "{bad json", valid.replace("schema\":1", "schema\":2")}) {
                Files.writeString(file, broken);
                try {
                    RecipeCatalog.read(file);
                    throw new AssertionError("invalid catalog was accepted");
                } catch (IOException expected) {
                    verify(Files.readString(file).equals(broken), "bad import preserved");
                }
            }
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private static void checkUpgradeFixture() throws IOException {
        Path dir = Path.of("build", "upgrade-test");
        Path file = dir.resolve(ProfileStore.digest("upgrade-test") + ".json");
        if (!Files.isRegularFile(file)) return;
        var store = new ProfileStore(dir, "upgrade-test");
        var previous = store.load();
        var old = previous.sources().get("Networks");
        var stock = ProfileStore.Stock.scan(old, ProfileStore.SourceType.GRID, "主网络", false,
                Map.of("test:added", 123L), Math.max(old.observed(), System.currentTimeMillis()), false);
        store.save(previous.withStock("Networks", stock, previous.labels()));
        var migrated = store.load();
        var current = migrated.sources().get("Networks");
        verify(current.items().entrySet().containsAll(old.items().entrySet()) &&
                current.items().size() == old.items().size() + 1 && previous.labels().equals(migrated.labels())
                && previous.recipes().equals(migrated.recipes()) && java.util.Objects.equals(previous.order(), migrated.order()),
                "existing profile migration");
        verify(old.items().keySet().stream().allMatch(id ->
                current.times().get(id).equals(old.times().getOrDefault(id, old.observed()))), "old timestamps");
        System.out.println("SA2 MIGRATION PASSED for " + old.items().size() + " items");
    }

    private static void checkStore() throws IOException {
        Path directory = Files.createTempDirectory(Path.of("build"), "test-profiles-");
        Path file = directory.resolve(ProfileStore.digest("mfha|player") + ".json");
        try {
            var store = new ProfileStore(directory, "mfha|player");
            var other = new ProfileStore(directory, "local|player");
            long now = System.currentTimeMillis();
            var profile = store.load()
                    .withRecipe("machine", RECIPES.get("machine"), Map.of("machine", "测试机"))
                    .withStock("box", new ProfileStore.Stock(now, Map.of("X", 9L)), Map.of("machine", "测试机"))
                    .withStock("box", new ProfileStore.Stock(now, Map.of("X", 4L)), Map.of("machine", "测试机"))
                    .withOrder(new Planner.Order("machine", 5, true, 2), Map.of("machine", "测试机"));
            store.save(profile);
            verify(profile.equals(store.load()), "UTF-8 profile round trip");
            verify(other.load().order() == null, "server scopes are separate");
            verify(store.load().stockIncluding(Map.of("X", 2L), now).get("X") == 6L, "source replacement");
            verify(store.load().stockIncluding(Map.of("X", 2L), now + ProfileStore.STOCK_MAX_AGE + 1).get("X") == 2L, "expired stock excluded");
            var grid = ProfileStore.Stock.scan(null, ProfileStore.SourceType.GRID, "主网络", false,
                    Map.of("iron", 10000L, "wire", 12L), now, false);
            var drawer = ProfileStore.Stock.scan(null, ProfileStore.SourceType.DRAWER, "抽屉", true,
                    Map.of("iron", 8000L), now, false);
            var warehouse = new ProfileStore.Stock(now, Map.of("iron", 500L));
            var combined = profile.withStock("Networks", grid, Map.of()).withStock("drawer:1", drawer, Map.of())
                    .withStock("仓", warehouse, Map.of()).withStock("停用", warehouse.settings("旧箱", true, false), Map.of());
            var ledger = InventoryLedger.build(combined, Map.of("iron", 64L), now);
            verify(ledger.total("iron") == 10564 && ledger.details().get("iron").size() == 5, "linked and disabled");
            verify(ledger.in("iron", "drawer:1") == 0 && ledger.in("iron", "Networks") == 10000L, "source split");
            verify(combined.stockIncluding(Map.of("iron",64L),now).equals(ledger.totals()), "shared totals");
            verify(Planner.calculate(new Planner.Order("iron", 11000, false, 0), Map.of(), ledger.totals()).remaining() == 436,
                    "order credits ledger");
            var second = ProfileStore.Stock.scan(grid, ProfileStore.SourceType.GRID, "主网络", false,
                    Map.of("iron", 7L), now + 100, false);
            verify(second.items().get("iron") == 7 && second.items().get("wire") == 12, "merge per item");
            verify(!second.fresh("wire", now + ProfileStore.STOCK_MAX_AGE + 1)
                    && second.fresh("iron", now + ProfileStore.STOCK_MAX_AGE + 1), "independent timestamps");
            verify(ProfileStore.Stock.scan(second, ProfileStore.SourceType.GRID, "主网络", false,
                    Map.of("iron", 3L), now + 200, true).items().size() == 1, "reset grid");
            store.save(combined);
            verify(store.load().equals(combined), "settings persisted");
            Files.writeString(file, "{\"schema\":1,\"labels\":{},\"recipes\":{},\"sources\":{\"Networks\":{\"observed\":" + now
                    + ",\"items\":{\"iron\":17}}}}");
            verify(store.load().stockIncluding(Map.of(), now).get("iron") == 17, "2.3 migration");
            Files.writeString(file, "{bad");
            try {
                store.load();
                throw new AssertionError("broken profile should be reported");
            } catch (IOException expected) {
                verify(Files.readString(file).equals("{bad"), "broken profile remains intact");
            }
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(file.resolveSibling(file.getFileName()+".pre-2.4.bak"));
            Files.delete(directory);
        }
    }

    private static void verifyRecipeLayouts() throws IOException {
        var book = RecipeCatalog.bundled();
        var motor = book.layouts().get("slimefun:electric_motor");
        verify(motor.columns() == 3 && motor.cells().size() == 9, "3x3 motor");
        verify(motor.cells().get(3).isEmpty() && motor.cells().get(5).isEmpty()
                && motor.cells().get(4).orElseThrow().item().equals("slimefun:electro_magnet"), "motor center and blanks");
        verify(java.util.List.of(0, 1, 2, 6, 7, 8).stream().allMatch(slot ->
                motor.cells().get(slot).orElseThrow().equals(new RecipeCatalog.Cell("slimefun:copper_wire", 1L))),
                "six copper wires stay in six different slots");
        verify(book.layouts().values().stream().anyMatch(layout -> layout.columns() == 6 && layout.cells().size() == 36),
                "Infinity Workbench uses a 6x6 grid");
        verify(!book.layouts().containsKey("slimefun:gold_4k"), "smeltery is an input list");
        verify(new RecipeCatalog.Import(Map.of(), Map.of(), Map.of(), "").layouts().isEmpty(), "legacy import has no layout");
        for (var entry : book.layouts().entrySet()) {
            var totals = new java.util.HashMap<String, Long>();
            entry.getValue().cells().stream().flatMap(java.util.Optional::stream)
                    .forEach(cell -> totals.merge(cell.item(), cell.count(), Math::addExact));
            verify(totals.equals(book.recipes().get(entry.getKey()).ingredients()), "layout totals " + entry.getKey());
        }
        System.out.println("Recipe placement verified: " + book.layouts().size());
    }

    private static Planner.Step step(Planner.Result result, String key) {
        return result.steps().stream().filter(step -> step.item().equals(key)).findFirst().orElseThrow();
    }

    private static void verify(boolean condition, String description) {
        if (!condition) {
            throw new AssertionError(description);
        }
    }
}
