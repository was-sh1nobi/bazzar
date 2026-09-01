package com.revokers.bazzar.auctionhouse.gui;

import com.revokers.bazzar.auctionhouse.model.Listing;
import com.revokers.bazzar.shop.util.Format;
import com.revokers.bazzar.util.Menu;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Auction House inventory. The first five rows (slots 0..44) are filled with
 * the fetched listings; the bottom row (45..53) hosts the control bar.
 */
public final class AuctionHouseGui implements InventoryHolder {

    public static final int ROWS = 6;
    public static final int COLUMNS = 9;

    public static final int ITEM_START = 0;
    public static final int ITEM_END = (ROWS - 1) * COLUMNS; // exclusive

    public static final int HISTORY = 45;
    public static final int IN_SALE = 46;
    public static final int BOUGHT = 47;
    public static final int STATS = 48;
    public static final int BALANCE = 49;
    public static final int PREV = 50;
    public static final int NEXT = 53;

    private static final Material FILL = Material.GRAY_STAINED_GLASS_PANE;
    private static final Material EMPTY = Material.BLACK_STAINED_GLASS_PANE;

    public enum Screen {
        HOME("Auction House"),
        BOUGHT("Bought Items"),
        IN_SALE("In-Sale Items"),
        HISTORY("History");

        private final String title;

        Screen(String title) {
            this.title = title;
        }

        public String title() {
            return title;
        }
    }

    private final Screen screen;
    private final List<Listing> listings;
    private final double balance;
    private final Inventory inventory;
    private final Map<Integer, Listing> slotListings = new HashMap<>();

    private AuctionHouseGui(JavaPlugin plugin, Screen screen, List<Listing> listings, double balance) {
        this.screen = screen;
        this.listings = listings;
        this.balance = balance;
        this.inventory = Bukkit.createInventory(this, ROWS * COLUMNS, Component.text(screen.title()));

        for (int i = 0; i < listings.size() && ITEM_START + i < ITEM_END; i++) {
            Listing listing = listings.get(i);
            int slot = ITEM_START + i;
            slotListings.put(slot, listing);

            List<Component> lore = new ArrayList<>();
            if (screen == Screen.HOME && listing.sellerName() != null && !listing.sellerName().isBlank()) {
                lore.add(Menu.deserialize("<gray>Seller:</gray> <yellow>" + listing.sellerName() + "</yellow>"));
            }
            lore.add(Menu.deserialize("<gray>Amount:</gray> <yellow>" + listing.amount() + "</yellow>"));
            lore.add(Menu.deserialize("<gray>Price:</gray> <gold>$" + Format.price(listing.totalPrice()) + "</gold>"));
            if (screen == Screen.HOME) {
                lore.add(Component.empty());
                lore.add(Menu.deserialize("<green>\u25B8</green> <gray>Left-click to buy</gray>"));
            }
            if (screen == Screen.IN_SALE) {
                lore.add(Component.empty());
                lore.add(Menu.deserialize("<yellow>\u25B8</yellow> <gray>Right-click to retrieve</gray>"));
            }

            ItemStack stack = new ItemStack(listing.material(), Math.max(1, Math.min(64, listing.amount())));
            stack.editMeta(meta -> {
                meta.displayName(Menu.title(Format.titleCase(listing.material().name())
                        + " \u00d7 " + listing.amount()));
                meta.lore(lore);
            });
            inventory.setItem(slot, stack);
        }

        for (int i = ITEM_START; i < ITEM_END; i++) {
            if (inventory.getItem(i) == null) {
                inventory.setItem(i, filler(EMPTY));
            }
        }

        drawBottomBar();
    }

    private void drawBottomBar() {
        set(HISTORY, button(Material.BOOK, Menu.title("History"), List.of(Menu.deserialize("<gray>Past activity</gray>"))));
        set(IN_SALE, button(Material.RED_TERRACOTTA, Menu.title("In-Sale Items"), List.of(Menu.deserialize("<gray>Your live listings</gray>"))));
        set(BOUGHT, button(Material.EMERALD, Menu.title("Bought Items"), List.of(Menu.deserialize("<gray>Items you purchased</gray>"))));
        set(STATS, button(Material.PAPER, Menu.title("Stats"), List.of(Menu.deserialize("<gray>Shop statistics</gray>"))));
        set(BALANCE, button(Material.GOLD_INGOT, Menu.title("Balance: $" + Format.price(balance), "#fbbf24", "#f59e0b"),
                List.of(Menu.deserialize("<gray>Your server-side balance</gray>"))));

        for (int slot = ITEM_START; slot < ROWS * COLUMNS; slot++) {
            if (inventory.getItem(slot) == null) {
                inventory.setItem(slot, filler(FILL));
            }
        }

        set(PREV, button(Material.ARROW, Menu.title("Previous Page"), List.of(Menu.deserialize("<gray>First page only</gray>"))));
        set(NEXT, button(Material.ARROW, Menu.title("Next Page"), List.of(Menu.deserialize("<gray>First page only</gray>"))));
    }

    public static void open(Player player, JavaPlugin plugin, Screen screen, List<Listing> listings, double balance) {
        player.openInventory(new AuctionHouseGui(plugin, screen, listings, balance).inventory);
    }

    public Listing listingAt(int slot) {
        return slotListings.get(slot);
    }

    public Screen getScreen() {
        return screen;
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