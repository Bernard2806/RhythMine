package com.rhythmine.midi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tick-based beatmap.
 *
 * We schedule in Minecraft ticks (20/s). MIDI is converted to ticks using tempo.
 */
public final class MidiBeatmap {

    public record SpawnEvent(long tick, int lane, int heightOffset, boolean isDrum) {
        public SpawnEvent(long tick, int lane, int heightOffset) {
            this(tick, lane, heightOffset, false);
        }
    }

    private final Map<Long, List<SpawnEvent>> notesByTick;
    private final Map<Long, List<SpawnEvent>> beatsByTick;
    private final long totalTicks;

    public MidiBeatmap(Map<Long, List<SpawnEvent>> notesByTick, Map<Long, List<SpawnEvent>> beatsByTick, long totalTicks) {
        this.notesByTick = notesByTick;
        this.beatsByTick = beatsByTick;
        this.totalTicks = totalTicks;
    }

    public List<SpawnEvent> notesAtTick(long tick) {
        return notesByTick.getOrDefault(tick, Collections.emptyList());
    }

    public List<SpawnEvent> beatsAtTick(long tick) {
        return beatsByTick.getOrDefault(tick, Collections.emptyList());
    }

    public long totalTicks() {
        return totalTicks;
    }

    public static final class Builder {
        private final Map<Long, List<SpawnEvent>> notesByTick = new HashMap<>();
        private final Map<Long, List<SpawnEvent>> beatsByTick = new HashMap<>();
        private long maxTick = 0;

        public void addNote(long tick, int lane, int heightOffset) {
            addNote(tick, lane, heightOffset, false);
        }

        public void addNote(long tick, int lane, int heightOffset, boolean isDrum) {
            notesByTick.computeIfAbsent(tick, k -> new ArrayList<>()).add(new SpawnEvent(tick, lane, heightOffset, isDrum));
            if (tick > maxTick) maxTick = tick;
        }

        public void addBeat(long tick, int lane, int heightOffset) {
            beatsByTick.computeIfAbsent(tick, k -> new ArrayList<>()).add(new SpawnEvent(tick, lane, heightOffset, false));
            if (tick > maxTick) maxTick = tick;
        }

        public MidiBeatmap build() {
            return new MidiBeatmap(notesByTick, beatsByTick, maxTick);
        }
    }
}
