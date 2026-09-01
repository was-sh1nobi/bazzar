package com.revokers.bazzar.auth.commands;

import com.revokers.bazzar.auth.AuthService;
import com.revokers.bazzar.util.Messages;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

/**
 * Namespaced auth: /bazzar login | /bazzar register | /bazzar logout
 * Avoids conflict with standalone /login plugins (AuthMe, etc).
 */
public final class BazzarAuthCommand implements CommandExecutor, TabCompleter {
    private final JavaPlugin plugin;
    private final AuthService auth;

    public BazzarAuthCommand(JavaPlugin plugin, AuthService auth) {
        this.plugin = plugin;
        this.auth = auth;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Players only.");
            return true;
        }
        if (args.length == 0) {
            p.sendMessage(Messages.info("Usage: /bazzar <login|register|logout>"));
            p.sendMessage(Messages.info("  /bazzar login - open GUI login (secure Anvil)"));
            p.sendMessage(Messages.info("  /bazzar register - open GUI register"));
            return true;
        }
        String sub = args[0].toLowerCase();
        String[] rest = args.length > 1 ? java.util.Arrays.copyOfRange(args, 1, args.length) : new String[0];
        switch (sub) {
            case "login" -> handleLogin(p, rest);
            case "register" -> handleRegister(p, rest);
            case "logout" -> {
                auth.logout(p.getUniqueId());
                p.sendMessage(Messages.info("Logged out. Use /bazzar login to re-authenticate."));
            }
            default -> p.sendMessage(Messages.error("Unknown subcommand. Use /bazzar <login|register|logout>"));
        }
        return true;
    }

    private void handleLogin(Player p, String[] args) {
        if (auth.isAuthenticated(p)) {
            p.sendMessage(Messages.info("Already authenticated."));
            return;
        }
        if (args.length >= 1) {
            p.sendMessage(Messages.info("Tip: /bazzar login without args opens secure GUI (avoids chat logs)."));
            String pass = String.join(" ", args);
            auth.loginAsync(p, pass, err -> {
                if (err != null) {
                    if (err.toLowerCase().contains("not registered")) p.sendMessage(Messages.authNotRegistered());
                    else if (err.toLowerCase().contains("invalid")) p.sendMessage(Messages.authWrongPassword());
                    else p.sendMessage(Messages.error(err));
                }
            });
            return;
        }
        if (auth.guiEnabled()) auth.openGui(p);
        else com.revokers.bazzar.auth.gui.AuthAnvilGui.open(p, plugin, auth, false);
    }

    private void handleRegister(Player p, String[] args) {
        if (args.length >= 1) {
            p.sendMessage(Messages.info("Tip: /bazzar register without args opens secure GUI."));
            String pass = args[0];
            if (pass.length() < 4 || pass.length() > 64) {
                p.sendMessage(Messages.error("Password must be 4-64 chars"));
                return;
            }
            auth.registerAsync(p, pass, err -> {
                if (err != null) {
                    if (err.toLowerCase().contains("already")) p.sendMessage(Messages.authAlreadyRegistered());
                    else p.sendMessage(Messages.error(err));
                }
            });
            return;
        }
        if (auth.guiEnabled()) auth.openGui(p);
        else com.revokers.bazzar.auth.gui.AuthAnvilGui.open(p, plugin, auth, true);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length == 1) return List.of("login", "register", "logout");
        return List.of();
    }
}
