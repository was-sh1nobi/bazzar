package com.revokers.bazzar.commands;

import com.revokers.bazzar.auctionhouse.service.AuctionService;
import com.revokers.bazzar.util.Messages;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public class AuctionHouseCommand implements CommandExecutor {
    private final AuctionService service;

    public AuctionHouseCommand(AuctionService service) {
        this.service = service;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String @NotNull [] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Messages.error("Only players can use this command."));
            return true;
        }

        if (args.length >= 1 && args[0].equalsIgnoreCase("sell")) {
            if (args.length < 2) {
                player.sendMessage(Messages.error("Usage: /ah sell <price>"));
                return true;
            }
            double price;
            try {
                price = Double.parseDouble(args[1]);
            } catch (NumberFormatException e) {
                player.sendMessage(Messages.error("Invalid price."));
                return true;
            }
            service.sellHeldItem(player, price);
            return true;
        }

        service.open(player);
        return true;
    }
}