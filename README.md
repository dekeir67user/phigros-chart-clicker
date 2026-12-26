# Phigros 谱面点击器（源码）

Android 无障碍自动点击工具：读取 Phigros 官方 JSON 谱面，按时间点向屏幕注入 Tap / Drag / Flick / Hold 手势。

这次交付按你的选择只提供**源码和构建说明**，不包含已构建的 APK。

> 你提供的 `EZ.json` 实际是 **Phigros 官方谱面格式**（根字段为 `formatVersion`、`offset`、`judgeLineList`），不是 Re:PhiEdit 的 `META` / `BPMList` 格式。本项目按你的实际文件实现，支持官方 `formatVersion` 1 和 3，不支持 RPE 原生格式。

## 已在本机验证的部分

本机已用 JDK 对核心解析/手势规划代码运行 `EZ.json`：

```text
formatVersion=3 offset=0.0 lines=1
413 音符 · Tap 136 · Drag 203 · Hold 36 · Flick 38 · 150.0 秒
batches=342 maxStrokes=6 maxDurationMs=16000 totalMs=150000
maxPathPoints=14377 totalPathPoints=38357
OK
```

- 谱面解析、事件插值、坐标计算、Hold 路径、手势分批均通过核心测试。
- 分辨率适配：核心测试会在 1920×1080、2400×1080、2560×1440、1280×720 四种尺寸下重新生成手势计划，并检查首音符归一化坐标一致、批次数一致。
- 资源已用 `aapt2 compile` 验证可编译。
- **Android 层（Activity / AccessibilityService）没有在本机下载 SDK 编译**：你选择了只交付源码，且 Android SDK 依赖的下载授权被拒绝。需要在电脑上或 GitHub Actions 里首次编译。构建脚本已写好。

## 支持与不支持

支持：

- Phigros 官方谱面 JSON，`formatVersion` 1 或 3
- 多条判定线、每条线独立 BPM
- Tap（type 1）、Drag（type 2）、Hold（type 3）、Flick（type 4）
- 判定线移动事件、旋转事件
- 谱面 `offset`
- 自动检测当前屏幕真实分辨率与方向，并按检出的宽高比例换算所有点击坐标

不支持：

- Re:PhiEdit 原生 `META` / `BPMList` / `eventLayers` 格式（会明确报错）
- 自动识别歌曲、监听音频或读取游戏画面
- 官方 Phigros 不会从 JSON 加载自定义谱面；本工具只能对“正在游戏里演奏的、与谱面匹配的歌曲”点击

## 分辨率自动识别

- 每次显示悬浮窗和每次点击“开始”前，程序都会通过 `WindowManager` 读取当前屏幕的真实像素尺寸和方向。
- 主界面会显示检测结果和 `1 X` 对应像素值；悬浮窗会显示当前屏幕的宽高、比例和横竖屏。
- 不写死 1920×1080：
  - 判定线 x/y 按 `x × 检测到的宽`、`y × 检测到的高` 换算；
  - 音符 `positionX` 按 `1 X = 0.05625 × 检测到的宽` 换算；
  - 旋转后的偏移在屏幕像素空间计算，自动使用当前宽高比；
  - 校准保存的开始按钮坐标是 0..1 归一化值，打歌时按新分辨率重新映射。
- 游戏旋转屏幕后悬浮窗会更新显示；每次开始打歌都会重新检测。
- 当前检测的是整块屏幕。如果游戏有黑边或只渲染屏幕的一部分，暂不会自动裁出内容区域。

## 文件结构

