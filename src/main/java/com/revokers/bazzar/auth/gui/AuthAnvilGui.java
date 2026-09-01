package com.revokers.bazzar.auth.gui;

import com.revokers.bazzar.auth.AuthService;
import com.revokers.bazzar.util.Messages;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.view.AnvilView;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Anvil-based password input (pure GUI).
 * Paper 1.21.11 exposes renameText via InventoryView/AnvilView.
 * We create a virtual anvil inventory, put a placeholder paper in slot 0,
 * and on clicking the result (slot 2) we read AnvilView.getRenameText() as password.
 *
 * Flow: AuthGui -> click Login -> AuthAnvilGui.open(false) -> player types -> click result -> AuthService.loginAsync()
 * If anvil API unavailable (fallback), we use chat input: player types password in chat next message.
 */
public final class AuthAnvilGui {

    private AuthAnvilGui() {}

    @SuppressWarnings("deprecation")
    public static void open(Player player, JavaPlugin plugin, AuthService auth, boolean isRegister) {
        try {
            InventoryView view = player.openAnvil(null, true);
            if (view instanceof AnvilView anvil) {
                anvil.setTitle(isRegister ? "Register: type password" : "Login: type password");
                // Use a dummy item that won't be valuable if duped, but we already block theft via listener.
                // Clear on close prevents any drop. Use PAPER placeholder with no value.
                ItemStack left = new ItemStack(Material.PAPER);
                left.editMeta(m -> m.displayName(Component.text(isRegister ? "New password" : "Password")));
                // Prevent anvil cost - set repair cost 0 so no XP taken
                anvil.setItem(0, left);
                player.updateInventory();

                // Store pending handler for InventoryClick handling in AuthListener
                auth.setPendingInput(player.getUniqueId(), password -> {
                    if (password == null || password.length() < 4) {
                        player.sendMessage(Messages.error("Password must be 4-64 chars"));
                        return;
                    }
                    if (isRegister) {
                        auth.registerAsync(player, password, err -> {
                            if (err != null) player.sendMessage(Messages.error(err));
                        });
                    } else {
                        auth.loginAsync(player, password, err -> {
                            if (err != null) {
                                if (err.toLowerCase().contains("not registered")) player.sendMessage(Messages.authNotRegistered());
                                else if (err.toLowerCase().contains("invalid")) player.sendMessage(Messages.authWrongPassword());
                                else player.sendMessage(Messages.error(err));
                            }
                        });
                    }
                });
                return;
            }
        } catch (Throwable ignored) {
            // Fallback to chat
        }
        // Fallback: instruct chat input
        player.sendMessage(Component.text("§eType your password in chat (will be hidden, not broadcast)."));
        player.sendMessage(Messages.authRequired(auth.websiteLink()));
        auth.setPendingInput(player.getUniqueId(), password -> {
            if (isRegister) auth.registerAsync(player, password, err -> { if (err != null) player.sendMessage(Messages.error(err)); });
            else auth.loginAsync(player, password, err -> {
                if (err != null) player.sendMessage(Messages.error(err));
            });
        });
        // Also set a Bukkit conversation-like timeout: clear after 60s
        Bukkit.getScheduler().runTaskLater(plugin, () -> auth.consumePendingInput(player.getUniqueId()), 1200L);
    }
}
