package com.rhythmine.difficulty;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;

public final class DifficultyService {
    private final JavaPlugin plugin;

    public DifficultyService(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public double multiplier(Difficulty d) {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("rhythm.difficulties");
        if (sec == null) return 1.0;
        return sec.getDouble(d.id(), 1.0);
    }

    /**
     * Time window (in server ticks) to break an active rhythm block.
     */
    public int ttlTicks(Difficulty d) {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("rhythm.ttl_ticks");
        if (sec == null) return 30;
        return Math.max(5, sec.getInt(d.id(), 30));
    }
}