```text
phigros-chart-clicker/
├── AndroidManifest.xml
├── build.sh                     # 本地 PC 构建脚本
├── test.sh                      # 核心逻辑测试
├── README.md
├── src/com/rpeautoclicker/
│   ├── Json.java                # 零依赖 JSON 解析器
│   ├── Chart.java               # 谱面模型
│   ├── ChartParser.java         # Phigros 官方格式解析
│   ├── PlaybackPlan.java        # 坐标、时间、Hold 路径、手势分批
│   ├── ScreenInfo.java          # 自动检测屏幕分辨率/比例
│   ├── Prefs.java               # 设置存储
│   ├── ChartStore.java          # 谱面内部缓存
│   ├── MainActivity.java        # 设置界面
│   └── AutoClickService.java    # 无障碍服务 + 悬浮窗 + 手势发送
├── res/
│   ├── drawable/ic_launcher.png
│   ├── values/strings.xml
│   ├── values/styles.xml
│   └── xml/accessibility_service_config.xml
├── tools/
│   ├── CoreTest.java
│   └── make_icon.py
└── .github/workflows/build.yml
```

## 构建

### 方式一：GitHub Actions（推荐，不用在手机上装 SDK）

1. 把本目录推到 GitHub 仓库（默认分支 `main`）。
2. 打开 Actions → **Build APK** → **Run workflow**。
3. 构建完成后下载 artifact `PhigrosChartClicker`，解压得到 `PhigrosChartClicker.apk`。

工作流会用：
- JDK 17
- Android SDK `platforms;android-34`
- `build-tools;34.0.0`
- `build.sh` 生成 APK，并自动生成一个仅用于调试签名的 keystore

### 方式二：电脑本地构建

需要：

- JDK 17 或更新
- Android SDK Platform 34 与 Build-Tools 34.0.0
- `zip` 命令

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"

