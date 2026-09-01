package com.revokers.bazzar.provenance;

import org.bukkit.NamespacedKey;
import org.bukkit.block.ShulkerBox;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public final class ProvenanceService {

    public static final String KEY_NAME = "origin";

    private final NamespacedKey key;
    private final JavaPlugin plugin;
    private Set<ItemOrigin> blockedOrigins;
    private boolean blockUnknownImplicit;

    public ProvenanceService(JavaPlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, KEY_NAME);
        reloadConfig();
    }

    public void reloadConfig() {
        FileConfiguration cfg = plugin.getConfig();
        List<String> blocked = cfg.getStringList("protector.blocked-origins");
        if (blocked.isEmpty()) {
            blocked = List.of("CREATIVE", "COMMAND");
        }
        EnumSet<ItemOrigin> set = EnumSet.noneOf(ItemOrigin.class);
        for (String s : blocked) {
            try {
                set.add(ItemOrigin.valueOf(s.trim().toUpperCase()));
            } catch (IllegalArgumentException ignored) {}
        }
        this.blockedOrigins = set;
        this.blockUnknownImplicit = cfg.getBoolean("protector.block-unknown-implicit", false);
    }

    public NamespacedKey key() {
        return key;
    }

    public Set<ItemOrigin> blockedOrigins() {
        return blockedOrigins;
    }

    public ItemOrigin getOrigin(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return ItemOrigin.SURVIVAL;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return ItemOrigin.SURVIVAL;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String raw = pdc.get(key, PersistentDataType.STRING);
        if (raw == null) {
            return blockUnknownImplicit ? ItemOrigin.UNKNOWN : ItemOrigin.SURVIVAL;
        }
        return ItemOrigin.fromString(raw);
    }

    public void setOrigin(ItemStack stack, ItemOrigin origin) {
        if (stack == null || stack.getType().isAir()) return;
        if (origin == ItemOrigin.SURVIVAL) {
            clearOrigin(stack);
            return;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return;
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, origin.name());
        stack.setItemMeta(meta);
    }

    public void clearOrigin(ItemStack stack) {
        if (stack == null) return;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return;
        meta.getPersistentDataContainer().remove(key);
        stack.setItemMeta(meta);
    }

    public boolean isBlocked(ItemStack stack) {
        return isBlocked(getOrigin(stack)) || hasTaintedInner(stack);
    }

    public boolean isBlocked(ItemOrigin origin) {
        if (origin == ItemOrigin.SURVIVAL) return false;
        return blockedOrigins.contains(origin);
    }

    /** Deep check: shulker box or bundle containing tainted items inside */
    public boolean hasTaintedInner(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return false;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return false;
        // Shulker boxes (and other BlockStateMeta containers)
        if (meta instanceof BlockStateMeta bsm) {
            if (bsm.getBlockState() instanceof ShulkerBox shulker) {
                for (ItemStack inner : shulker.getInventory().getStorageContents()) {
                    if (inner != null && !inner.getType().isAir() && isBlocked(inner)) return true;
                }
            }
        }
        if (meta instanceof BundleMeta bundle) {
            List<ItemStack> items = bundle.getItems();
            if (items != null) {
                for (ItemStack inner : items) {
                    if (inner != null && !inner.getType().isAir() && isBlocked(inner)) return true;
                }
            }
        }
        return false;
    }

    /** Returns outer origin or deepest inner tainted origin */
    public ItemOrigin deepOrigin(ItemStack stack) {
        ItemOrigin outer = getOrigin(stack);
        if (isBlocked(outer)) return outer;
        if (hasTaintedInner(stack)) {
            // Find inner tainted origin
            ItemMeta meta = stack.getItemMeta();
            if (meta instanceof BlockStateMeta bsm && bsm.getBlockState() instanceof ShulkerBox shulker) {
                for (ItemStack inner : shulker.getInventory().getStorageContents()) {
                    if (inner != null && !inner.getType().isAir()) {
                        ItemOrigin o = getOrigin(inner);
                        if (isBlocked(o)) return o;
                        if (isBlocked(inner)) return ItemOrigin.CREATIVE;
                    }
                }
            }
            if (meta instanceof BundleMeta bundle) {
                for (ItemStack inner : bundle.getItems()) {
                    if (inner != null && isBlocked(inner)) return getOrigin(inner);
                }
            }
            return ItemOrigin.CREATIVE;
        }
        return outer;
    }

    /** Returns most restrictive origin between two (taint wins). */
    public static ItemOrigin merge(ItemOrigin a, ItemOrigin b) {
        if (a == ItemOrigin.CREATIVE || b == ItemOrigin.CREATIVE) return ItemOrigin.CREATIVE;
        if (a == ItemOrigin.COMMAND || b == ItemOrigin.COMMAND) return ItemOrigin.COMMAND;
        if (a == ItemOrigin.UNKNOWN || b == ItemOrigin.UNKNOWN) return ItemOrigin.UNKNOWN;
        return ItemOrigin.SURVIVAL;
    }

    /**
     * Mark stack as tainted if not already tainted with a more restrictive origin.
     */
    public void taint(ItemStack stack, ItemOrigin origin) {
        if (stack == null || stack.getType().isAir()) return;
        if (origin == ItemOrigin.SURVIVAL) return;
        ItemOrigin current = getOrigin(stack);
        ItemOrigin merged = merge(current, origin);
        setOrigin(stack, merged);
    }

    public String describeBlocked() {
        if (blockedOrigins.isEmpty()) return "none";
        return blockedOrigins.toString();
    }
}
