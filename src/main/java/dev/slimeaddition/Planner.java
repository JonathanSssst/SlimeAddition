package dev.slimeaddition;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Planner {
    private Planner() {}

    public record Recipe(long yield, Map<String, Long> ingredients, String station) {
        public Recipe {
            if (yield <= 0 || ingredients.isEmpty() || ingredients.values().stream().anyMatch(n -> n <= 0)) {
                throw new IllegalArgumentException("每批产出和材料数量必须为正整数");
            }
            ingredients = Map.copyOf(ingredients);
            station = station.strip();
        }
    }

    public record Order(String target, long amount, boolean makeMore, long produced) {
        public Order {
            if (target.isBlank() || amount <= 0 || produced < 0 || produced > amount || (!makeMore && produced != 0)) {
                throw new IllegalArgumentException("请检查目标数量和本单已制作数量");
            }
        }
    }

    public record Step(String item, long demand, long available, long missing, long batches,
                       long surplus, String station, Map<String, Long> inputs, boolean cycle) {}

    public record Result(long remaining, List<Step> steps) {}

    public static Result calculate(Order order, Map<String, Recipe> recipes, Map<String, Long> stock) {
        long goal = order.amount() - order.produced();
        long targetStock = order.makeMore() ? 0 : stock.getOrDefault(order.target(), 0L);
        long remaining = Math.max(0, goal - targetStock);
        if (remaining == 0) {
            return new Result(0, List.of());
        }

        List<String> postorder = new ArrayList<>();
        Set<String> cycles = new HashSet<>();
        visit(order.target(), recipes, new HashSet<>(), new LinkedHashSet<>(), cycles, postorder);
        Collections.reverse(postorder);
        Map<String, Long> demand = new HashMap<>();
        demand.put(order.target(), goal);
        List<Step> steps = new ArrayList<>();
        for (String item : postorder) {
            long required = demand.getOrDefault(item, 0L);
            if (required == 0) {
                continue;
            }
            long owned = item.equals(order.target()) ? targetStock : stock.getOrDefault(item, 0L);
            long allocated = Math.min(required, owned);
            long missing = required - allocated;
            Recipe recipe = recipes.get(item);
            boolean cycle = cycles.contains(item);
            if (missing == 0 || recipe == null || cycle) {
                steps.add(new Step(item, required, allocated, missing, 0, 0, "", Map.of(), cycle));
                continue;
            }

            long batches = Math.ceilDiv(missing, recipe.yield());
            long surplus = Math.multiplyExact(batches, recipe.yield()) - missing;
            Map<String, Long> inputs = new HashMap<>();
            recipe.ingredients().forEach((ingredient, units) -> {
                long total = Math.multiplyExact(units, batches);
                inputs.put(ingredient, total);
                demand.merge(ingredient, total, Math::addExact);
            });
            steps.add(new Step(item, required, allocated, missing, batches, surplus, recipe.station(), Map.copyOf(inputs), false));
        }
        Collections.reverse(steps);
        return new Result(remaining, List.copyOf(steps));
    }

    private static void visit(String item, Map<String, Recipe> recipes, Set<String> visited,
                              LinkedHashSet<String> active, Set<String> cycles, List<String> postorder) {
        if (active.contains(item)) {
            boolean inCycle = false;
            for (String member : active) {
                inCycle |= member.equals(item);
                if (inCycle) {
                    cycles.add(member);
                }
            }
            return;
        }
        if (!visited.add(item)) {
            return;
        }
        if (active.size() >= 256) {
            throw new IllegalArgumentException("配方链超过 256 层，请将此任务拆开");
        }
        active.add(item);
        Recipe recipe = recipes.get(item);
        if (recipe != null) {
            for (String ingredient : recipe.ingredients().keySet().stream().sorted().toList()) {
                visit(ingredient, recipes, visited, active, cycles, postorder);
            }
        }
        active.remove(item);
        postorder.add(item);
    }
}
