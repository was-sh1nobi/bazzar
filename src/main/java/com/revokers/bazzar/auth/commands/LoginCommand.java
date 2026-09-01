package com.revokers.bazzar.auth.commands;

import com.revokers.bazzar.auth.AuthService;
import com.revokers.bazzar.util.Messages;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class LoginCommand implements CommandExecutor {
    private final AuthService auth;
    private final org.bukkit.plugin.java.JavaPlugin plugin;
    public LoginCommand(org.bukkit.plugin.java.JavaPlugin plugin, AuthService auth) { this.plugin = plugin; this.auth = auth; }
    @Override public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
        if (auth.isAuthenticated(p)) { p.sendMessage(Messages.info("Already authenticated.")); return true; }
        if (args.length >= 1) {
            // Legacy direct arg still supported but hidden (logs password) -> warn and use it
            p.sendMessage(Messages.info("Tip: use GUI next time - /login without args opens secure Anvil input."));
            String pass = String.join(" ", args);
            auth.loginAsync(p, pass, err -> {
                if (err != null) {
                    if (err.toLowerCase().contains("not registered")) p.sendMessage(Messages.authNotRegistered());
                    else if (err.toLowerCase().contains("invalid")) p.sendMessage(Messages.authWrongPassword());
                    else p.sendMessage(Messages.error(err));
                }
            });
            return true;
        }
        // GUI path: no args -> open Auth menu -> Anvil input (no password in chat/logs)
        if (auth.guiEnabled()) auth.openGui(p);
        else com.revokers.bazzar.auth.gui.AuthAnvilGui.open(p, plugin, auth, false);
        return true;
    }
}
