package com.revokers.bazzar.shop.gui;

import com.revokers.bazzar.shop.model.Category;
import com.revokers.bazzar.shop.model.ShopItem;
import com.revokers.bazzar.shop.model.ShopRepository;
import com.revokers.bazzar.shop.util.Format;
import com.revokers.bazzar.util.Menu;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

public final class ItemDetailGUI extends AbstractShopGui {

    public static final int ROWS = 6;
    public static final int COLUMNS = 9;
    public static final int MAX_QUANTITY = 64;

    public static final int SLOT_HOME = 0;
    public static final int SLOT_BACK = 8;
    private static final int SLOT_TITLE = 4;

    public static final int SELL_1 = 9;
    public static final int SELL_10 = 18;
    public static final int SELL_64 = 27;
    public static final int SELL_ALL = 36;

    public static final int BUY_1 = 17;
    public static final int BUY_10 = 26;
    public static final int BUY_64 = 35;
    public static final int BUY_SELECTED = 44;

    public static final int QTY_MINUS_10 = 12;
    public static final int QTY_MINUS_1 = 21;
    public static final int QTY_PLUS_1 = 23;
    public static final int QTY_PLUS_10 = 14;

    public static final int ICON_SLOT = 22;
    private static final int INFO_TOP = 13;
    private static final int INFO_BOTTOM = 31;

    public static final int BUY_STACK_START = 47;
    public static final int BUY_STACK_COUNT = 5;

    private static final Material RED_WOOL = Material.RED_WOOL;
    private static final Material GREEN_WOOL = Material.GREEN_WOOL;
    private static final Material RED_CONCRETE = Material.RED_CONCRETE;
    private static final Material GREEN_CONCRETE = Material.GREEN_CONCRETE;

    private final ShopItem item;
    private final Category category;
    private final int page;
    private final int quantity;

