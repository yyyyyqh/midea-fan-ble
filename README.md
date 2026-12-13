# 美菱 MPF-DZ2624 空气循环扇 · 蓝牙逆向与控制

家里这台美菱空气循环扇原本只能用微信小程序「质信物联」控制。这个仓库记录了完整的私下控制路径：怎么从微信小程序包里把通信协议扒出来、协议本身长什么样、以及在电脑和手机上怎么自己发指令。

核心结论：风扇用的是**启英泰伦（Chipintelli）CI23LC 系列蓝牙语音芯片**，协议不是美菱私有的，芯片厂商公开了整套小程序交互协议。逐字节核对下来，我们从小程序里逆向出来的帧格式、CRC 和加密算法跟官方文档完全一致。

## 当前进度

| 功能 | 状态 | 备注 |
| --- | --- | --- |
| 开关机 | 已实机验证 | `0x01`，`01` 关 / `02` 开 |
| 风速 1~32 档 | 已实机验证 | `0x02` |
| 模式（智能/宝宝/正常/暴风） | 已实机验证 | `0x04` |
| 定时关机 1~12 小时 | 已实机验证 | `0x08`，`A1`~`AC` |
| 上下角度 | 已实机验证 | `0x06` |
| 左右摇头 | 已实机验证 | `0x03`，`12` 开 / `11` 关；设备不回读该状态位 |
| 上下摇头 | 已实机验证 | `0x03`，`22` 开 / `21` 关；设备不回读该状态位 |
| 驱蚊 / 氛围灯 | 该机型不支持 | 下发无响应 |
| 电脑程序 | 可用 | Python + tkinter + bleak |
| 手机 APP | 可用，已装机实测 | Java + XML + Material 3，APK 见 `mobile/prebuilt/` |

## 仓库结构

```text
.
├── README.md                 本文件：项目总览、进度、快速开始
├── docs/
│   ├── 01-protocol.md        协议逐字节解析：帧格式、CRC16、异或加密、功能 ID 全表
│   ├── 02-wxapkg-decrypt.md  小程序包解密过程：V1MMWX 算法、解包工具、代码定位思路
│   └── 03-windows-ble.md     Windows 端 BLE 踩坑：GATT 缓存、配对、特征属性
├── desktop/                  电脑端程序
│   ├── fan_app.py            tkinter 界面 + bleak 通信
│   ├── crc_table.txt         协议用的 256 项 CRC16 查表
│   └── 启动风扇控制.cmd       双击启动，不留黑窗口
├── mobile/                   手机 APP（Android，Material 3）
│   ├── README.md             方案说明、协议移植点
│   ├── android/              可直接构建的 Gradle 工程（纯 Java + XML，无需 Android Studio）
│   └── prebuilt/app-debug.apk 已构建好的安装包，可直接 adb install
├── scripts/
│   └── build_apk.ps1         一键设置 JAVA_HOME/ANDROID_HOME 并打包 APK
└── tools/                    逆向与调试脚本
    ├── decrypt_pc_wxapkg.py  PC 微信 wxapkg 解密
    ├── unwxapkg.py           wxapkg 解包
    ├── winrt_cached.py       刷 Windows GATT 缓存
    ├── fan_query.py          发一帧全属性查询，打印回包
    ├── fan_ctl.py            发一条控制指令并回读
    ├── fan_probe2.py         单条指令逐帧观测（调试摇头用）
    ├── fan_test.py           批量回归测试
    └── fan_dump.py           全状态字节对比
```

## 快速开始

电脑端只需要 `bleak`：

```powershell
python -m pip install bleak
```

然后双击 `desktop/启动风扇控制.cmd`，或者：

```powershell
python desktop/fan_app.py
```

程序会自动连接固定 MAC 地址的设备，状态每 3 秒回读一次，界面上显示的都是设备自己回报的值。

## 手机 APP

现成安装包：`mobile/prebuilt/app-debug.apk`（包名 `com.yingqihao.fanble`），或自己重新构建：

```powershell
.\scripts\build_apk.ps1
adb install -r mobile\prebuilt\app-debug.apk
```

界面是 Material 3 暗色：顶部连接状态，电源大按钮，风速滑条 ± 按钮（1~32），模式 chip（智能/宝宝/正常/暴风），定时下拉 + 设定，底部左右/上下摇头开关。构建细节和踩过的坑见 `mobile/android/README.md`。

## 摇头

界面底部的「摇头」卡片有两行，左右、上下各一组「关 / 开」按钮：

| 动作 | 开 | 关 |
| --- | --- | --- |
| 左右摇头 | `03/12` | `03/11` |
| 上下摇头 | `03/22` | `03/21` |

两组都已在实机验证，开、关都能让电机动作和停止。

唯一要注意的是：设备**不回读**这个状态。下发后状态帧里的「风向」字节会短暂变成设定值，0.5 秒后回推 `01`，主动查询也永远是 `01`。所以界面上摇头的开关状态是本地记忆，不代表设备回报；关掉程序再打开会显示为「关」，此时若风扇仍在摆，点一次「关」即可同步。

只想在命令行里试一条指令：

```powershell
python tools/fan_query.py        # 查询全属性，打印解密后的回包
python tools/fan_ctl.py 01 02    # 功能 ID 0x01，数据 0x02，即开机
```

## 设备信息

| 项目 | 值 |
| --- | --- |
| 广播名 | `CI_BLE_D90A` |
| MAC | `0A:63:99:93:E9:D9` |
| 服务 | `0000ae3a-0000-1000-8000-00805f9b34fb` |
| 写特征 | `0000ae3b`（WRITE） |
| 通知特征 | `0000ae3c`（NOTIFY，状态回报） |
| 通知特征 | `0000ae3d`（NOTIFY，事件回报） |
| 芯片 | 启英泰伦 CI23LC |
| 设备名（协议内） | 语音智能设备 |

## 参考

启英泰伦公开的小程序交互协议文档，是本项目最关键的参考，比纯逆向可靠得多：

<https://document.chipintelli.com/软件.../CI23LC系列小程序交互协议与功能说明/>

同一套帧格式覆盖空调、灯控、茶吧机、风扇、取暖桌、取暖器、水暖毯、窗帘、加湿器、足浴盆，区别只是设备类型字节和功能 ID。以后家里别的启英泰伦设备可以直接复用这套代码。

## 免责

仅用于自己家里的设备。协议和固件归厂商所有，不要用于批量改造或商业用途。