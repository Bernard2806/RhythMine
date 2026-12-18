package com.rhythmine.commands;

import com.rhythmine.RhythMinePlugin;
import com.rhythmine.arenas.Arena;
import com.rhythmine.arenas.ArenaManager;
import com.rhythmine.arenas.gui.DifficultyMenu;
import com.rhythmine.arenas.runtime.ArenaRuntimeService;
import com.rhythmine.arenas.snapshot.ArenaSnapshotService;
import com.rhythmine.difficulty.Difficulty;
import com.rhythmine.i18n.Messages;
import com.rhythmine.inventory.PlayerInventoryStore;
import com.rhythmine.worldedit.WorldEditFacade;
import com.rhythmine.worldguard.WorldGuardFacade;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

public final class ArenaAdminCommand implements CommandExecutor {
    private final RhythMinePlugin plugin;
    private final ArenaManager arenas;
    private final WorldEditFacade worldEdit;
    private final WorldGuardFacade worldGuard;
    private final ArenaSnapshotService snapshots;
    private final PlayerInventoryStore inventoryStore;
    private final ArenaRuntimeService runtime;
    private final Messages messages;
    private final DifficultyMenu difficultyMenu;

    public ArenaAdminCommand(
            RhythMinePlugin plugin,
            ArenaManager arenas,
            WorldEditFacade worldEdit,
            WorldGuardFacade worldGuard,
            ArenaSnapshotService snapshots,
            PlayerInventoryStore inventoryStore,
            ArenaRuntimeService runtime,
            DifficultyMenu difficultyMenu
    ) {
        this.plugin = plugin;
        this.arenas = arenas;
        this.worldEdit = worldEdit;
        this.worldGuard = worldGuard;
        this.snapshots = snapshots;
        this.inventoryStore = inventoryStore;
        this.runtime = runtime;
        this.messages = plugin.messages();
        this.difficultyMenu = difficultyMenu;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage(messages.raw("errors.players_only"));
            return true;
        }

        if (args.length == 0) {
            p.sendMessage("Usage: /rmadmin <create|setspawn|join|leave|reset>");
            return true;
        }

