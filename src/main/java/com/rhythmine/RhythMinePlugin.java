package com.rhythmine;

import com.rhythmine.arenas.ArenaManager;
import com.rhythmine.arenas.gui.ArenaSelectorMenu;
import com.rhythmine.arenas.snapshot.ArenaSnapshotService;
import com.rhythmine.arenas.runtime.ArenaRuntimeService;
import com.rhythmine.commands.ArenaAdminCommand;
import com.rhythmine.commands.ArenasCommand;
import com.rhythmine.commands.TopCommand;
import com.rhythmine.inventory.PlayerInventoryStore;
import com.rhythmine.listeners.PlayerSafetyListener;
import com.rhythmine.listeners.RhythmGameplayListener;
import com.rhythmine.score.ScoreService;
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

    @Override
    public void onEnable() {
        saveDefaultConfig();

        if (!isPluginPresent("WorldGuard")) {
            getLogger().severe("WorldGuard is required. Disabling plugin.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        // For this plugin we require a WorldEdit implementation (WorldEdit or FAWE).
        if (!isPluginPresent("WorldEdit") && !isPluginPresent("FastAsyncWorldEdit")) {
            getLogger().severe("WorldEdit or FAWE is required. Disabling plugin.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        arenaManager = new ArenaManager(this);
        arenaManager.load();

        snapshotService = new ArenaSnapshotService();
        inventoryStore = new PlayerInventoryStore();
        scoreService = new ScoreService(new java.io.File(getDataFolder(), "scores.yml"));
        scoreService.load();
        runtimeService = new ArenaRuntimeService(this, arenaManager, snapshotService, scoreService);

        // Data folders
        if (!getDataFolder().exists() && !getDataFolder().mkdirs()) {
            getLogger().warning("Failed to create plugin data folder.");
        }
        var songs = getDataFolder().toPath().resolve("songs").toFile();
        if (!songs.exists() && !songs.mkdirs()) {
            getLogger().warning("Failed to create songs folder: " + songs);
        }

        var menu = new ArenaSelectorMenu(this, arenaManager);
        var arenasCmd = new ArenasCommand(menu);
        var cmd = getCommand("arenas");
        if (cmd != null) {
            cmd.setExecutor(arenasCmd);
        }

        // Listeners
        Bukkit.getPluginManager().registerEvents(new RhythmGameplayListener(arenaManager, runtimeService, inventoryStore, scoreService), this);
        Bukkit.getPluginManager().registerEvents(new PlayerSafetyListener(inventoryStore), this);

        var arenaAdminCmd = new ArenaAdminCommand(
                this,
                arenaManager,
                new WorldEditFacade(),
                new WorldGuardFacade(),
                snapshotService,
                inventoryStore,
                runtimeService
        );
        var admin = getCommand("arena");
        if (admin != null) {
            admin.setExecutor(arenaAdminCmd);
        }

        var topCmd = getCommand("top");
        if (topCmd != null) {
            topCmd.setExecutor(new TopCommand(scoreService));
        }
    }

    @Override
    public void onDisable() {
        if (runtimeService != null) {
            runtimeService.stopAll();
        }
        if (scoreService != null) {
            scoreService.save();
        }
        if (arenaManager != null) {
            arenaManager.save();
        }
    }

    public ArenaManager arenas() {
        return arenaManager;
    }

    private boolean isPluginPresent(String name) {
        Plugin p = Bukkit.getPluginManager().getPlugin(name);
        return p != null && p.isEnabled();
    }
}
