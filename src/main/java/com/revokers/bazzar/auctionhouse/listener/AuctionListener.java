package com.revokers.bazzar.auctionhouse.listener;

import com.revokers.bazzar.auctionhouse.gui.AuctionHouseGui;
import com.revokers.bazzar.auctionhouse.model.Listing;
import com.revokers.bazzar.auctionhouse.service.AuctionService;
import com.revokers.bazzar.util.Messages;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.InventoryHolder;

public final class AuctionListener implements Listener {

    private final AuctionService service;

    public AuctionListener(AuctionService service) {
        this.service = service;
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof AuctionHouseGui) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof AuctionHouseGui) {
            service.stopPolling((Player) event.getPlayer());
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (!(holder instanceof AuctionHouseGui gui)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() == null) return;
        if (event.getClickedInventory().getHolder() != holder) return;

        int slot = event.getSlot();

        // Upper area: left-click buys (home), right-click retrieves (in-sale).
        if (slot >= AuctionHouseGui.ITEM_START && slot < AuctionHouseGui.ITEM_END) {
            Listing listing = gui.listingAt(slot);
            if (listing == null) return;
            if (gui.getScreen() == AuctionHouseGui.Screen.HOME) {
                if (event.getClick() == ClickType.RIGHT) {
                    player.sendMessage(Messages.info("Left-click a listing to buy it."));
                } else {
                    service.buy(player, listing);
                }
            } else if (gui.getScreen() == AuctionHouseGui.Screen.IN_SALE) {
                if (event.getClick() == ClickType.RIGHT) {
                    service.retrieve(player, listing);
                } else {
                    player.sendMessage(Messages.ahRetrieveHint());
                }
            } else {
                player.sendMessage(Messages.info("This is a history record."));
            }
            return;
        }

        switch (slot) {
            case AuctionHouseGui.IN_SALE -> service.openActive(player);
            case AuctionHouseGui.BOUGHT -> service.openBought(player);
            case AuctionHouseGui.HISTORY -> service.openHistory(player);
            case AuctionHouseGui.STATS ->
                    player.sendMessage(Messages.info("Coming soon."));
            case AuctionHouseGui.PREV, AuctionHouseGui.NEXT ->
                    player.sendMessage(Messages.info("Only the first page is displayed."));
            default -> {
            }
        }
    }
}