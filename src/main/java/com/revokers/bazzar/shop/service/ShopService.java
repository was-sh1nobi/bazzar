package com.revokers.bazzar.shop.service;

import com.revokers.bazzar.api.BackendClient;
import com.revokers.bazzar.api.BackendClient.ApiException;
import com.revokers.bazzar.provenance.ItemOrigin;
import com.revokers.bazzar.provenance.ProvenanceService;
import com.revokers.bazzar.shop.model.ShopItem;
import com.revokers.bazzar.util.Messages;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.UUID;

public final class ShopService {

    private final JavaPlugin plugin;
    private final BackendClient backend;
    private final ProvenanceService provenance;
    // per-player cooldown to prevent spam (C2 sell loop, buy spam)
    private final java.util.Map<java.util.UUID, Long> lastBuy = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.Map<java.util.UUID, Long> lastSell = new java.util.concurrent.ConcurrentHashMap<>();
    private static final long BUY_COOLDOWN_MS = 500;
    private static final long SELL_COOLDOWN_MS = 500;

    public ShopService(JavaPlugin plugin, BackendClient backend, ProvenanceService provenance) {
        this.plugin = plugin;
        this.backend = backend;
        this.provenance = provenance;
    }

    private boolean checkCooldown(java.util.Map<java.util.UUID, Long> map, java.util.UUID uuid, long cooldown) {
        long now = System.currentTimeMillis();
        Long last = map.get(uuid);
        if (last != null && now - last < cooldown) return false;
        map.put(uuid, now);
        return true;
    }

