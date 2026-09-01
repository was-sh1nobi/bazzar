package com.revokers.bazzar.balance.gui;

import com.revokers.bazzar.shop.util.Format;
import com.revokers.bazzar.util.Menu;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public final class BalanceGui implements InventoryHolder {

    public static final int ROWS = 3;
    public static final int COLUMNS = 9;

    public static final int PAY_SLOT = 11;
    public static final int BALANCE_SLOT = 13;
    public static final int HISTORY_SLOT = 15;

    private static final Material BORDER = Material.GRAY_STAINED_GLASS_PANE;
    private static final Material TILE = Material.BLACK_STAINED_GLASS_PANE;

    private final double balance;
    private final Inventory inventory;

    public BalanceGui(double balance) {
        this.balance = balance;
        this.inventory = Bukkit.createInventory(this, ROWS * COLUMNS, Component.text("\u2745 Balance"));

        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, filler(TILE));
        }
        for (int i = 0; i < COLUMNS; i++) {
            inventory.setItem(i, filler(BORDER));
            inventory.setItem((ROWS - 1) * COLUMNS + i, filler(BORDER));
        }

        set(PAY_SLOT, button(Material.GOLD_INGOT, Menu.title("Pay", "#fbbf24", "#f59e0b"),
                List.of(Menu.deserialize("<gray>Pay another player</gray>"),
                        Menu.deserialize("<dark_gray>Coming soon</dark_gray>"))));
        set(BALANCE_SLOT, button(Material.EMERALD, Menu.title("Balance: $" + Format.price(balance), "#86efac", "#16a34a"),
                List.of(Menu.deserialize("<gray>Your current balance</gray>"),
                        Menu.deserialize("<gray>Click to view</gray>"))));
        set(HISTORY_SLOT, button(Material.BOOK, Menu.title("History", "#93c5fd", "#3b82f6"),
                List.of(Menu.deserialize("<gray>View your transactions</gray>"),
                        Menu.deserialize("<dark_gray>Coming soon</dark_gray>"))));
    }

    public static void open(Player player, double balance) {
        player.openInventory(new BalanceGui(balance).inventory);
    }

    public double getBalance() {
        return balance;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    private void set(int slot, ItemStack item) {
        inventory.setItem(slot, item);
    }

    private static ItemStack filler(Material material) {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> meta.displayName(Component.text(" ")));
        return item;
    }

    private static ItemStack button(Material material, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> {
            meta.displayName(name);
            meta.lore(lore);
        });
        return item;
    }
}
