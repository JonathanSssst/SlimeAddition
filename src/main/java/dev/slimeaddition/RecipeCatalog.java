package dev.slimeaddition;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

final class RecipeCatalog {
    private static final Pattern FORMAT = Pattern.compile("(?i)§[0-9a-fk-orx]");
    private static final Pattern KEY = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Map<String,String> STATIONS = Map.ofEntries(
            Map.entry("slimefun:enhanced_crafting_table", "增强型工作台"),
            Map.entry("slimefun:smeltery", "冶炼炉"),
            Map.entry("slimefun:magic_workbench", "魔法工作台"),
            Map.entry("slimefun:ancient_altar", "古代祭坛"),
            Map.entry("slimefun:juicer", "榨汁机"),
            Map.entry("slimefun:armor_forge", "盔甲锻造台"),
            Map.entry("slimefun:heated_pressure_chamber", "加热压力舱"),
            Map.entry("slimefun:refinery", "炼油厂"),
            Map.entry("slimefun:compressor", "压缩机"),
            Map.entry("slimefun:pressure_chamber", "压力舱"),
            Map.entry("slimefun:ore_crusher", "碎矿机"),
            Map.entry("slimefun:grind_stone", "磨石"),
            Map.entry("slimefun:food_composter", "食物堆肥器"),
            Map.entry("slimefun:food_fabricator", "食物加工机"),
            Map.entry("slimefun:freezer", "冰箱"),
            Map.entry("infinityexpansion:storage_forge", "存储工作台"),
            Map.entry("infinityexpansion:mob_data_infuser", "生物数据灌注器"),
            Map.entry("infinityexpansion:infinity_forge", "无尽工作台"),
            Map.entry("networks:expansion_workbench", "网络扩展工作台"),
            Map.entry("networks:storage_upgrade_table", "存储升级台"),
            Map.entry("networks:quantum-workbench", "量子工作台"));
    private static final Map<String,String> HINTS = Map.ofEntries(
            Map.entry("slimefun:ore_washer", "洗矿机 · 随机产出"),
            Map.entry("slimefun:gold_pan", "淘金盘 · 随机产出"),
            Map.entry("slimefun:mob_drop", "生物掉落"),
            Map.entry("slimefun:barter_drop", "猪灵交易"),
            Map.entry("slimefun:multiblock", "多方块结构 · 按指南搭建"),
            Map.entry("slimefun:geo_miner", "地质矿机"),
            Map.entry("slimefun:oil_pump", "抽油机"),
            Map.entry("slimefun:nuclear_reactor", "核反应堆"),
            Map.entry("infinityexpansion:singularity_constructor", "奇点构造器 · 用量请查本服配置"),
            Map.entry("infinityexpansion:void_harvester", "虚空采集器"));

    record Cell(String item, long count) {}
    record Layout(int columns, List<Optional<Cell>> cells) {
        Layout { cells = List.copyOf(cells); }
    }

    private static int gridSize(String station) {
        return switch (station) {
            case "infinityexpansion:infinity_forge" -> 6;
            case "slimefun:enhanced_crafting_table", "slimefun:magic_workbench", "slimefun:armor_forge", "slimefun:ancient_altar",
                    "infinityexpansion:storage_forge", "networks:expansion_workbench",
                    "networks:storage_upgrade_table", "networks:quantum-workbench" -> 3;
            default -> 0;
        };
    }

    private static int slot(JsonObject input, int capacity) {
        try {
            if (!input.has("slot") || !input.get("slot").isJsonPrimitive()
                    || !input.get("slot").getAsJsonPrimitive().isNumber()) return -1;
            int slot = input.get("slot").getAsBigDecimal().intValueExact();
            return slot >= 0 && slot < capacity ? slot : -1;
        } catch (ArithmeticException | NumberFormatException invalid) {
            return -1;
        }
    }

    record Import(Map<String, Planner.Recipe> recipes, Map<String, String> labels,
                  Map<String,String> hints, String source, Map<String,Layout> layouts) {
        Import(Map<String, Planner.Recipe> recipes, Map<String,String> labels, Map<String,String> hints, String source) {
            this(recipes, labels, hints, source, Map.of());
        }
        static final Import EMPTY = new Import(Map.of(), Map.of(), Map.of(), "");
        Map<String, Planner.Recipe> withManual(Map<String, Planner.Recipe> manual) {
            var result = new HashMap<>(recipes);
            result.putAll(manual);
            return Map.copyOf(result);
        }
    }

    private RecipeCatalog() {}

    // Alternative drops are kept separate from deterministic recipes, including for craftable items.
    static Map<String,String> simulations(Import catalog) throws IOException {
        if (!catalog.labels().containsKey("slimefun:mob_simulation_chamber")) return Map.of();
        var input = RecipeCatalog.class.getResourceAsStream("/assets/slimeaddition2/simulation.json");
        if (input == null) throw new IOException("缺少生物模拟室数据");
        var result = new HashMap<String,String>();
        try (Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            JsonParser.parseReader(reader).getAsJsonObject().entrySet().forEach(entry -> {
                var mobs = new ArrayList<String>();
                for (var card : entry.getValue().getAsJsonArray()) {
                    String label = catalog.labels().get("slimefun:" + card.getAsString() + "_data_card");
                    if (label != null) mobs.add(label.replace("生物芯片", ""));
                }
                if (!mobs.isEmpty()) result.put(entry.getKey(), String.join(" / ", mobs));
            });
        }
        return Map.copyOf(result);
    }