    public void buy(Player player, ShopItem item, int amount) {
        if (amount <= 0) return;
        UUID uuid = player.getUniqueId();
        if (!checkCooldown(lastBuy, uuid, BUY_COOLDOWN_MS)) {
            player.sendMessage(Messages.cooldown());
            return;
        }
        if (freeCapacity(player, item.material()) < amount) {
            player.sendMessage(Messages.notEnoughSpace());
            return;
        }

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            // Step 1: fetch balance (optimistic pre-check, as requested)
            double balance;
            try {
                balance = backend.getBalance(uuid);
            } catch (Exception e) {
                Bukkit.getScheduler().runTask(plugin,
                        () -> player.sendMessage(Messages.backendUnreachable(e.getMessage())));
                return;
            }
            double estimatedCost = item.buy() * amount;
            if (balance < estimatedCost) {
                double bal = balance;
                Bukkit.getScheduler().runTask(plugin,
                        () -> player.sendMessage(Messages.notEnoughBalance(bal, estimatedCost)));
                return;
            }
            // Step 2: authoritative purchase — backend validates price & balance and deducts
            BackendClient.ShopResult result;
            try {
                result = backend.shopBuy(uuid, player.getName(), item.id(), amount);
            } catch (ApiException e) {
                // backend rejected (insufficient funds, unknown item, etc.)
                String msg = e.getMessage();
                if (msg != null && msg.toLowerCase().contains("insufficient funds")) {
                    double currentBal;
                    try { currentBal = backend.getBalance(uuid); } catch (Exception ignored) { currentBal = balance; }
                    double cb = currentBal;
                    double ec = estimatedCost;
                    Bukkit.getScheduler().runTask(plugin,
                            () -> player.sendMessage(Messages.notEnoughBalance(cb, ec)));
                } else {
                    Bukkit.getScheduler().runTask(plugin,
                            () -> player.sendMessage(Messages.backendUnreachable(msg)));
                }
                return;
            } catch (Exception e) {
                Bukkit.getScheduler().runTask(plugin,
                        () -> player.sendMessage(Messages.backendUnreachable(e.getMessage())));
                return;
            }
            double newBalance = result.balance();
            double actualCost = result.costOrGain();
            Bukkit.getScheduler().runTask(plugin, () -> {
                Map<Integer, ItemStack> leftover = player.getInventory().addItem(new ItemStack(item.material(), amount));
                int placed = amount;
                if (!leftover.isEmpty()) {
                    int unplaced = leftover.values().stream().mapToInt(ItemStack::getAmount).sum();
                    placed = Math.max(0, amount - unplaced);
                    leftover.values().forEach(s -> player.getWorld().dropItemNaturally(player.getLocation(), s));
                }
                // For partial placement we already paid for full amount server-side;
                // actualCost from backend is authoritative total, but we report placed portion.
                double reportedCost = placed == amount ? actualCost : item.buy() * placed;
                player.sendMessage(Messages.buySuccess(placed, item.displayName(), reportedCost, newBalance));
            });
        });
    }

    public void buyStack(Player player, ShopItem item, int stacks) {
        long amount = (long) item.stackSize() * stacks;
        if (amount > Integer.MAX_VALUE) {
            player.sendMessage(Messages.tooManyAtOnce());
            return;
        }
        buy(player, item, (int) amount);
    }

    public void sell(Player player, ShopItem item, int amount) {
        if (amount <= 0) return;
        if (!checkCooldown(lastSell, player.getUniqueId(), SELL_COOLDOWN_MS)) {
            player.sendMessage(Messages.cooldown());
            return;
        }

        // ---- Provenance boundary check (tainted items cannot enter economy) ----
        int blockedCount = countBlocked(player, item.material());
        if (blockedCount > 0) {
            ItemOrigin blockedOrigin = firstBlockedOrigin(player, item.material());
            // Inform player but still allow selling clean portion
            if (blockedOrigin != null) {
                player.sendMessage(Messages.protectorBlockedStack(blockedOrigin.name(), blockedCount));
            }
        }
        int ownedClean = countClean(player, item.material());
        if (ownedClean <= 0) {
            if (blockedCount > 0) {
                // All owned items are tainted — already notified above
                return;
            }
            player.sendMessage(Messages.noneToSell(item.displayName()));
            return;
        }
        int toSell = Math.min(amount, ownedClean);
        if (toSell <= 0) {
            player.sendMessage(Messages.noneToSell(item.displayName()));
            return;
        }

        int removed = removeClean(player, item.material(), toSell);
        if (removed <= 0) return;

        UUID uuid = player.getUniqueId();
        ItemStack refund = new ItemStack(item.material(), removed);
        int removedFinal = removed;

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            BackendClient.ShopResult result;
            try {
                result = backend.shopSell(uuid, player.getName(), item.id(), removedFinal);
            } catch (ApiException e) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    refund(player, refund);
                    player.sendMessage(Messages.backendUnreachable(e.getMessage()));
                });
                return;
            } catch (Exception e) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    refund(player, refund);
                    player.sendMessage(Messages.backendUnreachable(e.getMessage()));
                });
                return;
            }
            double newBalance = result.balance();
            double gain = result.costOrGain();
            Bukkit.getScheduler().runTask(plugin, () ->
                    player.sendMessage(Messages.sellSuccess(removedFinal, item.displayName(), gain, newBalance)));
        });
    }

    public void sellAll(Player player, ShopItem item) {
        int ownedClean = countClean(player, item.material());
        int blockedCount = countBlocked(player, item.material());
        if (blockedCount > 0) {
            ItemOrigin blockedOrigin = firstBlockedOrigin(player, item.material());
            if (blockedOrigin != null) {
                player.sendMessage(Messages.protectorBlockedStack(blockedOrigin.name(), blockedCount));
            }
        }
        if (ownedClean <= 0) {
            if (blockedCount > 0) return;
            player.sendMessage(Messages.noneToSell(item.displayName()));
            return;
        }
        sell(player, item, ownedClean);
    }

    private void refund(Player player, ItemStack stack) {
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(stack);
        leftover.values().forEach(s -> player.getWorld().dropItemNaturally(player.getLocation(), s));
    }

    private int count(Player player, Material material) {
        return countClean(player, material) + countBlocked(player, material);
    }

    private int countClean(Player player, Material material) {
        int total = 0;
        for (ItemStack stack : player.getInventory().getStorageContents()) {
            if (stack != null && stack.getType() == material && !provenance.isBlocked(stack)) {
                total += stack.getAmount();
            }
        }
        return total;
    }

    private int countBlocked(Player player, Material material) {
        int total = 0;
        for (ItemStack stack : player.getInventory().getStorageContents()) {
            if (stack != null && stack.getType() == material && provenance.isBlocked(stack)) {
                total += stack.getAmount();
            }
        }
        return total;
    }

    private ItemOrigin firstBlockedOrigin(Player player, Material material) {
        for (ItemStack stack : player.getInventory().getStorageContents()) {
            if (stack != null && stack.getType() == material && provenance.isBlocked(stack)) {
                return provenance.deepOrigin(stack);
            }
        }
        return null;
    }

    /** Removes exactly amount of CLEAN items of material, returns amount actually removed. */
    private int removeClean(Player player, Material material, int amount) {
        int remaining = amount;
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack stack = contents[i];
            if (stack == null || stack.getType() != material) continue;
            if (provenance.isBlocked(stack)) continue;
            int take = Math.min(stack.getAmount(), remaining);
            stack.setAmount(stack.getAmount() - take);
            remaining -= take;
            if (stack.getAmount() <= 0) {
                player.getInventory().setItem(i, null);
            }
        }
        player.updateInventory();
        return amount - remaining;
    }

    private int freeCapacity(Player player, Material material) {
        int max = Math.max(1, material.getMaxStackSize());
        int free = 0;
        for (ItemStack stack : player.getInventory().getStorageContents()) {
            if (stack == null) {
                free += max;
            } else if (stack.getType() == material && stack.getAmount() < max) {
                free += max - stack.getAmount();
            }
        }
        return free;
    }
}