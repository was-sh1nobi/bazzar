package com.revokers.bazzar.provenance;

import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockCookEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.BrewEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.FurnaceExtractEvent;
import org.bukkit.event.inventory.FurnaceSmeltEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.event.inventory.SmithItemEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.BrewerInventory;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.FurnaceInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.StonecutterInventory;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Taint-only listener: tags CREATIVE/COMMAND items, propagates taint through
 * crafting/cooking/merging, and tracks creative-placed blocks to prevent laundering.
 */
public final class ProvenanceListener implements Listener {

    private final ProvenanceService provenance;
    private final JavaPlugin plugin;

    // Blocks placed by creative players or with creative-tagged items -> breaking them yields CREATIVE drops
    // Persisted to survive restart (laundering via restart)
    private final Set<Long> creativePlacedBlocks = ConcurrentHashMap.newKeySet();
    private static final String CREATIVE_BLOCKS_FILE = "creative-blocks.dat";

    // Players who recently ran a give-like command -> next few inventory insertions are COMMAND
    private final Map<UUID, Long> recentCommand = new ConcurrentHashMap<>();
    private final Map<UUID, String> recentCommandName = new ConcurrentHashMap<>();
    private static final long COMMAND_WINDOW_MS = 3000L;
    private static final Set<String> TAINTED_COMMANDS = Set.of(
            "give", "i", "item", "loot", "clone", "fill", "setblock", "summon", "gamerule"
    );
    private static final Set<String> BLOCK_PLACE_COMMANDS = Set.of("clone", "fill", "setblock");

