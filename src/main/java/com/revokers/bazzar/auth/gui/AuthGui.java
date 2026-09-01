package com.revokers.bazzar.auth.gui;

import com.revokers.bazzar.auth.AuthService;
import com.revokers.bazzar.util.Menu;
import com.revokers.bazzar.util.Messages;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

/**
 * GUI login: 27 slots, centered Login/Register, support link.
 * How it works: Player runs /shop without auth -> AuthService.requireAuth() cancels command,
 * sends text prompt and opens this GUI (if auth.gui-enabled). Clicking Login/Register opens
 * an Anvil GUI where the player types the password (see AuthAnvilGui). This keeps password
 * entry inside a GUI (no plain chat), while still keyboard-based.
 */
public final class AuthGui implements InventoryHolder {

    public static final String TITLE = "Auth";
    public static final int SLOT_LOGIN = 11;
    public static final int SLOT_REGISTER = 15;
    public static final int SLOT_SUPPORT = 22;
    public static final int SLOT_CLOSE = 26;

    private final Inventory inv;

    private AuthGui(JavaPlugin plugin, AuthService auth) {
        String title = plugin.getConfig().getString("auth.gui-title", "✦ Bazzar » Authentication");
        this.inv = Bukkit.createInventory(this, 27, Component.text(title));

        // filler
        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        filler.editMeta(m -> m.displayName(Component.text(" ")));
        for (int i = 0; i < 27; i++) inv.setItem(i, filler);

        ItemStack login = new ItemStack(Material.EMERALD_BLOCK);
        login.editMeta(m -> {
            m.displayName(Menu.title("Login"));
            m.lore(List.of(Component.text("§7Click to enter password"),
                    Component.text("§7via Anvil GUI"),
                    Component.text("§8» §7then press result to confirm")));
        });
        ItemStack register = new ItemStack(Material.GOLD_BLOCK);
        register.editMeta(m -> {
            m.displayName(Menu.title("Register", "#facc15", "#f97316"));
            m.lore(List.of(Component.text("§7Create a new password"),
                    Component.text("§7for your UUID"),
                    Component.text("§8» §eMixed mode: offline/online"),
                    Component.text("§8  padaban have different UUIDs")));
        });
        ItemStack support = new ItemStack(Material.PAPER);
        support.editMeta(m -> {
            m.displayName(Menu.title("Support"));
            m.lore(List.of(Component.text("§7Forgot password?"),
                    Component.text("§7Contact: §b" + auth.websiteLink()),
                    Component.text("§8Click to copy link in chat")));
        });
        ItemStack close = new ItemStack(Material.BARRIER);
        close.editMeta(m -> m.displayName(Component.text("§cClose")));

        inv.setItem(SLOT_LOGIN, login);
        inv.setItem(SLOT_REGISTER, register);
        inv.setItem(SLOT_SUPPORT, support);
        inv.setItem(SLOT_CLOSE, close);
    }

    @Override public Inventory getInventory() { return inv; }

    public static void open(Player player, JavaPlugin plugin, AuthService auth) {
        AuthGui gui = new AuthGui(plugin, auth);
        player.openInventory(gui.getInventory());
    }

    public static void handleClick(Player player, int slot, JavaPlugin plugin, AuthService auth) {
        if (slot == SLOT_LOGIN) {
            player.closeInventory();
            AuthAnvilGui.open(player, plugin, auth, false);
        } else if (slot == SLOT_REGISTER) {
            player.closeInventory();
            AuthAnvilGui.open(player, plugin, auth, true);
        } else if (slot == SLOT_SUPPORT) {
            player.closeInventory();
            player.sendMessage(Messages.authRequired(auth.websiteLink()));
        } else if (slot == SLOT_CLOSE) {
            player.closeInventory();
        }
    }
}
