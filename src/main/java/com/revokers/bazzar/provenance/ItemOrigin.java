package com.revokers.bazzar.provenance;

/**
 * Provenance marks for economy anti-abuse.
 * Inverted model: {@code SURVIVAL} is implicit (no PDC tag).
 * Only tainted origins are stored on the ItemStack.
 */
public enum ItemOrigin {
    SURVIVAL,
    CREATIVE,
    COMMAND,
    UNKNOWN;

    public static ItemOrigin fromString(String raw) {
        if (raw == null) return SURVIVAL;
        try {
            return valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return UNKNOWN;
        }
    }

    public boolean isTainted() {
        return this == CREATIVE || this == COMMAND || this == UNKNOWN;
    }
}
