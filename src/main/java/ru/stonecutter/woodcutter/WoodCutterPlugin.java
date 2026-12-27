package ru.stonecutter.woodcutter;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.StonecuttingRecipe;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

public final class WoodCutterPlugin extends JavaPlugin {
    private final Set<NamespacedKey> registered = new LinkedHashSet<>();
    private final Map<String, Integer> counts = new LinkedHashMap<>();
    private final Map<String, Integer> unavailable = new LinkedHashMap<>();
    private int failed;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        registered.clear();
        counts.clear();
        unavailable.clear();
        failed = 0;

        for (Material material : Material.values()) {
            String name = material.name();
            if (name.startsWith("LEGACY_") || !material.isItem()) continue;
            if (name.endsWith("_PLANKS")) {
                registerWood(name.substring(0, name.length() - "_PLANKS".length()));
            } else if (name.endsWith("_CONCRETE")) {
                registerColored(name, "_CONCRETE", "concrete");
            } else if (name.endsWith("_WOOL")) {
                registerColored(name, "_WOOL", "wool");
            }
        }

        for (Material material : Material.values()) {
            String name = material.name();
            if (!material.isItem() || name.startsWith("STRIPPED_")
                    || name.startsWith("LEGACY_")) continue;
            if (name.endsWith("_LOG") || name.endsWith("_STEM")) {
                add("stripped-logs", "stripped_" + name, name, "STRIPPED_" + name, 1);
            } else if (name.endsWith("_WOOD") || name.endsWith("_HYPHAE")) {
                add("stripped-wood", "stripped_" + name, name, "STRIPPED_" + name, 1);
            }
        }

        getLogger().info("Registered " + registered.size() + " stonecutting recipes: " + counts);
        if (!unavailable.isEmpty()) {
            getLogger().info("Skipped unavailable materials (not present in this server): " + unavailable);
        }
        if (failed > 0) getLogger().warning("Recipe registration failures: " + failed);
        if (registered.isEmpty()) {
            getLogger().warning("No recipes registered. Check config.yml and server logs.");

        }
    }

    private void registerWood(String wood) {
        String planks = wood + "_PLANKS";
        for (String suffix : List.of("LOG", "STEM", "WOOD", "HYPHAE")) {
            String input = wood + "_" + suffix;
            // Alternative wood forms do not exist for every species.
            if (findItem(input) != null) {
                add("planks", "planks_" + wood + "_" + suffix, input, planks, 4);
            }

            // Stripped logs, wood, stems and hyphae also yield planks.
            String stripped = "STRIPPED_" + input;
            if (findItem(stripped) != null) {
                add("planks", "planks_stripped_" + wood + "_" + suffix,
                        stripped, planks, 4);
            }
        }
        add("stairs", "stairs_" + wood, planks, wood + "_STAIRS", 1);
        add("slabs", "slabs_" + wood, planks, wood + "_SLAB", 2);
        add("fences", "fence_" + wood, planks, wood + "_FENCE", 1);
        add("fence-gates", "fence_gate_" + wood, planks, wood + "_FENCE_GATE", 1);
        add("doors", "door_" + wood, planks, wood + "_DOOR", 1);
        add("trapdoors", "trapdoor_" + wood, planks, wood + "_TRAPDOOR", 1);
        add("signs", "sign_" + wood, planks, wood + "_SIGN", 1);
        add("shelves", "shelf_" + wood, planks, wood + "_SHELF", 1);
    }

    private void registerColored(String input, String suffix, String type) {
        String color = input.substring(0, input.length() - suffix.length());
        add(type + "-stairs", type + "_stairs_" + color, input, input + "_STAIRS", 1);
        add(type + "-slabs", type + "_slabs_" + color, input, input + "_SLAB", 2);
    }

    private Material findItem(String name) {
        Material material = Material.matchMaterial(name);
        return material != null && material.isItem() ? material : null;
    }

    private void add(String category, String id, String inputName, String outputName, int defaultAmount) {
        String path = "recipes." + category;
        if (!getConfig().getBoolean(path + ".enabled", true)) return;

        Material input = findItem(inputName);
        Material output = findItem(outputName);
        if (input == null || output == null) {
            unavailable.merge(category, 1, Integer::sum);
            return;
        }

        int amount = getConfig().getInt(path + ".amount", defaultAmount);
        if (amount < 1 || amount > output.getMaxStackSize()) {
            failed++;
            getLogger().warning("Invalid amount " + amount + " for " + category
                    + " (" + outputName + "); allowed: 1.." + output.getMaxStackSize());
            return;
        }

        NamespacedKey key = new NamespacedKey(this, id.toLowerCase(Locale.ROOT));
        try {
            StonecuttingRecipe recipe = new StonecuttingRecipe(
                    key, new ItemStack(output, amount), new RecipeChoice.MaterialChoice(List.of(input)));
            // Replace only our own recipe keys, never vanilla or other plugins' keys.
            Bukkit.removeRecipe(key);
            if (Bukkit.addRecipe(recipe)) {
                registered.add(key);
                counts.merge(category, 1, Integer::sum);
            } else {
                failed++;
                getLogger().warning("Server rejected recipe: " + key);
            }
        } catch (RuntimeException exception) {
            failed++;
            getLogger().log(Level.WARNING, "Could not register recipe " + key, exception);
        }
    }

    @Override
    public void onDisable() {
        for (NamespacedKey key : registered) {
            try {
                Bukkit.removeRecipe(key);
            } catch (RuntimeException exception) {
                getLogger().log(Level.WARNING, "Could not remove recipe " + key, exception);
            }
        }
        registered.clear();
    }
}
