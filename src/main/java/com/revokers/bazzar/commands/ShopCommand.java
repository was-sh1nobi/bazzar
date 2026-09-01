package com.revokers.bazzar.commands;

import com.revokers.bazzar.api.BackendClient;
import com.revokers.bazzar.shop.gui.CategoryGUI;
import com.revokers.bazzar.shop.model.ShopRepository;
import com.revokers.bazzar.util.Messages;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

public final class ShopCommand implements CommandExecutor {

    private final JavaPlugin plugin;
    private final BackendClient backend;
    private final ShopRepository repository;

    public ShopCommand(JavaPlugin plugin, BackendClient backend, ShopRepository repository) {
        this.plugin = plugin;
        this.backend = backend;
        this.repository = repository;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Messages.error("Only players can use this command."));
            return true;
        }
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
            Bukkit.getScheduler().runTask(plugin, () ->
                    CategoryGUI.open(player, plugin, repository, bal));
        });
        return true;
    }
}