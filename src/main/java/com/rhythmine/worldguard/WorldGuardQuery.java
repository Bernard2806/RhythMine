package com.rhythmine.worldguard;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import org.bukkit.Location;

public final class WorldGuardQuery {
    public boolean isInRegion(Location loc, String regionId) {
        var container = WorldGuard.getInstance().getPlatform().getRegionContainer();
        var query = container.createQuery();
        var weLoc = BukkitAdapter.adapt(loc);
        ApplicableRegionSet set = query.getApplicableRegions(weLoc);
        for (ProtectedRegion r : set) {
            if (r.getId().equalsIgnoreCase(regionId)) return true;
        }
        return false;
    }
}
