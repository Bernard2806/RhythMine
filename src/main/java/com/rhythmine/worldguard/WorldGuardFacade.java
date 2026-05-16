package com.rhythmine.worldguard;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import org.bukkit.World;

public final class WorldGuardFacade {
    public boolean upsertArenaRegion(World world, String regionId, int minX, int minZ, int maxX, int maxZ) {
        RegionManager rm = WorldGuard.getInstance().getPlatform().getRegionContainer().get(BukkitAdapter.adapt(world));
        if (rm == null) return false;

        int x1 = Math.min(minX, maxX);
        int x2 = Math.max(minX, maxX);
        int z1 = Math.min(minZ, maxZ);
        int z2 = Math.max(minZ, maxZ);

        int minY = world.getMinHeight();
        int maxY = world.getMaxHeight() - 1;

        var min = com.sk89q.worldedit.math.BlockVector3.at(x1, minY, z1);
        var max = com.sk89q.worldedit.math.BlockVector3.at(x2, maxY, z2);
        ProtectedRegion region = new ProtectedCuboidRegion(regionId, min, max);

        // Default protection: deny building/breaking; we'll allow plugin-controlled blocks later.
        region.setFlag(Flags.BLOCK_BREAK, com.sk89q.worldguard.protection.flags.StateFlag.State.DENY);
        region.setFlag(Flags.BLOCK_PLACE, com.sk89q.worldguard.protection.flags.StateFlag.State.DENY);

        rm.addRegion(region);
        try {
            rm.save();
        } catch (Exception ignored) {
            // WorldGuard may fail to save depending on backend; region still exists in-memory.
        }
        return true;
    }
}
