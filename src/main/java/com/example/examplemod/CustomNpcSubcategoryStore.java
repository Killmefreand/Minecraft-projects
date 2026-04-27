package com.example.examplemod;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;

import net.minecraftforge.fml.loading.FMLPaths;

public final class CustomNpcSubcategoryStore {
    public static final String GENERAL = "General";

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH = FMLPaths.CONFIGDIR.get().resolve("landbridge_customnpc_subcategories.json");

    private static Data data;
    private static long modifiedTime = Long.MIN_VALUE;

    private CustomNpcSubcategoryStore() {
    }

    public static List<String> getSubcategories(String type, int categoryId) {
        return getSubcategories(type, Integer.toString(categoryId));
    }

    public static List<String> getSubcategories(String type, String categoryKey) {
        Section section = section(type);
        List<String> names = section.categorySubcategories.computeIfAbsent(categoryKey, ignored -> {
            ArrayList<String> initial = new ArrayList<>();
            initial.add(GENERAL);
            return initial;
        });

        LOGGER.debug("[Landbridge Subcategories] getSubcategories type={} categoryKey={} -> {}",
                type, categoryKey, names);
        return new ArrayList<>(names);
    }

    public static void addSubcategory(String type, int categoryId, String name) {
        addSubcategory(type, Integer.toString(categoryId), name);
    }

    public static void addSubcategory(String type, String categoryKey, String name) {
        String cleanName = cleanName(name);
        if (cleanName.isEmpty()) {
            return;
        }

        List<String> names = section(type).categorySubcategories.computeIfAbsent(categoryKey, ignored -> new ArrayList<>());

        if (!names.contains(cleanName)) {
            names.add(cleanName);
            LOGGER.info("[Landbridge Subcategories] addSubcategory type={} categoryKey={} name={}",
                    type, categoryKey, cleanName);
            save();
        } else {
            LOGGER.info("[Landbridge Subcategories] addSubcategory skipped duplicate type={} categoryKey={} name={}",
                    type, categoryKey, cleanName);
        }
    }

    public static void renameSubcategory(String type, int categoryId, String oldName, String newName) {
        renameSubcategory(type, Integer.toString(categoryId), oldName, newName);
    }

    public static void renameSubcategory(String type, String categoryKey, String oldName, String newName) {
        String cleanNewName = cleanName(newName);
        if (cleanNewName.isEmpty()) {
            return;
        }

        Section section = section(type);
        List<String> names = section.categorySubcategories.computeIfAbsent(categoryKey, ignored -> new ArrayList<>());
        int index = names.indexOf(oldName);
        if (index < 0 || names.contains(cleanNewName)) {
            return;
        }

        names.set(index, cleanNewName);
        for (Map.Entry<String, String> entry : section.itemSubcategories.entrySet()) {
            if (entry.getKey().startsWith(categoryKey + ":") && entry.getValue().equals(oldName)) {
                entry.setValue(cleanNewName);
            }
        }
        LOGGER.info("[Landbridge Subcategories] renameSubcategory type={} categoryKey={} oldName={} newName={}",
                type, categoryKey, oldName, cleanNewName);
        save();
    }

    public static void removeSubcategory(String type, int categoryId, String name) {
        removeSubcategory(type, Integer.toString(categoryId), name);
    }

    public static void removeSubcategory(String type, String categoryKey, String name) {
        Section section = section(type);
        List<String> names = section.categorySubcategories.computeIfAbsent(categoryKey, ignored -> new ArrayList<>());
        if (names.remove(name)) {
            String fallback = names.isEmpty() ? GENERAL : names.get(0);
            for (Map.Entry<String, String> entry : section.itemSubcategories.entrySet()) {
                if (entry.getKey().startsWith(categoryKey + ":") && entry.getValue().equals(name)) {
                    entry.setValue(fallback);
                }
            }
            LOGGER.info("[Landbridge Subcategories] removeSubcategory type={} categoryKey={} name={} fallback={}",
                    type, categoryKey, name, fallback);
            save();
        }
    }

