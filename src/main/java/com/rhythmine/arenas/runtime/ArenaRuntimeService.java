package com.rhythmine.arenas.runtime;

import com.rhythmine.RhythMinePlugin;
import com.rhythmine.difficulty.Difficulty;
import com.rhythmine.difficulty.DifficultyService;
import com.rhythmine.arenas.Arena;
import com.rhythmine.arenas.ArenaManager;
import com.rhythmine.arenas.snapshot.ArenaSnapshotService;
import com.rhythmine.midi.MidiBeatmap;
import com.rhythmine.midi.MidiLoader;
import com.rhythmine.i18n.Messages;
import com.rhythmine.inventory.PlayerInventoryStore;
import com.rhythmine.score.ScoreService;
import com.rhythmine.worldguard.WorldGuardQuery;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Color;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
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

    public record BlockPos(int x, int y, int z) {}
    private record ActiveBlock(long spawnTick, long expiryTick, int midiNote) {}

    public record RunningArena(String arenaId, String songId, BukkitTask task, long startTick, MidiBeatmap beatmap) {}

    private final RhythMinePlugin plugin;
    private final ArenaManager arenas;
    private final ArenaSnapshotService snapshots;
    private final MidiLoader midiLoader;
    private final WorldGuardQuery wgQuery;
    private final ScoreService scores;
    private final PlayerInventoryStore inventoryStore;
    private final Messages messages;
    private final List<Material> spawnPalette;
    private final DifficultyService difficultyService;

    private final Sound beatSound;
    private final float beatVolume;

    private final Map<String, RunningArena> runningByArenaId = new HashMap<>();
    // arenaId -> (pos -> active block data)
    private final Map<String, Map<BlockPos, ActiveBlock>> activeByArenaId = new HashMap<>();
    private record QueuedBlock(MidiBeatmap.SpawnEvent ev, long targetHitTick) {}
    // arenaId -> queued spawn events waiting to be spawned
    private final Map<String, java.util.ArrayDeque<QueuedBlock>> queueByArenaId = new HashMap<>();
    // arenaId -> difficulty for the running match
    private final Map<String, Difficulty> difficultyByArenaId = new HashMap<>();
    // arenaId -> last spawned block position (for reachable placement)
    private final Map<String, BlockPos> lastSpawnPosByArenaId = new HashMap<>();
    private final Map<UUID, ArenaSession> sessionByPlayer = new HashMap<>();
    // playerId -> tick until which miss feedback stays visible on the action bar
    private final Map<UUID, Long> missBannerUntilByPlayer = new HashMap<>();

    public ArenaRuntimeService(
            RhythMinePlugin plugin,
            ArenaManager arenas,
            ArenaSnapshotService snapshots,
            ScoreService scores,
            PlayerInventoryStore inventoryStore,
            Messages messages
    ) {
        this.plugin = plugin;
        this.arenas = arenas;
        this.snapshots = snapshots;
        this.midiLoader = new MidiLoader(plugin.getDataFolder().toPath().resolve("songs"));
        this.wgQuery = new WorldGuardQuery();
        this.scores = scores;
        this.inventoryStore = inventoryStore;
        this.messages = messages;

        this.spawnPalette = readPalette(plugin);
        this.difficultyService = new DifficultyService(plugin);

        this.beatSound = readSound(plugin.getConfig().getString("rhythm.sound.beat", "BLOCK_NOTE_BLOCK_HARP"));
        this.beatVolume = (float) plugin.getConfig().getDouble("rhythm.sound.volume", 0.9);
    }

    public Optional<RunningArena> running(String arenaId) {
        return Optional.ofNullable(runningByArenaId.get(arenaId));
    }

    public Optional<ArenaSession> session(UUID playerId) {
        return Optional.ofNullable(sessionByPlayer.get(playerId));
    }

    public boolean isBreakable(String arenaId, Block b) {
        Map<BlockPos, ActiveBlock> map = activeByArenaId.get(arenaId);
        if (map == null) return false;
        return map.containsKey(new BlockPos(b.getX(), b.getY(), b.getZ()));
    }

    public void removeBreakable(String arenaId, Block b) {
        Map<BlockPos, ActiveBlock> map = activeByArenaId.get(arenaId);
        if (map == null) return;
        map.remove(new BlockPos(b.getX(), b.getY(), b.getZ()));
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

        int ttlTicks = difficultyService.ttlTicks(difficulty);
        int minBeatGapTicks = difficultyService.minBeatGapTicks(difficulty);
        int maxStepDistance = difficultyService.maxStepDistance(difficulty);
        int maxNotesPerTick = Math.max(1, plugin.getConfig().getInt("rhythm.audio.max_notes_per_tick", MidiLoader.DEFAULT_MAX_NOTES_PER_TICK));
        int maxDrumsPerTick = Math.max(0, plugin.getConfig().getInt("rhythm.audio.max_drums_per_tick", MidiLoader.DEFAULT_MAX_DRUMS_PER_TICK));

        MidiBeatmap beatmap;
        try {
            beatmap = midiLoader.load(songId, minBeatGapTicks, maxNotesPerTick, maxDrumsPerTick);
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to load MIDI '" + songId + "': " + e.getMessage());
            return false;
        }

        // Clear any prior breakable set.
        activeByArenaId.put(arenaId, new HashMap<>());
        queueByArenaId.put(arenaId, new java.util.ArrayDeque<>());
        difficultyByArenaId.put(arenaId, difficulty);
        lastSpawnPosByArenaId.remove(arenaId);

        long startTick = Bukkit.getCurrentTick();
        double speed = Math.max(0.25, Math.min(3.0, plugin.getConfig().getDouble("rhythm.speed", 1.0)));
        // Difficulty scales hit window (TTL), beat spacing, and reach distance rather than rushing audio tempo.
        double mult = speed;
        long leadInBeatmapTicks = (long) Math.ceil(ttlTicks * mult);
        long[] state = new long[] { -leadInBeatmapTicks - 1 }; // state[0] = lastElapsed

        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long nowTick = Bukkit.getCurrentTick();
            long rawElapsed = nowTick - startTick;
            long elapsed = (long) Math.floor(rawElapsed * mult) - leadInBeatmapTicks;
            long lastElapsed = state[0];
            state[0] = elapsed;

            // Despawn old blocks to keep the arena clean and the rhythm readable.
            if (cleanupExpired(arenaId, world, nowTick)) {
                // Penalizar al jugador pero NO detener la arena
                for (ArenaSession s : sessionByPlayer.values()) {
                    if (s.arenaId().equals(arenaId)) {
                        s.miss(); // Resetea el combo
                        missBannerUntilByPlayer.put(s.playerId(), nowTick + 25);
                        Player p = Bukkit.getPlayer(s.playerId());
                        if (p != null) {
                            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0f, 0.5f);
                            String msg = "§c§l¡Fallo!   §6§lPuntos: §e" + s.score() + "   §c§lCombo: §c" + s.combo();
                            p.spigot().sendMessage(net.md_5.bungee.api.ChatMessageType.ACTION_BAR, new net.md_5.bungee.api.chat.TextComponent(msg));
                        }
                    }
                }
            }

            renderIndicators(arenaId, arena, world, nowTick);

            var q = queueByArenaId.get(arenaId);
            for (long t = lastElapsed + 1; t <= elapsed; t++) {
                // Play music for the current tick `t`
                for (MidiBeatmap.SpawnEvent ev : beatmap.notesAtTick(t)) {
                    playMidiNote(world, arena, ev);
                }

                // Enqueue events that need to spawn NOW for `t + leadInBeatmapTicks`
                long spawnT = t + leadInBeatmapTicks;
                if (q != null) {
                    for (MidiBeatmap.SpawnEvent ev : beatmap.beatsAtTick(spawnT)) {
                        long targetHitTick = startTick + (long) Math.round((spawnT + leadInBeatmapTicks) / mult);
                        q.addLast(new QueuedBlock(ev, targetHitTick));
                    }
                }
            }

            // Spawn at most until we have `lookahead` active blocks.
            spawnFromQueue(arenaId, arena, world, nowTick, ttlTicks, maxStepDistance);

            // Update Action Bar HUD (every 10 ticks = 0.5s), unless a miss banner is active
            if (nowTick % 10 == 0) {
                for (ArenaSession s : sessionByPlayer.values()) {
                    if (!s.arenaId().equals(arenaId)) continue;
                    if (nowTick < missBannerUntilByPlayer.getOrDefault(s.playerId(), 0L)) continue;
                    Player p = Bukkit.getPlayer(s.playerId());
                    if (p != null) {
                        String msg = "§6§lPuntos: §e" + s.score() + "   §c§lCombo: §c" + s.combo() + "   §a§lMejor: §a" + s.bestCombo();
                        p.spigot().sendMessage(net.md_5.bungee.api.ChatMessageType.ACTION_BAR, new net.md_5.bungee.api.chat.TextComponent(msg));
                    }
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

    private boolean placeRhythmBlock(String arenaId, Arena arena, World world, MidiBeatmap.SpawnEvent ev, long expiryTick, int maxStepDistance) {
        int x1 = Math.min(arena.minX(), arena.maxX());
        int x2 = Math.max(arena.minX(), arena.maxX());
        int z1 = Math.min(arena.minZ(), arena.maxZ());
        int z2 = Math.max(arena.minZ(), arena.maxZ());

        // Aplicar padding (margen interior) para que los bloques no spawneen en los bordes/paredes.
        if (x2 - x1 >= 2) {
            x1 += 1;
            x2 -= 1;
        }
        if (z2 - z1 >= 2) {
            z1 += 1;
            z2 -= 1;
        }

        int width = (x2 - x1 + 1);
        int depth = (z2 - z1 + 1);
        if (width <= 0 || depth <= 0) return false;

        int anchorX = (x1 + x2) / 2;
        int anchorZ = (z1 + z2) / 2;
        BlockPos prev = lastSpawnPosByArenaId.get(arenaId);
        if (prev != null) {
            anchorX = Math.max(x1, Math.min(x2, prev.x()));
            anchorZ = Math.max(z1, Math.min(z2, prev.z()));
        }

        int rx1 = Math.max(x1, anchorX - maxStepDistance);
        int rx2 = Math.min(x2, anchorX + maxStepDistance);
        int rz1 = Math.max(z1, anchorZ - maxStepDistance);
        int rz2 = Math.min(z2, anchorZ + maxStepDistance);

        int rWidth = (rx2 - rx1 + 1);
        int rDepth = (rz2 - rz1 + 1);
        int rArea = rWidth * rDepth;

        // Pseudo-random but deterministic mapping inside the reachable window around the previous block.
        int hash = (ev.lane() * 73856093) ^ ((int) ev.tick() * 19349663);
        int startIdx = Math.floorMod(hash, rArea);

        Block b = null;
        int targetY = arena.floorY() + 1 + ev.heightOffset();
        for (int i = 0; i < rArea; i++) {
            int posIdx = (startIdx + i) % rArea;
            int dx = posIdx % rWidth;
            int dz = posIdx / rWidth;
            Block candidate = world.getBlockAt(rx1 + dx, targetY, rz1 + dz);
            if (!candidate.getType().isAir()) continue;
            // Avoid spawning on the exact same spot as the previous block when alternatives exist.
            if (rArea > 1 && prev != null && candidate.getX() == prev.x() && candidate.getZ() == prev.z()) {
                continue;
            }
            b = candidate;
            break;
        }

        // Fallback: any free block in the reachable window, then full arena.
        if (b == null) {
            for (int x = x1; x <= x2 && b == null; x++) {
                for (int z = z1; z <= z2; z++) {
                    Block candidate = world.getBlockAt(x, targetY, z);
                    if (candidate.getType().isAir()) {
                        b = candidate;
                        break;
                    }
                }
            }
        }

        if (b == null) return false; // Arena is completely full

        Material m = spawnPalette.isEmpty() ? Material.AMETHYST_BLOCK : spawnPalette.get(Math.floorMod(ev.lane(), spawnPalette.size()));
        b.setType(m, false);
        long nowTick = Bukkit.getCurrentTick();
        markBreakable(arenaId, b, nowTick, expiryTick, ev.lane());
        lastSpawnPosByArenaId.put(arenaId, new BlockPos(b.getX(), b.getY(), b.getZ()));

        // Spawn visuals (separate from MIDI playback).
        if (plugin.getConfig().getBoolean("rhythm.particles.spawn", true)) {
            var loc = b.getLocation().add(0.5, 0.5, 0.5);
            world.spawnParticle(Particle.END_ROD, loc, 3, 0.14, 0.22, 0.14, 0.01);
        }

        return true;
    }

    /**
     * Map MIDI note numbers (0..127) into Minecraft note block indices (0..24).
     *
     * We align MIDI C4 (60) to note index 12 (pitch 1.0) and fold by octaves.
     */
    private static int noteIndexFromMidi(int midiNote) {
        int idx = midiNote - 48; // (midi - 60 + 12)
        while (idx < 0) idx += 12;
        while (idx > 24) idx -= 12;
        if (idx < 0) idx = 0;
        if (idx > 24) idx = 24;
        return idx;
    }

    /**
     * Note block pitch mapping used by the client: 0 -> 0.5, 12 -> 1.0, 24 -> 2.0.
     */
    private static float pitchFromNoteIndex(int note) {
        return (float) Math.pow(2.0, (note - 12) / 12.0);
    }

    private static Sound readSound(String name) {
        if (name == null) return Sound.BLOCK_NOTE_BLOCK_HARP;
        try {
            return Sound.valueOf(name);
        } catch (IllegalArgumentException e) {
            return Sound.BLOCK_NOTE_BLOCK_HARP;
        }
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

    private void markBreakable(String arenaId, Block b, long spawnTick, long expiryTick, int midiNote) {
        activeByArenaId.computeIfAbsent(arenaId, k -> new HashMap<>())
                .put(new BlockPos(b.getX(), b.getY(), b.getZ()), new ActiveBlock(spawnTick, expiryTick, midiNote));
    }

    /**
     * @return true if an active block expired (fail condition)
     */
    private boolean cleanupExpired(String arenaId, World world, long nowTick) {
        Map<BlockPos, ActiveBlock> map = activeByArenaId.get(arenaId);
        if (map == null || map.isEmpty()) return false;
        boolean expired = false;
        for (var it = map.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            ActiveBlock ab = e.getValue();
            if (nowTick < ab.expiryTick()) continue;
            BlockPos pos = e.getKey();
            Block b = world.getBlockAt(pos.x(), pos.y(), pos.z());
            if (!b.getType().isAir()) {
                b.setType(Material.AIR, false);
            }
            it.remove();
            expired = true;
        }
        return expired;
    }

    private void playMidiNote(World world, Arena arena, MidiBeatmap.SpawnEvent ev) {
        int midiNote = ev.lane();

        // Play at arena center to keep it coherent.
        int cx = (Math.min(arena.minX(), arena.maxX()) + Math.max(arena.minX(), arena.maxX())) / 2;
        int cz = (Math.min(arena.minZ(), arena.maxZ()) + Math.max(arena.minZ(), arena.maxZ())) / 2;
        var loc = world.getBlockAt(cx, arena.floorY() + 2, cz).getLocation().add(0.5, 0.5, 0.5);

        if (ev.isDrum()) {
            // Standard General MIDI percussion mapping (channel 10 / index 9)
            Sound drumSound = switch (midiNote) {
                case 35, 36 -> Sound.BLOCK_NOTE_BLOCK_BASEDRUM; // Kick drum
                case 38, 40, 37, 39 -> Sound.BLOCK_NOTE_BLOCK_SNARE; // Snare / rim / clap
                default -> Sound.BLOCK_NOTE_BLOCK_HAT; // Hi-hats / cymbals / other percussion
            };
            float drumPitch = (midiNote == 35 || midiNote == 36) ? 0.9f : (midiNote == 38 || midiNote == 40) ? 1.0f : 1.2f;
            world.playSound(loc, drumSound, beatVolume * 0.65f, drumPitch);
            return;
        }

        int note = noteIndexFromMidi(midiNote);
        float pitch = pitchFromNoteIndex(note);

        world.playSound(loc, beatSound, beatVolume, pitch);

        if (plugin.getConfig().getBoolean("rhythm.particles.spawn", true)) {
            world.spawnParticle(Particle.NOTE, loc, 1, note / 24.0, 0.0, 0.0, 1.0);
        }
    }

    private void renderIndicators(String arenaId, Arena arena, World world, long nowTick) {
        if (!plugin.getConfig().getBoolean("rhythm.indicator.enabled", true)) return;

        int interval = Math.max(1, plugin.getConfig().getInt("rhythm.indicator.interval_ticks", 1));
        if ((nowTick % interval) != 0) return;

        Map<BlockPos, ActiveBlock> map = activeByArenaId.get(arenaId);
        if (map == null || map.isEmpty()) return;

        double base = plugin.getConfig().getDouble("rhythm.indicator.size", 1.8);
        int steps = Math.max(4, plugin.getConfig().getInt("rhythm.indicator.steps", 16));
        int thickness = Math.max(1, plugin.getConfig().getInt("rhythm.indicator.thickness", 1));

        String mode = String.valueOf(plugin.getConfig().getString("rhythm.indicator.particle", "DUST")).trim().toUpperCase();
        boolean useBlock = mode.equals("BLOCK");
        Particle particle = useBlock ? Particle.BLOCK : Particle.DUST;
        Object particleData = null;
        if (useBlock) {
            Material mat = Material.matchMaterial(String.valueOf(plugin.getConfig().getString("rhythm.indicator.block", "GLASS")).trim().toUpperCase());
            if (mat == null) mat = Material.GLASS;
            particleData = mat.createBlockData();
        } else {
            String hex = plugin.getConfig().getString("rhythm.indicator.color", "#A78BFA");
            Color c = parseHexColor(hex, Color.fromRGB(167, 139, 250));
            particleData = new Particle.DustOptions(c, 1.25f);
        }

        // Only render for players that are in/near the arena region to keep perf reasonable.
        var receivers = new java.util.ArrayList<Player>();
        for (Player p : world.getPlayers()) {
            if (wgQuery.isInRegion(p.getLocation(), arena.worldGuardRegionId())) {
                receivers.add(p);
            }
        }
        if (receivers.isEmpty()) return;

        // Find the minimum expiry tick (the exact beat we need to hit next)
        long minExpiry = Long.MAX_VALUE;
        for (ActiveBlock ab : map.values()) {
            if (ab.expiryTick() < minExpiry) minExpiry = ab.expiryTick();
        }

        for (var e : map.entrySet()) {
            BlockPos pos = e.getKey();
            ActiveBlock ab = e.getValue();
            
            // Only render the blocks that belong to the IMMEDIATE next beat (handles chords perfectly)
            if (ab.expiryTick() > minExpiry) continue;

            long total = Math.max(1, ab.expiryTick() - ab.spawnTick());
            long remaining = Math.max(0, ab.expiryTick() - nowTick);
            double frac = remaining / (double) total;

            double half = 0.55 + (base * frac);
            double y = pos.y() + 0.12;
            double cx = pos.x() + 0.5;
            double cz = pos.z() + 0.5;

            // Square perimeter points.
            for (int i = 0; i <= steps; i++) {
                double t = i / (double) steps;
                double x = cx - half + (2 * half * t);
                double z = cz - half + (2 * half * t);

                // Top and bottom edges (vary x)
                spawnIndicator(receivers, particle, particleData, x, y, cz - half, thickness);
                spawnIndicator(receivers, particle, particleData, x, y, cz + half, thickness);
                // Left and right edges (vary z)
                spawnIndicator(receivers, particle, particleData, cx - half, y, z, thickness);
                spawnIndicator(receivers, particle, particleData, cx + half, y, z, thickness);
            }

            // Tiny sparkle as urgency increases.
            if (frac < 0.33) {
                double rate = (0.33 - frac) / 0.33;
                int count = (int) Math.ceil(1 + 5 * rate);
                for (int i = 0; i < count; i++) {
                    double ox = (Math.random() - 0.5) * 0.6;
                    double oz = (Math.random() - 0.5) * 0.6;
                    for (Player p : receivers) {
                        p.spawnParticle(Particle.END_ROD, cx + ox, y + 0.10, cz + oz, 1, 0, 0, 0, 0.0);
                    }
                }
            }
        }
    }

    private static void spawnIndicator(java.util.List<Player> receivers, Particle particle, Object data, double x, double y, double z, int thickness) {
        for (Player p : receivers) {
            if (data == null) {
                p.spawnParticle(particle, x, y, z, thickness, 0, 0, 0, 0.0);
            } else {
                p.spawnParticle(particle, x, y, z, thickness, 0, 0, 0, 0.0, data);
            }
        }
    }

    private static Color parseHexColor(String hex, Color fallback) {
        if (hex == null) return fallback;
        String s = hex.trim();
        if (s.startsWith("#")) s = s.substring(1);
        if (s.length() != 6) return fallback;
        try {
            int rgb = Integer.parseInt(s, 16);
            int r = (rgb >> 16) & 0xFF;
            int g = (rgb >> 8) & 0xFF;
            int b = rgb & 0xFF;
            return Color.fromRGB(r, g, b);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void failArena(String arenaId) {
        // Restore inventories of players in this arena and message.
        for (var it = sessionByPlayer.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            ArenaSession s = e.getValue();
            if (!s.arenaId().equals(arenaId)) continue;
            var p = Bukkit.getPlayer(s.playerId());
            if (p != null) {
                p.sendMessage(messages.raw("gameplay.failed"));
                p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 0.6f);
            }
        }
    }

    private void spawnFromQueue(String arenaId, Arena arena, World world, long nowTick, int ttlTicks, int maxStepDistance) {
        var q = queueByArenaId.get(arenaId);
        if (q == null) return;
        Map<BlockPos, ActiveBlock> active = activeByArenaId.get(arenaId);
        if (active == null) return;

        int lookahead = Math.max(1, plugin.getConfig().getInt("rhythm.lookahead", 1));
        long minRemainingTicks = Math.max(14, ttlTicks / 2);

        Set<Long> activeTicks = new HashSet<>();
        for (ActiveBlock ab : active.values()) {
            activeTicks.add(ab.expiryTick());
        }

        while (!q.isEmpty()) {
            QueuedBlock peek = q.peekFirst();
            if (peek == null) break;

            // Drop stale beats that already passed their hit window while waiting in the queue
            // so the player is never punished with impossible instant-miss catch-up blocks.
            if (nowTick >= peek.targetHitTick()) {
                q.pollFirst();
                continue;
            }

            if (!activeTicks.contains(peek.targetHitTick())) {
                if (activeTicks.size() >= lookahead) {
                    break;
                }
                activeTicks.add(peek.targetHitTick());
            }

            QueuedBlock qb = q.pollFirst();
            long expiryTick = Math.max(qb.targetHitTick(), nowTick + minRemainingTicks);
            placeRhythmBlock(arenaId, arena, world, qb.ev(), expiryTick, maxStepDistance);
        }
    }

    public boolean stop(String arenaId, boolean reset) {
        return stop(arenaId, reset, true);
    }

    private boolean stop(String arenaId, boolean reset, boolean submitScores) {
        RunningArena s = runningByArenaId.remove(arenaId);
        if (s == null) return false;
        s.task().cancel();
        activeByArenaId.remove(arenaId);
        queueByArenaId.remove(arenaId);
        difficultyByArenaId.remove(arenaId);
        lastSpawnPosByArenaId.remove(arenaId);

        // Finalize sessions in that arena.
        for (var it = sessionByPlayer.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            ArenaSession sess = e.getValue();
            if (!sess.arenaId().equals(arenaId)) continue;
            missBannerUntilByPlayer.remove(sess.playerId());
            if (submitScores) {
                scores.submit(sess.songId(), sess.playerId(), sess.score());
            }
            Player p = Bukkit.getPlayer(sess.playerId());
            if (p != null) {
                if (inventoryStore.hasSaved(p)) inventoryStore.restore(p);
                p.teleport(sess.startLocation());
                p.setGameMode(sess.startGameMode());
            }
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
        activeByArenaId.clear();
        queueByArenaId.clear();
        difficultyByArenaId.clear();
        lastSpawnPosByArenaId.clear();
        missBannerUntilByPlayer.clear();
    }

    public boolean ensurePlayerSession(UUID playerId, String arenaId, Location startLocation, org.bukkit.GameMode startGameMode) {
        RunningArena running = runningByArenaId.get(arenaId);
        if (running == null) return false;
        sessionByPlayer.putIfAbsent(playerId, new ArenaSession(playerId, arenaId, running.songId(), startLocation, startGameMode));
        return true;
    }

    public void clearArenaState(String arenaId) {
        activeByArenaId.remove(arenaId);
        queueByArenaId.remove(arenaId);
        difficultyByArenaId.remove(arenaId);
        lastSpawnPosByArenaId.remove(arenaId);
        // Remove sessions bound to this arena.
        for (var it = sessionByPlayer.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (e.getValue().arenaId().equals(arenaId)) {
                missBannerUntilByPlayer.remove(e.getKey());
                it.remove();
            }
        }
    }

    public boolean isInArenaRegion(Location loc, Arena arena) {
        return wgQuery.isInRegion(loc, arena.worldGuardRegionId());
    }

    public void surrender(UUID playerId) {
        ArenaSession sess = sessionByPlayer.remove(playerId);
        missBannerUntilByPlayer.remove(playerId);
        if (sess == null) return;
        scores.submit(sess.songId(), sess.playerId(), sess.score());
        Player p = Bukkit.getPlayer(playerId);
        if (p != null) {
            if (inventoryStore.hasSaved(p)) inventoryStore.restore(p);
            p.teleport(sess.startLocation());
            p.setGameMode(sess.startGameMode());
        }
    }

    public void recordHit(UUID playerId) {
        ArenaSession sess = sessionByPlayer.get(playerId);
        if (sess == null) return;
        sess.hit(Bukkit.getCurrentTick());
        missBannerUntilByPlayer.remove(playerId);

        Player p = Bukkit.getPlayer(playerId);
        if (p != null) {
            String msg = "§6§lPuntos: §e" + sess.score() + "   §c§lCombo: §c" + sess.combo() + "   §a§lMejor: §a" + sess.bestCombo();
            p.spigot().sendMessage(net.md_5.bungee.api.ChatMessageType.ACTION_BAR, new net.md_5.bungee.api.chat.TextComponent(msg));
        }
    }

    public Path songsDir() {
        return midiLoader.songsDir();
    }
}
