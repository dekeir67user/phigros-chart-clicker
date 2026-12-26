package com.rpeautoclicker;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

final class ChartStore {
    private static final String FILE_NAME = "chart.json";
    private static Chart chart;
    private static String fileName;

    private ChartStore() {
    }

    static synchronized Chart get() {
        return chart;
    }

    static synchronized String fileName() {
        return fileName;
    }

    static synchronized boolean ensureLoaded(Context context) {
        if (chart != null) return true;
        File file = new File(context.getFilesDir(), FILE_NAME);
        if (!file.exists()) return false;
        FileInputStream in = null;
        try {
            in = new FileInputStream(file);
            chart = ChartParser.parse(in, Prefs.chartName(context));
            fileName = Prefs.chartName(context);
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    static synchronized void set(Context context, Chart parsed, String name, byte[] raw) throws IOException {
        FileOutputStream out = new FileOutputStream(new File(context.getFilesDir(), FILE_NAME));
        try {
            out.write(raw);
        } finally {
            out.close();
        }
        Prefs.saveChartName(context, name);
        chart = parsed;
        fileName = name;
    }
}
