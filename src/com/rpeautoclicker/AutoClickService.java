package com.rpeautoclicker;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public final class AutoClickService extends AccessibilityService {
    private static volatile AutoClickService instance;

    private WindowManager windowManager;
    private Handler handler;
    private View overlayView;
    private WindowManager.LayoutParams overlayParams;
    private TextView resolutionView;
    private View calibrationView;
    private boolean playing;
    private boolean destroyed;
    private boolean dispatchErrorShown;
    private final List<Runnable> pending = new ArrayList<Runnable>();

    public static AutoClickService getInstance() {
        return instance;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        destroyed = false;
        windowManager = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        handler = new Handler(Looper.getMainLooper());
        if (ChartStore.ensureLoaded(this)) {
            showPanel();
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (resolutionView != null) {
            resolutionView.setText("屏幕 " + ScreenInfo.current(this).label() + " · 自动适配");
        }
    }

    @Override
    public void onDestroy() {
        destroyed = true;
        stopPlaybackInternal(false);
        removeOverlayView();
        hideCalibration();
        if (handler != null) handler.removeCallbacksAndMessages(null);
        instance = null;
        super.onDestroy();
    }

    public void showPanel() {
        if (destroyed || handler == null || playing || calibrationView != null) return;
        removeOverlayView();
        Chart chart = ChartStore.get();
        if (chart == null) {
            ChartStore.ensureLoaded(this);
            chart = ChartStore.get();
        }

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setClickable(true);
        panel.setPadding(dp(12), dp(8), dp(12), dp(10));
        panel.setMinimumWidth(dp(230));
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xCC111111);
        background.setCornerRadius(dp(12));
        background.setStroke(dp(1), 0x44FFFFFF);
        panel.setBackground(background);

        TextView title = new TextView(this);
        title.setText("≡ 谱面点击器（按住拖动）");
        title.setTextSize(14);
        title.setTextColor(Color.WHITE);
        title.setClickable(true);
        title.setPadding(dp(2), dp(4), dp(2), dp(6));
        panel.addView(title);

        TextView status = new TextView(this);
        if (chart == null) {
            status.setText("未加载谱面，请先在 App 中选择 JSON");
        } else {
            String name = ChartStore.fileName();
            status.setText((TextUtils.isEmpty(name) ? "chart.json" : name) + "\n" + chart.summary());
        }
        status.setTextColor(0xFFD1D5DB);
        status.setTextSize(11);
        status.setMaxLines(2);
        status.setEllipsize(TextUtils.TruncateAt.END);
        status.setMaxWidth(dp(270));
        status.setPadding(dp(2), 0, dp(2), dp(8));
        panel.addView(status);

        resolutionView = new TextView(this);
        resolutionView.setText("屏幕 " + ScreenInfo.current(this).label() + " · 自动适配");
        resolutionView.setTextColor(0xFF9CA3AF);
        resolutionView.setTextSize(10);
        resolutionView.setSingleLine(true);
        resolutionView.setPadding(dp(2), 0, dp(2), dp(8));
        panel.addView(resolutionView);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER_VERTICAL);

        TextView start = makeButton("开始", 0xFF2D7FF9);
        start.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startPlayback();
            }
        });
        buttons.addView(start, buttonParams(0));

        TextView calibrate = makeButton("校准", 0xFF4B5563);
        calibrate.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                beginCalibration();
            }
        });
        buttons.addView(calibrate, buttonParams(dp(6)));

        TextView hide = makeButton("隐藏", 0xFF4B5563);
        hide.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                removeOverlayView();
            }
        });
        buttons.addView(hide, buttonParams(dp(6)));
        panel.addView(buttons);

        TextView hint = new TextView(this);
        hint.setText("先校准开始按钮；分辨率按当前屏幕自动适配");
        hint.setTextColor(0xFF9CA3AF);
        hint.setTextSize(10);
        hint.setPadding(dp(2), dp(6), dp(2), 0);
        panel.addView(hint);

        title.setOnTouchListener(new DragListener(this));

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        params.x = 0;
        params.y = dp(40);
        addOverlay(panel, params);
    }

    private void showStopButton() {
        removeOverlayView();
        hideCalibration();
        TextView stop = makeButton("■ 停止", 0xCCB3261E);
        stop.setTextSize(15);
        stop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopPlayback();
            }
        });
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        params.x = 0;
        params.y = dp(16);
        addOverlay(stop, params);
    }

    private void addOverlay(View view, WindowManager.LayoutParams params) {
        if (windowManager == null) return;
        try {
            windowManager.addView(view, params);
            overlayView = view;
            overlayParams = params;
        } catch (Exception e) {
            Toast.makeText(this, "悬浮窗添加失败：" + e.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
            overlayView = null;
            overlayParams = null;
        }
    }

    private void removeOverlayView() {
        if (overlayView != null && windowManager != null) {
            try {
                windowManager.removeView(overlayView);
            } catch (Exception ignored) {
            }
        }
        overlayView = null;
        overlayParams = null;
        resolutionView = null;
    }

    private void hideCalibration() {
        if (calibrationView != null && windowManager != null) {
            try {
                windowManager.removeView(calibrationView);
            } catch (Exception ignored) {
            }
        }
        calibrationView = null;
    }

    private void beginCalibration() {
        if (playing) {
            Toast.makeText(this, "请先停止播放再校准", Toast.LENGTH_SHORT).show();
            return;
        }
        removeOverlayView();
        hideCalibration();
        final FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0x80000000);
        root.setClickable(true);

        TextView tip = new TextView(this);
        tip.setText("轻触游戏中『开始』按钮的位置\n用来记录自动启动坐标");
        tip.setTextColor(Color.WHITE);
        tip.setTextSize(20);
        tip.setGravity(Gravity.CENTER);
        tip.setPadding(dp(24), dp(24), dp(24), dp(24));
        FrameLayout.LayoutParams tipParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT);
        root.addView(tip, tipParams);

        root.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                    ScreenInfo info = ScreenInfo.current(AutoClickService.this);
                    float nx = Math.max(0f, Math.min(1f, event.getRawX() / (float) info.width));
                    float ny = Math.max(0f, Math.min(1f, event.getRawY() / (float) info.height));
                    Prefs.saveStartPoint(AutoClickService.this, nx, ny);
                    hideCalibration();
                    showPanel();
                    Toast.makeText(AutoClickService.this, "已记录开始按钮位置", Toast.LENGTH_SHORT).show();
                }
                return true;
            }
        });

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        try {
            windowManager.addView(root, params);
            calibrationView = root;
        } catch (Exception e) {
            Toast.makeText(this, "无法打开校准层", Toast.LENGTH_LONG).show();
            showPanel();
        }
    }

    private void startPlayback() {
        if (playing) return;
        Chart chart = ChartStore.get();
        if (chart == null) {
            ChartStore.ensureLoaded(this);
            chart = ChartStore.get();
        }
        if (chart == null) {
            Toast.makeText(this, "请先在 App 中选择谱面 JSON", Toast.LENGTH_LONG).show();
            return;
        }
        ScreenInfo screen = ScreenInfo.current(this);
        int width = screen.width;
        int height = screen.height;
        PlaybackPlan plan = PlaybackPlan.build(chart, width, height, Prefs.holdFollow(this));
        if (plan.error != null) {
            Toast.makeText(this, plan.error, Toast.LENGTH_LONG).show();
            return;
        }
        boolean auto = Prefs.autoStart(this);
        if (auto && !Prefs.hasStartPoint(this)) {
            Toast.makeText(this, "请先点『校准』记录游戏开始按钮位置，或在 App 中关闭自动启动", Toast.LENGTH_LONG).show();
            return;
        }
        int delay = Prefs.startDelayMs(this);
        int lead = Prefs.leadMs(this);
        List<GestureDescription> prepared = new ArrayList<GestureDescription>(plan.batches.size());
        try {
            for (PlaybackPlan.Batch batch : plan.batches) {
                prepared.add(buildBatchGesture(batch));
            }
        } catch (Exception e) {
            Toast.makeText(this, "手势构建失败：" + e.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
            return;
        }
        long now = SystemClock.uptimeMillis();
        long startTapAt = 0;
        long chartZero;
        if (auto) {
            startTapAt = now + 120;
            chartZero = startTapAt + delay;
        } else {
            chartZero = now + delay;
        }
        long firstClick = chartZero + plan.batches.get(0).startMs - lead;
        if (auto) {
            long minFirst = startTapAt + PlaybackPlan.TAP_MS + 60;
            if (firstClick < minFirst) {
                Toast.makeText(this, "谱面第一个音符离开始太近，无法先自动点击开始按钮", Toast.LENGTH_LONG).show();
                return;
            }
        } else if (firstClick < now - 50) {
            Toast.makeText(this, "谱面第一个音符时间已经过去，请调整启动延迟或整体提前", Toast.LENGTH_LONG).show();
            return;
        }

        playing = true;
        dispatchErrorShown = false;
        pending.clear();
        removeOverlayView();
        hideCalibration();

        if (auto) {
            final float tapX = clamp(Prefs.startX(this) * width, width);
            final float tapY = clamp(Prefs.startY(this) * height, height);
            Runnable tap = new Runnable() {
                @Override
                public void run() {
                    if (playing) dispatchSingleTap(tapX, tapY, PlaybackPlan.TAP_MS);
                }
            };
            schedule(tap, startTapAt);
            Runnable showStop = new Runnable() {
                @Override
                public void run() {
                    if (playing) showStopButton();
                }
            };
            schedule(showStop, startTapAt + PlaybackPlan.TAP_MS + 40);
        } else {
            showStopButton();
        }

        for (int i = 0; i < plan.batches.size(); i++) {
            PlaybackPlan.Batch batch = plan.batches.get(i);
            final GestureDescription gesture = prepared.get(i);
            long target = chartZero + batch.startMs - lead;
            if (target < now - 100) continue;
            Runnable run = new Runnable() {
                @Override
                public void run() {
                    if (playing) dispatchPrepared(gesture);
                }
            };
            schedule(run, Math.max(target, now + 1));
        }

        long finishAt = chartZero + plan.totalDurationMs - lead;
        Runnable finish = new Runnable() {
            @Override
            public void run() {
                if (playing) finishPlayback();
            }
        };
        schedule(finish, Math.max(finishAt, now + 1));
    }

    private void schedule(Runnable runnable, long uptime) {
        pending.add(runnable);
        handler.postAtTime(runnable, Math.max(uptime, SystemClock.uptimeMillis()));
    }

    private GestureDescription buildBatchGesture(PlaybackPlan.Batch batch) {
        GestureDescription.Builder builder = new GestureDescription.Builder();
        for (PlaybackPlan.Stroke stroke : batch.strokes) {
            Path path = new Path();
            PlaybackPlan.Pt first = stroke.path.get(0);
            path.moveTo(first.x, first.y);
            for (int i = 1; i < stroke.path.size(); i++) {
                PlaybackPlan.Pt point = stroke.path.get(i);
                path.lineTo(point.x, point.y);
            }
            long offset = Math.max(0, stroke.startMs - batch.startMs);
            builder.addStroke(new GestureDescription.StrokeDescription(path, offset, stroke.durationMs));
        }
        return builder.build();
    }

    private void dispatchPrepared(GestureDescription gesture) {
        if (!dispatchGesture(gesture, null, null)) {
            onDispatchFailed();
        }
    }

    private void dispatchSingleTap(float x, float y, long durationMs) {
        Path path = new Path();
        path.moveTo(x, y);
        float x2 = x + 0.5f;
        if (x2 > ScreenInfo.current(this).width - 1f) x2 = x - 0.5f;
        if (x2 < 0f) x2 = 0f;
        path.lineTo(x2, y);
        GestureDescription.Builder builder = new GestureDescription.Builder();
        builder.addStroke(new GestureDescription.StrokeDescription(path, 0, durationMs));
        if (!dispatchGesture(builder.build(), null, null)) {
            onDispatchFailed();
        }
    }

    private void onDispatchFailed() {
        if (!dispatchErrorShown) {
            dispatchErrorShown = true;
            Toast.makeText(this, "手势发送失败，请确认无障碍服务仍然开启", Toast.LENGTH_LONG).show();
        }
        stopPlaybackInternal(true);
    }

    private void stopPlayback() {
        stopPlaybackInternal(true);
    }

    private void stopPlaybackInternal(boolean showPanelAfter) {
        playing = false;
        if (handler != null) {
            for (Runnable runnable : pending) handler.removeCallbacks(runnable);
        }
        pending.clear();
        removeOverlayView();
        hideCalibration();
        if (showPanelAfter) {
            showPanel();
        }
    }

    private void finishPlayback() {
        playing = false;
        pending.clear();
        removeOverlayView();
        hideCalibration();
        showPanel();
    }

    private TextView makeButton(String text, int background) {
        TextView button = new TextView(this);
        button.setText(text);
        button.setTextColor(Color.WHITE);
        button.setTextSize(14);
        button.setGravity(Gravity.CENTER);
        button.setSingleLine(true);
        button.setPadding(dp(12), dp(7), dp(12), dp(7));
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(background);
        drawable.setCornerRadius(dp(8));
        button.setBackground(drawable);
        button.setClickable(true);
        button.setFocusable(true);
        return button;
    }

    private LinearLayout.LayoutParams buttonParams(int leftMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(leftMargin, 0, 0, 0);
        return params;
    }

    private float clamp(float value, int size) {
        if (Float.isNaN(value)) return 0f;
        if (value < 0f) return 0f;
        float max = size - 1f;
        return value > max ? Math.max(0f, max) : value;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private static final class DragListener implements View.OnTouchListener {
        private final AutoClickService outer;

        DragListener(AutoClickService outer) {
            this.outer = outer;
        }

        private float downRawX;
        private float downRawY;
        private int startX;
        private int startY;

        @Override
        public boolean onTouch(View v, MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downRawX = event.getRawX();
                    downRawY = event.getRawY();
                    if (outer.overlayParams != null) {
                        startX = outer.overlayParams.x;
                        startY = outer.overlayParams.y;
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (outer.overlayParams != null && outer.overlayView != null && outer.windowManager != null) {
                        outer.overlayParams.x = startX + Math.round(event.getRawX() - downRawX);
                        outer.overlayParams.y = startY + Math.round(event.getRawY() - downRawY);
                        try {
                            outer.windowManager.updateViewLayout(outer.overlayView, outer.overlayParams);
                        } catch (Exception ignored) {
                        }
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    return true;
                default:
                    return false;
            }
        }
    }
}
