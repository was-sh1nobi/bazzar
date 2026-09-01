package com.revokers.bazzar.shop.model;

import org.bukkit.Material;

import java.util.Locale;

public record ShopItem(String id, Material material, Category category, double buy, double sell) {

    public String displayName() {
        StringBuilder sb = new StringBuilder();
        String[] words = material.name().toLowerCase(Locale.ROOT).split("_");
        for (String word : words) {
            if (!word.isEmpty()) {
                sb.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1)).append(' ');
            }
        }
        String title = sb.toString().trim();
        return (id != null && !id.isBlank()) ? id : title;
    }

    public int stackSize() {
        return Math.max(1, material.getMaxStackSize());
    }
}