sdkmanager "platforms;android-34" "build-tools;34.0.0"
bash build.sh
```

产物：

```text
dist/PhigrosChartClicker.apk
```

`build.sh` 会：
1. `aapt2 compile` / `link` 编译资源；
2. `javac --release 8` 编译 Java；
3. `d8` 生成 `classes.dex`；
4. `zip` 加入 APK；
5. `zipalign`；
6. `apksigner` 使用 `keystore/debug.jks` 签名。

首次运行会生成该 keystore，默认：
- alias：`debug`
- store / key 密码：`android`

不要把这个 keystore 用于正式发布。

### 方式三：在手机上直接跑核心测试（不需要 Android SDK）

```bash
./test.sh /sdcard/Download/DSH-Go/EZ.json
```

只需要 JDK。它只编译不依赖 Android 的核心类。

> 不要在没装好 Android SDK（含 aarch64 可用的 `aapt2`/`d8`）的手机上直接执行 `build.sh`；当前脚本按电脑/CI 的 x86_64 SDK 工具链编写。

## 使用步骤

1. 安装 APK 后打开 App。
2. 开启无障碍服务：设置 → 无障碍 → 谱面点击器。
   - 服务只声明 `canPerformGestures`，不读取窗口内容；应用没有网络权限。
3. 点“选择谱面 JSON”，选 `EZ.json`。界面会显示音符统计。
   页面顶部会显示当前检测到的屏幕分辨率和 `1 X` 像素值；打歌时会按游戏当前宽高自动换算，不需要手动填写分辨率。
4. 打开 Phigros，进入歌曲准备开始的界面（能看到游戏自己的“开始”按钮）。
5. 点悬浮窗上的“校准”，然后轻触游戏“开始”按钮的位置。这一步只记录坐标，不会真正点游戏。
6. 调整设置：
   - **启动延迟 (ms)**：从程序点击游戏“开始”按钮，到谱面时间 0 之间的时间（默认 500）。
   - **整体提前 (ms)**：整体提前发送手势，正数表示更早，负数为更晚（默认 0）。
   - **自动点击游戏开始按钮**：关闭后改用人工同步（不推荐，精度差）。
   - **Hold 跟随判定线**：开启时尝试跟随移动的判定线；关闭时长按固定在头部位置。
7. 点悬浮窗“开始”。程序会：
   - 隐藏面板；
   - 120ms 后点击校准的游戏开始按钮；
   - 等待“启动延迟”；
   - 按 `谱面 offset + 音符时间 × 1.875 / bpm` 发送手势。
8. 结束后自动回到主面板。播放中会显示小“停止”按钮。

### 同步建议

- 先校准游戏开始按钮，使用自动启动。
- 若所有音符整体偏早/偏晚，先调“启动延迟”；若只是手势到达偏早/偏晚，再微调“整体提前”。
- 从横屏游戏界面校准，并保持横屏游玩。
- 自动启动时，程序发送的开始按钮点击和后续手势延迟会在相对时间上抵消一部分，但启动延迟仍建议按实际游戏加载时间校准。

## 实现说明

### 时间与坐标

以下 W/H 都是运行时检测到的屏幕宽高，不是固定 1920×1080。

时间：

```text
秒 = offset + time × 1.875 / bpm
```

坐标：

- `formatVersion` 3：`judgeLineMoveEvents` 的 `start`/`end` 为 x，`start2`/`end2` 为 y，范围 0..1（屏幕左下角为原点，y 向上）。
- `formatVersion` 1：事件值是 `x×1000 + y`，x 除以 880、y 除以 520 归一化。
- 旋转事件单位为度；正方向按顺时针处理。
- Note 的 `positionX` 单位：`1 X = 0.05625 × 屏幕宽度`。
- 判定线命中点为：

```text
屏幕坐标 = 判定线中心 + rotate(角度) × (positionX × 0.05625 × W, 0)
```

### 手势

- Tap / Drag：单点短按 30ms。
- Flick：从命中点向上（或向下，靠近边缘时）划一段约 8% 屏幕高度，持续 60ms。
- Hold：单指 `StrokeDescription`，持续整个 `holdTime`。
- 同一时间段内重叠的音符合并进一个 `GestureDescription`，最多 10 个触点；超过 Android 上限会直接报错而不是乱点。
- 单个手势超过 60 秒会报错。
- 使用了无障碍 overlay，不需要额外申请悬浮窗权限。

### Hold 跟随的近似

Android 的无障碍手势在一个 stroke 内是按**路径长度匀速**推进的，而谱面判定线的速度经常变化。`hold_follow` 开启时，程序会按约 10ms 采样判定线上的目标位置，并把路径重新参数化：在移动较慢的片段插入很小的等长回环，使总路径长度与时间对应。这样触点能大致留在判定线附近，但不是逐帧精确的物理输入。

长 Hold 或贴边 Hold（例如 `EZ.json` 里 16 秒的 Hold）可能明显抖动或短暂越出屏幕边缘；这是该方案的固有限制，不是官方游戏输入。

### 已测的 EZ.json

- `EZ.json` 是 `formatVersion=3`、BPM 210、一条判定线。
- 413 个音符，约 150 秒。
- 规划结果：342 个手势，单手势最多 6 个触点，最长手势 16 秒。
- 分辨率测试：1920×1080、2400×1080、2560×1440、1280×720 全部通过；首音符归一化坐标、批次数一致。

## 已知限制 / 风险

1. 本 App 不识别歌曲，也不读取 Phigros 画面；开始同步依赖校准坐标和启动延迟。如果游戏版本、按钮位置、加载时间变化，需要重新校准。
2. 对移动判定线 Hold 的跟随是近似方案，未在真机和 Phigros 中实测。
3. 停止播放时，如果当前正好有长按手势在执行，已发出的长按可能持续到该手势结束才松开（Android 无障碍手势无法原地取消）。
4. 谱面与游戏内歌曲不对应、或游戏内有额外偏移设置时，点击会失准。
5. 分辨率检测的是整块屏幕；如果游戏有黑边、分屏或只渲染屏幕一部分，当前不会自动识别内容区域。
6. 未实现 RPE 原生格式转换。
7. 仅用于自用/练习；自动化操作可能违反游戏服务条款。

## 许可

本项目为自用工具源码，未附带第三方代码。请自行评估使用风险。
