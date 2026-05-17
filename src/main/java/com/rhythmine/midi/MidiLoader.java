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

/**
 * Loads a MIDI file from plugins/RhythMine/songs/<songId>.mid
 *
 * Rules (MVP):
 * - Every NOTE_ON with velocity > 0 becomes a SpawnEvent.
 * - lane = note number (0..127)
 * - heightOffset = 0 (reserved)
 */
public final class MidiLoader {
    private static final int DEFAULT_TEMPO_US_PER_QN = 500_000; // 120 BPM
    private static final double MINECRAFT_TICK_MS = 50.0; // 20 TPS

    private final Path songsDir;

    public MidiLoader(Path songsDir) {
        this.songsDir = songsDir;
    }

    public Path songsDir() {
        return songsDir;
    }

    public MidiBeatmap load(String songId) throws Exception {
        File f = songsDir.resolve(songId + ".mid").toFile();
        if (!f.exists()) {
            throw new IllegalArgumentException("MIDI not found: " + f.getAbsolutePath());
        }

        Sequence seq = MidiSystem.getSequence(f);
        int ppq = seq.getResolution();
        if (seq.getDivisionType() != Sequence.PPQ) {
            throw new IllegalArgumentException("Only PPQ MIDI is supported for now.");
        }

        // Find first tempo meta; if none, default 120bpm.
        int tempo = firstTempoUsPerQuarter(seq);

        // tick -> ms = tick * (tempo / ppq) / 1000
        // mcTick = floor(ms / 50)
        MidiBeatmap.Builder out = new MidiBeatmap.Builder();

        for (Track t : seq.getTracks()) {
            for (int i = 0; i < t.size(); i++) {
                MidiEvent ev = t.get(i);
                MidiMessage msg = ev.getMessage();
                if (!(msg instanceof ShortMessage sm)) continue;
                if (sm.getCommand() != ShortMessage.NOTE_ON) continue;
                if (sm.getData2() <= 0) continue; // velocity 0 = note off

                long midiTick = ev.getTick();
                double ms = (midiTick * (tempo / (double) ppq)) / 1000.0;
                long mcTick = (long) Math.floor(ms / MINECRAFT_TICK_MS);

                int lane = sm.getData1();
                out.addNote(mcTick, lane, 0);
            }
        }

        // Generar pulsos (beats) para el gameplay
        // Hacemos que aparezca un bloque cada Blanca (Half Note) multiplicando ppq * 2.
        // Esto reduce a la mitad la velocidad de aparición, haciéndolo jugable en un entorno 3D.
        long maxMidiTick = seq.getTickLength();
        long step = ppq * 2;
        for (long midiTick = 0; midiTick <= maxMidiTick; midiTick += step) {
            double ms = (midiTick * (tempo / (double) ppq)) / 1000.0;
            long mcTick = (long) Math.floor(ms / MINECRAFT_TICK_MS);

            long beatNum = midiTick / step;
            int lane = (int) (beatNum % 24); 
            
            out.addBeat(mcTick, lane, 0);
        }

        return out.build();
    }

    private static int firstTempoUsPerQuarter(Sequence seq) {
        for (Track t : seq.getTracks()) {
            for (int i = 0; i < t.size(); i++) {
                MidiEvent ev = t.get(i);
                MidiMessage msg = ev.getMessage();
                if (!(msg instanceof MetaMessage mm)) continue;
                if (mm.getType() != 0x51) continue; // Set Tempo
                byte[] data = mm.getData();
                if (data.length != 3) continue;
                return ((data[0] & 0xFF) << 16) | ((data[1] & 0xFF) << 8) | (data[2] & 0xFF);
            }
        }
        return DEFAULT_TEMPO_US_PER_QN;
    }
}
