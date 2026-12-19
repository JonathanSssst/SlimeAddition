package dev.slimeaddition;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;

final class ProfileStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    static final long STOCK_MAX_AGE = Duration.ofHours(24).toMillis();

    enum SourceType { MANUAL, GRID, DRAWER, CHEST }

    record Stock(long observed, Map<String, Long> items, String name, SourceType type,
                 boolean disabled, boolean linked, Map<String, Long> times) {
        Stock(long observed, Map<String, Long> items) {
            this(observed, items, "", SourceType.MANUAL, false, false, Map.of());
        }

        Stock {
            items = Map.copyOf(items);
            name = name == null ? "" : name;
            type = type == null ? SourceType.MANUAL : type;
            times = times == null ? Map.of() : Map.copyOf(times);
            if (observed <= 0 || items.values().stream().anyMatch(value -> value < 0)
                    || times.values().stream().anyMatch(value -> value <= 0 || value > observed)) {
                throw new IllegalArgumentException("库存记录无效");
            }
        }

        String title(String key) {
            if (!name.isBlank()) return name;
            return key.equals(NetworkStock.SOURCE) ? "主网络" : key;
        }

        Stock settings(String label, boolean off, boolean inGrid) {
            return new Stock(observed, items, label, type, off, inGrid, times);
        }

        boolean fresh(long now) { return observed <= now && now - observed <= STOCK_MAX_AGE; }

        boolean fresh(String id, long now) {
            long stamp = times.getOrDefault(id, observed);
            return stamp <= now && now - stamp <= STOCK_MAX_AGE;
        }

        boolean active(String id, long now) { return !disabled && !linked && fresh(id, now); }

        boolean hasExpired(long now) {
            return !fresh(now) || times.keySet().stream().anyMatch(id -> !fresh(id, now));
        }

        // Only observations on the new page acquire a new timestamp.
        static Stock scan(Stock prior, SourceType type, String name, boolean linked,
                          Map<String, Long> page, long now, boolean reset) {
            Map<String,Long> values = new HashMap<>(), stamps = new HashMap<>();
            if (prior != null && type == SourceType.GRID && !reset) {
                prior.items.forEach((id, count) -> {
                    long seen = prior.times.getOrDefault(id, prior.observed);
                    if (seen <= now) {
                        values.put(id, count);
                        stamps.put(id, seen);
                    }
                });
            }
            page.forEach((id, count) -> {
                if (count == 0) values.remove(id);
                else values.put(id, count);
                stamps.remove(id);
            });
            return new Stock(now, values, name, type, prior != null && prior.disabled, linked, stamps);
        }
    }

    record Profile(int schema, Map<String, String> labels, Map<String, Planner.Recipe> recipes,
                   Map<String, Stock> sources, Planner.Order order, Boolean useCatalog) {
        Profile {
            if (schema != 1) {
                throw new IllegalArgumentException("档案格式版本不受支持");
            }
            labels = Map.copyOf(labels);
            recipes = Map.copyOf(recipes);
            sources = Map.copyOf(sources);
        }

        static Profile empty() {
            return new Profile(1, Map.of(), Map.of(), Map.of(), null, null);
        }

        Profile withOrder(Planner.Order next, Map<String, String> names) {
            return new Profile(schema, names, recipes, sources, next, useCatalog);
        }

        Profile withRecipe(String key, Planner.Recipe recipe, Map<String, String> names) {
            Map<String, Planner.Recipe> updated = new HashMap<>(recipes);
            if (recipe == null) {
                updated.remove(key);
            } else {
                updated.put(key, recipe);
            }
            return new Profile(schema, names, updated, sources, order, useCatalog);
        }

        Profile withStock(String source, Stock stock, Map<String, String> names) {
            Map<String, Stock> updated = new HashMap<>(sources);
            if (stock == null) {
                updated.remove(source);
            } else {
                updated.put(source, stock);
            }
            return new Profile(schema, names, recipes, updated, order, useCatalog);
        }

        Profile withCatalog(boolean enabled) {
            return new Profile(schema, labels, recipes, sources, order, enabled);
        }

        Map<String, Long> stockIncluding(Map<String, Long> inventory, long now) {
            return InventoryLedger.build(this, inventory, now).totals();
        }
    }

    private final Path file;

    ProfileStore(Path directory, String scope) {
        this.file = directory.resolve(digest(scope) + ".json");
    }

    Profile load() throws IOException {
        if (!Files.exists(file)) {
            return Profile.empty();
        }
        try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Profile profile = GSON.fromJson(reader, Profile.class);
            if (profile == null) {
                throw new IOException("档案为空，已保留原文件");
            }
            return profile;
        } catch (JsonParseException | IllegalArgumentException | NullPointerException badData) {
            throw new IOException("档案无法读取，已保留原文件", badData);
        }
    }

    void save(Profile profile) throws IOException {
        Files.createDirectories(file.getParent());
        Path backup = file.resolveSibling(file.getFileName() + ".pre-2.4.bak");
        if (Files.isRegularFile(file) && !Files.exists(backup)) Files.copy(file, backup);
        Path temp = Files.createTempFile(file.getParent(), "profile-", ".tmp");
        try {
            Files.writeString(temp, GSON.toJson(profile), StandardCharsets.UTF_8);
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    static String digest(String content) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
