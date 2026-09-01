package com.revokers.bazzar.shop.model;

import org.bukkit.Material;

import java.util.Locale;

public enum Category {
    BLOCKS("Blocks", Material.COBBLESTONE, 10),
    FOODS("Foods", Material.APPLE, 3),
    FARMING("Farming", Material.WHEAT, 3),
    DECORATION("Decoration", Material.PAINTING, 3),
    MUSIC("Music", Material.JUKEBOX, 3),
    ORES("Ores", Material.RAW_IRON, 3),
    WORKSTATIONS("Workstations", Material.CRAFTING_TABLE, 3),
    MOB_DROPS("Mob Drops", Material.ROTTEN_FLESH, 3);

    private final String displayName;
    private final Material icon;
    private final int maxPages;

    Category(String displayName, Material icon, int maxPages) {
        this.displayName = displayName;
        this.icon = icon;
        this.maxPages = maxPages;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Material getIcon() {
        return icon;
    }

    public int getMaxPages() {
        return maxPages;
    }

    public static Category fromName(String name) {
        for (Category category : values()) {
            if (category.name().equalsIgnoreCase(name)
                    || category.displayName.equalsIgnoreCase(name)) {
                return category;
            }
        }
        return null;
    }

    public static Category fromNameLocale(String name) {
        return fromName(name == null ? null : name.toUpperCase(Locale.ROOT));
    }
}