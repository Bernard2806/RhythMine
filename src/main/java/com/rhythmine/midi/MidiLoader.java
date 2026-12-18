package com.rhythmine.midi;

import javax.sound.midi.MetaMessage;
import javax.sound.midi.MidiEvent;
import javax.sound.midi.MidiMessage;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Sequence;
import javax.sound.midi.ShortMessage;
import javax.sound.midi.Track;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Loads a MIDI file from plugins/RhythMine/songs/<songId>.mid
 *
 * Improvements over MVP:
 * - Full tempo map support (handles tempo changes across all tracks).
 * - Separates percussion (MIDI channel 9 / 10 in 1-based) from melodic notes.
 * - Deduplicates identical simultaneous notes and caps polyphony per tick
 *   (keeping loudest notes) so dense MIDIs don't overwhelm Minecraft audio.
 * - Generates playable beats synced to real musical onsets with a configurable
 *   minimum gap in Minecraft ticks so fast songs remain playable.
 */
public final class MidiLoader {
    private static final int DEFAULT_TEMPO_US_PER_QN = 500_000; // 120 BPM
    private static final double MINECRAFT_TICK_MS = 50.0; // 20 TPS
    private static final int DRUM_CHANNEL = 9; // 0-based MIDI channel 10

    public static final int DEFAULT_MIN_BEAT_GAP_TICKS = 36; // 1.8s
    public static final int DEFAULT_MAX_NOTES_PER_TICK = 4;
    public static final int DEFAULT_MAX_DRUMS_PER_TICK = 2;

    private record TempoSegment(long startTick, double startMs, int usPerQuarter) {}
    private record RawNote(long mcTick, int note, int velocity, boolean isDrum) {}
    private record NoteKey(int note, boolean isDrum) {}

    private final Path songsDir;

    public MidiLoader(Path songsDir) {
        this.songsDir = songsDir;
    }

    public Path songsDir() {
        return songsDir;
    }

    public MidiBeatmap load(String songId) throws Exception {
        return load(songId, DEFAULT_MIN_BEAT_GAP_TICKS, DEFAULT_MAX_NOTES_PER_TICK, DEFAULT_MAX_DRUMS_PER_TICK);
    }

    public MidiBeatmap load(String songId, int minBeatGapTicks, int maxNotesPerTick, int maxDrumsPerTick) throws Exception {
        File f = songsDir.resolve(songId + ".mid").toFile();
        if (!f.exists()) {
            throw new IllegalArgumentException("MIDI not found: " + f.getAbsolutePath());
        }

        Sequence seq = MidiSystem.getSequence(f);
        if (seq.getDivisionType() != Sequence.PPQ) {
            throw new IllegalArgumentException("Only PPQ MIDI files are supported.");
        }
        int ppq = seq.getResolution();
        if (ppq <= 0) {
            throw new IllegalArgumentException("Invalid MIDI PPQ resolution: " + ppq);
        }

        List<TempoSegment> tempoMap = buildTempoMap(seq, ppq);
        Map<Long, List<RawNote>> rawNotesByTick = new TreeMap<>();

        for (Track t : seq.getTracks()) {
            for (int i = 0; i < t.size(); i++) {
                MidiEvent ev = t.get(i);
                MidiMessage msg = ev.getMessage();
                if (!(msg instanceof ShortMessage sm)) continue;
                if (sm.getCommand() != ShortMessage.NOTE_ON) continue;
                int velocity = sm.getData2();
                if (velocity <= 0) continue; // velocity 0 == NOTE_OFF

                long midiTick = ev.getTick();
                double ms = midiTickToMs(midiTick, tempoMap, ppq);
                long mcTick = (long) Math.floor(ms / MINECRAFT_TICK_MS);
                if (mcTick < 0) mcTick = 0;

                int note = sm.getData1();
                boolean isDrum = (sm.getChannel() == DRUM_CHANNEL);
                rawNotesByTick.computeIfAbsent(mcTick, k -> new ArrayList<>())
                        .add(new RawNote(mcTick, note, velocity, isDrum));
            }
        }

        MidiBeatmap.Builder out = new MidiBeatmap.Builder();
        int melodicCap = Math.max(1, maxNotesPerTick);
        int drumCap = Math.max(0, maxDrumsPerTick);

        // Track onset ticks for playable beat generation.
        List<long[]> melodicOnsets = new ArrayList<>(); // [mcTick, representativeNote]
        List<long[]> drumOnsets = new ArrayList<>();

        for (var entry : rawNotesByTick.entrySet()) {
            long mcTick = entry.getKey();
            List<RawNote> notes = entry.getValue();

            // Keep loudest note when deduplicating identical (note, isDrum) pairs at same tick.
            Map<NoteKey, RawNote> dedup = new HashMap<>();
            for (RawNote rn : notes) {
                NoteKey key = new NoteKey(rn.note(), rn.isDrum());
                RawNote prev = dedup.get(key);
                if (prev == null || rn.velocity() > prev.velocity()) {
                    dedup.put(key, rn);
                }
            }

            List<RawNote> melodic = new ArrayList<>();
            List<RawNote> drums = new ArrayList<>();
            for (RawNote rn : dedup.values()) {
                if (rn.isDrum()) {
                    drums.add(rn);
                } else {
                    melodic.add(rn);
                }
            }

            melodic.sort(Comparator.comparingInt(RawNote::velocity).reversed());
            drums.sort(Comparator.comparingInt(RawNote::velocity).reversed());

            int melodicAdded = 0;
            for (RawNote rn : melodic) {
                if (melodicAdded >= melodicCap) break;
                out.addNote(mcTick, rn.note(), 0, false);
                melodicAdded++;
            }
            if (melodicAdded > 0) {
                melodicOnsets.add(new long[] { mcTick, melodic.get(0).note() });
            }

            int drumAdded = 0;
            for (RawNote rn : drums) {
                if (drumAdded >= drumCap) break;
                out.addNote(mcTick, rn.note(), 0, true);
                drumAdded++;
            }
            if (drumAdded > 0) {
                drumOnsets.add(new long[] { mcTick, drums.get(0).note() });
            }
        }

        // Generate beats synced to real musical onsets, respecting minimum spacing so
        // fast songs (150–250+ BPM) are always playable and silent intros/outros stay clean.
        List<long[]> onsets = !melodicOnsets.isEmpty() ? melodicOnsets : drumOnsets;
        int minGap = Math.max(8, minBeatGapTicks);
        long lastBeatTick = Long.MIN_VALUE;
        Set<Long> beatTicks = new HashSet<>();

        for (long[] onset : onsets) {
            long tick = onset[0];
            int lane = (int) onset[1];
            if (lastBeatTick == Long.MIN_VALUE || (tick - lastBeatTick) >= minGap) {
                if (beatTicks.add(tick)) {
                    out.addBeat(tick, lane, 0);
                    lastBeatTick = tick;
                }
            }
        }

        return out.build();
    }

