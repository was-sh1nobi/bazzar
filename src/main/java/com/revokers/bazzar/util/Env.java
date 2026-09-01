package com.revokers.bazzar.util;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

/**
 * Minimal .env reader for the plugin. Values are resolved from (highest
 * priority first): a {@code plugins/bazzar/.env} file in the plugin's data
 * folder, then the {@code .env} resource bundled inside the jar. Keys are
 * trimmed, lines starting with '#' are ignored.
 */
public final class Env {

    private final Map<String, String> values = new HashMap<>();

    public Env(JavaPlugin plugin) {
        loadBundled(plugin);
        loadFile(new File(plugin.getDataFolder(), ".env"));
    }

    public String get(String key, String fallback) {
        String value = values.get(key);
        return value == null ? fallback : value;
    }

    private void loadBundled(JavaPlugin plugin) {
        try (InputStream in = plugin.getResource(".env")) {
            if (in != null) {
                parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        } catch (IOException ignored) {
        }
    }

    private void loadFile(File file) {
        if (!file.isFile()) return;
        try {
            parse(Files.readString(file.toPath(), StandardCharsets.UTF_8));
        } catch (IOException ignored) {
        }
    }

    private void parse(String content) {
        for (String raw : content.split("\\R")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String key = line.substring(0, eq).trim();
            String value = line.substring(eq + 1).trim();
            if (!key.isEmpty()) {
                values.put(key, value);
            }
        }
    }
}