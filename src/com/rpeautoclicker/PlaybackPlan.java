package com.rpeautoclicker;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public final class PlaybackPlan {
    public static final int TAP_MS = 30;
    public static final int FLICK_MS = 60;
    public static final int MAX_STROKES = 10;
    public static final long MAX_GESTURE_MS = 60000;
    private static final double HOLD_SAMPLE_MS = 10.0;
    private static final int LOOP_SIDES = 8;
    private static final double MIN_LOOP_EXTRA = 0.01;

    public static final class Pt {
        public final float x;
        public final float y;

        public Pt(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    public static final class Stroke {
        public long startMs;
        public long durationMs;
        public int type;
        public int lineIndex;
        public double chartTime;
        public List<Pt> path;
    }

    public static final class Batch {
        public long startMs;
        public long durationMs;
        public final List<Stroke> strokes = new ArrayList<Stroke>();
    }

    public final List<Batch> batches = new ArrayList<Batch>();
    public long totalDurationMs;
    public String error;

    private PlaybackPlan() {
    }

    public static PlaybackPlan build(Chart chart, int width, int height, boolean holdFollow) {
        PlaybackPlan plan = new PlaybackPlan();
        if (width <= 1 || height <= 1) {
            plan.error = "屏幕尺寸无效";
            return plan;
        }
        List<Stroke> strokes = new ArrayList<Stroke>();
        for (int lineIndex = 0; lineIndex < chart.lines.size(); lineIndex++) {
            Chart.Line line = chart.lines.get(lineIndex);
            double secPerT = 1.875 / line.bpm;
            for (Chart.Note note : line.notes) {
                Stroke stroke = new Stroke();
                stroke.type = note.type;
                stroke.lineIndex = lineIndex;
                stroke.chartTime = note.time;
                stroke.startMs = Math.round((chart.offsetSeconds + note.time * secPerT) * 1000.0);
                if (note.type == 4) {
                    stroke.durationMs = FLICK_MS;
                    stroke.path = flickPath(line, note, width, height);
                } else if (note.type == 3) {
                    stroke.durationMs = Math.max(1, Math.round(note.holdTime * secPerT * 1000.0));
                    stroke.path = holdPath(line, note, width, height, holdFollow);
                } else {
                    stroke.durationMs = TAP_MS;
                    stroke.path = tapPath(line, note, width, height);
                }
                strokes.add(stroke);
            }
        }
        if (strokes.isEmpty()) {
            plan.error = "谱面没有可点击的音符";
            return plan;
        }
        Collections.sort(strokes, new Comparator<Stroke>() {
            @Override
            public int compare(Stroke a, Stroke b) {
                int c = Long.compare(a.startMs, b.startMs);
                if (c != 0) return c;
                return Integer.compare(a.type, b.type);
            }
        });

        int index = 0;
        while (index < strokes.size()) {
            Stroke first = strokes.get(index);
            Batch batch = new Batch();
            batch.startMs = first.startMs;
            long end = first.startMs + first.durationMs;
            batch.strokes.add(first);
            int next = index + 1;
            while (next < strokes.size() && strokes.get(next).startMs < end) {
                if (batch.strokes.size() >= MAX_STROKES) {
                    Stroke offending = strokes.get(next);
                    plan.error = "在 " + offending.startMs + " ms 附近重叠的音符超过 " + MAX_STROKES + " 个，超出了 Android 无障碍手势的触点上限";
                    return plan;
                }
                Stroke stroke = strokes.get(next++);
                batch.strokes.add(stroke);
                end = Math.max(end, stroke.startMs + stroke.durationMs);
            }
            batch.durationMs = end - batch.startMs;
            if (batch.durationMs > MAX_GESTURE_MS) {
                plan.error = "在 " + batch.startMs + " ms 开始的手势超过 60 秒，Android 不支持";
                return plan;
            }
            plan.batches.add(batch);
            plan.totalDurationMs = Math.max(plan.totalDurationMs, batch.startMs + batch.durationMs);
            index = next;
        }
        return plan;
    }

    private static List<Pt> tapPath(Chart.Line line, Chart.Note note, int width, int height) {
        float[] p = hit(line, note.time, note.positionX, width, height);
        return stationaryPath(clamp(p[0], width), clamp(p[1], height), width);
    }

    private static List<Pt> flickPath(Chart.Line line, Chart.Note note, int width, int height) {
        float[] p = hit(line, note.time, note.positionX, width, height);
        float x = clamp(p[0], width);
        float y = clamp(p[1], height);
        float distance = Math.max(24.0f, height * 0.08f);
        float y2;
        if (y - distance >= 0) {
            y2 = y - distance;
        } else {
            y2 = Math.min(height - 1.0f, y + distance);
        }
        if (Math.abs(y2 - y) < 0.5f) {
            y2 = y > height / 2.0f ? Math.max(0.0f, y - distance) : Math.min(height - 1.0f, y + distance);
        }
        List<Pt> path = new ArrayList<Pt>(2);
        path.add(new Pt(x, y));
        path.add(new Pt(x, y2));
        return path;
    }

    private static List<Pt> holdPath(Chart.Line line, Chart.Note note, int width, int height, boolean follow) {
        float[] head = hit(line, note.time, note.positionX, width, height);
        float hx = clamp(head[0], width);
        float hy = clamp(head[1], height);
        if (!follow) {
            return stationaryPath(hx, hy, width);
        }
        double secPerT = 1.875 / line.bpm;
        double durationMs = note.holdTime * secPerT * 1000.0;
        int segments = Math.max(1, (int) Math.ceil(durationMs / HOLD_SAMPLE_MS));
        double[] xs = new double[segments + 1];
        double[] ys = new double[segments + 1];
        for (int i = 0; i <= segments; i++) {
            double t = note.time + note.holdTime * i / segments;
            float[] p = hit(line, t, note.positionX, width, height);
            xs[i] = clamp(p[0], width);
            ys[i] = clamp(p[1], height);
        }
        double step = 0;
        for (int i = 1; i <= segments; i++) {
            step = Math.max(step, Math.hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1]));
        }
        if (step < 0.25) {
            return stationaryPath((float) xs[0], (float) ys[0], width);
        }

        List<Pt> path = new ArrayList<Pt>(segments * 4);
        path.add(new Pt((float) xs[0], (float) ys[0]));
        double sin = Math.sin(Math.PI / LOOP_SIDES);
        for (int i = 1; i <= segments; i++) {
            double ax = xs[i - 1];
            double ay = ys[i - 1];
            double bx = xs[i];
            double by = ys[i];
            double d = Math.hypot(bx - ax, by - ay);
            path.add(new Pt((float) bx, (float) by));
            double extra = step - d;
            if (extra > MIN_LOOP_EXTRA) {
                double r = extra / (2.0 * LOOP_SIDES * sin);
                double cx = bx;
                double cy = by + r;
                for (int j = 1; j < LOOP_SIDES; j++) {
                    double angle = -Math.PI / 2.0 + 2.0 * Math.PI * j / LOOP_SIDES;
                    path.add(new Pt((float) (cx + Math.cos(angle) * r), (float) (cy + Math.sin(angle) * r)));
                }
                path.add(new Pt((float) bx, (float) by));
            }
        }
        return path;
    }

    private static List<Pt> stationaryPath(float x, float y, int width) {
        float x2 = x + 0.5f;
        if (x2 > width - 1.0f) x2 = x - 0.5f;
        if (x2 < 0.0f) x2 = 0.0f;
        List<Pt> path = new ArrayList<Pt>(2);
        path.add(new Pt(x, y));
        path.add(new Pt(x2, y));
        return path;
    }

    private static float clamp(float value, int size) {
        if (Float.isNaN(value)) return 0.0f;
        if (value < 0.0f) return 0.0f;
        float max = size - 1.0f;
        if (value > max) return Math.max(0.0f, max);
        return value;
    }

    public static float[] hit(Chart.Line line, double timeT, double positionX, int width, int height) {
        double[] pos = moveAt(line, timeT);
        double rotate = rotateAt(line, timeT);
        double lineX = pos[0] * width;
        double lineY = (1.0 - pos[1]) * height;
        double dist = positionX * 0.05625 * width;
        double angle = Math.toRadians(rotate);
        double x = lineX + Math.cos(angle) * dist;
        double y = lineY + Math.sin(angle) * dist;
        return new float[] { (float) x, (float) y };
    }

    private static double[] moveAt(Chart.Line line, double t) {
        if (line.moves.isEmpty()) return new double[] { 0.5, 0.5 };
        int lo = 0;
        int hi = line.moves.size() - 1;
        int found = 0;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            Chart.MoveEvent event = line.moves.get(mid);
            if (event.startTime <= t) {
                found = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        Chart.MoveEvent event = line.moves.get(found);
        double f;
        if (t <= event.startTime) {
            f = 0.0;
        } else if (t >= event.endTime || event.endTime <= event.startTime) {
            f = 1.0;
        } else {
            f = (t - event.startTime) / (event.endTime - event.startTime);
        }
        if (f < 0) f = 0;
        if (f > 1) f = 1;
        return new double[] {
                event.startX + (event.endX - event.startX) * f,
                event.startY + (event.endY - event.startY) * f
        };
    }

    private static double rotateAt(Chart.Line line, double t) {
        if (line.rotates.isEmpty()) return 0;
        int lo = 0;
        int hi = line.rotates.size() - 1;
        int found = 0;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            Chart.Event event = line.rotates.get(mid);
            if (event.startTime <= t) {
                found = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        Chart.Event event = line.rotates.get(found);
        double f;
        if (t <= event.startTime) {
            f = 0.0;
        } else if (t >= event.endTime || event.endTime <= event.startTime) {
            f = 1.0;
        } else {
            f = (t - event.startTime) / (event.endTime - event.startTime);
        }
        if (f < 0) f = 0;
        if (f > 1) f = 1;
        return event.start + (event.end - event.start) * f;
    }
}
