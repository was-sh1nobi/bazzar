package com.revokers.bazzar.shop.gui;

import com.revokers.bazzar.shop.model.Category;
import com.revokers.bazzar.shop.model.ShopRepository;
import com.revokers.bazzar.shop.util.Format;
import com.revokers.bazzar.util.Menu;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class CategoryGUI extends AbstractShopGui {

    public static final int ROWS = 5;
    public static final int COLUMNS = 9;

    private static final int[] CATEGORY_SLOTS = {25, 19, 13, 23, 20, 21, 31, 24};
    private static final int INFO_SLOT = 22;
    private static final Material BORDER = Material.GRAY_STAINED_GLASS_PANE;
    private static final Material TILE = Material.BLACK_STAINED_GLASS_PANE;

    private final Map<Integer, Category> slotCategories = new HashMap<>();

    private CategoryGUI(JavaPlugin plugin, ShopRepository repository, double balance) {
        super(plugin, repository, ROWS * COLUMNS, "\u2745 Shop Home");

        for (int i = 0; i < COLUMNS; i++) {
            set(i, filler(BORDER));
            set((ROWS - 1) * COLUMNS + i, filler(BORDER));
        }

        Category[] categories = Category.values();
        for (int i = 0; i < CATEGORY_SLOTS.length && i < categories.length; i++) {
            int slot = CATEGORY_SLOTS[i];
            Category category = categories[i];
            slotCategories.put(slot, category);

            List<Component> lore = new ArrayList<>();
            lore.add(Menu.deserialize("<gray>Items:</gray> <yellow>" + repository.count(category) + "</yellow>"));
            lore.add(Component.empty());
            lore.add(Menu.deserialize("<green>\u25B8</green> <yellow>Click to browse</yellow>"));
            set(slot, button(category.getIcon(), Menu.title(category.getDisplayName()), lore));
        }

        List<Component> infoLore = new ArrayList<>();
        infoLore.add(Menu.deserialize("<gray>Balance:</gray> <green>$" + Format.price(balance) + "</green>"));
        set(INFO_SLOT, button(Material.EMERALD, Menu.title("Bazzar Shop"), infoLore));
    }

    public static void open(Player player, JavaPlugin plugin, ShopRepository repository, double balance) {
        CategoryGUI gui = new CategoryGUI(plugin, repository, balance);
        player.openInventory(gui.getInventory());
    }

    public Category categoryAt(int slot) {
        return slotCategories.get(slot);
    }
}