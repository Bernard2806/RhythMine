package com.rhythmine;

import com.rhythmine.arenas.ArenaManager;
import com.rhythmine.arenas.gui.DifficultyMenu;
import com.rhythmine.arenas.gui.ArenaSelectorMenu;
import com.rhythmine.arenas.snapshot.ArenaSnapshotService;
import com.rhythmine.arenas.runtime.ArenaRuntimeService;
import com.rhythmine.commands.ArenaAdminCommand;
import com.rhythmine.commands.ArenasCommand;
import com.rhythmine.commands.RythmCommand;
import com.rhythmine.commands.SoundsCommand;
import com.rhythmine.commands.TopCommand;
import com.rhythmine.inventory.PlayerInventoryStore;
import com.rhythmine.i18n.Messages;
import com.rhythmine.listeners.PlayerSafetyListener;
import com.rhythmine.listeners.RhythmGameplayListener;
import com.rhythmine.score.ScoreService;
import com.rhythmine.rythm.gui.RythmArenaMenu;
import com.rhythmine.songs.SongCatalog;
import com.rhythmine.songs.gui.SoundsAdminMenu;
import com.rhythmine.worldedit.WorldEditFacade;
import com.rhythmine.worldguard.WorldGuardFacade;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public final class RhythMinePlugin extends JavaPlugin {

    private ArenaManager arenaManager;
    private ArenaSnapshotService snapshotService;
    private PlayerInventoryStore inventoryStore;
    private ArenaRuntimeService runtimeService;
    private ScoreService scoreService;
    private Messages messages;
    private DifficultyMenu difficultyMenu;
    private RythmArenaMenu rythmArenaMenu;
    private SongCatalog songCatalog;
    private SoundsAdminMenu soundsAdminMenu;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        messages = new Messages(this);
        messages.load();

        if (!isPluginPresent("WorldGuard")) {
            getLogger().severe(stripColors(messages.raw("errors.worldguard_required")));
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        // For this plugin we require a WorldEdit implementation (WorldEdit or FAWE).
        if (!isPluginPresent("WorldEdit") && !isPluginPresent("FastAsyncWorldEdit")) {
            getLogger().severe(stripColors(messages.raw("errors.worldedit_required")));
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        arenaManager = new ArenaManager(this);
        arenaManager.load();

        snapshotService = new ArenaSnapshotService();
        inventoryStore = new PlayerInventoryStore();
        scoreService = new ScoreService(new java.io.File(getDataFolder(), "scores.yml"));
        scoreService.load();
        runtimeService = new ArenaRuntimeService(this, arenaManager, snapshotService, scoreService, inventoryStore, messages);

        // Data folders
        if (!getDataFolder().exists() && !getDataFolder().mkdirs()) {
            getLogger().warning("Failed to create plugin data folder.");
        }
        var songs = getDataFolder().toPath().resolve("songs").toFile();
        if (!songs.exists() && !songs.mkdirs()) {
            getLogger().warning("Failed to create songs folder: " + songs);
        }

        songCatalog = new SongCatalog(getDataFolder().toPath().resolve("songs"), new java.io.File(getDataFolder(), "songs.yml"));
        songCatalog.load();

        var menu = new ArenaSelectorMenu(this, arenaManager);
        var arenasCmd = new ArenasCommand(menu, messages);
        var cmd = getCommand("rmarenas");
        if (cmd != null) {
            cmd.setExecutor(arenasCmd);
        }

        // Listeners
        boolean breakParticles = getConfig().getBoolean("rhythm.particles.break", true);
        Bukkit.getPluginManager().registerEvents(new RhythmGameplayListener(arenaManager, runtimeService, inventoryStore, scoreService, messages, breakParticles), this);
        Bukkit.getPluginManager().registerEvents(new PlayerSafetyListener(inventoryStore), this);

        difficultyMenu = new DifficultyMenu(messages);
        difficultyMenu.register(this);

        rythmArenaMenu = new RythmArenaMenu(this, messages, arenaManager, runtimeService, inventoryStore, difficultyMenu);

        soundsAdminMenu = new SoundsAdminMenu(this, messages, songCatalog);

        var arenaAdminCmd = new ArenaAdminCommand(
                this,
                arenaManager,
                new WorldEditFacade(),
                new WorldGuardFacade(),
                snapshotService,
                inventoryStore,
                runtimeService,
                difficultyMenu
        );
        var admin = getCommand("rmadmin");
        if (admin != null) {
            admin.setExecutor(arenaAdminCmd);
        }

        var topCmd = getCommand("rmtop");
        if (topCmd != null) {
            topCmd.setExecutor(new TopCommand(scoreService, messages));
        }

        var rythmCmd = getCommand("rmplay");
        if (rythmCmd != null) {
            rythmCmd.setExecutor(new RythmCommand(rythmArenaMenu));
        }

        var soundsCmd = getCommand("rmsounds");
        if (soundsCmd != null) {
            soundsCmd.setExecutor(new SoundsCommand(soundsAdminMenu, messages));
        }
    }

    @Override
    public void onDisable() {
        if (runtimeService != null) {
            runtimeService.stopAll();
        }
        if (difficultyMenu != null) {
            difficultyMenu.shutdown();
        }
        if (rythmArenaMenu != null) {
            rythmArenaMenu.shutdown();
        }
        if (soundsAdminMenu != null) {
            soundsAdminMenu.shutdown();
        }
        if (songCatalog != null) {
            songCatalog.save();
        }
        if (scoreService != null) {
            scoreService.save();
        }
        if (arenaManager != null) {
            arenaManager.save();
        }
    }

    public Messages messages() {
        return messages;
    }

    private static String stripColors(String s) {
        return org.bukkit.ChatColor.stripColor(s);
    }

    public ArenaManager arenas() {
        return arenaManager;
    }

    private boolean isPluginPresent(String name) {
        Plugin p = Bukkit.getPluginManager().getPlugin(name);
        return p != null && p.isEnabled();
    }
}
