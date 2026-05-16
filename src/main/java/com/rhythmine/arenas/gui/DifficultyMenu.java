package com.rhythmine.arenas.gui;

import com.rhythmine.difficulty.Difficulty;
import com.rhythmine.i18n.Messages;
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

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Inventory GUI (works with Geyser) for difficulty selection.
 */
public final class DifficultyMenu implements Listener {
    private final Messages messages;
    private final Map<UUID, BiConsumer<Player, Difficulty>> callbacks = new HashMap<>();

    public DifficultyMenu(Messages messages) {
        this.messages = messages;
    }

    public void register(org.bukkit.plugin.Plugin plugin) {
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public void open(Player p, BiConsumer<Player, Difficulty> onPick) {
        callbacks.put(p.getUniqueId(), onPick);
        Inventory inv = Bukkit.createInventory(p, 9, messages.raw("difficulty.title"));

        inv.setItem(1, item(Material.LIME_WOOL, messages.raw("gui.easy")));
        inv.setItem(3, item(Material.YELLOW_WOOL, messages.raw("gui.normal")));
        inv.setItem(5, item(Material.RED_WOOL, messages.raw("gui.hard")));
        inv.setItem(7, item(Material.PURPLE_WOOL, messages.raw("gui.expert")));

        p.openInventory(inv);
        p.sendMessage(messages.raw("difficulty.choose"));
    }

    private static ItemStack item(Material mat, String name) {
        ItemStack it = new ItemStack(mat);
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            it.setItemMeta(meta);
        }
        return it;
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (!e.getView().getTitle().equals(messages.raw("difficulty.title"))) return;
        e.setCancelled(true);

        Difficulty d = switch (e.getRawSlot()) {
            case 1 -> Difficulty.EASY;
            case 3 -> Difficulty.NORMAL;
            case 5 -> Difficulty.HARD;
            case 7 -> Difficulty.EXPERT;
            default -> null;
        };
        if (d == null) return;

        BiConsumer<Player, Difficulty> cb = callbacks.remove(p.getUniqueId());
        p.closeInventory();
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1.0f, 1.0f);
        p.sendMessage(messages.format("difficulty.selected", java.util.Map.of("difficulty", d.id())));
        if (cb != null) cb.accept(p, d);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getPlayer() instanceof Player p)) return;
        if (!e.getView().getTitle().equals(messages.raw("difficulty.title"))) return;
        callbacks.remove(p.getUniqueId());
    }

    public void shutdown() {
        HandlerList.unregisterAll(this);
        callbacks.clear();
    }
}
