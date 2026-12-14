# 手机端（Android）构建与安装

纯 Java + XML + Material Components（Material 3 主题），不依赖 Android Studio，也不需要 Kotlin/Compose。

## 环境要求

- JDK 17（`JAVA_HOME` 指向它）
- Android SDK：`platforms/android-34`、`build-tools/34.0.0`、`platform-tools`
- Gradle 8.7（本仓库用本地解压的 gradle，不用 wrapper）
- AGP 8.5.2，`compileSdk 34 / minSdk 26 / targetSdk 34`

腾讯镜像很快（8~60MB/s），`dl.google.com` 只有 75~100KB/s，国内务必走镜像：

- `https://mirrors.cloud.tencent.com/AndroidSDK/build-tools_r34-windows.zip`
- `https://mirrors.cloud.tencent.com/AndroidSDK/platform-34-ext7_r03.zip`（注意是 ext7，`platform-34_r03.zip` 在镜像上是 404）
- `https://mirrors.cloud.tencent.com/AndroidSDK/platform-tools-latest-windows.zip`
- `https://mirrors.cloud.tencent.com/gradle/gradle-8.7-bin.zip`

依赖解析走阿里云：`https://maven.aliyun.com/repository/{google,public,gradle-plugin}`。

## 构建

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.16.8-hotspot"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\scripts\build_apk.ps1
```

产物：`mobile\android\app\build\outputs\apk\debug\app-debug.apk`（约 5.3MB）。

## 安装到手机

无线调试（手机和电脑同一 WiFi）：

```powershell
adb pair 192.168.0.14:43423 <配对码>
adb connect 192.168.0.14:46888
adb -s <序列号> install -r app-debug.apk
adb -s <序列号> shell am start -n com.yingqihao.fanble/.MainActivity
```

装好后首次启动需要在系统弹窗里允许「附近的设备」（Android 12+ 的 `BLUETOOTH_SCAN/CONNECT`），否则扫描不到 `CI_BLE_D90A`。

## 代码结构

- `Proto.java`：CRC16 查表、自反异或加解密、组帧、状态帧解析（与 `desktop/fan_app.py` 逐字节一致）
- `BleFan.java`：扫描 → 连接 → 发现服务 → 串行写两个 CCCD → 查询；回调统一 `ui.post` 回主线程
- `MainActivity.java`：Material 3 界面（电源、风速滑条、模式 chip、定时、左右/上下摇头开关）

## 踩过的坑（改代码前必读）

1. **CRC 只算前 `10 + len` 字节**，Java 里必须 `crc16(Arrays.copyOf(f, 10 + n))`，把两个 CRC 占位字节也算进去会导致设备静默丢弃所有指令。
2. **BLE 回调在 Binder 线程**，直接碰 UI 会 `CalledFromWrongThreadException`，全部 `ui.post(...)`。
3. **两个 CCCD 必须串行写**，并发写第二个必失败；在 `onDescriptorWrite` 里写下一个。
4. **API 33+ 只认 `onCharacteristicChanged(gatt, ch, value)`**，旧签名收不到通知。
5. 设备写特征 `0xAE3B` 只支持 `WRITE_TYPE_DEFAULT`（带响应）。
6. **滑块值要以设备回报为准**：± 按钮不能读 `slider.getValue()`，否则一旦两者不同步（比如拖拽手势被 NestedScrollView 抢走、`onStopTrackingTouch` 没回调，`dragging` 卡死），点减号会从 1 直接减到 1。现在用 `curSpeed` 保存设备回报值，另加「拖拽超过 1.2 秒自动解除 dragging」兜底。
7. 滑块要加 `android:stepSize="1"`，否则能拖出小数，显示取整后和实际下发值对不上。
## 界面结构

`activity_main.xml` 是「内容区 + 底部导航」两段式：内容区是个 `FrameLayout`，里面 `pageHome` 和 `pageLog`（日志页）叠放，靠 `BottomNavigationView` 切 `visibility`，不用 Fragment，也不重建界面。

主页是「一页纸」布局，借鉴官方小程序：整屏不滚动，自上而下 = 状态行（状态文字 + 连接按钮）→ 大圆盘电源（蓝色圆 + 两圈脉冲扩散动效，`ObjectAnimator` + `ring_pulse`）→ 风速（滑块两侧 －/＋）→ 模式（五个图标：正常风/智能风/宝宝风/暴风风/负离子，选中图标与文字变蓝）→ 摇头角度（左右、上下各一行 chip）→ 定时（－/小时/＋ 步进）。圆盘区域用 `layout_weight=1` 吃掉剩余高度，保证任意机型都撑满一屏。

负离子是独立开关（`0x07`，`02`开 `01`关），实测必须机身已开机才生效：关机状态下发开，设备先回 `02` 再自动回落 `01`。所以 UI 状态一律以状态帧第 6 字节为准，关机时图标会自己变灰。

摇头区是两行「按钮条」：每行前面一个「左右」「上下」小标签，行内 = 关 + 30°/60°/90°/120°（上下多 180°）。去掉 45°（本机不支持），也去掉了原来的左右/上下开关，点角度就等同「开摇头+设角度」，350ms 后补发一次角度值（设备重启摇头会打回 30°）。为了让 180° 也一行放得下，chip 文字 12sp、内边距 6dp、最小高度 30dp、关掉最小触控尺寸。

电源圆盘照官方小程序做成「光环」结构：`sweep` 渐变实心圆打底（蓝→青）、内缩 13dp 盖一层径向渐变的浅色玻璃面，中间再放 48dp 蓝色小圆核 + 电源图标，外圈两圈 `ring_pulse` 呼吸扩散，状态文字放在圆盘下方。按压态是 `selector` 切换（变暗 + 顶部内阴影），配合整体缩到 0.955、阴影 10dp→4dp，松手 Overshoot 弹回。
光环上叠了两条绸带式流光（`RibbonRingView`）：一条顺时针、一条逆时针，各自沿环正弦内外轻摆（2\.4dp / 1\.5dp，波数 3 和 2），两端都渐隐、不留游动的端点。只在开机时出现；转速跟风速走（`12 + 档位 × 3.2` °/s），按住圆盘时再加速 1.8 倍并提亮。

模式图标有动效：选中瞬间图标弹一下（1.0→1.35→1.0，Overshoot 回弹），随后进入 1.0↔1.12 的缓慢呼吸；切到别的模式时旧图标立刻归位。负离子同理，开的时候弹+呼吸，关掉就停。
：全部 / 发送 / 接收 / 信息。数据来自 `BleFan.Listener.onFrame(tx, data)`（收发帧，`Proto.crypt` 解出来的明文十六进制 + 功能名）和 `onLog`（连接、扫描等信息）。缓冲区最多 500 条，存在静态 List 里，切页不丢；支持一键复制和清空。

顺手修掉的老问题：状态帧同步模式 chip 时，`ChipGroup` 的选中回调会在 `applying` 复位之后才触发，导致每次刷新都回发一条 `0x04`。现在额外加 600ms 的 `modeSyncAt` 静默窗口。

