package dev.slimeaddition;

import java.util.*;

/** Single view of counted and informational quantities for both planner and inventory. */
record InventoryLedger(Map<String, Long> totals, Map<String, List<Part>> details, int active, int stale) {
    static final String BAG = "@backpack";
    record Part(String key, String name, long count, String exclusion, long observed) {
        boolean counted() { return exclusion.isEmpty(); }
    }

    static InventoryLedger build(ProfileStore.Profile profile, Map<String, Long> backpack, long now) {
        return build(profile, backpack, now, null);
    }

    static InventoryLedger build(ProfileStore.Profile profile, Map<String, Long> backpack, long now,
                                 Map<String, Long> liveNetwork) {
        if (liveNetwork != null) {
            var live = new ProfileStore.Stock(now, liveNetwork, "实时网络", ProfileStore.SourceType.GRID,
                    false, false, Map.of());
            profile = profile.withStock(NetworkStock.SOURCE, live, profile.labels());
        }
        Map<String, Long> totals = new HashMap<>();
        Map<String, List<Part>> details = new HashMap<>();
        backpack.forEach((id, count) -> {
            if (count > 0) {
                totals.put(id, count);
                details.computeIfAbsent(id, ignored -> new ArrayList<>()).add(new Part(BAG, "背包", count, "", now));
            }
        });
        int active = 0, stale = 0;
        for (String key : profile.sources().keySet().stream().sorted().toList()) {
            var stock = profile.sources().get(key);
            if (!stock.disabled() && !stock.linked() && stock.fresh(now)) active++;
            if (stock.hasExpired(now)) stale++;
            stock.items().forEach((id, count) -> {
                if (count == 0) return;
                String reason = stock.disabled() ? "已停用" : stock.linked() ? "属主网" :
                        !stock.fresh(id, now) ? "已过期" : "";
                var part = new Part(key, stock.title(key), count, reason, stock.times().getOrDefault(id, stock.observed()));
                details.computeIfAbsent(id, ignored -> new ArrayList<>()).add(part);
                if (part.counted()) totals.merge(id, count, Math::addExact);
            });
        }
        details.replaceAll((id, parts) -> List.copyOf(parts));
        return new InventoryLedger(Map.copyOf(totals), Map.copyOf(details), active, stale);
    }

    long total(String id) { return totals.getOrDefault(id, 0L); }
    long in(String id, String key) {
        return details.getOrDefault(id, List.of()).stream().filter(p -> p.counted() && p.key().equals(key))
                .mapToLong(Part::count).sum();
    }
}
