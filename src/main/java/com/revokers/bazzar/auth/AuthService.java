package com.revokers.bazzar.auth;

import com.revokers.bazzar.api.BackendClient;
import com.revokers.bazzar.util.Env;
import com.revokers.bazzar.util.Messages;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * UUID-based auth (mixed online/offline: key is player.getUniqueId()).
 * Offline padaban and online padaban have different UUIDs -> different rows in backend
 * users(playeruuid PK) therefore different passwords - correct by design.
 */
public final class AuthService {

    private final JavaPlugin plugin;
    private final BackendClient backend;
    private final String websiteLink;
    private final boolean guiEnabled;
    private final long sessionTimeoutMs;

    // uuid -> expiry epoch millis (or Long.MAX_VALUE if 0 timeout)
    private final Map<UUID, Long> authenticated = new ConcurrentHashMap<>();
    // pending anvil input callbacks (used by AuthAnvilGui)
    private final Map<UUID, Consumer<String>> pendingInput = new ConcurrentHashMap<>();

    public AuthService(JavaPlugin plugin, BackendClient backend) {
        this.plugin = plugin;
        this.backend = backend;
        Env env = new Env(plugin);
        String fromEnv = env.get("WEBSITE_URL", null);
        String fromConfig = plugin.getConfig().getString("auth.website-link", "https://revokers.com/support");
        this.websiteLink = (fromEnv != null && !fromEnv.isBlank()) ? fromEnv : fromConfig;
        this.guiEnabled = plugin.getConfig().getBoolean("auth.gui-enabled", true);
        int minutes = plugin.getConfig().getInt("auth.session-timeout-minutes", 60);
        this.sessionTimeoutMs = minutes <= 0 ? Long.MAX_VALUE : minutes * 60_000L;
    }

    public String websiteLink() { return websiteLink; }
    public boolean guiEnabled() { return guiEnabled; }

    public boolean isEnabled() {
        return plugin.getConfig().getBoolean("auth.enabled", true);
    }

    public boolean isAuthenticated(Player player) {
        return isAuthenticated(player.getUniqueId());
    }

    public boolean isAuthenticated(UUID uuid) {
        Long exp = authenticated.get(uuid);
        if (exp == null) return false;
        if (System.currentTimeMillis() > exp) {
            authenticated.remove(uuid);
            return false;
        }
        return true;
    }

    public void setAuthenticated(UUID uuid) {
        long exp = sessionTimeoutMs == Long.MAX_VALUE ? Long.MAX_VALUE : System.currentTimeMillis() + sessionTimeoutMs;
        authenticated.put(uuid, exp);
    }

    public void logout(UUID uuid) {
        authenticated.remove(uuid);
    }

    /**
     * Lazy check called from command executors / Preprocess.
     * @return true if already authenticated or auth disabled, false if blocked (prompt shown)
     */
    public boolean requireAuth(Player player) {
        if (!isEnabled()) return true;
        if (isAuthenticated(player)) return true;
        player.sendMessage(Messages.authRequired(websiteLink));
        if (guiEnabled) {
            // open GUI on main thread next tick to avoid command-preprocess cancellation issues
            plugin.getServer().getScheduler().runTask(plugin, () -> openGui(player));
        }
        return false;
    }

    public void openGui(Player player) {
        com.revokers.bazzar.auth.gui.AuthGui.open(player, plugin, this);
    }

    // --- Backend delegation (must be called off main thread) ---

    public void loginAsync(Player player, String password, Consumer<String> onResult) {
        UUID uuid = player.getUniqueId();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                backend.login(uuid, password);
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    setAuthenticated(uuid);
                    player.sendMessage(Messages.authSuccess());
                    onResult.accept(null);
                });
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "login failed" : e.getMessage();
                plugin.getServer().getScheduler().runTask(plugin, () -> onResult.accept(msg));
            }
        });
    }

    public void registerAsync(Player player, String password, Consumer<String> onResult) {
        UUID uuid = player.getUniqueId();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                backend.register(uuid, player.getName(), password);
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    setAuthenticated(uuid);
                    player.sendMessage(Messages.authRegistered());
                    onResult.accept(null);
                });
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "register failed" : e.getMessage();
                plugin.getServer().getScheduler().runTask(plugin, () -> onResult.accept(msg));
            }
        });
    }

    // Anvil input plumbing
    public void setPendingInput(UUID uuid, Consumer<String> cb) { pendingInput.put(uuid, cb); }
    public Consumer<String> consumePendingInput(UUID uuid) { return pendingInput.remove(uuid); }
    public boolean hasPendingInput(UUID uuid) { return pendingInput.containsKey(uuid); }
}
