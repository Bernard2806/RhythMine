package com.rhythmine.arenas;

import org.bukkit.Location;

import java.util.Objects;

public final class Arena {
    private final String id;
    private final String displayName;
    private final String worldName;
    private final Location spawn;
    private final String worldGuardRegionId;
    private final int floorY;
    private final int minX;
    private final int minZ;
    private final int maxX;
    private final int maxZ;

    public Arena(
            String id,
            String displayName,
            String worldName,
            Location spawn,
            String worldGuardRegionId,
            int floorY,
            int minX,
            int minZ,
            int maxX,
            int maxZ
    ) {
        this.id = Objects.requireNonNull(id, "id");
        this.displayName = Objects.requireNonNull(displayName, "displayName");
        this.worldName = Objects.requireNonNull(worldName, "worldName");
        this.spawn = Objects.requireNonNull(spawn, "spawn");
        this.worldGuardRegionId = Objects.requireNonNull(worldGuardRegionId, "worldGuardRegionId");
        this.floorY = floorY;
        this.minX = minX;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxZ = maxZ;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public String worldName() {
        return worldName;
    }

    public Location spawn() {
        return spawn.clone();
    }

    public String worldGuardRegionId() {
        return worldGuardRegionId;
    }

    public int floorY() {
        return floorY;
    }

    public int minX() {
        return minX;
    }

    public int minZ() {
        return minZ;
    }

    public int maxX() {
        return maxX;
    }

    public int maxZ() {
        return maxZ;
    }
}