    private ItemDetailGUI(JavaPlugin plugin, ShopRepository repository, ShopItem item,
                          Category category, int page, int quantity) {
        super(plugin, repository, ROWS * COLUMNS, "Detail \u2014 " + item.displayName());
        this.item = item;
        this.category = category;
        this.page = page;
        this.quantity = quantity;

        set(SLOT_HOME, button(Material.COMPASS, Menu.title("Home"), List.of(Menu.deserialize("<gray>Return to the shop home</gray>"))));
        set(SLOT_BACK, button(Material.OAK_DOOR, Menu.title("Back to Category"), new ArrayList<>()));
        set(SLOT_TITLE, button(item.material(), Menu.title(item.displayName()), new ArrayList<>()));

        set(SELL_1, button(RED_WOOL, Menu.title("Sell 1", "#f87171", "#ef4444"),
                List.of(Menu.deserialize("<gray>Click to sell one</gray>"))));
        set(SELL_10, button(RED_WOOL, Menu.title("Sell 10", "#f87171", "#ef4444"),
                List.of(Menu.deserialize("<gray>Click to sell ten</gray>"))));
        set(SELL_64, button(RED_WOOL, Menu.title("Sell 64", "#f87171", "#ef4444"),
                List.of(Menu.deserialize("<gray>Click to sell a full stack</gray>"))));
        set(SELL_ALL, button(RED_CONCRETE, Menu.title("Sell All", "#fca5a5", "#dc2626"),
                List.of(Menu.deserialize("<gray>Sell every</gray> <yellow>" + item.displayName()
                        + "</yellow> <gray>you own</gray>"))));

        set(BUY_1, button(GREEN_WOOL, Menu.title("Buy 1", "#4ade80", "#22c55e"),
                List.of(Menu.deserialize("<gray>Click to buy one</gray>"))));
        set(BUY_10, button(GREEN_WOOL, Menu.title("Buy 10", "#4ade80", "#22c55e"),
                List.of(Menu.deserialize("<gray>Click to buy ten</gray>"))));
        set(BUY_64, button(GREEN_WOOL, Menu.title("Buy 64", "#4ade80", "#22c55e"),
                List.of(Menu.deserialize("<gray>Click to buy a full stack</gray>"))));
        set(BUY_SELECTED, button(GREEN_CONCRETE, Menu.title("Buy Selected", "#86efac", "#16a34a"),
                List.of(Menu.deserialize("<gray>Buy</gray> <yellow>" + quantity + "</yellow>"
                        + " <gray>for</gray> <gold>$" + Format.price(item.buy() * quantity) + "</gold>"))));

        set(QTY_MINUS_10, button(RED_WOOL, Menu.title("-10", "#f87171", "#ef4444"),
                List.of(Menu.deserialize("<gray>Decrease by 10</gray>"))));
        set(QTY_MINUS_1, button(RED_WOOL, Menu.title("-1", "#f87171", "#ef4444"),
                List.of(Menu.deserialize("<gray>Decrease by 1</gray>"))));
        set(QTY_PLUS_1, button(GREEN_WOOL, Menu.title("+1", "#4ade80", "#22c55e"),
                List.of(Menu.deserialize("<gray>Increase by 1</gray>"))));
        set(QTY_PLUS_10, button(GREEN_WOOL, Menu.title("+10", "#4ade80", "#22c55e"),
                List.of(Menu.deserialize("<gray>Increase by 10</gray>"))));

        ItemStack icon = new ItemStack(item.material());
        icon.editMeta(meta -> meta.displayName(Menu.title(item.displayName())));
        set(ICON_SLOT, icon);

        set(INFO_TOP, button(Material.PAPER, Menu.title(item.displayName()),
                List.of(Menu.deserialize("<green>Buy:</green> <gold>$" + Format.price(item.buy()) + "</gold>"),
                        Menu.deserialize("<red>Sell:</red> <gold>$" + Format.price(item.sell()) + "</gold>"))));

        set(INFO_BOTTOM, button(Material.PAPER, Menu.title("Selected quantity: " + quantity),
                List.of(Menu.deserialize("<gray>Total buy cost:</gray> <gold>$"
                                + Format.price(item.buy() * quantity) + "</gold>"),
                        Menu.deserialize("<dark_gray>\u2022</dark_gray> <gray>Middle-click the icon to sell all</gray>"))));

        for (int slot = 1; slot < inventory.getSize(); slot++) {
            if (inventory.getItem(slot) == null) {
                boolean leftColumn = slot % COLUMNS == 0;
                boolean rightColumn = slot % COLUMNS == COLUMNS - 1;
                Material fill = leftColumn ? Material.RED_STAINED_GLASS_PANE
                        : rightColumn ? Material.GREEN_STAINED_GLASS_PANE
                        : Material.GRAY_STAINED_GLASS_PANE;
                inventory.setItem(slot, filler(fill));
            }
        }

        long stack = item.stackSize();
        for (int i = 0; i < BUY_STACK_COUNT; i++) {
            int slot = BUY_STACK_START + i;
            if (slot >= inventory.getSize()) break;
            int stacks = i + 1;
            long amount = Math.min(Integer.MAX_VALUE, stack * stacks);
            List<Component> lore = new ArrayList<>();
            lore.add(Menu.deserialize("<gray>Items:</gray> <yellow>" + Format.price(amount) + "</yellow>"));
            lore.add(Menu.deserialize("<gray>Cost:</gray> <gold>$" + Format.price(item.buy() * amount) + "</gold>"));
            inventory.setItem(slot, button(GREEN_CONCRETE,
                    Menu.title("Buy " + stacks + " stack" + (stacks > 1 ? "s" : ""), "#86efac", "#16a34a"), lore));
        }
    }

    public static void open(Player player, JavaPlugin plugin, ShopRepository repository,
                            ShopItem item, Category category, int page, int quantity) {
        ItemDetailGUI gui = new ItemDetailGUI(plugin, repository, item, category, page, quantity);
        player.openInventory(gui.getInventory());
    }

    public ShopItem getItem() {
        return item;
    }

    public int getQuantity() {
        return quantity;
    }

    public Category getCategory() {
        return category;
    }

    public int getPage() {
        return page;
    }
}