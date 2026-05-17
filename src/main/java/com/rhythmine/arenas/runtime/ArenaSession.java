package com.rhythmine.arenas.runtime;

import java.util.UUID;

public final class ArenaSession {
    private final UUID playerId;
    private final String arenaId;
    private final String songId;
    private final org.bukkit.Location startLocation;
    private final org.bukkit.GameMode startGameMode;
    private int score;
    private int combo;
    private int bestCombo;
    private long lastHitTick = -1;

    public ArenaSession(UUID playerId, String arenaId, String songId, org.bukkit.Location startLocation, org.bukkit.GameMode startGameMode) {
        this.playerId = playerId;
        this.arenaId = arenaId;
        this.songId = songId;
        this.startLocation = startLocation;
        this.startGameMode = startGameMode;
    }

    public UUID playerId() {
        return playerId;
    }

    public String arenaId() {
        return arenaId;
    }

    public String songId() {
        return songId;
    }

    public org.bukkit.Location startLocation() {
        return startLocation;
    }

    public org.bukkit.GameMode startGameMode() {
        return startGameMode;
    }

    public int score() {
        return score;
    }

    public int combo() {
        return combo;
    }

    public int bestCombo() {
        return bestCombo;
    }

    public long lastHitTick() {
        return lastHitTick;
    }

    public void hit(long tick) {
        lastHitTick = tick;
        combo++;
        if (combo > bestCombo) bestCombo = combo;
        score += 10 + Math.min(50, combo); // simple scaling
    }

    public void miss() {
        combo = 0;
    }
}
