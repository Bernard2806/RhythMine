package com.rhythmine.rythm.gui;

import com.rhythmine.arenas.Arena;
import com.rhythmine.arenas.ArenaManager;
import com.rhythmine.arenas.gui.DifficultyMenu;
import com.rhythmine.arenas.runtime.ArenaRuntimeService;
import com.rhythmine.i18n.Messages;
import com.rhythmine.inventory.PlayerInventoryStore;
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
import java.util.UUID;

public final class RythmArenaMenu implements Listener {
    private final Messages messages;
    private final ArenaManager arenas;
    private final RythmSongsMenu songsMenu;

    private final Map<UUID, Map<Integer, String>> slotToArenaByViewer = new HashMap<>();

    public RythmArenaMenu(
            org.bukkit.plugin.Plugin plugin,
            Messages messages,
            ArenaManager arenas,
            ArenaRuntimeService runtime,
            PlayerInventoryStore inventoryStore,
            DifficultyMenu difficultyMenu
    ) {
        this.messages = messages;
        this.arenas = arenas;
        this.songsMenu = new RythmSongsMenu(plugin, messages, runtime, arenas, inventoryStore, difficultyMenu);
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public Messages messages() {
        return messages;
    }

    public void open(Player player) {
        List<Arena> list = arenas.list();
        int size = Math.min(54, Math.max(9, ((list.size() + 8) / 9) * 9));
        Inventory inv = Bukkit.createInventory(player, size, messages.raw("rythm.arenas_title"));

        Map<Integer, String> slotMap = new HashMap<>();
        for (int i = 0; i < list.size() && i < size; i++) {
            Arena a = list.get(i);
            ItemStack item = new ItemStack(Material.NOTE_BLOCK);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(a.displayName());
                List<String> lore = new ArrayList<>();
                lore.add("ID: " + a.id());
                lore.add("World: " + a.worldName());
                meta.setLore(lore);
                item.setItemMeta(meta);
            }
            inv.setItem(i, item);
            slotMap.put(i, a.id());
        }

        slotToArenaByViewer.put(player.getUniqueId(), slotMap);
        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (!e.getView().getTitle().equals(messages.raw("rythm.arenas_title"))) return;

        e.setCancelled(true);
        Map<Integer, String> slotMap = slotToArenaByViewer.get(p.getUniqueId());
        if (slotMap == null) return;
        String arenaId = slotMap.get(e.getRawSlot());
        if (arenaId == null) return;

        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1.0f, 1.2f);
        songsMenu.open(p, arenaId);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getPlayer() instanceof Player p)) return;
        if (!e.getView().getTitle().equals(messages.raw("rythm.arenas_title"))) return;
        slotToArenaByViewer.remove(p.getUniqueId());
    }

    public void shutdown() {
        HandlerList.unregisterAll(this);
        slotToArenaByViewer.clear();
        songsMenu.shutdown();
    }
}
