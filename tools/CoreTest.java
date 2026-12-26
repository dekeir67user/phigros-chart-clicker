package com.rpeautoclicker;

import java.io.File;
import java.io.FileInputStream;
import java.util.List;

public final class CoreTest {
    private CoreTest() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("用法: CoreTest <chart.json>");
            System.exit(2);
        }
        File file = new File(args[0]);
        Chart chart;
        FileInputStream in = new FileInputStream(file);
        try {
            chart = ChartParser.parse(in, file.getName());
        } finally {
            in.close();
        }
        System.out.println("formatVersion=" + chart.formatVersion + " offset=" + chart.offsetSeconds + " lines=" + chart.lines.size());
        System.out.println(chart.summary());
        System.out.println("notes=" + chart.noteCount() + " duration=" + chart.durationSeconds());
        if (chart.noteCount() <= 0) throw new RuntimeException("谱面没有音符");
        if (chart.lines.get(0).notes.isEmpty()) throw new RuntimeException("第一条判定线没有音符");

        int width = 1920;
        int height = 1080;
        Chart.Note firstNote = chart.lines.get(0).notes.get(0);
        float[] firstHit = PlaybackPlan.hit(chart.lines.get(0), firstNote.time, firstNote.positionX, width, height);
        System.out.println("firstHitPx=" + firstHit[0] + "," + firstHit[1]);

        PlaybackPlan plan = PlaybackPlan.build(chart, width, height, true);
        if (plan.error != null) throw new RuntimeException(plan.error);
        if (plan.batches.isEmpty()) throw new RuntimeException("没有生成任何手势");
        long maxDuration = 0;
        int maxStrokes = 0;
        int maxPath = 0;
        int points = 0;
        int outside = 0;
        long previousEnd = -1;
        for (PlaybackPlan.Batch batch : plan.batches) {
            if (batch.strokes.isEmpty()) throw new RuntimeException("空手势");
            if (batch.strokes.size() > PlaybackPlan.MAX_STROKES) throw new RuntimeException("触点超过上限");
            if (batch.durationMs > PlaybackPlan.MAX_GESTURE_MS) throw new RuntimeException("手势超过 60 秒");
            if (previousEnd >= 0 && batch.startMs < previousEnd) throw new RuntimeException("手势批次发生时间重叠");
            previousEnd = batch.startMs + batch.durationMs;
            maxDuration = Math.max(maxDuration, batch.durationMs);
            maxStrokes = Math.max(maxStrokes, batch.strokes.size());
            for (PlaybackPlan.Stroke stroke : batch.strokes) {
                if (stroke.path == null || stroke.path.isEmpty()) throw new RuntimeException("空路径");
                maxPath = Math.max(maxPath, stroke.path.size());
                points += stroke.path.size();
                for (PlaybackPlan.Pt p : stroke.path) {
                    if (Float.isNaN(p.x) || Float.isNaN(p.y) || Float.isInfinite(p.x) || Float.isInfinite(p.y)) {
                        throw new RuntimeException("路径坐标非法");
                    }
                    if (p.x < -0.001f || p.x > width - 0.999f || p.y < -0.001f || p.y > height - 0.999f) {
                        outside++;
                    }
                }
            }
        }
        if (plan.totalDurationMs <= 0) throw new RuntimeException("总时长无效");
        if (chart.durationSeconds() <= 0) throw new RuntimeException("谱面时长无效");
        System.out.println("batches=" + plan.batches.size() + " maxStrokes=" + maxStrokes
                + " maxDurationMs=" + maxDuration + " totalMs=" + plan.totalDurationMs
                + " maxPathPoints=" + maxPath + " totalPathPoints=" + points + " outside=" + outside);
        List<PlaybackPlan.Batch> batches = plan.batches;
        PlaybackPlan.Batch last = batches.get(batches.size() - 1);
        System.out.println("lastBatchStartMs=" + last.startMs + " lastBatchDurationMs=" + last.durationMs);

        Chart.Note sample = firstNote;
        for (Chart.Note note : chart.lines.get(0).notes) {
            if (Math.abs(note.positionX) > 0.5) {
                sample = note;
                break;
            }
        }
        int[][] resolutions = { { 1920, 1080 }, { 2400, 1080 }, { 2560, 1440 }, { 1280, 720 } };
        double baseX = firstHit[0] / (double) width;
        double baseY = firstHit[1] / (double) height;
        for (int[] resolution : resolutions) {
            int w = resolution[0];
            int h = resolution[1];
            PlaybackPlan resolutionPlan = PlaybackPlan.build(chart, w, h, true);
            if (resolutionPlan.error != null) throw new RuntimeException("分辨率 " + w + "x" + h + " 规划失败: " + resolutionPlan.error);
            float[] first = PlaybackPlan.hit(chart.lines.get(0), firstNote.time, firstNote.positionX, w, h);
            float[] proportional = PlaybackPlan.hit(chart.lines.get(0), sample.time, sample.positionX, w, h);
            double nx = first[0] / (double) w;
            double ny = first[1] / (double) h;
            if (Math.abs(nx - baseX) > 1e-4 || Math.abs(ny - baseY) > 1e-4) {
                throw new RuntimeException("首音符没有按分辨率等比映射");
            }
            if (resolutionPlan.batches.size() != plan.batches.size()) {
                throw new RuntimeException("不同分辨率下批次数不一致");
            }
            System.out.println("res=" + w + "x" + h + " firstNorm=" + nx + "," + ny
                    + " samplePx=" + proportional[0] + "," + proportional[1]
                    + " sampleNorm=" + (proportional[0] / (double) w) + "," + (proportional[1] / (double) h)
                    + " batches=" + resolutionPlan.batches.size());
        }
        System.out.println("OK");
    }
}
