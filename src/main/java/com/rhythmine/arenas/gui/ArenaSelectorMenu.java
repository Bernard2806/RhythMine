package com.rhythmine.arenas.gui;

import com.rhythmine.RhythMinePlugin;
import com.rhythmine.arenas.Arena;
import com.rhythmine.arenas.ArenaManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ArenaSelectorMenu implements Listener {
    private static final String TITLE = "RhythMine Arenas";

    private final RhythMinePlugin plugin;
    private final ArenaManager arenaManager;
    private final Map<Integer, String> slotToArenaId = new HashMap<>();

    public ArenaSelectorMenu(RhythMinePlugin plugin, ArenaManager arenaManager) {
        this.plugin = plugin;
        this.arenaManager = arenaManager;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public void open(Player player) {
        List<Arena> arenas = arenaManager.list();
        int size = Math.min(54, Math.max(9, ((arenas.size() + 8) / 9) * 9));
        Inventory inv = Bukkit.createInventory(player, size, TITLE);

        slotToArenaId.clear();
        for (int i = 0; i < arenas.size() && i < size; i++) {
            Arena a = arenas.get(i);
            ItemStack item = new ItemStack(Material.NOTE_BLOCK);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(a.displayName());
                List<String> lore = new ArrayList<>();
                lore.add("ID: " + a.id());
                lore.add("World: " + a.worldName());
                lore.add("Region: " + a.worldGuardRegionId());
                meta.setLore(lore);
                item.setItemMeta(meta);
            }
            inv.setItem(i, item);
            slotToArenaId.put(i, a.id());
        }

        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getView().getTitle() == null || !e.getView().getTitle().equals(TITLE)) return;

        e.setCancelled(true);
        Integer slot = e.getRawSlot();
        String arenaId = slotToArenaId.get(slot);
        if (arenaId == null) return;

        arenaManager.get(arenaId).ifPresent(arena -> {
            p.closeInventory();
            p.teleport(arena.spawn());
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1.0f, 1.2f);
        });
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getView().getTitle() == null || !e.getView().getTitle().equals(TITLE)) return;
        // Keep mapping small; menu is rebuilt per open.
        slotToArenaId.clear();
    }

    public void shutdown() {
        HandlerList.unregisterAll(this);
        slotToArenaId.clear();
    }
}
