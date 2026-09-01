package com.revokers.bazzar.auth.commands;

import com.revokers.bazzar.auth.AuthService;
import com.revokers.bazzar.util.Messages;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class LogoutCommand implements CommandExecutor {
    private final AuthService auth;
    public LogoutCommand(AuthService auth) { this.auth = auth; }
    @Override public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
        auth.logout(p.getUniqueId());
        p.sendMessage(Messages.info("Logged out. Use /login to re-authenticate."));
        return true;
    }
}
