package com.rhythmine.i18n;

import org.bukkit.ChatColor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.Map;

public final class Messages {
    private final JavaPlugin plugin;
    private YamlConfiguration yml;

    public Messages(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File f = new File(plugin.getDataFolder(), "messages.yml");
        if (!f.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        yml = YamlConfiguration.loadConfiguration(f);
    }

    public String raw(String key) {
        if (yml == null) load();
        String s = yml.getString(key);
        if (s == null) s = key;
        // prefix replacement
        String prefix = yml.getString("prefix", "");
        s = s.replace("{prefix}", prefix);
        return color(s);
    }

    public String format(String key, Map<String, String> vars) {
        String s = raw(key);
        for (var e : vars.entrySet()) {
            s = s.replace("{" + e.getKey() + "}", e.getValue());
        }
        return s;
    }

    private static String color(String s) {
        return ChatColor.translateAlternateColorCodes('&', s);
    }
}
