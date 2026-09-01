package com.revokers.bazzar.auctionhouse.service;

import com.google.gson.JsonObject;
import com.revokers.bazzar.api.BackendClient;
import com.revokers.bazzar.api.BackendClient.ApiException;
import com.revokers.bazzar.api.BackendClient.Page;
import com.revokers.bazzar.auctionhouse.gui.AuctionHouseGui;
import com.revokers.bazzar.auctionhouse.gui.AuctionHouseGui.Screen;
import com.revokers.bazzar.auctionhouse.model.Listing;
import com.revokers.bazzar.provenance.ItemOrigin;
import com.revokers.bazzar.provenance.ProvenanceService;
import com.revokers.bazzar.shop.util.Format;
import com.revokers.bazzar.util.Messages;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Orchestrates the auction house: fetches listings and the player's server-side
 * balance from the backend asynchronously and opens the GUI on the main thread.
 * While the home screen is open, a long-poll loop keeps the feed live.
 */
public final class AuctionService {

    private static final long SELL_COOLDOWN_MS = 1500L;
    private static final double MAX_LISTING_PRICE = 1_000_000_000d;
    private static final int POLL_TIMEOUT_SECONDS = 25;

    private final JavaPlugin plugin;
    private final BackendClient api;
    private final ProvenanceService provenance;
    private final Set<UUID> pendingSells = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> lastSell = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> lastVersion = new ConcurrentHashMap<>();
    private final Set<UUID> polling = ConcurrentHashMap.newKeySet();

    public AuctionService(JavaPlugin plugin, BackendClient api, ProvenanceService provenance) {
        this.plugin = plugin;
        this.api = api;
        this.provenance = provenance;
    }

    /** Opens the home (first page) of the auction house. */
    public void open(Player player) {
        openScreen(player, Screen.HOME, () -> api.fetchFirstPage(player.getUniqueId()));
    }

    /** Opens the player's purchased-items view. */
    public void openBought(Player player) {
        openScreen(player, Screen.BOUGHT, () -> api.fetchBought(player.getUniqueId()));
    }

    /** Opens the player's in-sale / active-listings view. */
    public void openActive(Player player) {
        openScreen(player, Screen.IN_SALE, () -> api.fetchActive(player.getUniqueId()));
    }

    /** Opens the player's history view. */
    public void openHistory(Player player) {
        openScreen(player, Screen.HISTORY, () -> api.fetchHistory(player.getUniqueId()));
    }

