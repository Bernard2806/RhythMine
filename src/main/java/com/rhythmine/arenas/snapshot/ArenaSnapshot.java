package com.rhythmine.arenas.snapshot;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

import java.util.HashMap;
import java.util.Map;

/**
 * Minimal snapshot for resetting a rectangular prism.
 *
 * Stores BlockData (not tile entity NBT). Good enough for early prototyping.
 */
public final class ArenaSnapshot {
    private final Map<Long, BlockData> blocks;

    public ArenaSnapshot(Map<Long, BlockData> blocks) {
        this.blocks = blocks;
    }

    public void restore(Iterable<Block> targets) {
        for (Block b : targets) {
            BlockData data = blocks.get(key(b.getX(), b.getY(), b.getZ()));
            if (data == null) {
                b.setType(Material.AIR, false);
            } else {
                b.setBlockData(data, false);
            }
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static long key(int x, int y, int z) {
        // Pack coords into a long (range is fine for typical arenas).
        // 21 bits each for x,z and 22 bits for y.
        long lx = ((long) x & 0x1FFFFF);
        long ly = ((long) y & 0x3FFFFF);
        long lz = ((long) z & 0x1FFFFF);
        return (lx << 43) | (ly << 21) | lz;
    }

    public static final class Builder {
        private final Map<Long, BlockData> blocks = new HashMap<>();

        public void put(Block b) {
            blocks.put(key(b.getX(), b.getY(), b.getZ()), b.getBlockData().clone());
        }

        public ArenaSnapshot build() {
            return new ArenaSnapshot(new HashMap<>(blocks));
        }
    }
}
