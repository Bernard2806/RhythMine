package com.rhythmine.listeners;

import com.rhythmine.arenas.Arena;
import com.rhythmine.arenas.ArenaManager;
import com.rhythmine.arenas.runtime.ArenaRuntimeService;
import com.rhythmine.i18n.Messages;
import com.rhythmine.inventory.PlayerInventoryStore;
import com.rhythmine.score.ScoreService;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerMoveEvent;

public final class RhythmGameplayListener implements Listener {
    private final ArenaManager arenas;
    private final ArenaRuntimeService runtime;
    private final PlayerInventoryStore inv;
    private final ScoreService scores;
    private final Messages messages;

    public RhythmGameplayListener(ArenaManager arenas, ArenaRuntimeService runtime, PlayerInventoryStore inv, ScoreService scores, Messages messages) {
        this.arenas = arenas;
        this.runtime = runtime;
        this.inv = inv;
        this.scores = scores;
        this.messages = messages;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        Location to = e.getTo();
        if (to == null) return;

        // If player has an active session, enforce region containment.
        var sessOpt = runtime.session(p.getUniqueId());
        if (sessOpt.isEmpty()) return;

        Arena a = arenas.get(sessOpt.get().arenaId()).orElse(null);
        if (a == null) return;

        if (!runtime.isInArenaRegion(to, a)) {
            // Surrender.
            runtime.surrender(p.getUniqueId());
            if (inv.hasSaved(p)) inv.restore(p);
            p.sendMessage(messages.raw("gameplay.surrendered_region"));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 0.8f);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        var sessOpt = runtime.session(p.getUniqueId());
        if (sessOpt.isEmpty()) {
            // If they're not in a session, don't interfere.
            return;
        }

        Arena a = arenas.get(sessOpt.get().arenaId()).orElse(null);
        if (a == null) return;

        // Only allow breaking plugin-generated blocks.
        if (!runtime.isBreakable(a.id(), e.getBlock())) {
            e.setCancelled(true);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.6f);
            // Optional feedback
            // p.sendMessage(messages.raw("gameplay.break_denied"));
            return;
        }

        // Instant-feel: prevent drops/exp and add synced particles.
        e.setDropItems(false);
        e.setExpToDrop(0);

        runtime.recordHit(p.getUniqueId());

        // Visuals: a "beat pop". We keep it cheap but pretty.
        var loc = e.getBlock().getLocation().add(0.5, 0.5, 0.5);
        p.getWorld().spawnParticle(Particle.DUST_PLUME, loc, 18, 0.15, 0.15, 0.15, 0.02);
        p.getWorld().spawnParticle(Particle.BLOCK, loc, 22, 0.20, 0.20, 0.20, 0.02, e.getBlock().getBlockData());
        p.playSound(loc, Sound.BLOCK_AMETHYST_BLOCK_BREAK, 0.9f, 1.2f);

        // Simple HUD feedback (action bar could be nicer later).
        runtime.session(p.getUniqueId()).ifPresent(s -> {
            // Throttle messages: only every ~5 ticks.
            long t = Bukkit.getCurrentTick();
            if (t % 5 == 0) {
                p.sendMessage("Score: " + s.score() + " | Combo: " + s.combo());
            }
        });
    }
}
