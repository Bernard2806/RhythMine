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
        int fallback = switch (d) {
            case EASY -> 60;
            case NORMAL -> 45;
            case HARD -> 32;
            case EXPERT -> 24;
        };
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("rhythm.ttl_ticks");
        if (sec == null) return fallback;
        return Math.max(10, sec.getInt(d.id(), fallback));
    }

    /**
     * Minimum spacing (in song ticks) between consecutive generated rhythm blocks.
     * Prevents fast songs (150–250+ BPM) from becoming physically unplayable.
     */
    public int minBeatGapTicks(Difficulty d) {
        int fallback = switch (d) {
            case EASY -> 55;
            case NORMAL -> 40;
            case HARD -> 28;
            case EXPERT -> 20;
        };
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("rhythm.min_beat_gap_ticks");
        if (sec == null) return fallback;
        return Math.max(8, sec.getInt(d.id(), fallback));
    }

    /**
     * Maximum Manhattan/Chebyshev step distance (in blocks) from the previous
     * spawned block so the player can physically reach it in time.
     */
    public int maxStepDistance(Difficulty d) {
        int fallback = switch (d) {
            case EASY -> 3;
            case NORMAL -> 4;
            case HARD -> 5;
            case EXPERT -> 6;
        };
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("rhythm.max_step_distance");
        if (sec == null) return fallback;
        return Math.max(1, sec.getInt(d.id(), fallback));
    }
}
