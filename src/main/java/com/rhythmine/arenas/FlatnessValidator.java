package com.rhythmine.arenas;

import org.bukkit.World;

/**
 * Minimal helper for the "arenas must be flat" constraint.
 *
 * This does not integrate with WorldGuard/WorldEdit yet; it's ready for use once
 * we have an explicit region/bounds for the arena.
 */
public final class FlatnessValidator {
    private FlatnessValidator() {}

    public static boolean isFlat(World world, int minX, int minZ, int maxX, int maxZ, int expectedY) {
        int x1 = Math.min(minX, maxX);
        int x2 = Math.max(minX, maxX);
        int z1 = Math.min(minZ, maxZ);
        int z2 = Math.max(minZ, maxZ);

        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                int y = world.getHighestBlockYAt(x, z);
                if (y != expectedY) return false;
            }
        }
        return true;
    }
}