    public ProvenanceListener(JavaPlugin plugin, ProvenanceService provenance) {
        this.plugin = plugin;
        this.provenance = provenance;
        loadCreativeBlocks();
        // Diff-based scan for creative pick-block clone (middle-click) - only taints NEW stacks while in creative
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::scanCreativeDiff, 10L, 5L);
    }

    private final Map<UUID, ItemStack[]> creativeSnapshot = new ConcurrentHashMap<>();

    private void scanCreativeDiff() {
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            UUID uuid = p.getUniqueId();
            ItemStack[] cur = p.getInventory().getStorageContents();
            ItemStack[] prev = creativeSnapshot.get(uuid);
            boolean isCreative = p.getGameMode() == GameMode.CREATIVE;
            boolean recentCmd = isRecentCommand(uuid);
            if (!isCreative && !recentCmd) {
                creativeSnapshot.put(uuid, cloneSnapshot(cur));
                continue;
            }
            if (prev == null) {
                creativeSnapshot.put(uuid, cloneSnapshot(cur));
                continue;
            }
            for (int i = 0; i < cur.length && i < prev.length; i++) {
                ItemStack now = cur[i];
                ItemStack before = prev[i];
                if (now == null || now.getType().isAir()) continue;
                if (provenance.getOrigin(now) != ItemOrigin.SURVIVAL) continue;
                boolean isNew = before == null || before.getType().isAir() || before.getType() != now.getType() || before.getAmount() < now.getAmount();
                if (!isNew) continue;
                if (isCreative) provenance.taint(now, ItemOrigin.CREATIVE);
                else if (recentCmd) provenance.taint(now, ItemOrigin.COMMAND);
            }
            ItemStack cursor = p.getItemOnCursor();
            if (cursor != null && !cursor.getType().isAir() && provenance.getOrigin(cursor) == ItemOrigin.SURVIVAL) {
                if (isCreative) provenance.taint(cursor, ItemOrigin.CREATIVE);
                else if (recentCmd) provenance.taint(cursor, ItemOrigin.COMMAND);
            }
            creativeSnapshot.put(uuid, cloneSnapshot(cur));
        }
    }

    private ItemStack[] cloneSnapshot(ItemStack[] src) {
        ItemStack[] copy = new ItemStack[src.length];
        for (int i = 0; i < src.length; i++) {
            ItemStack s = src[i];
            copy[i] = s == null ? null : s.clone();
        }
        return copy;
    }

    private void loadCreativeBlocks() {
        File f = new File(plugin.getDataFolder(), CREATIVE_BLOCKS_FILE);
        if (!f.isFile()) return;
        try {
            List<String> lines = Files.readAllLines(f.toPath());
            for (String l : lines) {
                try { creativePlacedBlocks.add(Long.parseLong(l.trim())); } catch (NumberFormatException ignored) {}
            }
            if (!creativePlacedBlocks.isEmpty()) plugin.getLogger().info("Loaded " + creativePlacedBlocks.size() + " creative-placed blocks.");
        } catch (IOException e) {
            plugin.getLogger().warning("Could not load creative blocks: " + e.getMessage());
        }
    }

    private void saveCreativeBlocks() {
        File f = new File(plugin.getDataFolder(), CREATIVE_BLOCKS_FILE);
        try {
            Files.createDirectories(f.getParentFile().toPath());
            StringBuilder sb = new StringBuilder();
            for (Long k : creativePlacedBlocks) sb.append(k).append('\n');
            Files.writeString(f.toPath(), sb.toString());
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save creative blocks: " + e.getMessage());
        }
    }



    // ---- Creative source ----

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCreativeInventory(InventoryCreativeEvent event) {
        ItemStack cursor = event.getCursor();
        if (cursor != null && !cursor.getType().isAir()) {
            provenance.taint(cursor, ItemOrigin.CREATIVE);
        }
        ItemStack current = event.getCurrentItem();
        if (current != null && !current.getType().isAir()) {
            provenance.taint(current, ItemOrigin.CREATIVE);
        }
        // Middle-click clone (pick block placed in creative) - cursor/current may be different instance
        // from the hotbar item. Diff-scan handles it next tick, but also taint directly:
        if (event.getWhoClicked() instanceof Player p && p.getGameMode() == GameMode.CREATIVE) {
            ItemStack clone = cursor != null && !cursor.getType().isAir() ? cursor : current;
            if (clone != null && !clone.getType().isAir()) {
                Material mat = clone.getType();
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    for (ItemStack s : p.getInventory().getStorageContents()) {
                        if (s != null && s.getType() == mat && provenance.getOrigin(s) == ItemOrigin.SURVIVAL) {
                            provenance.taint(s, ItemOrigin.CREATIVE);
                            break;
                        }
                    }
                });
            }
        }
    }



    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameModeChange(PlayerGameModeChangeEvent event) {
        // No direct tagging needed; creative inventory events cover items.
        // Block placement tracking uses current gamemode at place time.
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player p = event.getPlayer();
        boolean isCreative = p.getGameMode() == GameMode.CREATIVE;
        ItemStack inHand = event.getItemInHand();
        boolean itemTainted = inHand != null && provenance.isBlocked(inHand);
        boolean isCommandBlock = isRecentBlockCommand(p.getUniqueId());
        if (isCreative || itemTainted || isCommandBlock) {
            Block b = event.getBlockPlaced();
            creativePlacedBlocks.add(blockKey(b));
            saveCreativeBlocks();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockDrop(BlockDropItemEvent event) {
        Block block = event.getBlock();
        long key = blockKey(block);
        if (creativePlacedBlocks.contains(key)) {
            for (var entity : event.getItems()) {
                ItemStack stack = entity.getItemStack();
                provenance.taint(stack, ItemOrigin.CREATIVE);
                entity.setItemStack(stack);
            }
            // Keep entry but also clean up to bound file size after legitimate drop
            // creativePlacedBlocks.remove(key); saveCreativeBlocks();
        }
        // Also if breaker is in creative, drops are tainted
        Player breaker = event.getPlayer();
        if (breaker != null && breaker.getGameMode() == GameMode.CREATIVE) {
            for (var entity : event.getItems()) {
                ItemStack stack = entity.getItemStack();
                provenance.taint(stack, ItemOrigin.CREATIVE);
                entity.setItemStack(stack);
            }
        }
    }

    // --- Explosion laundering: creative block -> TNT/Creeper -> clean drop ---
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        handleExplosionBlocks(event.blockList());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        handleExplosionBlocks(event.blockList());
    }

    private void handleExplosionBlocks(List<Block> blocks) {
        boolean removedAny = false;
        var it = blocks.listIterator();
        while (it.hasNext()) {
            Block b = it.next();
            long key = blockKey(b);
            if (!creativePlacedBlocks.contains(key)) continue;
            // Prevent vanilla clean drop - we will spawn tainted drop and destroy block manually
            it.remove();
            // Capture drops before destroying
            for (ItemStack drop : b.getDrops()) {
                provenance.taint(drop, ItemOrigin.CREATIVE);
                b.getWorld().dropItemNaturally(b.getLocation(), drop);
            }
            // Destroy block to avoid duplication (block stays if we only remove from list)
            b.setType(Material.AIR, false);
            creativePlacedBlocks.remove(key);
            removedAny = true;
        }
        if (removedAny) plugin.getServer().getScheduler().runTask(plugin, this::saveCreativeBlocks);
    }

    // Piston moving creative block -> transfer tracking to new location (otherwise laundered)
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        boolean dirty = false;
        for (Block b : event.getBlocks()) {
            long from = blockKey(b);
            if (!creativePlacedBlocks.contains(from)) continue;
            Block to = b.getRelative(event.getDirection());
            creativePlacedBlocks.add(blockKey(to));
            // Keep old? Old becomes piston base/air, remove
            creativePlacedBlocks.remove(from);
            dirty = true;
        }
        if (dirty) saveCreativeBlocks();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        boolean dirty = false;
        for (Block b : event.getBlocks()) {
            long from = blockKey(b);
            if (!creativePlacedBlocks.contains(from)) continue;
            Block to = b.getRelative(event.getDirection());
            creativePlacedBlocks.add(blockKey(to));
            creativePlacedBlocks.remove(from);
            dirty = true;
        }
        if (dirty) saveCreativeBlocks();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        Block b = event.getBlock();
        long key = blockKey(b);
        if (!creativePlacedBlocks.contains(key)) return;
        // Enderman picking up creative block -> keep tracking at new location if placed
        // For pickup (to AIR), just remove; for place, add new
        if (event.getTo() == org.bukkit.Material.AIR) {
            creativePlacedBlocks.remove(key);
            saveCreativeBlocks();
        } else {
            // Entity placing block (falling sand landing, enderman placing)
            // New block location is same b, but after event it will be new material - keep tracking
            // If it's moving, we keep key (same location)
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBurn(BlockBurnEvent event) {
        Block b = event.getBlock();
        long key = blockKey(b);
        if (creativePlacedBlocks.contains(key)) {
            event.setCancelled(true);
            // Optionally remove and void to prevent farm, but cancel preserves block
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockFade(BlockFadeEvent event) {
        Block b = event.getBlock();
        long key = blockKey(b);
        if (creativePlacedBlocks.contains(key)) {
            // Ice melt, etc. - taint resulting? For ice->water, no drop. Just remove tracking
            creativePlacedBlocks.remove(key);
            saveCreativeBlocks();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        // Item already carries its PDC tag from drop; ensure creative pickups propagate
        ItemStack stack = event.getItem().getItemStack();
        // If player is in creative picking up survival item, do NOT taint (item stays survival)
        // Only taint if player recently used a tainted command and item is untagged (heuristic)
        if (isRecentCommand(player.getUniqueId()) && provenance.getOrigin(stack) == ItemOrigin.SURVIVAL) {
            // Only mark if item appears suspiciously soon after command
            // We schedule a check: if item was just spawned, the Item entity will be recent
            provenance.taint(stack, ItemOrigin.COMMAND);
            event.getItem().setItemStack(stack);
        }
    }

    // ---- Crafting / Furnace propagation ----

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        ItemStack result = event.getInventory().getResult();
        if (result == null || result.getType().isAir()) return;
        CraftingInventory inv = event.getInventory();
        ItemOrigin merged = ItemOrigin.SURVIVAL;
        for (ItemStack ingredient : inv.getMatrix()) {
            if (ingredient == null || ingredient.getType().isAir()) continue;
            merged = ProvenanceService.merge(merged, provenance.getOrigin(ingredient));
            if (merged == ItemOrigin.CREATIVE) break;
        }
        if (merged != ItemOrigin.SURVIVAL) {
            ItemStack copy = result.clone();
            provenance.taint(copy, merged);
            event.getInventory().setResult(copy);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        // Ensure cursor/result already handled via Prepare; also handle shift-click matrix consumption
        ItemStack result = event.getCurrentItem();
        if (result != null && !result.getType().isAir()) {
            // Already tainted via Prepare, but re-apply if needed
            ItemOrigin merged = ItemOrigin.SURVIVAL;
            for (ItemStack ingredient : event.getInventory().getMatrix()) {
                if (ingredient == null || ingredient.getType().isAir()) continue;
                merged = ProvenanceService.merge(merged, provenance.getOrigin(ingredient));
            }
            if (merged != ItemOrigin.SURVIVAL) {
                provenance.taint(result, merged);
            }
        }
    }

    // --- Smelting / cooking taint propagation (creative ore -> ingot laundering) ---
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFurnaceSmelt(FurnaceSmeltEvent event) {
        ItemStack source = event.getSource();
        ItemStack result = event.getResult();
        if (source == null || result == null) return;
        ItemOrigin srcOrigin = provenance.getOrigin(source);
        if (srcOrigin != ItemOrigin.SURVIVAL) {
            provenance.taint(result, srcOrigin);
        }
        // Also deep check for shulker/bundle inside source? Not needed for furnace
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockCook(BlockCookEvent event) {
        ItemStack source = event.getSource();
        ItemStack result = event.getResult();
        if (source == null || result == null) return;
        ItemOrigin srcOrigin = provenance.getOrigin(source);
        if (srcOrigin != ItemOrigin.SURVIVAL) {
            provenance.taint(result, srcOrigin);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBrew(BrewEvent event) {
        BrewerInventory inv = event.getContents();
        ItemStack ingredient = inv.getIngredient();
        if (ingredient == null || ingredient.getType().isAir()) return;
        ItemOrigin ingOrigin = provenance.getOrigin(ingredient);
        if (ingOrigin == ItemOrigin.SURVIVAL) return;
        for (ItemStack pot : event.getResults()) {
            if (pot != null && !pot.getType().isAir()) provenance.taint(pot, ingOrigin);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPrepareSmithing(PrepareSmithingEvent event) {
        ItemStack result = event.getResult();
        if (result == null || result.getType().isAir()) return;
        ItemOrigin merged = ItemOrigin.SURVIVAL;
        for (ItemStack s : event.getInventory().getStorageContents()) {
            if (s == null || s.getType().isAir()) continue;
            merged = ProvenanceService.merge(merged, provenance.getOrigin(s));
        }
        if (merged != ItemOrigin.SURVIVAL) provenance.taint(result, merged);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSmith(SmithItemEvent event) {
        ItemStack result = event.getCurrentItem();
        if (result == null || result.getType().isAir()) return;
        ItemOrigin merged = ItemOrigin.SURVIVAL;
        for (ItemStack s : event.getInventory().getStorageContents()) {
            if (s == null || s.getType().isAir()) continue;
            merged = ProvenanceService.merge(merged, provenance.getOrigin(s));
        }
        if (merged != ItemOrigin.SURVIVAL) provenance.taint(result, merged);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        // Anvil combine: if either input is tainted, output is tainted (prevents laundering via repair/rename)
        ItemStack first = event.getInventory().getFirstItem();
        ItemStack second = event.getInventory().getSecondItem();
        ItemStack result = event.getResult();
        if (result == null || result.getType().isAir()) return;
        ItemOrigin a = first == null ? ItemOrigin.SURVIVAL : provenance.getOrigin(first);
        ItemOrigin b = second == null ? ItemOrigin.SURVIVAL : provenance.getOrigin(second);
        ItemOrigin merged = ProvenanceService.merge(a, b);
        // Also check inner shulker/bundle contents for deep taint
        if (provenance.hasTaintedInner(first) || provenance.hasTaintedInner(second)) merged = ProvenanceService.merge(merged, ItemOrigin.CREATIVE);
        if (merged != ItemOrigin.SURVIVAL) provenance.taint(result, merged);
    }

    // Stonecutter: result inherits input taint (no Prepare event in this API, handle click)
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onStonecutterClick(InventoryClickEvent event) {
        if (!(event.getInventory() instanceof StonecutterInventory inv)) return;
        if (event.getSlot() != 1) return; // result slot
        ItemStack input = inv.getInputItem();
        ItemStack result = event.getCurrentItem();
        if (input == null || result == null || result.getType().isAir()) return;
        ItemOrigin o = provenance.getOrigin(input);
        if (provenance.hasTaintedInner(input)) o = ProvenanceService.merge(o, ItemOrigin.CREATIVE);
        if (o != ItemOrigin.SURVIVAL) provenance.taint(result, o);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPrepareGrindstone(PrepareGrindstoneEvent event) {
        ItemStack upper = event.getInventory().getUpperItem();
        ItemStack lower = event.getInventory().getLowerItem();
        ItemStack result = event.getResult();
        if (result == null || result.getType().isAir()) return;
        ItemOrigin a = upper == null ? ItemOrigin.SURVIVAL : provenance.getOrigin(upper);
        ItemOrigin b = lower == null ? ItemOrigin.SURVIVAL : provenance.getOrigin(lower);
        ItemOrigin merged = ProvenanceService.merge(a, b);
        if (provenance.hasTaintedInner(upper) || provenance.hasTaintedInner(lower)) merged = ProvenanceService.merge(merged, ItemOrigin.CREATIVE);
        if (merged != ItemOrigin.SURVIVAL) provenance.taint(result, merged);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFurnaceExtract(FurnaceExtractEvent event) {
        // Furnace extract doesn't directly give ItemStack with PDC for source; we tag if player is creative
        Player p = event.getPlayer();
        if (p != null && p.getGameMode() == GameMode.CREATIVE) {
            Material mat = event.getItemType();
            plugin.getServer().getScheduler().runTask(plugin, () -> taintNewItems(p, mat, event.getItemAmount(), ItemOrigin.CREATIVE));
        }
        // Also handle tainted input -> extract should already be tainted via FurnaceSmelt, so nothing extra
    }

    // ---- Inventory merge propagation ----

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        ItemStack cursor = event.getCursor();
        ItemStack current = event.getCurrentItem();
        if (cursor == null || current == null) return;
        if (cursor.getType().isAir() || current.getType().isAir()) return;
        if (cursor.getType() != current.getType()) return;
        // Merging stacks: result should be most restrictive
        ItemOrigin a = provenance.getOrigin(cursor);
        ItemOrigin b = provenance.getOrigin(current);
        ItemOrigin merged = ProvenanceService.merge(a, b);
        if (merged != ItemOrigin.SURVIVAL && merged != a) {
            provenance.taint(cursor, merged);
        }
        if (merged != ItemOrigin.SURVIVAL && merged != b) {
            provenance.taint(current, merged);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        ItemStack oldCursor = event.getOldCursor();
        if (oldCursor == null || oldCursor.getType().isAir()) return;
        ItemOrigin origin = provenance.getOrigin(oldCursor);
        if (origin == ItemOrigin.SURVIVAL) return;
        // Dragging tainted stack across slots: new items inherit taint
        event.getNewItems().values().forEach(stack -> provenance.taint(stack, origin));
    }

    // ---- Command heuristic ----

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        String msg = event.getMessage().toLowerCase().split("\\s+")[0].replaceFirst("/", "");
        if (TAINTED_COMMANDS.contains(msg)) {
            UUID uuid = event.getPlayer().getUniqueId();
            recentCommand.put(uuid, System.currentTimeMillis());
            recentCommandName.put(uuid, msg);
            // Schedule scan for COMMAND items appearing in inventory within window
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> scanCommandItems(uuid), 1L);
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> scanCommandItems(uuid), 20L);
        }
    }

    private void scanCommandItems(UUID uuid) {
        Player p = plugin.getServer().getPlayer(uuid);
        if (p == null || !isRecentCommand(uuid)) return;
        for (ItemStack stack : p.getInventory().getStorageContents()) {
            if (stack == null || stack.getType().isAir()) continue;
            if (provenance.getOrigin(stack) != ItemOrigin.SURVIVAL) continue;
            // Heuristic: only tag items that are not already legit-survival?
            // We cannot distinguish; so we conservatively do NOT bulk-tag here to avoid false positives.
            // Instead, tagging happens on pickup of command-spawned entities.
            // This scan is intentionally no-op unless extended.
        }
    }

    private boolean isRecentCommand(UUID uuid) {
        Long t = recentCommand.get(uuid);
        if (t == null) return false;
        if (System.currentTimeMillis() - t > COMMAND_WINDOW_MS) {
            recentCommand.remove(uuid);
            recentCommandName.remove(uuid);
            return false;
        }
        return true;
    }

    private boolean isRecentBlockCommand(UUID uuid) {
        if (!isRecentCommand(uuid)) return false;
        String name = recentCommandName.get(uuid);
        return name != null && BLOCK_PLACE_COMMANDS.contains(name);
    }

    private void taintNewItems(Player p, Material mat, int amount, ItemOrigin origin) {
        int remaining = amount;
        for (ItemStack stack : p.getInventory().getStorageContents()) {
            if (stack == null || stack.getType() != mat) continue;
            if (provenance.getOrigin(stack) != ItemOrigin.SURVIVAL) continue;
            // Taint only up to amount
            ItemOrigin current = provenance.getOrigin(stack);
            if (current == ItemOrigin.SURVIVAL) {
                provenance.taint(stack, origin);
                remaining -= stack.getAmount();
                if (remaining <= 0) break;
            }
        }
    }

    public static long blockKey(Block b) {
        World w = b.getWorld();
        int x = b.getX(), y = b.getY(), z = b.getZ();
        long hash = ((long) x * 3129871L) ^ ((long) z * 116129781L) ^ y;
        hash ^= w.getUID().getMostSignificantBits() ^ w.getUID().getLeastSignificantBits();
        return hash;
    }

    // Allow clearing stale entries on chunk unload etc if needed
    public void clearCreativeBlock(long key) {
        creativePlacedBlocks.remove(key);
    }
}
