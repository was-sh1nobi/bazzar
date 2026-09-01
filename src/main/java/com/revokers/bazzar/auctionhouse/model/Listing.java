package com.revokers.bazzar.auctionhouse.model;

import org.bukkit.Material;

/**
 * A single auction-house listing delivered by the backend API.
 */
public record Listing(String id, String sellerName, String materialName, int amount, double price) {

    /**
     * Resolves the material from the backend-provided name, falling back to PAPER.
     */
    public Material material() {
        Material m = Material.matchMaterial(materialName);
        return m == null ? Material.PAPER : m;
    }

    /**
     * Total value of the listing (price is per-unit).
     */
    public double totalPrice() {
        return price * amount;
    }
}