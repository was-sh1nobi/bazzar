package com.revokers.bazzar.shop.listener;

import com.revokers.bazzar.api.BackendClient;
import com.revokers.bazzar.shop.gui.AbstractShopGui;
import com.revokers.bazzar.shop.gui.CategoryGUI;
import com.revokers.bazzar.shop.gui.CategoryItemsGUI;
import com.revokers.bazzar.shop.gui.ItemDetailGUI;
import com.revokers.bazzar.shop.model.Category;
import com.revokers.bazzar.shop.model.ShopItem;
import com.revokers.bazzar.shop.model.ShopRepository;
import com.revokers.bazzar.shop.service.ShopService;
import com.revokers.bazzar.util.Messages;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.java.JavaPlugin;

public final class ShopListener implements Listener {

    private final JavaPlugin plugin;
    private final ShopRepository repository;
    private final ShopService service;
    private final BackendClient backend;

    public ShopListener(JavaPlugin plugin, ShopRepository repository, ShopService service, BackendClient backend) {
        this.plugin = plugin;
        this.repository = repository;
        this.service = service;
        this.backend = backend;
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof AbstractShopGui) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (!(holder instanceof AbstractShopGui)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() == null) return;
        if (event.getClickedInventory().getHolder() != holder) return;

        if (holder instanceof CategoryGUI gui) {
            handleCategory(player, gui, event.getSlot());
        } else if (holder instanceof CategoryItemsGUI gui) {
            handleCategoryItems(player, gui, event.getSlot());
        } else if (holder instanceof ItemDetailGUI gui) {
            handleItemDetail(player, gui, event.getSlot(), event.getClick());
        }
    }

    private void openHome(Player player) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            double balance;
            try {
                balance = backend.getBalance(player.getUniqueId());
            } catch (Exception e) {
                Bukkit.getScheduler().runTask(plugin,
                        () -> player.sendMessage(Messages.backendUnreachable(e.getMessage())));
                return;
            }
            double bal = balance;
            Bukkit.getScheduler().runTask(plugin,
                    () -> CategoryGUI.open(player, plugin, repository, bal));
        });
    }

    private void handleCategory(Player player, CategoryGUI gui, int slot) {
        Category category = gui.categoryAt(slot);
        if (category != null) {
            CategoryItemsGUI.open(player, plugin, repository, category, 0);
        }
    }

    private void handleCategoryItems(Player player, CategoryItemsGUI gui, int slot) {
        ShopItem item = gui.itemAt(slot);
        if (item != null) {
            ItemDetailGUI.open(player, plugin, repository, item, gui.getCategory(), gui.getPage(), 1);
            return;
        }
        if (slot == CategoryItemsGUI.SLOT_CLOSE || slot == CategoryItemsGUI.SLOT_CLOSE2) {
            player.closeInventory();
        } else if (slot == CategoryItemsGUI.SLOT_HOME || slot == CategoryItemsGUI.SLOT_BACK) {
            openHome(player);
        } else if (slot == CategoryItemsGUI.SLOT_PREV && gui.getPage() > 0) {
            CategoryItemsGUI.open(player, plugin, repository, gui.getCategory(), gui.getPage() - 1);
        } else if (slot == CategoryItemsGUI.SLOT_NEXT && gui.getPage() < gui.getLastPage()) {
            CategoryItemsGUI.open(player, plugin, repository, gui.getCategory(), gui.getPage() + 1);
        }
    }

    private void handleItemDetail(Player player, ItemDetailGUI gui, int slot, ClickType click) {
        ShopItem item = gui.getItem();
        int qty = gui.getQuantity();

        if (slot == ItemDetailGUI.ICON_SLOT && click == ClickType.MIDDLE) {
            service.sellAll(player, item);
            return;
        }

        if (slot < ItemDetailGUI.BUY_STACK_START) {
            switch (slot) {
                case ItemDetailGUI.SLOT_HOME -> openHome(player);
                case ItemDetailGUI.SLOT_BACK -> CategoryItemsGUI.open(player, plugin, repository,
                        gui.getCategory(), gui.getPage());
                case ItemDetailGUI.SELL_1 -> service.sell(player, item, 1);
                case ItemDetailGUI.SELL_10 -> service.sell(player, item, 10);
                case ItemDetailGUI.SELL_64 -> service.sell(player, item, 64);
                case ItemDetailGUI.SELL_ALL -> service.sellAll(player, item);
                case ItemDetailGUI.BUY_1 -> service.buy(player, item, 1);
                case ItemDetailGUI.BUY_10 -> service.buy(player, item, 10);
                case ItemDetailGUI.BUY_64 -> service.buy(player, item, 64);
                case ItemDetailGUI.BUY_SELECTED -> service.buy(player, item, qty);
                case ItemDetailGUI.QTY_MINUS_10 -> reopenQty(player, gui, Math.max(1, qty - 10));
                case ItemDetailGUI.QTY_MINUS_1 -> reopenQty(player, gui, Math.max(1, qty - 1));
                case ItemDetailGUI.QTY_PLUS_1 -> reopenQty(player, gui, Math.min(ItemDetailGUI.MAX_QUANTITY, qty + 1));
                case ItemDetailGUI.QTY_PLUS_10 -> reopenQty(player, gui, Math.min(ItemDetailGUI.MAX_QUANTITY, qty + 10));
                default -> {
                }
            }
            return;
        }

        int stackIndex = slot - ItemDetailGUI.BUY_STACK_START;
        if (stackIndex >= 0 && stackIndex < ItemDetailGUI.BUY_STACK_COUNT) {
            service.buyStack(player, item, stackIndex + 1);
        }
    }

    private void reopenQty(Player player, ItemDetailGUI gui, int qty) {
        ItemDetailGUI.open(player, plugin, repository, gui.getItem(), gui.getCategory(), gui.getPage(), qty);
    }
}