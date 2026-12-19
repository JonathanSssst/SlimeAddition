package dev.slimeaddition;

import java.util.*;

/** A view of the planner's merged graph. Each material owns at most one expanded subtree. */
final class MaterialTree {
    enum View { TREE, SHORTAGES, STEPS }

    record Row(Planner.Step step, String parent, long edge, List<Boolean> branches,
               boolean reference, boolean shared) {
        int depth() { return branches.size(); }
        boolean expandable() { return !reference && !step.inputs().isEmpty(); }
    }

    private final Map<String, Planner.Step> index = new HashMap<>();
    private final Map<String, Integer> users = new HashMap<>();
    private final List<Planner.Step> steps;

    MaterialTree(Planner.Result result) {
        steps = result.steps();
        for (var step : steps) {
            index.put(step.item(), step);
            step.inputs().keySet().forEach(id -> users.merge(id, 1, Integer::sum));
        }
    }

    List<Row> rows(View view, Set<String> folded) {
        List<Row> out = new ArrayList<>();
        if (steps.isEmpty()) return List.of();
        if (view == View.TREE) {
            var root = steps.getLast();
            visit(root, "", root.demand(), List.of(), folded, new HashSet<>(), out);
        } else {
            for (var step : steps) {
                if (view == View.SHORTAGES && (step.batches() > 0 || step.missing() == 0)) continue;
                out.add(new Row(step, "", step.demand(), List.of(), false, false));
            }
        }
        return List.copyOf(out);
    }

    private void visit(Planner.Step step, String parent, long edge, List<Boolean> branches,
                       Set<String> folded, Set<String> seen, List<Row> out) {
        boolean ref = !seen.add(step.item());
        out.add(new Row(step, parent, edge, branches, ref, users.getOrDefault(step.item(), 0) > 1));
        if (ref || folded.contains(step.item())) return;
        var children = step.inputs().keySet().stream().sorted().toList();
        for (int i = 0; i < children.size(); i++) {
            String id = children.get(i);
            var path = new ArrayList<>(branches);
            path.add(i + 1 < children.size());
            visit(index.get(id), step.item(), step.inputs().get(id), List.copyOf(path), folded, seen, out);
        }
    }

    static String byStacksOf64(long count) {
        return (count / 64) + " × 64 + " + (count % 64);
    }

    static String method(Planner.Step step, Map<String,String> hints) {
        if (step.missing() == 0) return "库存已足";
        if (step.cycle()) return "循环配方 · 请核对";
        if (step.batches() > 0) return (step.station().isBlank() ? "手填配方" : step.station()) + " ×" + step.batches() + "批";
        if (hints.containsKey(step.item())) return hints.get(step.item());
        return switch (step.item()) {
            case "minecraft:nether_star" -> "击败凋灵";
            case "minecraft:redstone" -> "开采红石矿";
            case "minecraft:coal" -> "开采煤矿";
            case "minecraft:diamond" -> "开采钻石矿";
            case "minecraft:iron_ingot" -> "冶炼粗铁";
            case "minecraft:gold_ingot" -> "冶炼粗金";
            case "minecraft:copper_ingot" -> "冶炼粗铜";
            case "minecraft:sand" -> "采集沙子";
            case "minecraft:water_bucket" -> "用桶取水";
            case "minecraft:glass" -> "烧制沙子";
            case "minecraft:quartz" -> "开采下界石英矿";
            case "minecraft:ender_pearl" -> "末影人掉落";
            default -> step.item().startsWith("minecraft:") ? "查原版配方或采集" : "查指南或补录配方";
        };
    }
}
