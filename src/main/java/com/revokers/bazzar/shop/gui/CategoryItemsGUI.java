package com.revokers.bazzar.shop.gui;

import com.revokers.bazzar.shop.model.Category;
import com.revokers.bazzar.shop.model.ShopItem;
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

public final class CategoryItemsGUI extends AbstractShopGui {

    public static final int ROWS = 6;
    public static final int COLUMNS = 9;
    public static final int ITEM_START = 9;
    public static final int PAGE_SIZE = 27;

    public static final int SLOT_HOME = 0;
    public static final int SLOT_CLOSE = 8;
    public static final int SLOT_BACK = 45;
    public static final int SLOT_PREV = 46;
    public static final int SLOT_NEXT = 50;
    private static final int SLOT_INFO = 48;
    public static final int SLOT_CLOSE2 = 53;

    private static final Material BORDER = Material.GRAY_STAINED_GLASS_PANE;
    private static final Material ITEM_BG = Material.BLACK_STAINED_GLASS_PANE;

    private final Category category;
    private final int page;
    private final int lastPage;
    private final Map<Integer, ShopItem> slotItems = new HashMap<>();

    private CategoryItemsGUI(JavaPlugin plugin, ShopRepository repository, Category category, int page) {
        super(plugin, repository, ROWS * COLUMNS, "\u25C8 " + category.getDisplayName());
        this.category = category;
        this.page = page;
        this.lastPage = repository.pageCount(category, PAGE_SIZE) - 1;

        fillRow(0, COLUMNS, BORDER);
        set(SLOT_HOME, button(Material.COMPASS, Menu.title("Home"), List.of(Menu.deserialize("<gray>Return to the shop home</gray>"))));
        set(SLOT_CLOSE, button(Material.BARRIER, Menu.title("Close"), new ArrayList<>()));

        List<ShopItem> items = repository.itemsForPage(category, page, PAGE_SIZE);
        for (int i = 0; i < Math.min(items.size(), PAGE_SIZE); i++) {
            ShopItem item = items.get(i);
            int slot = ITEM_START + i;
            slotItems.put(slot, item);

            List<Component> lore = new ArrayList<>();
            lore.add(Menu.deserialize("<green>Buy:</green> <gold>$" + Format.price(item.buy())
                    + "</gold> <dark_gray>\u2502</dark_gray> <red>Sell:</red> <gold>$"
                    + Format.price(item.sell()) + "</gold>"));
            lore.add(Component.empty());
            lore.add(Menu.deserialize("<yellow>\u25B8</yellow> <gray>Click to open details</gray>"));
            set(slot, button(item.material(), Menu.title(item.displayName()), lore));
        }

        for (int i = ITEM_START; i < ITEM_START + PAGE_SIZE; i++) {
            if (inventory.getItem(i) == null) {
                inventory.setItem(i, filler(ITEM_BG));
            }
        }

        fillRow(4, COLUMNS, BORDER);
        fillRow(5, COLUMNS, BORDER);

        boolean hasPrev = page > 0;
        boolean hasNext = page < lastPage;
        set(SLOT_BACK, button(Material.OAK_DOOR, Menu.title("Back to Categories"), new ArrayList<>()));
        set(SLOT_PREV, button(hasPrev ? Material.ARROW : Material.GRAY_DYE,
                Menu.title(hasPrev ? "Previous" : "No previous page", hasPrev ? "#a78bfa" : "#6b7280", "#6366f1"), new ArrayList<>()));
        set(SLOT_NEXT, button(hasNext ? Material.ARROW : Material.GRAY_DYE,
                Menu.title(hasNext ? "Next" : "No next page", hasNext ? "#a78bfa" : "#6b7280", "#6366f1"), new ArrayList<>()));
        set(SLOT_INFO, button(Material.PAPER,
                Menu.title("Page " + (page + 1) + " / " + (lastPage + 1)),
                List.of(Menu.deserialize("<gray>Browsing</gray> <yellow>" + category.getDisplayName() + "</yellow>"))));
        set(SLOT_CLOSE2, button(Material.BARRIER, Menu.title("Close"), new ArrayList<>()));
    }

    public static void open(Player player, JavaPlugin plugin, ShopRepository repository,
                            Category category, int page) {
        CategoryItemsGUI gui = new CategoryItemsGUI(plugin, repository, category, page);
        player.openInventory(gui.getInventory());
    }

    public ShopItem itemAt(int slot) {
        return slotItems.get(slot);
    }

    public Category getCategory() {
        return category;
    }

    public int getPage() {
        return page;
    }

    public int getLastPage() {
        return lastPage;
    }
}