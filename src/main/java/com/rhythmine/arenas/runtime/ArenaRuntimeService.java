package com.rhythmine.arenas.runtime;

import com.rhythmine.RhythMinePlugin;
import com.rhythmine.difficulty.Difficulty;
import com.rhythmine.difficulty.DifficultyService;
import com.rhythmine.arenas.Arena;
import com.rhythmine.arenas.ArenaManager;
import com.rhythmine.arenas.snapshot.ArenaSnapshotService;
import com.rhythmine.midi.MidiBeatmap;
import com.rhythmine.midi.MidiLoader;
import com.rhythmine.score.ScoreService;
import com.rhythmine.worldguard.WorldGuardQuery;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.scheduler.BukkitTask;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class ArenaRuntimeService {

    public record RunningArena(String arenaId, String songId, BukkitTask task, long startTick, MidiBeatmap beatmap) {}

    private final RhythMinePlugin plugin;
    private final ArenaManager arenas;
    private final ArenaSnapshotService snapshots;
    private final MidiLoader midiLoader;
    private final WorldGuardQuery wgQuery;
    private final ScoreService scores;
    private final List<Material> spawnPalette;
    private final DifficultyService difficultyService;

    private final Map<String, RunningArena> runningByArenaId = new HashMap<>();
    private final Map<String, Set<Long>> breakableBlocksByArenaId = new HashMap<>();
    private final Map<UUID, ArenaSession> sessionByPlayer = new HashMap<>();

    public ArenaRuntimeService(RhythMinePlugin plugin, ArenaManager arenas, ArenaSnapshotService snapshots, ScoreService scores) {
        this.plugin = plugin;
        this.arenas = arenas;
        this.snapshots = snapshots;
        this.midiLoader = new MidiLoader(plugin.getDataFolder().toPath().resolve("songs"));
        this.wgQuery = new WorldGuardQuery();
        this.scores = scores;

        this.spawnPalette = readPalette(plugin);
        this.difficultyService = new DifficultyService(plugin);
    }

    public Optional<RunningArena> running(String arenaId) {
        return Optional.ofNullable(runningByArenaId.get(arenaId));
    }

    public Optional<ArenaSession> session(UUID playerId) {
        return Optional.ofNullable(sessionByPlayer.get(playerId));
    }

    public boolean isBreakable(String arenaId, Block b) {
        Set<Long> set = breakableBlocksByArenaId.get(arenaId);
        if (set == null) return false;
        return set.contains(pack(b.getX(), b.getY(), b.getZ()));
    }

    public boolean start(String arenaId, String songId) {
        return start(arenaId, songId, Difficulty.NORMAL);
    }

    public boolean start(String arenaId, String songId, Difficulty difficulty) {
        if (runningByArenaId.containsKey(arenaId)) return false;

        Arena arena = arenas.get(arenaId).orElse(null);
        if (arena == null) return false;

        World world = Bukkit.getWorld(arena.worldName());
        if (world == null) return false;

        // Ensure we have a snapshot.
        snapshots.capture(arena, arena.floorY(), arena.floorY() + 60);

        MidiBeatmap beatmap;
        try {
            beatmap = midiLoader.load(songId);
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to load MIDI '" + songId + "': " + e.getMessage());
            return false;
        }

        // Clear any prior breakable set.
        breakableBlocksByArenaId.put(arenaId, new HashSet<>());

        long startTick = Bukkit.getCurrentTick();
        double mult = Math.max(0.25, Math.min(4.0, difficultyService.multiplier(difficulty)));

        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long nowTick = Bukkit.getCurrentTick();
            long rawElapsed = nowTick - startTick;
            long elapsed = (long) Math.floor(rawElapsed * mult);

            for (MidiBeatmap.SpawnEvent ev : beatmap.eventsAtTick(elapsed)) {
                placeRhythmBlock(arenaId, arena, world, ev);
            }

            // Mark misses (if player didn't hit anything for a while).
            for (ArenaSession s : sessionByPlayer.values()) {
                if (!s.arenaId().equals(arenaId)) continue;
                if (s.lastHitTick() >= 0 && (nowTick - s.lastHitTick()) > 20) {
                    s.miss();
                }
            }

            // End song.
            if (elapsed > beatmap.totalTicks() + 40) {
                stop(arenaId, true);
            }
        }, 1L, 1L);

        runningByArenaId.put(arenaId, new RunningArena(arenaId, songId, task, startTick, beatmap));
        return true;
    }

    private void placeRhythmBlock(String arenaId, Arena arena, World world, MidiBeatmap.SpawnEvent ev) {
        int x1 = Math.min(arena.minX(), arena.maxX());
        int x2 = Math.max(arena.minX(), arena.maxX());
        int z1 = Math.min(arena.minZ(), arena.maxZ());
        int z2 = Math.max(arena.minZ(), arena.maxZ());

        int width = (x2 - x1 + 1);
        int depth = (z2 - z1 + 1);
        if (width <= 0 || depth <= 0) return;

        // Deterministic mapping from lane to position.
        int lane = Math.floorMod(ev.lane(), width * depth);
        int dx = lane % width;
        int dz = lane / width;

        int x = x1 + dx;
        int z = z1 + Math.floorMod(dz, depth);
        int y = arena.floorY() + 1 + ev.heightOffset();

        Block b = world.getBlockAt(x, y, z);
        if (!b.getType().isAir()) return;

        Material m = spawnPalette.isEmpty() ? Material.AMETHYST_BLOCK : spawnPalette.get(Math.floorMod(ev.lane(), spawnPalette.size()));
        b.setType(m, false);
        markBreakable(arenaId, b);
    }

    private static List<Material> readPalette(RhythMinePlugin plugin) {
        List<String> names = plugin.getConfig().getStringList("rhythm.blocks");
        if (names == null || names.isEmpty()) {
            return List.of(Material.AMETHYST_BLOCK);
        }
        java.util.ArrayList<Material> out = new java.util.ArrayList<>();
        for (String n : names) {
            if (n == null) continue;
            Material m = Material.matchMaterial(n);
            if (m == null || m.isAir()) {
                plugin.getLogger().warning("Unknown/invalid rhythm block material in config: " + n);
                continue;
            }
            out.add(m);
        }
        return List.copyOf(out);
    }

    private void markBreakable(String arenaId, Block b) {
        breakableBlocksByArenaId.computeIfAbsent(arenaId, k -> new HashSet<>()).add(pack(b.getX(), b.getY(), b.getZ()));
    }

    public boolean stop(String arenaId, boolean reset) {
        RunningArena s = runningByArenaId.remove(arenaId);
        if (s == null) return false;
        s.task().cancel();
        breakableBlocksByArenaId.remove(arenaId);

        // Finalize sessions in that arena (submit to top).
        for (var it = sessionByPlayer.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            ArenaSession sess = e.getValue();
            if (!sess.arenaId().equals(arenaId)) continue;
            scores.submit(sess.songId(), sess.playerId(), sess.score());
            it.remove();
        }

        if (reset) {
            arenas.get(arenaId).ifPresent(arena -> snapshots.restore(arena, arena.floorY(), arena.floorY() + 60));
        }
        return true;
    }

    public void stopAll() {
        for (String arenaId : Set.copyOf(runningByArenaId.keySet())) {
            stop(arenaId, false);
        }
        runningByArenaId.clear();
        breakableBlocksByArenaId.clear();
    }

    public boolean ensurePlayerSession(UUID playerId, String arenaId) {
        RunningArena running = runningByArenaId.get(arenaId);
        if (running == null) return false;
        sessionByPlayer.putIfAbsent(playerId, new ArenaSession(playerId, arenaId, running.songId()));
        return true;
    }

    public boolean isInArenaRegion(Location loc, Arena arena) {
        return wgQuery.isInRegion(loc, arena.worldGuardRegionId());
    }

    public void surrender(UUID playerId) {
        ArenaSession sess = sessionByPlayer.remove(playerId);
        if (sess == null) return;
        scores.submit(sess.songId(), sess.playerId(), sess.score());
    }

    public void recordHit(UUID playerId) {
        ArenaSession sess = sessionByPlayer.get(playerId);
        if (sess == null) return;
        sess.hit(Bukkit.getCurrentTick());
    }

    public Path songsDir() {
        return midiLoader.songsDir();
    }

    private static long pack(int x, int y, int z) {
        long lx = ((long) x & 0x1FFFFF);
        long ly = ((long) y & 0x3FFFFF);
        long lz = ((long) z & 0x1FFFFF);
        return (lx << 43) | (ly << 21) | lz;
    }
}