    static Import bundled() throws IOException {
        InputStream resource = RecipeCatalog.class.getResourceAsStream("/assets/slimeaddition2/mfha.json");
        if (resource == null) throw new IOException("内置配方库缺失");
        try (Reader reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            return parse(reader);
        }
    }

    static Import read(Path file) throws IOException {
        if (!Files.isRegularFile(file) || Files.size(file) > 16 * 1024 * 1024)
            throw new IOException("请检查配方文件，最大 16 MiB");
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return parse(reader);
        }
    }

    private static Import parse(Reader reader) throws IOException {
        try {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            if (positive(root, "schema") != 1) throw new IOException("不支持的配方版本");
            Map<String, Planner.Recipe> recipes = new HashMap<>();
            Map<String, String> labels = new HashMap<>(), hints = new HashMap<>();
            Set<String> ambiguous = new HashSet<>();
            Map<String, Layout> layouts = new HashMap<>();
            for (JsonElement element : root.getAsJsonArray("recipes")) {
                JsonObject entry = element.getAsJsonObject();
                String station = key(entry.get("workstation").getAsString());
                if (station.equals("slimefun:null")) continue;
                String output = key(entry.get("output").getAsString());
                if (!KEY.matcher(output).matches()) continue;
                if (entry.has("slimefunId") && !output.equals(key("slimefun:" + entry.get("slimefunId").getAsString()))) {
                    continue; // Vanilla overrides and aliases need an explicit choice of route.
                }
                labels.put(output, label(entry, "outputName", output));
                if (!STATIONS.containsKey(station)) {
                    hints.put(output, HINTS.getOrDefault(station, "获取方式待核对 · " + station));
                    continue;
                }
                Map<String, Long> ingredients = new HashMap<>();
                boolean valid = true;
                int columns = gridSize(station);
                boolean positioned = columns > 0;
                var cells = new ArrayList<Optional<Cell>>(Collections.nCopies(columns * columns, Optional.empty()));
                for (JsonElement inputElement : entry.getAsJsonArray("ingredients")) {
                    JsonObject input = inputElement.getAsJsonObject();
                    String id = key(input.get("item").getAsString());
                    if (!KEY.matcher(id).matches() || id.equals("minecraft:player_head")) {
                        valid = false;
                        break;
                    }
                    labels.putIfAbsent(id, label(input, "name", id));
                    long amount = positive(input, "amount");
                    ingredients.merge(id, amount, Math::addExact);
                    if (positioned) {
                        int slot = slot(input, cells.size());
                        if (slot < 0 || cells.get(slot).isPresent()) positioned = false;
                        else cells.set(slot, Optional.of(new Cell(id, amount)));
                    }
                }
                if (!valid || ingredients.isEmpty()) continue;
                var recipe = new Planner.Recipe(positive(entry, "outputAmount"), ingredients, STATIONS.get(station));
                var older = recipes.putIfAbsent(output, recipe);
                Layout layout = positioned ? new Layout(columns, cells) : null;
                if (older == null && layout != null) layouts.put(output, layout);
                if (older != null) {
                    if (!older.equals(recipe)) ambiguous.add(output);
                    // Conflicting slot layouts do not change the aggregate recipe.
                    if (!Objects.equals(layouts.get(output), layout)) layouts.remove(output);
                }
            }
            for (String id : ambiguous) {
                recipes.remove(id);
                layouts.remove(id);
                hints.put(id, "存在多条配方，请手动指定路线");
            }
            if (recipes.isEmpty()) throw new IOException("未发现可计算的配方");
            String generated = root.has("generatedAt") ? root.get("generatedAt").getAsString() : "";
            return new Import(Map.copyOf(recipes), Map.copyOf(labels), Map.copyOf(hints), generated, Map.copyOf(layouts));
        } catch (RuntimeException invalid) {
            throw new IOException("配方导出格式错误", invalid);
        }
    }

    static String key(String value) {
        String text = value.strip().toLowerCase(Locale.ROOT);
        int colon = text.indexOf(':');
        return colon < 0 ? text : text.substring(0, colon).strip() + ":" + text.substring(colon + 1).strip();
    }

    private static String label(JsonObject entry, String field, String fallback) {
        if (!entry.has(field)) return fallback;
        String name = FORMAT.matcher(entry.get(field).getAsString()).replaceAll("").strip();
        return name.isBlank() ? fallback : name;
    }

    static List<String> search(String query, Map<String, Planner.Recipe> recipes, Map<String, String> labels) {
        return search(query, recipes.keySet(), labels);
    }

    static List<String> search(String query, Set<String> ids, Map<String, String> labels) {
        String needle = query.strip().toLowerCase(Locale.ROOT);
        return ids.stream().filter(id -> id.contains(needle)
                        || Pinyin.matches(needle, labels.getOrDefault(id, id)))
                .sorted(Comparator.<String>comparingInt(id -> labels.getOrDefault(id,id).equalsIgnoreCase(needle)
                        || id.equals(needle) || id.equals("slimefun:" + needle) ? 0 : 1).thenComparing(id -> id))
                .toList();
    }

    private static long positive(JsonObject object, String name) throws IOException {
        long value = object.get(name).getAsBigDecimal().longValueExact();
        if (value <= 0) throw new IOException("配方数量必须为正整数");
        return value;
    }
}
