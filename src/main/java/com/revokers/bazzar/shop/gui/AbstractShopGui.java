package com.revokers.bazzar.shop.gui;

import com.revokers.bazzar.shop.model.ShopRepository;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public abstract class AbstractShopGui implements InventoryHolder {

    protected final JavaPlugin plugin;
    protected final ShopRepository repository;
    protected final Inventory inventory;

    protected AbstractShopGui(JavaPlugin plugin, ShopRepository repository, int size, String title) {
        this.plugin = plugin;
        this.repository = repository;
        this.inventory = Bukkit.createInventory(this, size, Component.text(title));
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    protected void set(int slot, ItemStack item) {
        inventory.setItem(slot, item);
    }

    protected void fill(int from, int to, Material material) {
        for (int i = from; i < to; i++) {
            if (inventory.getItem(i) == null) {
                inventory.setItem(i, filler(material));
            }
        }
    }

    protected void fillRow(int row, int columns, Material material) {
        int from = row * columns;
        for (int i = from; i < from + columns; i++) {
            inventory.setItem(i, filler(material));
        }
    }

    protected static ItemStack filler(Material material) {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> meta.displayName(Component.text(" ")));
        return item;
    }

    protected static ItemStack button(Material material, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> {
            meta.displayName(name);
            meta.lore(lore);
        });
        return item;
    }
}