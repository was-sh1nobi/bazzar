package com.revokers.bazzar.balance.listener;

import com.revokers.bazzar.api.BackendClient;
import com.revokers.bazzar.balance.gui.BalanceGui;
import com.revokers.bazzar.util.Messages;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.java.JavaPlugin;

public final class BalanceListener implements Listener {

    private final JavaPlugin plugin;
    private final BackendClient backend;

    public BalanceListener(JavaPlugin plugin, BackendClient backend) {
        this.plugin = plugin;
        this.backend = backend;
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof BalanceGui) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (!(holder instanceof BalanceGui)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() == null) return;
        if (event.getClickedInventory().getHolder() != holder) return;

        if (event.getSlot() == BalanceGui.BALANCE_SLOT) {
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
                Bukkit.getScheduler().runTask(plugin, () -> player.sendMessage(Messages.balance(bal)));
            });
        }
        // Pay and History are placeholders for now.
    }
}