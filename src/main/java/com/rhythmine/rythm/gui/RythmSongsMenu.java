package com.rhythmine.rythm.gui;

import com.rhythmine.arenas.Arena;
import com.rhythmine.arenas.ArenaManager;
import com.rhythmine.arenas.gui.DifficultyMenu;
import com.rhythmine.arenas.runtime.ArenaRuntimeService;
import com.rhythmine.difficulty.Difficulty;
import com.rhythmine.i18n.Messages;
import com.rhythmine.inventory.PlayerInventoryStore;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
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

public final class RythmSongsMenu implements Listener {
    private final Messages messages;
    private final ArenaRuntimeService runtime;
    private final ArenaManager arenas;
    private final PlayerInventoryStore inventoryStore;
    private final DifficultyMenu difficultyMenu;
    private final com.rhythmine.songs.SongCatalog catalog;

    private final Map<UUID, String> arenaByViewer = new HashMap<>();
    private final Map<UUID, Map<Integer, String>> songsByViewerSlot = new HashMap<>();

    public RythmSongsMenu(
            org.bukkit.plugin.Plugin plugin,
            Messages messages,
            ArenaRuntimeService runtime,
            ArenaManager arenas,
            PlayerInventoryStore inventoryStore,
            DifficultyMenu difficultyMenu
    ) {
        this.messages = messages;
        this.runtime = runtime;
        this.arenas = arenas;
        this.inventoryStore = inventoryStore;
        this.difficultyMenu = difficultyMenu;
        // Reuse the same state file as the admin menu.
        this.catalog = new com.rhythmine.songs.SongCatalog(runtime.songsDir(), new java.io.File(plugin.getDataFolder(), "songs.yml"));
        this.catalog.load();
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public void open(Player p, String arenaId) {
        catalog.load();
        List<String> songs = new ArrayList<>();
        for (var s : catalog.listEnabled()) {
            songs.add(s.id());
        }
        if (songs.isEmpty()) {
            p.closeInventory();
            p.sendMessage(messages.raw("rythm.no_songs"));
            return;
        }

        int size = Math.min(54, Math.max(9, ((songs.size() + 8) / 9) * 9));
        Inventory inv = Bukkit.createInventory(p, size, messages.raw("rythm.songs_title"));

        Map<Integer, String> slotMap = new HashMap<>();
        for (int i = 0; i < songs.size() && i < size; i++) {
            String songId = songs.get(i);
            ItemStack item = new ItemStack(Material.MUSIC_DISC_13);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(songId);
                List<String> lore = new ArrayList<>();
                lore.add("File: " + songId + ".mid");
                meta.setLore(lore);
                item.setItemMeta(meta);
            }
            inv.setItem(i, item);
            slotMap.put(i, songId);
        }

        arenaByViewer.put(p.getUniqueId(), arenaId);
        songsByViewerSlot.put(p.getUniqueId(), slotMap);

        p.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (!e.getView().getTitle().equals(messages.raw("rythm.songs_title"))) return;
        e.setCancelled(true);

        Map<Integer, String> map = songsByViewerSlot.get(p.getUniqueId());
        if (map == null) return;
        String songId = map.get(e.getRawSlot());
        if (songId == null) return;

        String arenaId = arenaByViewer.get(p.getUniqueId());
        if (arenaId == null) return;

        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1.0f, 1.2f);

        // If already running, just join.
        if (runtime.running(arenaId).isPresent()) {
            p.closeInventory();
            p.sendMessage(messages.raw("rythm.already_running"));
            joinArena(p, arenaId);
            return;
        }

        difficultyMenu.open(p, (player, difficulty) -> startAndJoin(player, arenaId, songId, difficulty));
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getPlayer() instanceof Player p)) return;
        if (!e.getView().getTitle().equals(messages.raw("rythm.songs_title"))) return;
        arenaByViewer.remove(p.getUniqueId());
        songsByViewerSlot.remove(p.getUniqueId());
    }

    private List<String> listSongs() {
        // Deprecated: use SongCatalog
        return List.of();
    }

    private void startAndJoin(Player p, String arenaId, String songId, Difficulty difficulty) {
        boolean ok = runtime.start(arenaId, songId, difficulty);
        if (!ok) {
            p.sendMessage(messages.raw("rythm.start_failed"));
            return;
        }
        p.sendMessage(messages.format("rythm.starting", java.util.Map.of("song", songId, "arena", arenaId)));
        joinArena(p, arenaId);
    }

    private void joinArena(Player p, String arenaId) {
        Arena arena = arenas.get(arenaId).orElse(null);
        if (arena == null) {
            p.sendMessage(messages.format("errors.arena_not_found", java.util.Map.of("arena", arenaId)));
            return;
        }

        runtime.ensurePlayerSession(p.getUniqueId(), arenaId, p.getLocation(), p.getGameMode());

        if (!inventoryStore.hasSaved(p)) {
            inventoryStore.save(p);
        }

        p.getInventory().clear();
        p.getInventory().setArmorContents(null);

        ItemStack pick = new ItemStack(Material.DIAMOND_PICKAXE);
        ItemMeta meta = pick.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("Rhythm Pick");
            meta.addAttributeModifier(
                    org.bukkit.attribute.Attribute.GENERIC_ATTACK_SPEED,
                    new org.bukkit.attribute.AttributeModifier(
                            java.util.UUID.randomUUID(),
                            "generic.attackSpeed",
                            100.0,
                            org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER,
                            org.bukkit.inventory.EquipmentSlot.HAND
                    )
            );
            meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ATTRIBUTES);
            pick.setItemMeta(meta);
        }
        p.getInventory().addItem(pick);
        p.updateInventory();

        p.setGameMode(org.bukkit.GameMode.ADVENTURE);
        p.teleport(arena.spawn());
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f);
    }

    public void shutdown() {
        arenaByViewer.clear();
        songsByViewerSlot.clear();
    }
}
