package com.revokers.bazzar.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.revokers.bazzar.auctionhouse.model.Listing;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Thin client for the bazzar backend. All calls are blocking and must be
 * performed off the main thread (see the owning services).
 *
 * <p>Covers the global balance/money API, the shop economy, and every
 * auction-house screen (home, bought, in-sale, history) including selling,
 * buying, retrieving and long-polling.
 */
public final class BackendClient {

    /** Thrown when the backend answers with success=false (carries its message). */
    public static final class ApiException extends Exception {
        public ApiException(String message) {
            super(message);
        }
    }

    public record Page(List<Listing> items, int total, int totalPages, int version) {
    }

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    private final HttpClient http;
    private final String baseUrl;
    private final String pluginSecret;

    public BackendClient(String baseUrl) {
        this(baseUrl, "");
    }

    public BackendClient(String baseUrl, String pluginSecret) {
        this.http = HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NEVER).build();
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.pluginSecret = pluginSecret == null ? "" : pluginSecret;
    }

    // ---------------- Money ----------------

    /** GET /balance?player=&lt;uuid&gt; — the player's server-side balance. */
    public double getBalance(UUID player) throws Exception {
        JsonObject root = parseObject(get("/balance?player=" + player));
        if (!root.has("balance")) throw new ApiException("missing balance in response");
        return root.get("balance").getAsDouble();
    }

    // REMOVED: POST /balance/change and POST /balance/set were deleted.
    // Balance mutations are now private backend services only
    // (POST /shop/buy, POST /shop/sell, POST /items/buy).
    // Plugin must never send a delta — it only sends MATERIAL/itemId + amount
    // and the backend fetches price from DB. This method is kept only to
    // avoid breaking compilation for any leftover callers but will always fail.
    @Deprecated
    public double changeBalance(UUID player, String playerName, double delta) throws Exception {
        throw new ApiException("POST /balance/change has been removed — use shopBuy/shopSell (server-authoritative)");
    }

    // ---------------- Auction house ----------------

    /** GET /items?page=0&amp;player=&lt;uuid&gt; — the first page of listings (own items excluded). */
    public Page fetchFirstPage(UUID player) throws Exception {
        return parsePage(get("/items?page=0&player=" + player));
    }

    /** GET /items/bought?player=&lt;uuid&gt; — items the player already purchased. */
    public Page fetchBought(UUID player) throws Exception {
        return parsePage(get("/items/bought?player=" + player));
    }

    /** GET /items/active?player=&lt;uuid&gt; — items currently on sale by the player. */
    public Page fetchActive(UUID player) throws Exception {
        return parsePage(get("/items/active?player=" + player));
    }

    /** GET /items/history?player=&lt;uuid&gt; — the player's past activity. */
    public Page fetchHistory(UUID player) throws Exception {
        return parsePage(get("/items/history?player=" + player));
    }

    /**
     * GET /items/poll — long-poll. Blocks server-side until the feed changes
     * (version bump) or the timeout elapses; useful for live auto-refresh.
     */
    public Page pollFirstPage(UUID player, int since, int timeoutSeconds) throws Exception {
        return parsePage(get("/items/poll?page=0&player=" + player + "&since=" + since + "&timeout=" + timeoutSeconds));
    }

    /** POST /list — puts the held item on sale. Provenance double-check in backend. */
    public void sell(UUID player, String playerName, String material, int amount, double price) throws Exception {
        sell(player, playerName, material, amount, price, "player", "survival");
    }

    public void sell(UUID player, String playerName, String material, int amount, double price, String source, String origin) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("playerUuid", player.toString());
        body.addProperty("playerName", playerName);
        body.addProperty("material", material);
        body.addProperty("amount", amount);
        body.addProperty("price", price);
        body.addProperty("source", source);
        body.addProperty("origin", origin);
        JsonObject root = parseObject(post("/list", body));
        requireSuccess(root);
    }

    /**
     * POST /items/buy — purchases a listing. The backend moves money server-side
     * and rejects own-listing purchases. Returns the buyer's new balance.
     */
    public double buy(UUID buyer, String buyerName, long listingId) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("wantedId", listingId);
        body.addProperty("buyerId", buyer.toString());
        JsonObject root = parseObject(post("/items/buy", body));
        requireSuccess(root);
        return root.has("balance") ? root.get("balance").getAsDouble() : 0;
    }

    /** POST /items/retrieve — takes an in-sale listing back. Returns {material, amount}. */
    public JsonObject retrieve(UUID seller, long listingId) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("wantedId", listingId);
        body.addProperty("sellerId", seller.toString());
        JsonObject root = parseObject(post("/items/retrieve", body));
        requireSuccess(root);
        return root;
    }

    // ---------------- Auth (UUID-based, mixed online/offline) ----------------

    public boolean isRegistered(UUID player) throws Exception {
        JsonObject root = parseObject(get("/auth/status?player=" + player));
        return root.has("registered") && root.get("registered").getAsBoolean();
    }

    public void register(UUID player, String playerName, String password) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("playerUuid", player.toString());
        body.addProperty("playerName", playerName);
        body.addProperty("password", password);
        JsonObject root = parseObject(post("/auth/register", body));
        requireSuccess(root);
    }

    public void login(UUID player, String password) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("playerUuid", player.toString());
        body.addProperty("password", password);
        JsonObject root = parseObject(post("/auth/login", body));
        requireSuccess(root);
    }

    public void changePassword(UUID player, String oldPassword, String newPassword) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("playerUuid", player.toString());
        body.addProperty("oldPassword", oldPassword);
        body.addProperty("newPassword", newPassword);
        JsonObject root = parseObject(post("/auth/change", body));
        requireSuccess(root);
    }

    // ---------------- Shop catalog (cached 72h) ----------------

    public JsonObject fetchShopCatalog() throws Exception {
        JsonObject root = parseObject(get("/shop/catalog"));
        if (!root.has("items")) throw new ApiException("shop catalog missing items");
        return root;
    }

    // ---------------- Shop buy/sell (server-authoritative) ----------------

    public record ShopResult(double balance, double costOrGain, int amount, String material, String itemId) {}

    /** POST /shop/buy — server validates price & balance, deducts atomically. */
    public ShopResult shopBuy(UUID player, String playerName, String itemId, int amount) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("playerUuid", player.toString());
        body.addProperty("playerName", playerName);
        body.addProperty("itemId", itemId);
        body.addProperty("amount", amount);
        JsonObject root = parseObject(post("/shop/buy", body));
        requireSuccess(root);
        double balance = root.has("balance") ? root.get("balance").getAsDouble() : 0;
        double cost = root.has("cost") ? root.get("cost").getAsDouble() : 0;
        int amt = root.has("amount") ? root.get("amount").getAsInt() : amount;
        String mat = root.has("material") && !root.get("material").isJsonNull() ? root.get("material").getAsString() : "";
        String id = root.has("itemId") && !root.get("itemId").isJsonNull() ? root.get("itemId").getAsString() : itemId;
        return new ShopResult(balance, cost, amt, mat, id);
    }

    /** POST /shop/sell — server validates price, credits atomically. */
    public ShopResult shopSell(UUID player, String playerName, String itemId, int amount) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("playerUuid", player.toString());
        body.addProperty("playerName", playerName);
        body.addProperty("itemId", itemId);
        body.addProperty("amount", amount);
        JsonObject root = parseObject(post("/shop/sell", body));
        requireSuccess(root);
        double balance = root.has("balance") ? root.get("balance").getAsDouble() : 0;
        double gain = root.has("gain") ? root.get("gain").getAsDouble() : 0;
        int amt = root.has("amount") ? root.get("amount").getAsInt() : amount;
        String mat = root.has("material") && !root.get("material").isJsonNull() ? root.get("material").getAsString() : "";
        String id = root.has("itemId") && !root.get("itemId").isJsonNull() ? root.get("itemId").getAsString() : itemId;
        return new ShopResult(balance, gain, amt, mat, id);
    }

    // ---------------- HTTP helpers ----------------

    private String get(String path) throws Exception {
        return send(HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(TIMEOUT)
                .GET()
                .build());
    }

    private String post(String path, JsonObject body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(TIMEOUT)
                .header("Content-Type", "application/json");
        if (!pluginSecret.isBlank()) b.header("x-plugin-secret", pluginSecret);
        return send(b.POST(HttpRequest.BodyPublishers.ofString(body.toString())).build());
    }

    private String send(HttpRequest request) throws Exception {
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        int status = response.statusCode();
        String body = response.body();
        if (body == null) body = "";
        // 3xx redirect (e.g. http → https) → HTML, not JSON. Fail fast with clear message.
        if (status >= 300 && status < 400) {
            String loc = response.headers().firstValue("Location").orElse("");
            throw new ApiException("backend redirected (HTTP " + status + ")" + (loc.isEmpty() ? "" : " → " + loc) + " - use https:// and correct API_URL");
        }
        if (status >= 500) {
            String snippet = body.length() > 300 ? body.substring(0, 300) + "..." : body;
            throw new ApiException("backend error (HTTP " + status + ")" + (snippet.isBlank() ? "" : ": " + snippet));
        }
        if (body.isBlank()) {
            throw new ApiException("empty response from backend (HTTP " + status + ")");
        }
        // For 4xx we still return body – caller will parse and check success/message.
        return body;
    }

    private static JsonObject parseObject(String json) throws Exception {
        if (json == null || json.isBlank()) throw new ApiException("empty response from backend");
        try {
            JsonElement el = JsonParser.parseString(json);
            if (!el.isJsonObject()) throw new ApiException("invalid response from backend: expected JSON object but got " + el);
            return el.getAsJsonObject();
        } catch (ApiException ae) {
            throw ae;
        } catch (Exception e) {
            String snippet = json.length() > 300 ? json.substring(0, 300) + "..." : json;
            throw new ApiException("invalid response from backend: " + snippet);
        }
    }

    private static void requireSuccess(JsonObject root) throws ApiException {
        // Backend always returns {success: true/false} – but Fastify validation errors
        // return {statusCode, error, message, code}. Normalize both.
        if (root.has("success")) {
            JsonElement v = root.get("success");
            if (v != null && !v.isJsonNull() && v.getAsBoolean()) return;
            throw new ApiException(message(root));
        }
        // No success field → treat as failure if statusCode/error present
        if (root.has("statusCode") || root.has("error") || root.has("code")) {
            throw new ApiException(message(root));
        }
        // Unknown shape – require success explicitly
        throw new ApiException(message(root));
    }

    private static String message(JsonObject root) {
        if (root.has("message") && !root.get("message").isJsonNull()) {
            String m = root.get("message").getAsString();
            if (!m.isBlank()) return m;
        }
        if (root.has("error") && !root.get("error").isJsonNull()) {
            String e = root.get("error").getAsString();
            String m = root.has("message") && !root.get("message").isJsonNull() ? root.get("message").getAsString() : "";
            return m.isBlank() ? e : e + ": " + m;
        }
        return "backend rejected the request";
    }

    /** Parses an envelope of the form { "items": [ ... ], "version": n }. */
    private Page parsePage(String json) throws Exception {
        JsonObject root = parseObject(json);
        List<Listing> listings = new ArrayList<>();
        JsonArray array = root.has("items") ? root.getAsJsonArray("items") : null;
        if (array != null) {
            for (JsonElement element : array) {
                if (!element.isJsonObject()) continue;
                JsonObject o = element.getAsJsonObject();
                String id = o.has("id") ? o.get("id").getAsString() : "";
                String seller = o.has("sellerName") ? o.get("sellerName").getAsString() : "";
                String material = o.has("material") && !o.get("material").isJsonNull()
                        ? o.get("material").getAsString() : "";
                int amount = o.has("amount") ? o.get("amount").getAsInt() : 1;
                double price = o.has("price") ? o.get("price").getAsDouble() : 0.0;
                listings.add(new Listing(id, seller, material, amount, price));
            }
        }
        int total = root.has("total") ? root.get("total").getAsInt() : listings.size();
        int totalPages = root.has("totalPages") ? root.get("totalPages").getAsInt() : 1;
        int version = root.has("version") ? root.get("version").getAsInt() : 0;
        return new Page(listings, total, totalPages, version);
    }
}