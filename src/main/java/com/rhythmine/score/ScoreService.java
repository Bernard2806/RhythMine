package com.rhythmine.score;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ScoreService {
    public record Entry(UUID playerId, String playerName, int score) {}

    private final File file;
    private final Map<String, List<Entry>> topBySongId = new HashMap<>();

    public ScoreService(File file) {
        this.file = file;
    }

    public void load() {
        topBySongId.clear();
        if (!file.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection songs = yml.getConfigurationSection("songs");
        if (songs == null) return;

        for (String songId : songs.getKeys(false)) {
            ConfigurationSection s = songs.getConfigurationSection(songId);
            if (s == null) continue;
            List<Map<?, ?>> list = s.getMapList("top");
            List<Entry> entries = new ArrayList<>();
            for (Map<?, ?> m : list) {
                Object pid = m.get("playerId");
                Object pname = m.get("playerName");
                Object score = m.get("score");
                if (!(pid instanceof String) || !(pname instanceof String) || !(score instanceof Number)) continue;
                try {
                    entries.add(new Entry(UUID.fromString((String) pid), (String) pname, ((Number) score).intValue()));
                } catch (IllegalArgumentException ignored) {
                }
            }
            entries.sort(Comparator.comparingInt(Entry::score).reversed());
            if (entries.size() > 10) entries = entries.subList(0, 10);
            topBySongId.put(songId, entries);
        }
    }

    public void save() {
        YamlConfiguration yml = new YamlConfiguration();
        for (var e : topBySongId.entrySet()) {
            String songId = e.getKey();
            List<Entry> entries = e.getValue();
            List<Map<String, Object>> out = new ArrayList<>();
            for (Entry ent : entries) {
                Map<String, Object> m = new HashMap<>();
                m.put("playerId", ent.playerId().toString());
                m.put("playerName", ent.playerName());
                m.put("score", ent.score());
                out.add(m);
            }
            yml.set("songs." + songId + ".top", out);
        }

        try {
            yml.save(file);
        } catch (IOException ignored) {
        }
    }

    public List<Entry> top(String songId) {
        return topBySongId.getOrDefault(songId, List.of());
    }

    public void submit(String songId, UUID playerId, int score) {
        OfflinePlayer op = Bukkit.getOfflinePlayer(playerId);
        String name = op.getName() != null ? op.getName() : playerId.toString();

        List<Entry> entries = new ArrayList<>(topBySongId.getOrDefault(songId, List.of()));
        entries.add(new Entry(playerId, name, score));
        entries.sort(Comparator.comparingInt(Entry::score).reversed());

        // Keep best per player.
        Map<UUID, Entry> best = new HashMap<>();
        for (Entry e : entries) {
            Entry cur = best.get(e.playerId());
            if (cur == null || e.score() > cur.score()) best.put(e.playerId(), e);
        }
        entries = new ArrayList<>(best.values());
        entries.sort(Comparator.comparingInt(Entry::score).reversed());
        if (entries.size() > 10) entries = entries.subList(0, 10);

        topBySongId.put(songId, entries);
    }
}