    public static void removeCategory(String type, String categoryKey) {
        Section section = section(type);
        boolean changed = section.categorySubcategories.remove(categoryKey) != null;
        List<String> removedItems = new ArrayList<>();
        for (String itemKey : new ArrayList<>(section.itemSubcategories.keySet())) {
            if (itemKey.startsWith(categoryKey + ":")) {
                section.itemSubcategories.remove(itemKey);
                removedItems.add(itemKey);
                changed = true;
            }
        }

        if (changed) {
            LOGGER.info("[Landbridge Subcategories] removeCategory type={} categoryKey={} removedItems={}",
                    type, categoryKey, removedItems.size());
            save();
        }
    }

    public static void renameCategory(String type, String oldCategoryKey, String newCategoryKey) {
        if (oldCategoryKey == null
                || newCategoryKey == null
                || oldCategoryKey.equals(newCategoryKey)) {
            return;
        }

        Section section = section(type);
        boolean changed = false;
        List<String> oldFolders = section.categorySubcategories.remove(oldCategoryKey);
        if (oldFolders != null) {
            section.categorySubcategories.put(newCategoryKey, oldFolders);
            changed = true;
        }

        Map<String, String> migratedItems = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : new ArrayList<>(section.itemSubcategories.entrySet())) {
            if (entry.getKey().startsWith(oldCategoryKey + ":")) {
                String suffix = entry.getKey().substring(oldCategoryKey.length());
                migratedItems.put(newCategoryKey + suffix, entry.getValue());
                section.itemSubcategories.remove(entry.getKey());
                changed = true;
            }
        }
        section.itemSubcategories.putAll(migratedItems);

