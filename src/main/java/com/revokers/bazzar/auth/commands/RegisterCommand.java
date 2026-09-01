package com.revokers.bazzar.auth.commands;

import com.revokers.bazzar.auth.AuthService;
import com.revokers.bazzar.util.Messages;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class RegisterCommand implements CommandExecutor {
    private final AuthService auth;
    private final org.bukkit.plugin.java.JavaPlugin plugin;
    public RegisterCommand(org.bukkit.plugin.java.JavaPlugin plugin, AuthService auth) { this.plugin = plugin; this.auth = auth; }
    @Override public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
        if (args.length >= 1) {
            p.sendMessage(Messages.info("Tip: use GUI next time - /register without args opens secure Anvil input."));
            String pass = args[0];
            if (pass.length() < 4 || pass.length() > 64) { p.sendMessage(Messages.error("Password must be 4-64 chars")); return true; }
            auth.registerAsync(p, pass, err -> {
                if (err != null) {
                    if (err.toLowerCase().contains("already")) p.sendMessage(Messages.authAlreadyRegistered());
                    else p.sendMessage(Messages.error(err));
                }
            });
            return true;
        }
        if (auth.guiEnabled()) auth.openGui(p);
        else com.revokers.bazzar.auth.gui.AuthAnvilGui.open(p, plugin, auth, true);
        return true;
    }
}
