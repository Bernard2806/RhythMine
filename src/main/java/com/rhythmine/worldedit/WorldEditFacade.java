package com.rhythmine.worldedit;

import com.sk89q.worldedit.IncompleteRegionException;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.regions.Region;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.Optional;

public final class WorldEditFacade {

    public record FlatSelection(World world, int minX, int minZ, int maxX, int maxZ, int y) {}

    public Optional<FlatSelection> getFlatSelection(Player player) {
        var wePlayer = BukkitAdapter.adapt(player);
        var session = WorldEdit.getInstance().getSessionManager().get(wePlayer);

        Region region;
        try {
            region = session.getSelection(session.getSelectionWorld());
        } catch (IncompleteRegionException e) {
            return Optional.empty();
        }

        var min = region.getMinimumPoint();
        var max = region.getMaximumPoint();

        if (min.getBlockY() != max.getBlockY()) {
            return Optional.empty();
        }

        World world = player.getWorld();
        return Optional.of(new FlatSelection(
                world,
                min.getBlockX(),
                min.getBlockZ(),
                max.getBlockX(),
                max.getBlockZ(),
                min.getBlockY()
        ));
    }
}