        if (changed) {
            LOGGER.info("[Landbridge Subcategories] renameCategory type={} oldKey={} newKey={} migratedItems={}",
                    type, oldCategoryKey, newCategoryKey, migratedItems.size());
            save();
        }
    }

    public static void retainCategories(String type, Set<String> activeCategoryKeys) {
        if (activeCategoryKeys == null || activeCategoryKeys.isEmpty()) {
            return;
        }

        Section section = section(type);
        boolean changed = false;
        List<String> removedCategories = new ArrayList<>();
        for (String categoryKey : new ArrayList<>(section.categorySubcategories.keySet())) {
            if (!activeCategoryKeys.contains(categoryKey)) {
                section.categorySubcategories.remove(categoryKey);
                removedCategories.add(categoryKey);
                changed = true;
            }
        }

        int removedItems = 0;
        for (String itemKey : new ArrayList<>(section.itemSubcategories.keySet())) {
            int separator = itemKey.lastIndexOf(':');
            if (separator <= 0) {
                continue;
            }

            String categoryKey = itemKey.substring(0, separator);
            if (!activeCategoryKeys.contains(categoryKey)) {
                section.itemSubcategories.remove(itemKey);
                removedItems++;
                changed = true;
            }
        }

        if (changed) {
            LOGGER.info("[Landbridge Subcategories] retainCategories type={} removedCategories={} removedItems={}",
                    type, removedCategories, removedItems);
            save();
        }
    }

    public static String getItemSubcategory(String type, int itemId) {
        return getItemSubcategory(type, "", itemId);
    }

    public static String getItemSubcategory(String type, String categoryKey, int itemId) {
        Section section = section(type);
        String itemKey = itemKey(categoryKey, itemId);
        String value = section.itemSubcategories.get(itemKey);
        if ((value == null || value.isBlank()) && categoryKey.isEmpty()) {
            value = section.itemSubcategories.get(Integer.toString(itemId));
        }
        String fallback = defaultSubcategory(section, categoryKey);
        LOGGER.debug("[Landbridge Subcategories] getItemSubcategory type={} categoryKey={} itemId={} -> {}",
                type, categoryKey, itemId, value == null || value.isBlank() ? fallback : value);
        return value == null || value.isBlank() ? fallback : value;
    }

    public static boolean hasItemAssignment(String type, String categoryKey, int itemId) {
        Section section = section(type);
        boolean assigned = section.itemSubcategories.containsKey(itemKey(categoryKey, itemId));
        LOGGER.debug("[Landbridge Subcategories] hasItemAssignment type={} categoryKey={} itemId={} -> {}",
                type, categoryKey, itemId, assigned);
        return assigned;
    }

    public static void assignItem(String type, int categoryId, int itemId, String subcategory) {
        assignItem(type, Integer.toString(categoryId), itemId, subcategory);
    }

    public static void assignItem(String type, String categoryKey, int itemId, String subcategory) {
        String cleanName = cleanName(subcategory);
        if (cleanName.isEmpty()) {
            cleanName = GENERAL;
        }

        addSubcategory(type, categoryKey, cleanName);
        section(type).itemSubcategories.put(itemKey(categoryKey, itemId), cleanName);
        LOGGER.info("[Landbridge Subcategories] assignItem type={} categoryKey={} itemId={} subcategory={}",
                type, categoryKey, itemId, cleanName);
        save();
    }

    private static Section section(String type) {
        load();
        return "dialog".equals(type) ? data.dialogs : data.quests;
    }

    private static void load() {
        try {
            if (!Files.exists(PATH)) {
                Files.createDirectories(PATH.getParent());
                data = new Data();
                save();
                modifiedTime = Files.getLastModifiedTime(PATH).toMillis();
                LOGGER.info("[Landbridge Subcategories] Created new store at {}", PATH);
                return;
            }

            long currentModifiedTime = Files.getLastModifiedTime(PATH).toMillis();
            if (data != null && modifiedTime == currentModifiedTime) {
                return;
            }

            try (Reader reader = Files.newBufferedReader(PATH)) {
                Data loaded = GSON.fromJson(reader, Data.class);
                data = loaded != null ? loaded : new Data();
                data.ensure();
                modifiedTime = currentModifiedTime;
                LOGGER.info("[Landbridge Subcategories] Loaded store from {}", PATH);
            }
        } catch (IOException exception) {
            LOGGER.error("[Landbridge CustomNPC Subcategories] Failed to load {}", PATH, exception);
            data = data != null ? data : new Data();
        }
    }

    private static void save() {
        try {
            if (data == null) {
                data = new Data();
            }

            data.ensure();
            Files.createDirectories(PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(PATH)) {
                GSON.toJson(data, writer);
            }
            modifiedTime = Files.getLastModifiedTime(PATH).toMillis();
            LOGGER.info("[Landbridge Subcategories] Saved store to {}", PATH);
        } catch (IOException exception) {
            LOGGER.error("[Landbridge CustomNPC Subcategories] Failed to save {}", PATH, exception);
        }
    }

    private static String cleanName(String name) {
        return name == null ? "" : name.trim();
    }

    private static String itemKey(String categoryKey, int itemId) {
        return categoryKey == null || categoryKey.isBlank()
                ? Integer.toString(itemId)
                : categoryKey + ":" + itemId;
    }

    private static String defaultSubcategory(Section section, String categoryKey) {
        if (categoryKey != null && !categoryKey.isBlank()) {
            List<String> names = section.categorySubcategories.get(categoryKey);
            if (names != null && !names.isEmpty()) {
                return names.get(0);
            }
        }
        return GENERAL;
    }

    private static final class Data {
        Section quests = new Section();
        Section dialogs = new Section();

        void ensure() {
            if (quests == null) {
                quests = new Section();
            }
            if (dialogs == null) {
                dialogs = new Section();
            }
            quests.ensure();
            dialogs.ensure();
        }
    }

    private static final class Section {
        Map<String, List<String>> categorySubcategories = new LinkedHashMap<>();
        Map<String, String> itemSubcategories = new LinkedHashMap<>();

        void ensure() {
            if (categorySubcategories == null) {
                categorySubcategories = new LinkedHashMap<>();
            }
            if (itemSubcategories == null) {
                itemSubcategories = new LinkedHashMap<>();
            }
        }
    }
}
