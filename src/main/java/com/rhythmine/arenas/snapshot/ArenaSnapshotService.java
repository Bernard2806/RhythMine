package com.rhythmine.arenas.snapshot;

import com.rhythmine.arenas.Arena;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class ArenaSnapshotService {
    private final Map<String, ArenaSnapshot> snapshotsByArenaId = new HashMap<>();

    public Optional<ArenaSnapshot> get(String arenaId) {
        return Optional.ofNullable(snapshotsByArenaId.get(arenaId));
    }

    public void capture(Arena arena, int minY, int maxY) {
        World world = Bukkit.getWorld(arena.worldName());
        if (world == null) return;

        int x1 = Math.min(arena.minX(), arena.maxX());
        int x2 = Math.max(arena.minX(), arena.maxX());
        int z1 = Math.min(arena.minZ(), arena.maxZ());
        int z2 = Math.max(arena.minZ(), arena.maxZ());

        int y1 = Math.min(minY, maxY);
        int y2 = Math.max(minY, maxY);

        ArenaSnapshot.Builder b = ArenaSnapshot.builder();
        for (int x = x1; x <= x2; x++) {
            for (int y = y1; y <= y2; y++) {
                for (int z = z1; z <= z2; z++) {
                    b.put(world.getBlockAt(x, y, z));
                }
            }
        }
        snapshotsByArenaId.put(arena.id(), b.build());
    }

    public boolean restore(Arena arena, int minY, int maxY) {
        World world = Bukkit.getWorld(arena.worldName());
        if (world == null) return false;

        ArenaSnapshot snap = snapshotsByArenaId.get(arena.id());
        if (snap == null) return false;

        int x1 = Math.min(arena.minX(), arena.maxX());
        int x2 = Math.max(arena.minX(), arena.maxX());
        int z1 = Math.min(arena.minZ(), arena.maxZ());
        int z2 = Math.max(arena.minZ(), arena.maxZ());

        int y1 = Math.min(minY, maxY);
        int y2 = Math.max(minY, maxY);

        List<Block> blocks = new ArrayList<>((x2 - x1 + 1) * (y2 - y1 + 1) * (z2 - z1 + 1));
        for (int x = x1; x <= x2; x++) {
            for (int y = y1; y <= y2; y++) {
                for (int z = z1; z <= z2; z++) {
                    blocks.add(world.getBlockAt(x, y, z));
                }
            }
        }
        snap.restore(blocks);
        return true;
    }
}
