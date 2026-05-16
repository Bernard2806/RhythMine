package com.rhythmine.arenas.runtime;

import java.util.UUID;

public final class ArenaSession {
    private final UUID playerId;
    private final String arenaId;
    private final String songId;
    private int score;
    private int combo;
    private int bestCombo;
    private long lastHitTick = -1;

    public ArenaSession(UUID playerId, String arenaId, String songId) {
        this.playerId = playerId;
        this.arenaId = arenaId;
        this.songId = songId;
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
