package com.revokers.bazzar.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;

public final class Menu {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private Menu() {
    }

    /** Bold gradient display name used for GUI item titles. */
    public static Component title(String name) {
        return MM.deserialize("<bold><gradient:#6ee7ff:#a78bfa>" + escape(name) + "</gradient></bold>");
    }

    /** Bold gradient display name with a custom start/end colour pair. */
    public static Component title(String name, String start, String end) {
        return MM.deserialize("<bold><gradient:" + start + ":" + end + ">" + escape(name) + "</gradient></bold>");
    }

    public static Component deserialize(String mini) {
        return MM.deserialize(mini);
    }

    private static String escape(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
