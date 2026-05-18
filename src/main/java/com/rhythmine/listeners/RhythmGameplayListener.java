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
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class RhythmGameplayListener implements Listener {
    private final ArenaManager arenas;
    private final ArenaRuntimeService runtime;
    private final PlayerInventoryStore inv;
    private final ScoreService scores;
    private final Messages messages;
    private final boolean breakParticles;

    public RhythmGameplayListener(ArenaManager arenas, ArenaRuntimeService runtime, PlayerInventoryStore inv, ScoreService scores, Messages messages, boolean breakParticles) {
        this.arenas = arenas;
        this.runtime = runtime;
        this.inv = inv;
        this.scores = scores;
        this.messages = messages;
        this.breakParticles = breakParticles;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        Location to = e.getTo();
        if (to == null) return;

        // Optimization: Only check region entry/exit if they moved to a new block
        if (e.getFrom().getBlockX() == to.getBlockX() 
            && e.getFrom().getBlockY() == to.getBlockY() 
            && e.getFrom().getBlockZ() == to.getBlockZ()) {
            return;
        }

        var sessOpt = runtime.session(p.getUniqueId());
        if (sessOpt.isPresent()) {
            // Player is in a session: prevent them from leaving the region.
            Arena a = arenas.get(sessOpt.get().arenaId()).orElse(null);
            if (a == null) return;

            boolean wasIn = runtime.isInArenaRegion(e.getFrom(), a);
            boolean isIn = runtime.isInArenaRegion(to, a);

            if (wasIn && !isIn) {
                e.setCancelled(true);
                p.sendMessage(messages.raw("errors.cannot_leave"));
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 0.8f);
            }
            return;
        }

        // Player is NOT in a session: prevent entering any running arena.
        for (Arena a : arenas.list()) {
            if (runtime.running(a.id()).isPresent()) {
                boolean wasIn = runtime.isInArenaRegion(e.getFrom(), a);
                boolean isIn = runtime.isInArenaRegion(to, a);
                if (!wasIn && isIn) {
                    e.setCancelled(true);
                    p.sendMessage(messages.raw("errors.arena_in_progress"));
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 0.8f);
                    return; // Stop checking
                }
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        // If they quit while playing, clean up their session and restore inventory.
        // We surrender them so their inventory and location are properly managed when they return.
        runtime.session(e.getPlayer().getUniqueId()).ifPresent(s -> {
            runtime.surrender(e.getPlayer().getUniqueId());
        });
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

        // Remove from active set so it won't despawn later.
        runtime.removeBreakable(a.id(), e.getBlock());

        // Instant-feel: prevent drops/exp and add synced particles.
        e.setDropItems(false);
        e.setExpToDrop(0);

        runtime.recordHit(p.getUniqueId());

        // Visuals: a "beat pop". We keep it cheap but pretty.
        var loc = e.getBlock().getLocation().add(0.5, 0.5, 0.5);
        if (breakParticles) {
            p.getWorld().spawnParticle(Particle.DUST_PLUME, loc, 5, 0.15, 0.15, 0.15, 0.02);
            p.getWorld().spawnParticle(Particle.BLOCK, loc, 8, 0.20, 0.20, 0.20, 0.02, e.getBlock().getBlockData());
            p.getWorld().spawnParticle(Particle.FIREWORK, loc, 1, 0.05, 0.05, 0.05, 0.0);
        }
        // Sharp percussive sounds fit rhythm games much better than melodic dings
        p.playSound(loc, Sound.BLOCK_NOTE_BLOCK_HAT, 1.0f, 1.5f);
        p.playSound(loc, Sound.BLOCK_NOTE_BLOCK_SNARE, 0.5f, 1.8f);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(BlockDamageEvent e) {
        // Make break feel instant: if it's a rhythm block, break immediately on damage.
        Player p = e.getPlayer();
        var sessOpt = runtime.session(p.getUniqueId());
        if (sessOpt.isEmpty()) return;

        Arena a = arenas.get(sessOpt.get().arenaId()).orElse(null);
        if (a == null) return;

        if (!runtime.isBreakable(a.id(), e.getBlock())) return;
        e.setInstaBreak(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.LEFT_CLICK_BLOCK) return;
        if (e.getClickedBlock() == null) return;

        Player p = e.getPlayer();
        var sessOpt = runtime.session(p.getUniqueId());
        if (sessOpt.isEmpty()) return;

        Arena a = arenas.get(sessOpt.get().arenaId()).orElse(null);
        if (a == null) return;

        if (!runtime.isBreakable(a.id(), e.getClickedBlock())) return;

        // Force instant break on click (more consistent across clients).
        e.setCancelled(true);

        var b = e.getClickedBlock();
        runtime.removeBreakable(a.id(), b);
        b.setType(org.bukkit.Material.AIR, false);

        runtime.recordHit(p.getUniqueId());

        var loc = b.getLocation().add(0.5, 0.5, 0.5);
        if (breakParticles) {
            p.getWorld().spawnParticle(Particle.DUST_PLUME, loc, 5, 0.15, 0.15, 0.15, 0.02);
            p.getWorld().spawnParticle(Particle.FIREWORK, loc, 1, 0.05, 0.05, 0.05, 0.0);
        }
        p.playSound(loc, Sound.BLOCK_NOTE_BLOCK_HAT, 1.0f, 1.5f);
        p.playSound(loc, Sound.BLOCK_NOTE_BLOCK_SNARE, 0.5f, 1.8f);

        // Spawn next block immediately if we're doing one-at-a-time/low lookahead.
        // (Actual spawn logic runs each tick, so this is just a "feel" improvement.)
    }
}
