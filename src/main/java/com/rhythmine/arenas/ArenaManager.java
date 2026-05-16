package com.rhythmine.arenas;

import com.rhythmine.RhythMinePlugin;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class ArenaManager {
    private final RhythMinePlugin plugin;
    private final Map<String, Arena> arenasById = new LinkedHashMap<>();

    public ArenaManager(RhythMinePlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        arenasById.clear();
        plugin.reloadConfig();
        ConfigurationSection arenas = plugin.getConfig().getConfigurationSection("arenas");
        if (arenas == null) return;

        for (String id : arenas.getKeys(false)) {
            ConfigurationSection a = arenas.getConfigurationSection(id);
            if (a == null) continue;

            String name = a.getString("name", id);
            String world = a.getString("world");
            String region = a.getString("region");
            ConfigurationSection spawn = a.getConfigurationSection("spawn");
            ConfigurationSection floor = a.getConfigurationSection("floor");

            if (world == null || region == null || spawn == null || floor == null) {
                plugin.getLogger().warning("Arena '" + id + "' is missing required fields (world/region/spawn/floor). Skipping.");
                continue;
            }

            int floorY = floor.getInt("y", Integer.MIN_VALUE);
            ConfigurationSection min = floor.getConfigurationSection("min");
            ConfigurationSection max = floor.getConfigurationSection("max");
            if (floorY == Integer.MIN_VALUE || min == null || max == null) {
                plugin.getLogger().warning("Arena '" + id + "' is missing required floor fields (y/min/max). Skipping.");
                continue;
            }

            int minX = min.getInt("x");
            int minZ = min.getInt("z");
            int maxX = max.getInt("x");
            int maxZ = max.getInt("z");

            double x = spawn.getDouble("x");
            double y = spawn.getDouble("y");
            double z = spawn.getDouble("z");
            float yaw = (float) spawn.getDouble("yaw", 0.0);
            float pitch = (float) spawn.getDouble("pitch", 0.0);

            var bWorld = Bukkit.getWorld(world);
            if (bWorld == null) {
                plugin.getLogger().warning("Arena '" + id + "' references unloaded world '" + world + "'. Skipping.");
                continue;
            }

            Location loc = new Location(bWorld, x, y, z, yaw, pitch);
            arenasById.put(id, new Arena(id, name, world, loc, region, floorY, minX, minZ, maxX, maxZ));
        }
    }

    public void save() {
        // Currently config-driven; we keep save() for future admin commands.
        plugin.saveConfig();
    }

    public List<Arena> list() {
        return Collections.unmodifiableList(new ArrayList<>(arenasById.values()));
    }

    public Optional<Arena> get(String id) {
        return Optional.ofNullable(arenasById.get(id));
    }
}
