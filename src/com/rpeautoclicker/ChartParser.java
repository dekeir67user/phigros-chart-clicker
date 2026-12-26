package com.rpeautoclicker;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public final class ChartParser {
    private ChartParser() {
    }

    public static Chart parse(InputStream in, String fileName) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
            if (out.size() > 32 * 1024 * 1024) {
                throw new IllegalArgumentException("谱面文件过大（超过 32MB）");
            }
        }
        return parse(new String(out.toByteArray(), StandardCharsets.UTF_8), fileName);
    }

    public static Chart parse(String text, String fileName) {
        Object rootObject = Json.parse(text);
        if (!(rootObject instanceof Map)) {
            throw new IllegalArgumentException("谱面根节点不是 JSON 对象");
        }
        Map<?, ?> root = (Map<?, ?>) rootObject;
        if (root.containsKey("META") || root.containsKey("BPMList")) {
            throw new IllegalArgumentException("这是 RPE/Re:PhiEdit 的 META/BPMList 格式；当前版本只支持 Phigros 官方 formatVersion 1 或 3 的谱面 JSON");
        }
        Chart chart = new Chart();
        chart.fileName = fileName;
        chart.formatVersion = toInt(root.get("formatVersion"), 3);
        if (chart.formatVersion != 1 && chart.formatVersion != 3) {
            throw new IllegalArgumentException("不支持的 formatVersion: " + chart.formatVersion + "（只支持 1 和 3）");
        }
        chart.offsetSeconds = toDouble(root.get("offset"), 0);
        Object linesObject = root.get("judgeLineList");
        if (!(linesObject instanceof List)) {
            throw new IllegalArgumentException("缺少 judgeLineList 数组");
        }
        int lineIndex = 0;
        for (Object lineObject : (List<?>) linesObject) {
            lineIndex++;
            if (!(lineObject instanceof Map)) continue;
            Map<?, ?> lm = (Map<?, ?>) lineObject;
            Chart.Line line = new Chart.Line();
            line.bpm = toDouble(lm.get("bpm"), 0);
            if (!(line.bpm > 0) || Double.isInfinite(line.bpm) || Double.isNaN(line.bpm)) {
                throw new IllegalArgumentException("第 " + lineIndex + " 条判定线的 bpm 无效");
            }
            readNotes(line, lm.get("notesAbove"), true);
            readNotes(line, lm.get("notesBelow"), false);
            readMoves(line, lm.get("judgeLineMoveEvents"), chart.formatVersion);
            readRotates(line, lm.get("judgeLineRotateEvents"));
            chart.lines.add(line);
        }
        return chart;
    }

    private static void readNotes(Chart.Line line, Object arrayObject, boolean above) {
        if (!(arrayObject instanceof List)) return;
        for (Object item : (List<?>) arrayObject) {
            if (!(item instanceof Map)) continue;
            Map<?, ?> nm = (Map<?, ?>) item;
            int type = toInt(nm.get("type"), 1);
            if (type < 1 || type > 4) continue;
            if (isTrue(nm.get("isFake"))) continue;
            double time = toDouble(nm.get("time"), Double.NaN);
            if (Double.isNaN(time) || Double.isInfinite(time)) continue;
            double positionX = toDouble(nm.get("positionX"), 0);
            double holdTime = type == 3 ? toDouble(nm.get("holdTime"), 0) : 0;
            if (type == 3 && !(holdTime > 0)) continue;
            Chart.Note note = new Chart.Note();
            note.type = type;
            note.time = time;
            note.positionX = positionX;
            note.holdTime = holdTime;
            note.above = above;
            line.notes.add(note);
        }
    }

    private static void readMoves(Chart.Line line, Object arrayObject, int formatVersion) {
        if (!(arrayObject instanceof List)) return;
        for (Object item : (List<?>) arrayObject) {
            if (!(item instanceof Map)) continue;
            Map<?, ?> em = (Map<?, ?>) item;
            double startTime = toDouble(em.get("startTime"), 0);
            double endTime = toDouble(em.get("endTime"), startTime);
            if (Double.isNaN(startTime) || Double.isNaN(endTime)) continue;
            Chart.MoveEvent event = new Chart.MoveEvent();
            event.startTime = startTime;
            event.endTime = endTime;
            if (formatVersion == 1) {
                double start = toDouble(em.get("start"), 0);
                double end = toDouble(em.get("end"), start);
                double sx = Math.floor(start / 1000.0);
                double sy = start - sx * 1000.0;
                double ex = Math.floor(end / 1000.0);
                double ey = end - ex * 1000.0;
                event.startX = sx / 880.0;
                event.endX = ex / 880.0;
                event.startY = sy / 520.0;
                event.endY = ey / 520.0;
            } else {
                event.startX = toDouble(em.get("start"), 0.5);
                event.endX = toDouble(em.get("end"), event.startX);
                event.startY = toDouble(em.get("start2"), 0.5);
                event.endY = toDouble(em.get("end2"), event.startY);
            }
            line.moves.add(event);
        }
        Collections.sort(line.moves, new Comparator<Chart.MoveEvent>() {
            @Override
            public int compare(Chart.MoveEvent a, Chart.MoveEvent b) {
                return Double.compare(a.startTime, b.startTime);
            }
        });
    }

    private static void readRotates(Chart.Line line, Object arrayObject) {
        if (!(arrayObject instanceof List)) return;
        for (Object item : (List<?>) arrayObject) {
            if (!(item instanceof Map)) continue;
            Map<?, ?> em = (Map<?, ?>) item;
            double startTime = toDouble(em.get("startTime"), 0);
            double endTime = toDouble(em.get("endTime"), startTime);
            if (Double.isNaN(startTime) || Double.isNaN(endTime)) continue;
            Chart.Event event = new Chart.Event();
            event.startTime = startTime;
            event.endTime = endTime;
            event.start = toDouble(em.get("start"), 0);
            event.end = toDouble(em.get("end"), event.start);
            line.rotates.add(event);
        }
        Collections.sort(line.rotates, new Comparator<Chart.Event>() {
            @Override
            public int compare(Chart.Event a, Chart.Event b) {
                return Double.compare(a.startTime, b.startTime);
            }
        });
    }

    private static int toInt(Object object, int defaultValue) {
        if (object instanceof Number) return ((Number) object).intValue();
        return defaultValue;
    }

    private static double toDouble(Object object, double defaultValue) {
        if (object instanceof Number) return ((Number) object).doubleValue();
        return defaultValue;
    }

    private static boolean isTrue(Object object) {
        if (object instanceof Boolean) return ((Boolean) object).booleanValue();
        if (object instanceof Number) return ((Number) object).intValue() != 0;
        return false;
    }
}
