package dev.slimeaddition;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import com.google.gson.JsonParser;
import java.util.*;

/** Resolve icons from the player's enabled resource packs. No third-party images in the mod. */
final class ItemIcons {
    private static final Set<String> PACKS = Set.of("slimefun", "infinityexpansion", "extra_gear", "extra_tools", "networks");
    private static final Map<String, String> ALIASES = Map.of(
            "infinity_workbench_top", "infinity_forge",
            "electric_gold_pan2", "electric_gold_pan_2",
            "electric_gold_pan3", "electric_gold_pan_3",
            "electric_ingot_factory2", "electric_ingot_factory_2",
            "electric_ingot_factory3", "electric_ingot_factory_3",
            "electrified_crucible2", "electrified_crucible_2",
            "electrified_crucible3", "electrified_crucible_3");

    private static final Map<String, String> MATERIALS = readMaterials();
    private final Map<String, String> observed = new HashMap<>();

    private static Map<String, String> readMaterials() {
        var input = ItemIcons.class.getResourceAsStream("/assets/slimeaddition2/materials.json");
        if (input == null) return Map.of();
        try (var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            var map = new HashMap<String, String>();
            JsonParser.parseReader(reader).getAsJsonObject().entrySet()
                    .forEach(e -> map.put(e.getKey(), e.getValue().getAsString()));
            return Map.copyOf(map);
        } catch (IOException | RuntimeException bad) {
            return Map.of();
        }
    }

    void observe(SlimeAdditionClient.Item item) {
        if (!item.base().isEmpty()) observed.put(item.id(), item.base());
    }

    String material(String key) {
        if (key.startsWith("minecraft:")) return key;
        return observed.getOrDefault(key, MATERIALS.get(key));
    }

    private final Map<String, Identifier> textures = new HashMap<>();
    private final Map<String, ItemStack> vanilla = new HashMap<>();
    private final Map<Identifier, Integer> frames = new HashMap<>();
    private final ResourceManager resources;

    ItemIcons(ResourceManager resources) {
        this.resources = resources;
        var candidates = resources.findResources("textures", key ->
                PACKS.contains(key.getNamespace()) && key.getPath().endsWith(".png"));
        var ambiguous = new HashSet<String>();
        for (var id : candidates.keySet()) {
            String path = id.getPath();
            String name = path.substring(path.lastIndexOf('/') + 1, path.length() - 4);
            if (path.contains("/talisman1/") || path.contains("/talisman2/")) {
                name = switch (name) {
                    case "0_default" -> "common";
                    case "magican" -> "magician";
                    case "firefighter" -> "fire";
                    case "water_breather" -> "water";
                    case "lava_walker" -> "lava";
                    default -> name;
                };
                name = (path.contains("/talisman2/") ? "ender_" : "") + name + "_talisman";
            } else if (path.contains("/singularities/") && name.endsWith("_singularity_0")) {
                name = name.substring(0, name.length() - 2);
            } else name = ALIASES.getOrDefault(name, name);
            String key = "slimefun:" + name;
            if (textures.putIfAbsent(key, id) != null) ambiguous.add(key);
        }
        ambiguous.forEach(textures::remove);
    }

    Identifier texture(String key) { return textures.get(key); }

    // Multi-frame item sheets are vertical. Display only the first square frame.
    private int frameCount(Identifier id) {
        Resource resource = resources.getResource(id).orElse(null);
        if (resource == null) return 0;
        try (var in = new DataInputStream(resource.getInputStream())) {
            if (in.readLong() != 0x89504e470d0a1a0aL) return 0;
            in.skipNBytes(8);
            int w = in.readInt(), h = in.readInt();
            if (w < 1 || h < 1 || w > 4096 || h > 16384) return 0;
            return h % w == 0 ? h / w : 1;
        } catch (IOException invalid) {
            return 0;
        }
    }

    void draw(DrawContext c, String key, int x, int y, int size) {
        Identifier texture = textures.get(key);
        if (texture != null) {
            int count = frames.computeIfAbsent(texture, this::frameCount);
            if (count > 0) {
                c.drawTexture(RenderPipelines.GUI_TEXTURED, texture, x, y, 0, 0, size, size, size, size * count);
                return;
            }
        }
        String base = material(key);
        if (base == null) return;
        var stack = vanilla.computeIfAbsent(base, name -> {
            Identifier id = Identifier.tryParse(name);
            return id == null ? ItemStack.EMPTY : Registries.ITEM.getOptionalValue(id)
                    .map(ItemStack::new).orElse(ItemStack.EMPTY);
        });
        if (stack.isEmpty()) return;
        var m = c.getMatrices();
        m.pushMatrix();
        m.translate(x, y);
        m.scale(size / 16f);
        c.drawItem(stack, 0, 0);
        m.popMatrix();
    }
}