        return switch (args[0].toLowerCase()) {
            case "create" -> handleCreate(p, args);
            case "setspawn" -> handleSetSpawn(p, args);
            case "join" -> handleJoin(p, args);
            case "leave" -> handleLeave(p);
            case "reset" -> handleReset(p, args);
            case "restart" -> handleRestart(p, args);
            case "start" -> handleStart(p, args);
            case "stop" -> handleStop(p, args);
            default -> {
                p.sendMessage(messages.raw("errors.unknown_subcommand"));
                yield true;
            }
        };
    }

    private boolean handleStart(Player p, String[] args) {
        if (args.length < 3) {
            p.sendMessage("Usage: /rmadmin start <arenaId> <songId>");
            p.sendMessage("MIDI path: plugins/RhythMine/songs/<songId>.mid");
            return true;
        }
        String arenaId = args[1].toLowerCase();
        String songId = args[2];

        // Early validation: MIDI file must exist.
        java.io.File f = runtime.songsDir().resolve(songId + ".mid").toFile();
        if (!f.exists()) {
            p.sendMessage(messages.format("errors.midi_missing", java.util.Map.of("song", songId)));
            return true;
        }

        difficultyMenu.open(p, (player, difficulty) -> {
            boolean ok = runtime.start(arenaId, songId, difficulty);
            if (!ok) {
                player.sendMessage(messages.raw("errors.start_failed"));
                return;
            }
            player.sendMessage(messages.format("arena.started", java.util.Map.of("song", songId, "arena", arenaId)));
        });
        return true;
    }

    private boolean handleStop(Player p, String[] args) {
        if (args.length < 2) {
            p.sendMessage("Usage: /rmadmin stop <arenaId>");
            return true;
        }
        String arenaId = args[1].toLowerCase();
        boolean ok = runtime.stop(arenaId, true);
        p.sendMessage(ok
                ? messages.format("arena.stopped", java.util.Map.of("arena", arenaId))
                : messages.format("arena.not_running", java.util.Map.of("arena", arenaId)));
        return true;
    }

    private boolean handleCreate(Player p, String[] args) {
        if (args.length < 2) {
            p.sendMessage("Usage: /rmadmin create <id> [displayName...]");
            return true;
        }

        var selOpt = worldEdit.getFlatSelection(p);
        if (selOpt.isEmpty()) {
            p.sendMessage(messages.raw("errors.selection_required"));
            return true;
        }

        String id = args[1].toLowerCase();
        String displayName = args.length >= 3 ? String.join(" ", List.of(args).subList(2, args.length)) : id;

        var sel = selOpt.get();
        int width = Math.abs(sel.maxX() - sel.minX()) + 1;
        int depth = Math.abs(sel.maxZ() - sel.minZ()) + 1;
        if (width < 3 || depth < 3) {
            p.sendMessage("§cLa arena debe ser al menos de 3x3 bloques. (Recomendado: 5x5 o 7x3 para un buen gameplay)");
            return true;
        }

        String regionId = "rhythm_" + id;
        boolean ok = worldGuard.upsertArenaRegion(sel.world(), regionId, sel.minX(), sel.minZ(), sel.maxX(), sel.maxZ());
        if (!ok) {
            p.sendMessage(messages.raw("errors.wg_region_failed"));
            return true;
        }

        // Persist to config.
        ConfigurationSection arenasSec = plugin.getConfig().getConfigurationSection("arenas");
        if (arenasSec == null) arenasSec = plugin.getConfig().createSection("arenas");

        ConfigurationSection a = arenasSec.createSection(id);
        a.set("name", displayName);
        a.set("world", sel.world().getName());
        a.set("region", regionId);
        a.set("floor.y", sel.y());
        a.set("floor.min.x", sel.minX());
        a.set("floor.min.z", sel.minZ());
        a.set("floor.max.x", sel.maxX());
        a.set("floor.max.z", sel.maxZ());
        a.set("spawn.x", p.getLocation().getX());
        a.set("spawn.y", p.getLocation().getY());
        a.set("spawn.z", p.getLocation().getZ());
        a.set("spawn.yaw", (double) p.getLocation().getYaw());
        a.set("spawn.pitch", (double) p.getLocation().getPitch());

        plugin.saveConfig();
        arenas.load();

        // Capture snapshot around the play-space. We'll keep it conservative for now.
        // floorY is the plane; blocks will spawn above it, so snapshot [floorY .. floorY+60].
        Arena arena = arenas.get(id).orElse(null);
        if (arena != null) {
            snapshots.capture(arena, arena.floorY(), arena.floorY() + 60);
        }

        p.sendMessage(messages.format("arena.created", java.util.Map.of("arena", id, "region", regionId)));
        return true;
    }

    private boolean handleSetSpawn(Player p, String[] args) {
        if (args.length < 2) {
            p.sendMessage("Usage: /rmadmin setspawn <id>");
            return true;
        }

        String id = args[1].toLowerCase();
        ConfigurationSection a = plugin.getConfig().getConfigurationSection("arenas." + id);
        if (a == null) {
            p.sendMessage(messages.format("errors.arena_not_found", java.util.Map.of("arena", id)));
            return true;
        }

        a.set("spawn.x", p.getLocation().getX());
        a.set("spawn.y", p.getLocation().getY());
        a.set("spawn.z", p.getLocation().getZ());
        a.set("spawn.yaw", (double) p.getLocation().getYaw());
        a.set("spawn.pitch", (double) p.getLocation().getPitch());
        plugin.saveConfig();
        arenas.load();
        p.sendMessage(messages.format("arena.spawn_updated", java.util.Map.of("arena", id)));
        return true;
    }

    private boolean handleJoin(Player p, String[] args) {
        if (args.length < 2) {
            p.sendMessage("Usage: /rmadmin join <id>");
            return true;
        }

        String id = args[1].toLowerCase();
        Arena arena = arenas.get(id).orElse(null);
        if (arena == null) {
            p.sendMessage(messages.format("errors.arena_not_found", java.util.Map.of("arena", id)));
            return true;
        }

        // Require a running song to join a match.
        if (runtime.running(arena.id()).isEmpty()) {
            p.sendMessage(messages.raw("errors.arena_not_running"));
            return true;
        }

        // If there's a running song on this arena, start tracking score for this player.
        runtime.ensurePlayerSession(p.getUniqueId(), arena.id(), p.getLocation(), p.getGameMode());

        if (!inventoryStore.hasSaved(p)) {
            inventoryStore.save(p);
        }

        p.getInventory().clear();
        p.getInventory().setArmorContents(null);

        ItemStack pick = new ItemStack(Material.DIAMOND_PICKAXE);
        ItemMeta meta = pick.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("Rhythm Pick");
            meta.addAttributeModifier(org.bukkit.attribute.Attribute.GENERIC_ATTACK_SPEED, new org.bukkit.attribute.AttributeModifier(java.util.UUID.randomUUID(), "generic.attackSpeed", 100.0, org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER, org.bukkit.inventory.EquipmentSlot.HAND));
            meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ATTRIBUTES);
            pick.setItemMeta(meta);
        }
        p.getInventory().addItem(pick);
        p.updateInventory();

        p.setGameMode(org.bukkit.GameMode.ADVENTURE);
        p.teleport(arena.spawn());
        p.sendMessage(messages.format("arena.joined", java.util.Map.of("name", arena.displayName())));
        return true;
    }

    private boolean handleLeave(Player p) {
        boolean inSession = runtime.session(p.getUniqueId()).isPresent();
        if (!inSession && !inventoryStore.hasSaved(p)) {
            p.sendMessage(messages.raw("errors.no_saved_inventory"));
            return true;
        }

        // Leaving manually also surrenders (submits score and restores inventory if saved).
        runtime.surrender(p.getUniqueId());

        if (inventoryStore.hasSaved(p)) {
            inventoryStore.restore(p);
        }
        p.sendMessage(messages.raw("arena.inventory_restored"));
        return true;
    }

    private boolean handleReset(Player p, String[] args) {
        if (args.length < 2) {
            p.sendMessage("Usage: /rmadmin reset <id>");
            return true;
        }

        String id = args[1].toLowerCase();
        Arena arena = arenas.get(id).orElse(null);
        if (arena == null) {
            p.sendMessage(messages.format("errors.arena_not_found", java.util.Map.of("arena", id)));
            return true;
        }

        // Ensure arena runtime state is cleared.
        runtime.stop(id, false);
        runtime.clearArenaState(id);

        boolean ok = snapshots.restore(arena, arena.floorY(), arena.floorY() + 60);
        if (!ok) {
            p.sendMessage(messages.raw("errors.snapshot_missing"));
            return true;
        }

        p.sendMessage(messages.format("arena.reset", java.util.Map.of("arena", id)));
        return true;
    }

    private boolean handleRestart(Player p, String[] args) {
        if (args.length < 2) {
            p.sendMessage("Usage: /rmadmin restart <id>");
            return true;
        }
        String id = args[1].toLowerCase();
        Arena arena = arenas.get(id).orElse(null);
        if (arena == null) {
            p.sendMessage(messages.format("errors.arena_not_found", java.util.Map.of("arena", id)));
            return true;
        }

        // Collect players currently in a session for this arena before stop() clears sessions.
        List<Player> toNotify = new java.util.ArrayList<>();
        for (Player online : org.bukkit.Bukkit.getOnlinePlayers()) {
            var sess = runtime.session(online.getUniqueId());
            if (sess.isPresent() && sess.get().arenaId().equals(id)) {
                toNotify.add(online);
            }
        }

        // Stop runtime, restore inventories/locations, and reset blocks.
        runtime.stop(id, true);

        for (Player online : toNotify) {
            if (!online.equals(p)) {
                online.sendMessage(messages.format("arena.restarted", java.util.Map.of("arena", id)));
            }
        }

        p.sendMessage(messages.format("arena.restarted", java.util.Map.of("arena", id)));
        return true;
    }
}
