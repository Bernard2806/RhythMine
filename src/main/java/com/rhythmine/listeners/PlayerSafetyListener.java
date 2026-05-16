package com.rhythmine.listeners;

import com.rhythmine.inventory.PlayerInventoryStore;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

public final class PlayerSafetyListener implements Listener {
    private final PlayerInventoryStore inventoryStore;

    public PlayerSafetyListener(PlayerInventoryStore inventoryStore) {
        this.inventoryStore = inventoryStore;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        // If they disconnect mid-session, at least restore inventory when possible.
        // We can't safely teleport or message here; just restore.
        if (inventoryStore.hasSaved(p)) {
            inventoryStore.restore(p);
        }
    }
}
