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

    public record SpawnEvent(long tick, int lane, int heightOffset) {}

    private final Map<Long, List<SpawnEvent>> eventsByTick;
    private final long totalTicks;

    public MidiBeatmap(Map<Long, List<SpawnEvent>> eventsByTick, long totalTicks) {
        this.eventsByTick = eventsByTick;
        this.totalTicks = totalTicks;
    }

    public List<SpawnEvent> eventsAtTick(long tick) {
        return eventsByTick.getOrDefault(tick, Collections.emptyList());
    }

    public long totalTicks() {
        return totalTicks;
    }

    public static final class Builder {
        private final Map<Long, List<SpawnEvent>> eventsByTick = new HashMap<>();
        private long maxTick = 0;

        public void add(long tick, int lane, int heightOffset) {
            eventsByTick.computeIfAbsent(tick, k -> new ArrayList<>()).add(new SpawnEvent(tick, lane, heightOffset));
            if (tick > maxTick) maxTick = tick;
        }

        public MidiBeatmap build() {
            return new MidiBeatmap(eventsByTick, maxTick);
        }
    }
}
