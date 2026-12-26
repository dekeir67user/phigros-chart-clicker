package com.rpeautoclicker;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class Chart {
    public int formatVersion;
    public double offsetSeconds;
    public String fileName;
    public final List<Line> lines = new ArrayList<Line>();

    public static final class Line {
        public double bpm;
        public final List<Note> notes = new ArrayList<Note>();
        public final List<MoveEvent> moves = new ArrayList<MoveEvent>();
        public final List<Event> rotates = new ArrayList<Event>();
    }

    public static final class Note {
        public int type;
        public double time;
        public double positionX;
        public double holdTime;
        public boolean above;
    }

    public static final class MoveEvent {
        public double startTime;
        public double endTime;
        public double startX;
        public double endX;
        public double startY;
        public double endY;
    }

    public static final class Event {
        public double startTime;
        public double endTime;
        public double start;
        public double end;
    }

    public int noteCount() {
        int total = 0;
        for (Line line : lines) total += line.notes.size();
        return total;
    }

    public int[] typeCounts() {
        int[] counts = new int[5];
        for (Line line : lines) {
            for (Note note : line.notes) {
                if (note.type >= 1 && note.type <= 4) counts[note.type]++;
            }
        }
        return counts;
    }

    public double durationSeconds() {
        double maxEnd = 0;
        for (Line line : lines) {
            for (Note note : line.notes) {
                double end = note.time + (note.type == 3 ? Math.max(0, note.holdTime) : 0);
                maxEnd = Math.max(maxEnd, end * 1.875 / line.bpm);
            }
        }
        return offsetSeconds + maxEnd;
    }

    public String summary() {
        int[] c = typeCounts();
        return String.format(Locale.US, "%d 音符 · Tap %d · Drag %d · Hold %d · Flick %d · %.1f 秒",
                noteCount(), c[1], c[2], c[3], c[4], Math.max(0, durationSeconds()));
    }
}