    private static List<TempoSegment> buildTempoMap(Sequence seq, int ppq) {
        TreeMap<Long, Integer> tempoByTick = new TreeMap<>();
        for (Track t : seq.getTracks()) {
            for (int i = 0; i < t.size(); i++) {
                MidiEvent ev = t.get(i);
                MidiMessage msg = ev.getMessage();
                if (!(msg instanceof MetaMessage mm)) continue;
                if (mm.getType() != 0x51) continue; // Set Tempo
                byte[] data = mm.getData();
                if (data.length != 3) continue;
                int usPerQuarter = ((data[0] & 0xFF) << 16) | ((data[1] & 0xFF) << 8) | (data[2] & 0xFF);
                if (usPerQuarter <= 0) continue;
                tempoByTick.put(ev.getTick(), usPerQuarter);
            }
        }

        if (tempoByTick.isEmpty() || tempoByTick.firstKey() > 0) {
            tempoByTick.putIfAbsent(0L, DEFAULT_TEMPO_US_PER_QN);
        }

        List<TempoSegment> segments = new ArrayList<>(tempoByTick.size());
        long prevTick = 0;
        double currentMs = 0.0;
        int prevTempo = DEFAULT_TEMPO_US_PER_QN;
        boolean first = true;

        for (var e : tempoByTick.entrySet()) {
            long tick = e.getKey();
            int tempo = e.getValue();
            if (!first) {
                currentMs += ((tick - prevTick) * (prevTempo / (double) ppq)) / 1000.0;
            }
            segments.add(new TempoSegment(tick, currentMs, tempo));
            prevTick = tick;
            prevTempo = tempo;
            first = false;
        }
        return segments;
    }

    private static double midiTickToMs(long midiTick, List<TempoSegment> tempoMap, int ppq) {
        // Binary search for the last segment with startTick <= midiTick.
        int lo = 0;
        int hi = tempoMap.size() - 1;
        int idx = 0;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (tempoMap.get(mid).startTick() <= midiTick) {
                idx = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        TempoSegment seg = tempoMap.get(idx);
        return seg.startMs() + ((midiTick - seg.startTick()) * (seg.usPerQuarter() / (double) ppq)) / 1000.0;
    }
}
