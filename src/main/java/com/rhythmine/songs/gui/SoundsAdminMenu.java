package com.rhythmine.songs.gui;

import com.rhythmine.i18n.Messages;
import com.rhythmine.songs.SongCatalog;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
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

/**
 * Admin panel for managing MIDI songs.
 *
 * UI style: "Discord-like" compact list (name + filename + status).
 */
public final class SoundsAdminMenu implements Listener {
    private final org.bukkit.plugin.Plugin plugin;
    private final Messages messages;
    private final SongCatalog catalog;

    private final Map<Integer, String> slotToSong = new HashMap<>();
    private final Map<UUID, String> pendingDelete = new HashMap<>();

    public SoundsAdminMenu(org.bukkit.plugin.Plugin plugin, Messages messages, SongCatalog catalog) {
        this.plugin = plugin;
        this.messages = messages;
        this.catalog = catalog;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public void open(Player p) {
        var songs = catalog.listAll();
        if (songs.isEmpty()) {
            p.sendMessage(messages.raw("sounds.no_songs"));
            return;
        }

        int size = Math.min(54, Math.max(9, ((songs.size() + 8) / 9) * 9));
        Inventory inv = Bukkit.createInventory(p, size, messages.raw("sounds.title"));

        slotToSong.clear();
        for (int i = 0; i < songs.size() && i < size; i++) {
            var s = songs.get(i);

            Material icon = s.enabled() ? Material.LIME_DYE : Material.GRAY_DYE;
            ItemStack it = new ItemStack(icon);
            ItemMeta meta = it.getItemMeta();
            if (meta != null) {
                meta.setDisplayName((s.enabled() ? "[ON] " : "[OFF] ") + s.id());
                List<String> lore = new ArrayList<>();
                lore.add("File: " + s.fileName());
                lore.add("Status: " + (s.enabled() ? "Enabled" : "Disabled"));
                lore.add(" ");
                lore.add("Left click: toggle");
                lore.add("Shift + Right click: delete");
                meta.setLore(lore);
                it.setItemMeta(meta);
            }

            inv.setItem(i, it);
            slotToSong.put(i, s.id());
        }

        p.openInventory(inv);
        p.sendMessage(messages.raw("sounds.hint"));
    }

    private void openConfirm(Player p, String songId) {
        pendingDelete.put(p.getUniqueId(), songId);

        Inventory inv = Bukkit.createInventory(p, 9, messages.raw("sounds.confirm_title"));
        inv.setItem(3, button(Material.RED_WOOL, "Delete", List.of(songId)));
        inv.setItem(5, button(Material.GREEN_WOOL, "Cancel", List.of()));
        p.openInventory(inv);
    }

    private static ItemStack button(Material mat, String name, List<String> lore) {
        ItemStack it = new ItemStack(mat);
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            meta.setLore(lore);
            it.setItemMeta(meta);
        }
        return it;
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        String title = e.getView().getTitle();
        if (!title.equals(messages.raw("sounds.title")) && !title.equals(messages.raw("sounds.confirm_title"))) return;
        e.setCancelled(true);

        if (title.equals(messages.raw("sounds.confirm_title"))) {
            if (e.getRawSlot() == 3) {
                String songId = pendingDelete.remove(p.getUniqueId());
                if (songId == null) {
                    p.closeInventory();
                    return;
                }
                boolean deleted = catalog.delete(songId);
                catalog.save();
                p.closeInventory();
                if (deleted) {
                    p.sendMessage(messages.format("sounds.deleted", java.util.Map.of("song", songId)));
                    p.playSound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 0.8f);
                } else {
                    p.sendMessage(messages.raw("sounds.delete_missing"));
                }
                return;
            }
            if (e.getRawSlot() == 5) {
                pendingDelete.remove(p.getUniqueId());
                p.closeInventory();
                p.sendMessage(messages.raw("sounds.delete_cancelled"));
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1.0f, 0.9f);
                return;
            }
            return;
        }

        String songId = slotToSong.get(e.getRawSlot());
        if (songId == null) return;

        ClickType click = e.getClick();
        if (click == ClickType.SHIFT_RIGHT) {
            openConfirm(p, songId);
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1.0f, 0.8f);
            return;
        }

        if (click.isLeftClick()) {
            boolean enabled = catalog.toggle(songId);
            catalog.save();
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1.0f, enabled ? 1.2f : 0.8f);
            p.sendMessage(enabled
                    ? messages.format("sounds.toggled_on", java.util.Map.of("song", songId))
                    : messages.format("sounds.toggled_off", java.util.Map.of("song", songId)));
            // Refresh UI.
            Bukkit.getScheduler().runTask(plugin, () -> open(p));
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getView().getTitle().equals(messages.raw("sounds.title"))) {
            slotToSong.clear();
        }
        if (e.getView().getTitle().equals(messages.raw("sounds.confirm_title"))) {
            pendingDelete.remove(e.getPlayer().getUniqueId());
        }
    }

    public void shutdown() {
        HandlerList.unregisterAll(this);
        slotToSong.clear();
        pendingDelete.clear();
    }
}
