package com.revokers.bazzar.auth;

import com.revokers.bazzar.auth.gui.AuthAnvilGui;
import com.revokers.bazzar.auth.gui.AuthGui;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.view.AnvilView;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Set;

public final class AuthListener implements Listener {

    private final JavaPlugin plugin;
    private final AuthService auth;
    private final Set<String> protectedCommands = Set.of("/shop", "/ah", "/auction", "/auctionhouse", "/balance", "/bazzar:shop", "/bazzar:ah", "/bazzar:balance");

    public AuthListener(JavaPlugin plugin, AuthService auth) {
        this.plugin = plugin;
        this.auth = auth;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPreprocess(PlayerCommandPreprocessEvent e) {
        String raw = e.getMessage().toLowerCase();
        String first = raw.split("\\s+")[0];
        // allow namespaced auth itself: /bazzar login|register|logout
        if (first.equals("/bazzar")) {
            String second = raw.split("\\s+").length > 1 ? raw.split("\\s+")[1] : "";
            if (second.equals("login") || second.equals("register") || second.equals("logout")) return;
            // other /bazzar subcommands not protected
            return;
        }
        if (!protectedCommands.contains(first)) return;
        if (!auth.isEnabled()) return;
        if (auth.isAuthenticated(e.getPlayer())) return;
        e.setCancelled(true);
        auth.requireAuth(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        // keep session? optional: clear on quit to force re-auth next join
        // auth.logout(e.getPlayer().getUniqueId());
    }

    // --- Auth GUI clicks ---
    @EventHandler
    public void onAuthGuiClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof AuthGui)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() == null || e.getClickedInventory().getHolder() != e.getView().getTopInventory().getHolder()) return;
        AuthGui.handleClick(p, e.getSlot(), plugin, auth);
    }

    // --- Anvil GUI handling (password input) - no free items ---
    @EventHandler
    public void onPrepareAnvil(PrepareAnvilEvent e) {
        if (!(e.getView() instanceof AnvilView av)) return;
        if (!(e.getView().getPlayer() instanceof Player p)) return;
        if (!auth.hasPendingInput(p.getUniqueId())) return;
        String text = av.getRenameText();
        if (text != null && !text.isBlank()) {
            ItemStack result = new ItemStack(org.bukkit.Material.PAPER);
            result.editMeta(m -> m.displayName(net.kyori.adventure.text.Component.text("§aConfirm: " + "*".repeat(Math.min(text.length(), 16)))));
            e.setResult(result);
        } else {
            e.setResult(null);
        }
    }

    @EventHandler
    public void onAnvilClick(InventoryClickEvent e) {
        InventoryView view = e.getView();
        if (!(view instanceof AnvilView av)) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (!auth.hasPendingInput(p.getUniqueId())) return;
        // Block ALL anvil interactions except our confirm - prevents free PAPER dupe
        // Slot 0 = left input, 1 = right, 2 = result. Cancel theft of placeholder PAPER.
        if (e.getClickedInventory() instanceof AnvilInventory) {
            if (e.getSlot() == 2) {
                e.setCancelled(true);
                String password = av.getRenameText();
                if (password == null) password = "";
                password = password.trim();
                if (password.isEmpty() || password.equalsIgnoreCase("enter password") || password.equalsIgnoreCase("password")) {
                    p.sendMessage(com.revokers.bazzar.util.Messages.error("Type a password in the anvil's rename field, then click the result."));
                    return;
                }
                // Clear anvil before close to prevent drop
                av.setItem(0, null);
                av.setItem(1, null);
                av.setItem(2, null);
                var cb = auth.consumePendingInput(p.getUniqueId());
                if (cb != null) {
                    p.closeInventory();
                    cb.accept(password);
                }
                return;
            } else {
                // Prevent taking left PAPER (free item exploit)
                e.setCancelled(true);
                return;
            }
        }
        // Also cancel shift-click / drag into anvil
        if (e.getView() instanceof AnvilView) {
            // Any click that would move items into anvil top while pending - cancel if top is anvil
            e.setCancelled(true);
        }
    }

    // --- Chat fallback for password (if anvil unsupported or player typed in chat after GUI prompt) ---
    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        if (!auth.hasPendingInput(p.getUniqueId())) return;
        // Treat next chat message as password input (hide from others)
        e.setCancelled(true);
        String plain = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        var cb = auth.consumePendingInput(p.getUniqueId());
        if (cb != null) {
            // must run callback on main thread for Bukkit API, but loginAsync handles async itself
            plugin.getServer().getScheduler().runTask(plugin, () -> cb.accept(plain));
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (!(e.getView() instanceof AnvilView)) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (!auth.hasPendingInput(p.getUniqueId())) return;
        e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getView() instanceof AnvilView av)) return;
        if (!(e.getPlayer() instanceof Player p)) return;
        // If player closed anvil without confirming, clear left/result to prevent drop -> inventory
        // Keep pending for chat fallback, but nuke items so no free PAPER on close
        try {
            if (av.getItem(0) != null) av.setItem(0, null);
            if (av.getItem(1) != null) av.setItem(1, null);
            if (av.getItem(2) != null) av.setItem(2, null);
        } catch (Throwable ignored) {}
        // Don't consume pending here - chat fallback still needs it; let timeout clear it
    }
}
