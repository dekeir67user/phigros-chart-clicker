package com.rpeautoclicker;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.view.accessibility.AccessibilityManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class MainActivity extends Activity {
    private static final int REQUEST_OPEN_CHART = 1001;
    private static final String PHIGROS_PACKAGE = "com.PigeonGames.Phigros";

    private TextView serviceStatus;
    private TextView chartInfo;
    private TextView resolutionInfo;
    private EditText delayInput;
    private EditText leadInput;
    private CheckBox autoStartBox;
    private CheckBox holdFollowBox;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        updateResolutionInfo();
        loadPrefs();
        updateServiceStatus();
        loadSavedChart();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateResolutionInfo();
        updateServiceStatus();
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveSettings(false);
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xFFF4F6FA);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("谱面点击器");
        title.setTextSize(24);
        title.setTextColor(0xFF111827);
        title.setGravity(Gravity.START);
        add(root, title, 4);

        TextView subtitle = new TextView(this);
        subtitle.setText("读取 Phigros 官方谱面 JSON，自动检测当前屏幕分辨率并按比例换算坐标，再通过无障碍服务注入点击、滑动和长按手势。");
        subtitle.setTextSize(13);
        subtitle.setTextColor(0xFF6B7280);
        subtitle.setLineSpacing(0, 1.15f);
        add(root, subtitle, 10);

        resolutionInfo = new TextView(this);
        resolutionInfo.setTextSize(12);
        resolutionInfo.setTextColor(0xFF374151);
        resolutionInfo.setLineSpacing(0, 1.15f);
        resolutionInfo.setPadding(dp(12), dp(8), dp(12), dp(8));
        resolutionInfo.setBackground(rounded(0xFFF8FAFC, 0xFFE5E7EB));
        add(root, resolutionInfo, 12);

        serviceStatus = new TextView(this);
        serviceStatus.setTextSize(14);
        serviceStatus.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable serviceBg = rounded(0xFFFFFFFF, 0xFFE5E7EB);
        serviceStatus.setBackground(serviceBg);
        add(root, serviceStatus, 10);

        chartInfo = new TextView(this);
        chartInfo.setText("尚未选择谱面");
        chartInfo.setTextSize(14);
        chartInfo.setTextColor(0xFF374151);
        chartInfo.setLineSpacing(0, 1.15f);
        chartInfo.setPadding(dp(12), dp(10), dp(12), dp(10));
        chartInfo.setBackground(rounded(0xFFFFFFFF, 0xFFE5E7EB));
        add(root, chartInfo, 14);

        Button choose = button("选择谱面 JSON", true);
        choose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickChart();
            }
        });
        add(root, choose, 8);

        Button accessibility = button("开启无障碍服务", false);
        accessibility.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        });
        add(root, accessibility, 8);

        Button panel = button("显示悬浮控制面板", true);
        panel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AutoClickService service = AutoClickService.getInstance();
                if (service == null) {
                    Toast.makeText(MainActivity.this, "请先开启无障碍服务，然后再显示面板", Toast.LENGTH_LONG).show();
                } else {
                    service.showPanel();
                }
            }
        });
        add(root, panel, 8);

        Button phigros = button("打开 Phigros", false);
        phigros.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent launch = getPackageManager().getLaunchIntentForPackage(PHIGROS_PACKAGE);
                if (launch == null) {
                    Toast.makeText(MainActivity.this, "未找到 Phigros（com.PigeonGames.Phigros）", Toast.LENGTH_LONG).show();
                } else {
                    startActivity(launch);
                }
            }
        });
        add(root, phigros, 18);

        addHeading(root, "启动与点击设置");

        LinearLayout settingsRow = new LinearLayout(this);
        settingsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowParams.setMargins(0, 0, 0, dp(8));
        settingsRow.setLayoutParams(rowParams);

        LinearLayout delayColumn = new LinearLayout(this);
        delayColumn.setOrientation(LinearLayout.VERTICAL);
        delayColumn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        delayColumn.addView(fieldLabel("启动延迟 (ms)"));
        delayInput = field(InputType.TYPE_CLASS_NUMBER);
        delayColumn.addView(delayInput);
        settingsRow.addView(delayColumn);

        LinearLayout leadColumn = new LinearLayout(this);
        leadColumn.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams leadParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        leadParams.setMargins(dp(12), 0, 0, 0);
        leadColumn.setLayoutParams(leadParams);
        leadColumn.addView(fieldLabel("整体提前 (ms)"));
        leadInput = field(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
        leadColumn.addView(leadInput);
        settingsRow.addView(leadColumn);
        root.addView(settingsRow);

        autoStartBox = new CheckBox(this);
        autoStartBox.setText("自动点击游戏开始按钮（需先校准）");
        autoStartBox.setTextSize(14);
        autoStartBox.setTextColor(0xFF374151);
        add(root, autoStartBox, 4);

        holdFollowBox = new CheckBox(this);
        holdFollowBox.setText("Hold 跟随判定线（更贴近长按，但属于近似路径）");
        holdFollowBox.setTextSize(14);
        holdFollowBox.setTextColor(0xFF374151);
        add(root, holdFollowBox, 4);

        TextView hint = new TextView(this);
        hint.setText("自动启动：先在游戏中校准『开始』按钮位置，再按悬浮窗的『开始』。程序会先点一下该位置，再等待启动延迟后按谱面点击。关闭自动启动则按手动同步方式启动。");
        hint.setTextSize(12);
        hint.setTextColor(0xFF6B7280);
        hint.setLineSpacing(0, 1.15f);
        add(root, hint, 8);

        Button save = button("保存设置", true);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveSettings(true);
            }
        });
        add(root, save, 18);

        addHeading(root, "使用步骤");
        TextView steps = new TextView(this);
        steps.setText(
                "1. 开启无障碍服务（只注入手势，不读取窗口内容）。\n" +
                        "2. 选择谱面 JSON，确认下方显示音符数量。\n" +
                        "3. 打开 Phigros，进入歌曲准备开始的界面。\n" +
                        "4. 点悬浮窗『校准』，轻触游戏里的『开始』按钮位置。\n" +
                        "5. 点悬浮窗『开始』，先自动点游戏开始，再按设置延迟点击谱面。\n" +
                        "6. 点击偏早/偏晚时，调整『启动延迟』或『整体提前』。\n\n" +
                        "分辨率：打歌时会自动检测当前屏幕分辨率和方向，按宽高比例换算坐标；换手机或旋转屏幕不需要改谱面。\n\n" +
                        "注意：此程序不会自动识别歌曲，也不读取游戏画面；谱面必须与游戏中要演奏的歌曲匹配。当前支持 Phigros 官方 formatVersion 1 和 3 的 JSON，不支持 RPE 的 META/BPMList 格式。");
        steps.setTextSize(13);
        steps.setTextColor(0xFF374151);
        steps.setLineSpacing(0, 1.2f);
        add(root, steps, 8);

        TextView limit = new TextView(this);
        limit.setText("仅用于自用/练习。自动化操作可能违反游戏服务条款；请自行承担使用风险。");
        limit.setTextSize(12);
        limit.setTextColor(0xFF6B7280);
        add(root, limit, 12);

        setContentView(scroll);
    }

    private TextView fieldLabel(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(12);
        view.setTextColor(0xFF6B7280);
        view.setPadding(0, 0, 0, dp(4));
        return view;
    }

    private EditText field(int inputType) {
        EditText edit = new EditText(this);
        edit.setInputType(inputType);
        edit.setSingleLine(true);
        edit.setTextSize(16);
        edit.setTextColor(0xFF111827);
        edit.setPadding(0, dp(6), 0, dp(6));
        edit.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return edit;
    }

    private void add(LinearLayout parent, View child, int bottomMarginDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, 0, dp(bottomMarginDp));
        parent.addView(child, params);
    }

    private void addHeading(LinearLayout parent, String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(16);
        view.setTextColor(0xFF111827);
        view.setPadding(0, dp(6), 0, dp(8));
        add(parent, view, 2);
    }

    private Button button(String text, boolean primary) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(15);
        button.setMinimumHeight(0);
        button.setPadding(dp(12), dp(8), dp(12), dp(8));
        if (primary) {
            button.setBackgroundTintList(ColorStateList.valueOf(0xFF2D7FF9));
            button.setTextColor(Color.WHITE);
        }
        return button;
    }

    private GradientDrawable rounded(int fillColor, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fillColor);
        drawable.setCornerRadius(dp(10));
        drawable.setStroke(dp(1), strokeColor);
        return drawable;
    }

    private void updateResolutionInfo() {
        ScreenInfo info = ScreenInfo.current(this);
        resolutionInfo.setText("检测到屏幕：" + info.label() + "\n自动适配：" + info.mappingLabel() + "；打歌时按游戏当前宽高重新检测换算");
    }

    private void loadPrefs() {
        delayInput.setText(String.valueOf(Prefs.startDelayMs(this)));
        leadInput.setText(String.valueOf(Prefs.leadMs(this)));
        autoStartBox.setChecked(Prefs.autoStart(this));
        holdFollowBox.setChecked(Prefs.holdFollow(this));
    }

    private void saveSettings(boolean showToast) {
        int delay = parseInt(delayInput.getText().toString(), Prefs.startDelayMs(this));
        int lead = parseInt(leadInput.getText().toString(), Prefs.leadMs(this));
        delay = Math.max(0, Math.min(10000, delay));
        lead = Math.max(-500, Math.min(500, lead));
        Prefs.saveGeneral(this, delay, lead, autoStartBox.isChecked(), holdFollowBox.isChecked());
        if (showToast) {
            delayInput.setText(String.valueOf(delay));
            leadInput.setText(String.valueOf(lead));
            Toast.makeText(this, "设置已保存", Toast.LENGTH_SHORT).show();
        }
    }

    private int parseInt(String text, int fallback) {
        try {
            return Integer.parseInt(text.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private void updateServiceStatus() {
        boolean enabled = false;
        AccessibilityManager manager = (AccessibilityManager) getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (manager != null) {
            List<AccessibilityServiceInfo> list = manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
            if (list != null) {
                for (AccessibilityServiceInfo info : list) {
                    if (info.getResolveInfo() == null || info.getResolveInfo().serviceInfo == null) continue;
                    String packageName = info.getResolveInfo().serviceInfo.packageName;
                    String className = info.getResolveInfo().serviceInfo.name;
                    if (getPackageName().equals(packageName) && AutoClickService.class.getName().equals(className)) {
                        enabled = true;
                        break;
                    }
                }
            }
        }
        if (enabled) {
            serviceStatus.setText("无障碍服务：已开启");
            serviceStatus.setTextColor(0xFF16794B);
        } else {
            serviceStatus.setText("无障碍服务：未开启");
            serviceStatus.setTextColor(0xFFB42318);
        }
    }

    private void loadSavedChart() {
        if (!ChartStore.ensureLoaded(this)) return;
        Chart chart = ChartStore.get();
        if (chart == null) return;
        String name = ChartStore.fileName();
        chartInfo.setText((TextUtils.isEmpty(name) ? "chart.json" : name) + "\n" + chart.summary());
        chartInfo.setTextColor(0xFF374151);
    }

    private void pickChart() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] { "application/json", "text/plain", "application/octet-stream" });
        startActivityForResult(intent, REQUEST_OPEN_CHART);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_OPEN_CHART || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        loadChart(data.getData());
    }

    private void loadChart(Uri uri) {
        InputStream in = null;
        try {
            String name = displayName(uri);
            in = getContentResolver().openInputStream(uri);
            if (in == null) throw new IOException("无法打开文件");
            byte[] raw = readAll(in);
            String text = new String(raw, StandardCharsets.UTF_8);
            Chart chart = ChartParser.parse(text, name);
            ChartStore.set(this, chart, name, raw);
            chartInfo.setText(name + "\n" + chart.summary());
            chartInfo.setTextColor(0xFF374151);
            Toast.makeText(this, "已加载谱面", Toast.LENGTH_SHORT).show();
            AutoClickService service = AutoClickService.getInstance();
            if (service != null) service.showPanel();
        } catch (Exception e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            chartInfo.setText("加载失败：" + message);
            chartInfo.setTextColor(0xFFB42318);
            Toast.makeText(this, "加载失败：" + message, Toast.LENGTH_LONG).show();
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
            if (out.size() > 32 * 1024 * 1024) throw new IOException("谱面文件超过 32MB");
        }
        return out.toByteArray();
    }

    private String displayName(Uri uri) {
        String name = uri.getLastPathSegment();
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri, new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) {
                    String value = cursor.getString(index);
                    if (value != null && !value.trim().isEmpty()) name = value;
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        return name == null || name.trim().isEmpty() ? "chart.json" : name;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
