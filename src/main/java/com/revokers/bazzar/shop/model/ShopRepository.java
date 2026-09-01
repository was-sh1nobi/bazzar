package com.revokers.bazzar.shop.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.revokers.bazzar.api.BackendClient;
import org.bukkit.Material;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class ShopRepository {

    private static final long CACHE_TTL_MS = TimeUnit.HOURS.toMillis(72);

    private final JavaPlugin plugin;
    private final BackendClient backend;
    private final Map<Category, List<ShopItem>> byCategory = new EnumMap<>(Category.class);
    private final Map<Material, ShopItem> byMaterial = new HashMap<>();
    private final List<ShopItem> all = new ArrayList<>();

    public ShopRepository(JavaPlugin plugin, BackendClient backend) {
        this.plugin = plugin;
        this.backend = backend;
        load();
    }

    /** Legacy ctor for tests */
    public ShopRepository(JavaPlugin plugin) {
        this(plugin, null);
    }

    private void load() {
        Path dataFolder = plugin.getDataFolder().toPath();
        try {
            Files.createDirectories(dataFolder);
        } catch (IOException e) {
            plugin.getLogger().severe("Could not create data folder: " + dataFolder);
            return;
        }

        Path cacheFile = dataFolder.resolve("shop-cache.json");
        Path legacyFile = dataFolder.resolve("items.json");
        boolean loaded = false;

        // 1) Try cache file if fresh (<72h) - efficient, avoids HTTP on every restart
        if (Files.exists(cacheFile) && isCacheFresh(cacheFile)) {
            try {
                loaded = loadFromPath(cacheFile, "shop-cache.json");
                if (loaded) {
                    plugin.getLogger().info("Loaded shop catalog from cache (fresh <72h).");
                    // schedule async refresh in background if we want to prefetch before expiry
                    scheduleRefreshIfStale(cacheFile);
                    return;
                }
            } catch (Exception e) {
                plugin.getLogger().warning("Cache load failed, will try backend: " + e.getMessage());
            }
        }

        // 2) Cache missing or stale (>72h) or memory clean on restart -> fetch from backend
        if (backend != null) {
            JsonObject remote = fetchFromBackend();
            if (remote != null) {
                try {
                    // persist raw remote JSON as cache
                    Files.writeString(cacheFile, remote.toString());
                    loaded = loadFromJson(remote, "backend /shop/catalog");
                    if (loaded) {
                        plugin.getLogger().info("Loaded shop catalog from backend (" + all.size() + " items) and cached for 72h.");
                        return;
                    }
                } catch (Exception e) {
                    plugin.getLogger().warning("Failed to cache backend catalog: " + e.getMessage());
                }
            } else {
                plugin.getLogger().warning("Backend catalog unavailable, falling back to cache/bundled.");
                // try stale cache as fallback
                if (Files.exists(cacheFile)) {
                    try {
                        loaded = loadFromPath(cacheFile, "shop-cache.json (stale fallback)");
                        if (loaded) {
                            plugin.getLogger().info("Loaded stale shop cache as fallback.");
                            return;
                        }
                    } catch (Exception ignored) {}
                }
            }
        }

        // 3) Fallback to legacy dataFolder items.json (migration) or bundled resource
        Path file = legacyFile;
        if (!Files.exists(file)) {
            file = null;
            // copy bundled resource to cacheFile for next time
            try (InputStream in = plugin.getResource("items.json")) {
                if (in != null) {
                    Files.copy(in, cacheFile);
                    file = cacheFile;
                }
            } catch (IOException e) {
                plugin.getLogger().severe("Could not write default shop-cache.json: " + e.getMessage());
            }
        }
        // if legacy items.json existed but cache didn't, migrate
        if (file == null && Files.exists(cacheFile)) file = cacheFile;

        if (file != null && Files.exists(file)) {
            try {
                loadFromPath(file, file.getFileName().toString());
                plugin.getLogger().info("Loaded " + all.size() + " shop items from " + file.getFileName());
            } catch (Exception e) {
                plugin.getLogger().severe("Could not parse " + file + ": " + e.getMessage());
            }
        } else if (!loaded) {
            // last resort: parse directly from bundled resource stream
            try (InputStream in = plugin.getResource("items.json")) {
                if (in != null) {
                    String json = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                    JsonObject root = JsonParser.parseString(json).getAsJsonObject();
                    loadFromJson(root, "bundled items.json");
                    plugin.getLogger().info("Loaded " + all.size() + " shop items from bundled resource.");
                }
            } catch (Exception e) {
                plugin.getLogger().severe("Bundled items.json unreadable: " + e.getMessage());
            }
        }

        // After initial sync load, schedule async refresh if cache was stale
        if (Files.exists(cacheFile) && !isCacheFresh(cacheFile) && backend != null) {
            scheduleAsyncFetch(cacheFile);
        }
    }

    private boolean isCacheFresh(Path file) {
        try {
            long age = System.currentTimeMillis() - Files.getLastModifiedTime(file).toMillis();
            return age < CACHE_TTL_MS;
        } catch (IOException e) {
            return false;
        }
    }

    private void scheduleRefreshIfStale(Path cacheFile) {
        // If cache is close to expiry (>60h), prefetch in background to keep efficient
        try {
            long age = System.currentTimeMillis() - Files.getLastModifiedTime(cacheFile).toMillis();
            if (age > TimeUnit.HOURS.toMillis(60) && backend != null) {
                scheduleAsyncFetch(cacheFile);
            }
        } catch (IOException ignored) {}
    }

    private void scheduleAsyncFetch(Path cacheFile) {
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            JsonObject remote = fetchFromBackend();
            if (remote == null) return;
            try {
                String newStr = remote.toString();
                String oldStr = Files.exists(cacheFile) ? Files.readString(cacheFile) : "";
                if (newStr.equals(oldStr)) return; // unchanged
                Files.writeString(cacheFile, newStr);
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    try {
                        clear();
                        loadFromJson(remote, "backend async refresh");
                        plugin.getLogger().info("Shop catalog refreshed from backend (" + all.size() + " items).");
                    } catch (Exception e) {
                        plugin.getLogger().warning("Async refresh parse failed: " + e.getMessage());
                    }
                });
            } catch (Exception e) {
                plugin.getLogger().warning("Async shop refresh failed: " + e.getMessage());
            }
        });
    }

    private JsonObject fetchFromBackend() {
        try {
            return backend.fetchShopCatalog();
        } catch (Exception e) {
            plugin.getLogger().warning("Shop catalog fetch failed: " + e.getMessage());
            return null;
        }
    }

    private boolean loadFromPath(Path file, String source) throws Exception {
        JsonObject root;
        try (Reader reader = Files.newBufferedReader(file)) {
            root = JsonParser.parseReader(reader).getAsJsonObject();
        }
        return loadFromJson(root, source);
    }

    private boolean loadFromJson(JsonObject root, String source) {
        JsonArray array = root.getAsJsonArray("items");
        if (array == null) {
            plugin.getLogger().severe(source + " has no 'items' array.");
            return false;
        }
        clear();
        for (JsonElement element : array) {
            if (!element.isJsonObject()) continue;
            JsonObject obj = element.getAsJsonObject();
            String id = obj.has("id") ? obj.get("id").getAsString() : "";
            String matName = obj.has("material") ? obj.get("material").getAsString() : "";
            String catName = obj.has("category") ? obj.get("category").getAsString() : "";
            double buy = obj.has("buy") ? obj.get("buy").getAsDouble() : 0.0;
            double sell = obj.has("sell") ? obj.get("sell").getAsDouble() : 0.0;

            Material material = Material.matchMaterial(matName.toUpperCase(Locale.ROOT));
            Category category = Category.fromName(catName);
            if (material == null || category == null || buy < 0 || sell < 0) {
                plugin.getLogger().warning("Skipping invalid item: material='" + matName + "' category='" + catName + "'");
                continue;
            }

            ShopItem item = new ShopItem(id, material, category, buy, sell);
            ShopItem existing = byMaterial.putIfAbsent(material, item);
            if (existing != null && (existing.buy() != buy || existing.sell() != sell)) {
                plugin.getLogger().warning("Duplicate material '" + material + "' with different prices; keeping first.");
                continue;
            }
            all.add(item);
            byCategory.computeIfAbsent(category, k -> new ArrayList<>()).add(item);
        }
        return !all.isEmpty();
    }

    private void clear() {
        byCategory.clear();
        byMaterial.clear();
        all.clear();
    }

    public List<ShopItem> all() {
        return Collections.unmodifiableList(all);
    }

    public List<ShopItem> items(Category category) {
        return Collections.unmodifiableList(byCategory.getOrDefault(category, List.of()));
    }

    public int count(Category category) {
        return byCategory.getOrDefault(category, List.of()).size();
    }

    public int pageCount(Category category, int pageSize) {
        int count = count(category);
        return Math.max(1, (int) Math.ceil(count / (double) pageSize));
    }

    public List<ShopItem> itemsForPage(Category category, int page, int pageSize) {
        List<ShopItem> list = items(category);
        int from = Math.min(list.size(), Math.max(0, page) * pageSize);
        int to = Math.min(list.size(), from + pageSize);
        return list.subList(from, to);
    }
}