    private void openScreen(Player player, Screen screen, Callable<Page> fetch) {
        UUID uuid = player.getUniqueId();
        stopPolling(uuid);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Page page;
            double balance;
            try {
                page = fetch.call();
                balance = api.getBalance(uuid);
            } catch (Exception e) {
                Bukkit.getScheduler().runTask(plugin,
                        () -> player.sendMessage(Messages.backendUnreachable(e.getMessage())));
                return;
            }
            Page result = page;
            double bal = balance;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!player.isOnline()) return;
                lastVersion.put(uuid, result.version());
                AuctionHouseGui.open(player, plugin, screen, result.items(), bal);
                if (screen == Screen.HOME) {
                    startPolling(player);
                }
            });
        });
    }

    /**
     * Long-poll loop: keeps the home feed live while the player is viewing it.
     * A single in-flight request is held by the backend until listings change
     * or the timeout expires, then the GUI is refreshed with the new data.
     */
    private void startPolling(Player player) {
        UUID uuid = player.getUniqueId();
        if (!polling.add(uuid)) return;
        pollLoop(player);
    }

    private void pollLoop(Player player) {
        UUID uuid = player.getUniqueId();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            if (!player.isOnline() || !polling.contains(uuid) || !isViewingAuction(player)) {
                polling.remove(uuid);
                return;
            }
            try {
                int since = lastVersion.getOrDefault(uuid, 0);
                Page page = api.pollFirstPage(uuid, since, POLL_TIMEOUT_SECONDS);
                double balance = api.getBalance(uuid);
                lastVersion.put(uuid, page.version());
                Page result = page;
                double bal = balance;
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline() && isViewingAuction(player) && polling.contains(uuid)) {
                        AuctionHouseGui.open(player, plugin, Screen.HOME, result.items(), bal);
                    }
                    pollLoop(player);
                });
            } catch (Exception e) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline() && polling.contains(uuid) && isViewingAuction(player)) {
                        pollLoop(player);
                    } else {
                        polling.remove(uuid);
                    }
                }, 40L);
            }
        });
    }

    /** Stops the long-poll loop for a player (e.g. when they close the GUI). */
    public void stopPolling(Player player) {
        stopPolling(player.getUniqueId());
    }

    private void stopPolling(UUID uuid) {
        polling.remove(uuid);
    }

    private boolean isViewingAuction(Player player) {
        Inventory inv = player.getOpenInventory().getTopInventory();
        return inv != null && inv.getHolder() instanceof AuctionHouseGui;
    }

    /**
     * Purchases a listing. The backend validates ownership, checks funds and
     * moves the money server-side; the item is then delivered to the player.
     */
    public void buy(Player player, Listing listing) {
        UUID uuid = player.getUniqueId();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            double newBalance;
            try {
                newBalance = api.buy(uuid, player.getName(), Long.parseLong(listing.id()));
            } catch (ApiException e) {
                String message = e.getMessage() == null ? "" : e.getMessage();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (message.toLowerCase().contains("own")) {
                        player.sendMessage(Messages.ahOwnItem());
                    } else {
                        player.sendMessage(Messages.error(message));
                    }
                });
                return;
            } catch (Exception e) {
                Bukkit.getScheduler().runTask(plugin,
                        () -> player.sendMessage(Messages.backendUnreachable(e.getMessage())));
                return;
            }
            double balance = newBalance;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!player.isOnline()) return;
                Map<Integer, ItemStack> leftover = player.getInventory()
                        .addItem(new ItemStack(listing.material(), Math.max(1, Math.min(64, listing.amount()))));
                leftover.values().forEach(s -> player.getWorld().dropItemNaturally(player.getLocation(), s));
                player.sendMessage(Messages.buySuccess(listing.amount(),
                        Format.titleCase(listing.material().name()), listing.totalPrice(), balance));
                open(player);
            });
        });
    }

    /**
     * Retrieves an in-sale listing back into the player's inventory.
     */
    public void retrieve(Player player, Listing listing) {
        UUID uuid = player.getUniqueId();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            JsonObject result;
            try {
                result = api.retrieve(uuid, Long.parseLong(listing.id()));
            } catch (ApiException e) {
                Bukkit.getScheduler().runTask(plugin,
                        () -> player.sendMessage(Messages.error(e.getMessage() == null ? "Could not retrieve." : e.getMessage())));
                return;
            } catch (Exception e) {
                Bukkit.getScheduler().runTask(plugin,
                        () -> player.sendMessage(Messages.backendUnreachable(e.getMessage())));
                return;
            }
            String materialName = result.has("material") && !result.get("material").isJsonNull()
                    ? result.get("material").getAsString() : listing.materialName();
            int amount = result.has("amount") ? result.get("amount").getAsInt() : listing.amount();
            Material material = Material.matchMaterial(materialName);
            if (material == null) material = listing.material();
            int amt = Math.max(1, Math.min(64, amount));
            Material mat = material;
            int amountFinal = amount;
            int amtFinal = amt;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!player.isOnline()) return;
                Map<Integer, ItemStack> leftover = player.getInventory().addItem(new ItemStack(mat, amtFinal));
                leftover.values().forEach(s -> player.getWorld().dropItemNaturally(player.getLocation(), s));
                player.sendMessage(Messages.ahRetrieved(amountFinal, Format.titleCase(mat.name())));
                openActive(player);
            });
        });
    }

    /**
     * `/ah sell <price>` — takes the item out of the player's hand immediately on
     * the main thread (so it can never be sold twice), then confirms the listing
     * with the backend. The item is returned if the backend rejects it.
     */
    public void sellHeldItem(Player player, double price) {
        UUID uuid = player.getUniqueId();

        if (pendingSells.contains(uuid)) {
            player.sendMessage(Messages.error("You have a sale in progress."));
            return;
        }
        Long last = lastSell.get(uuid);
        if (last != null && System.currentTimeMillis() - last < SELL_COOLDOWN_MS) {
            player.sendMessage(Messages.error("Please wait before selling again."));
            return;
        }
        if (Double.isNaN(price) || Double.isInfinite(price) || price <= 0 || price > MAX_LISTING_PRICE) {
            player.sendMessage(Messages.error("Invalid price. Must be greater than 0 and below 1B."));
            return;
        }

        ItemStack held = player.getInventory().getItemInMainHand();
        if (held == null || held.getType() == Material.AIR) {
            player.sendMessage(Messages.ahNeedItem());
            return;
        }

        // ---- Provenance check (first line of defense) - deep inner check for shulker/bundle ----
        if (provenance.isBlocked(held)) {
            ItemOrigin origin = provenance.deepOrigin(held);
            player.sendMessage(Messages.protectorBlocked(origin.name()));
            return;
        }
        ItemOrigin origin = provenance.getOrigin(held);

        Material material = held.getType();
        int amount = held.getAmount();
        ItemStack sold = held.clone();

        Map<Integer, ItemStack> leftover = player.getInventory().removeItem(sold);
        if (!leftover.isEmpty()) {
            player.sendMessage(Messages.error("Could not take the item from your hand."));
            return;
        }

        // Derive source/origin for backend double-check (CREATIVE/COMMAND blocked server-side too)
        String source = origin == ItemOrigin.COMMAND ? "command" : origin == ItemOrigin.CREATIVE ? "creative" : "player";
        String originStr = origin.name().toLowerCase();

        pendingSells.add(uuid);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                api.sell(uuid, player.getName(), material.name(), amount, price, source, originStr);
            } catch (Exception e) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    finish(uuid);
                    refund(player, sold);
                    player.sendMessage(Messages.backendUnreachable(e.getMessage()));
                });
                return;
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                finish(uuid);
                player.sendMessage(Messages.ahListingPlaced(amount, Format.titleCase(material.name()), price));
            });
        });
    }

    private void finish(UUID uuid) {
        pendingSells.remove(uuid);
        lastSell.put(uuid, System.currentTimeMillis());
    }

    private void refund(Player player, ItemStack stack) {
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(stack);
        leftover.values().forEach(s -> player.getWorld().dropItemNaturally(player.getLocation(), s));
    }
}