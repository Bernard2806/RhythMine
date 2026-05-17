package com.rhythmine.songs;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class SongCatalog {

    public record Song(String id, String fileName, boolean enabled) {}

    private final Path songsDir;
    private final File stateFile;

    // id -> enabled
    private final Map<String, Boolean> enabledById = new HashMap<>();

    public SongCatalog(Path songsDir, File stateFile) {
        this.songsDir = songsDir;
        this.stateFile = stateFile;
    }

    public void load() {
        enabledById.clear();
        if (!stateFile.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(stateFile);
        var sec = yml.getConfigurationSection("songs");
        if (sec == null) return;
        for (String id : sec.getKeys(false)) {
            enabledById.put(id, sec.getBoolean(id + ".enabled", true));
        }
    }

    public void save() {
        YamlConfiguration yml = new YamlConfiguration();
        for (var e : enabledById.entrySet()) {
            yml.set("songs." + e.getKey() + ".enabled", e.getValue());
        }
        try {
            yml.save(stateFile);
        } catch (IOException ignored) {
        }
    }

    public List<Song> listAll() {
        File dir = songsDir.toFile();
        File[] files = dir.listFiles((d, name) -> name.toLowerCase().endsWith(".mid"));
        if (files == null) return List.of();

        List<Song> out = new ArrayList<>();
        for (File f : files) {
            String name = f.getName();
            if (name.length() <= 4) continue;
            String id = name.substring(0, name.length() - 4);
            boolean enabled = enabledById.getOrDefault(id, true);
            out.add(new Song(id, name, enabled));
        }
        out.sort((a, b) -> String.CASE_INSENSITIVE_ORDER.compare(a.id(), b.id()));
        return out;
    }

    public List<Song> listEnabled() {
        List<Song> all = listAll();
        List<Song> out = new ArrayList<>();
        for (Song s : all) {
            if (s.enabled()) out.add(s);
        }
        return out;
    }

    public boolean toggle(String id) {
        boolean next = !enabledById.getOrDefault(id, true);
        enabledById.put(id, next);
        return next;
    }

    public boolean isEnabled(String id) {
        return enabledById.getOrDefault(id, true);
    }

    public boolean delete(String id) {
        File f = songsDir.resolve(id + ".mid").toFile();
        boolean existed = f.exists();
        boolean ok = !existed || f.delete();
        if (ok) {
            enabledById.remove(id);
        }
        return ok && existed;
    }

    public Path songsDir() {
        return songsDir;
    }
}
