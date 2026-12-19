package dev.slimeaddition.bridge;

import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun4.api.researches.Research;
import io.github.thebusybiscuit.slimefun4.core.SlimefunRegistry;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class SlimeAdditionBridge extends JavaPlugin implements CommandExecutor {
    private static final int SCHEMA = 1;
    private Runnable stopAnalyzer;

    @Override
    public void onEnable() {
        PluginCommand command = getCommand("saexport");
        if (command == null) {
            getLogger().severe("saexport command is missing from plugin.yml");
            return;
        }
        command.setExecutor(this);
        getLogger().info("Enabled. Run /saexport to export registered Slimefun recipes.");
        saveDefaultConfig();
        var networks = Bukkit.getPluginManager().getPlugin("Networks");
        if (!getConfig().getBoolean("enabled", true) || networks == null || !networks.isEnabled()) {
            getLogger().info("Analyzer disabled or Networks unavailable. Export only.");
            return;
        }
        if (!"2.1.123".equals(networks.getPluginMeta().getVersion()) || !"2f2a286-Beta".equals(Slimefun.getVersion())) {
            getLogger().warning("Unsupported Networks/Slimefun build. Export only.");
            return;
        }
        try {
            stopAnalyzer = NetworkAnalyzer.start(this);
        } catch (LinkageError | RuntimeException incompatible) {
            getLogger().log(java.util.logging.Level.WARNING, "Analyzer unavailable. Export only.", incompatible);
        }
    }

    @Override
    public void onDisable() {
        if (stopAnalyzer != null) stopAnalyzer.run();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("slimeaddition.bridge.export")) {
            sender.sendMessage(ChatColor.RED + "You do not have permission to export recipes.");
            return true;
        }
        String fileName = args.length == 0 ? "recipes.json" : args[0];
        if (!fileName.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,63}\\.json")) {
            sender.sendMessage(ChatColor.RED + "File name must be a simple .json file name.");
            return true;
        }
        try {
            Path dataFolder = getDataFolder().toPath().toAbsolutePath().normalize();
            Path output = dataFolder.resolve(fileName).normalize();
            if (!output.getParent().equals(dataFolder)) {
                throw new IOException("output path is outside plugin data folder");
            }
            ExportResult result = export(output);
            sender.sendMessage(ChatColor.GREEN + "Exported " + result.recipes() + " registry records and "
                    + result.items() + " items to " + output);
        } catch (Exception error) {
            getLogger().log(java.util.logging.Level.SEVERE, "Recipe export failed", error);
            sender.sendMessage(ChatColor.RED + "Recipe export failed. See the server log.");
        }
        return true;
    }

    private ExportResult export(Path output) throws IOException {
        SlimefunRegistry registry = Slimefun.getRegistry();
        if (registry == null) {
            throw new IOException("Slimefun registry is not ready");
        }
        List<SlimefunItem> items = registry.getEnabledSlimefunItems().stream()
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(SlimefunItem::getId))
                .toList();
        Path parent = output.getParent();
        Files.createDirectories(parent);
        Path temporary = Files.createTempFile(parent, "recipes-", ".tmp");
        int recipeCount = 0;
        try {
            try (BufferedWriter writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                Json json = new Json(writer);
                json.openObject();
                json.field("schema", SCHEMA);
                json.field("generatedAt", Instant.now().toString());
                json.field("minecraftVersion", Bukkit.getMinecraftVersion());
                json.field("slimefunVersion", Slimefun.getVersion());
                json.name("recipes");
                json.openArray();
                for (SlimefunItem item : items) {
                    if (writeRecipe(json, item)) {
                        recipeCount++;
                    }
                }
                json.closeArray();
                json.field("itemCount", items.size());
                json.closeObject();
                json.finish();
            }
            try {
                Files.move(temporary, output, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, output, StandardCopyOption.REPLACE_EXISTING);
            }
            return new ExportResult(recipeCount, items.size());
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private boolean writeRecipe(Json json, SlimefunItem item) throws IOException {
        ItemStack output = item.getRecipeOutput();
        ItemStack[] recipe = item.getRecipe();
        if (output == null || output.getType() == Material.AIR || recipe == null) {
            return false;
        }
        RecipeType type = item.getRecipeType();
        json.openObject();
        json.field("output", stackKey(output));
        json.field("outputName", displayName(item, output));
        json.field("outputAmount", output.getAmount());
        json.field("slimefunId", item.getId().strip());
        json.field("workstation", type == null ? "unknown" : type.getKey().toString());
        if (item.hasResearch()) {
            Research research = item.getResearch();
            json.field("research", research.getKey().toString());
            json.field("researchCost", research.getCost());
            json.field("researchLevelCost", research.getLevelCost());
        }
        json.name("ingredients");
        json.openArray();
        for (int slot = 0; slot < recipe.length; slot++) {
            ItemStack ingredient = recipe[slot];
            if (ingredient == null || ingredient.getType() == Material.AIR) {
                continue;
            }
            json.openObject();
            json.field("slot", slot);
            json.field("item", stackKey(ingredient));
            json.field("name", displayName(null, ingredient));
            json.field("amount", ingredient.getAmount());
            json.closeObject();
        }
        json.closeArray();
        json.closeObject();
        return true;
    }

    private String stackKey(ItemStack stack) {
        SlimefunItem slimefun = SlimefunItem.getByItem(stack);
        if (slimefun != null) {
            return "slimefun:" + slimefun.getId().strip().toLowerCase(Locale.ROOT);
        }
        return stack.getType().getKey().toString();
    }

    private String displayName(SlimefunItem slimefun, ItemStack stack) {
        if (slimefun != null && slimefun.getItemName() != null && !slimefun.getItemName().isBlank()) {
            return slimefun.getItemName();
        }
        ItemMeta meta = stack.getItemMeta();
        return meta != null && meta.hasDisplayName() ? meta.getDisplayName() : stack.getType().name();
    }

    private record ExportResult(int recipes, int items) {}

    private static final class Json {
        private final BufferedWriter out;
        private final List<Boolean> first = new ArrayList<>();
        private boolean expectingValue;

        Json(BufferedWriter out) { this.out = out; }
        void openObject() throws IOException { valuePrefix(); out.write('{'); first.add(true); }
        void closeObject() throws IOException { out.write('}'); first.removeLast(); }
        void openArray() throws IOException { valuePrefix(); out.write('['); first.add(true); }
        void closeArray() throws IOException { out.write(']'); first.removeLast(); }
        void name(String value) throws IOException { memberPrefix(); out.write(quote(value)); out.write(':'); expectingValue = true; }
        void field(String name, Object value) throws IOException { name(name); raw(value); }
        void raw(Object value) throws IOException {
            expectingValue = false;
            if (value == null) out.write("null");
            else if (value instanceof Number || value instanceof Boolean) out.write(value.toString());
            else out.write(quote(value.toString()));
        }
        void finish() throws IOException { out.flush(); }
        private void memberPrefix() throws IOException { if (first.set(first.size() - 1, false)) return; out.write(','); }
        private void valuePrefix() throws IOException {
            if (expectingValue) {
                expectingValue = false;
                return;
            }
            if (!first.isEmpty()) {
                if (first.set(first.size() - 1, false)) return;
                out.write(',');
            }
        }
        private String quote(String value) {
            StringBuilder result = new StringBuilder(value.length() + 2).append('"');
            for (int i = 0; i < value.length(); i++) {
                char c = value.charAt(i);
                switch (c) {
                    case '"' -> result.append("\\\"");
                    case '\\' -> result.append("\\\\");
                    case '\n' -> result.append("\\n");
                    case '\r' -> result.append("\\r");
                    case '\t' -> result.append("\\t");
                    default -> {
                        if (c < 0x20) result.append(String.format("\\u%04x", (int) c));
                        else result.append(c);
                    }
                }
            }
            return result.append('"').toString();
        }
    }
}
