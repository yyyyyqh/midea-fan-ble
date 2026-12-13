# 手机 APP（预留）

这个目录留给手机端实现。电脑端已经跑通，协议层可以原样搬过去，不需要重新逆向。

## 建议的技术选型

| 方案 | 优点 | 缺点 |
| --- | --- | --- |
| **Android 原生（Kotlin + BluetoothGatt）** | 最稳，BLE 权限和重连可控，无额外运行时 | 需要 Android Studio 或命令行 SDK |
| Flutter + flutter_blue_plus | 一套代码跨平台 | 打包体积大，BLE 回调要处理平台差异 |
| Web Bluetooth（手机 Chrome） | 零安装，改一行 Frida 就能调 | 国内多数安卓浏览器不支持，微信内置更不支持 |

真要出 APK，建议直接上原生，把这台设备的协议做成一个精简的遥控面板，不做通用化。

## 协议移植点

电脑端代码在 `desktop/fan_app.py`，需要搬的只有四块，全都不依赖平台：

1. `crc16(data, table)` —— 纯计算，连表一起拷 `crc_table.txt`；
2. `crypt(b)` —— 纯计算，自反异或；
3. `frame(func_type, func_id, payload)` —— 纯拼装；
4. 状态解析 —— 取 `A5 5A 03` 之后的下标 0~14。

平台相关的只有三条：

| 电脑（bleak） | 安卓（BluetoothGatt） |
| --- | --- |
| `BleakClient(addr)` | `device.connectGatt(context, false, callback)` |
| `start_notify(AE3C, cb)` | `gatt.setCharacteristicNotification` + 写 CCCD `0x2902` 为 `01 00` |
| `write_gatt_char(AE3B, data, response=True)` | `characteristic.setValue(...)` + `writeCharacteristic` |

安卓侧几个必须注意的点：

- 写特征 `ae3b` 的属性是 WRITE（带响应），必须用 `WRITE_TYPE_DEFAULT`，用 `WRITE_TYPE_NO_RESPONSE` 设备不认；
- 拿到 `STATE_CONNECTED` 之后还要等 `onServicesDiscovered` 才能发指令，直接发会失败；
- 开通知前先写 CCCD `00002902-0000-1000-8000-00805f9b34fb` 为 `01 00`；
- Android 12 以上要申请 `BLUETOOTH_SCAN` / `BLUETOOTH_CONNECT` 运行时权限，低于 12 需要定位权限才扫得到 BLE；
- 服务发现偶尔返回空列表，重试一次 `discoverServices()` 通常就好了，和 Windows 那边的缓存问题不是一回事。

## 目录约定

```text
mobile/
└── android/
    ├── app/src/main/java/.../BleFanClient.kt   协议封装（对应 desktop 的 FanLink）
    ├── app/src/main/java/.../MainActivity.kt   界面
    └── app/src/main/res/                       图标、布局
```

暂时空着，等确定要做再补。

## 待研究

摇头功能（功能 ID `0x03`）目前下发后会被设备在 0.5 秒内回退到关闭状态，但文档里明确支持 `0x11`/`0x12` 左右、`0x21`/`0x22` 上下、`0x31`/`0x32` 左右上下。可能的方向：

- 需要先开机或在特定模式下才允许摇头；
- 需要先设角度（`0x05`/`0x06`）再开摇头；
- 功能设置帧里 `0x1D`、`0x5D` 两个角度位图的实际含义还没完全对上。

查这一项用 `tools/fan_probe2.py`，它每条指令单独建连接、把 4.5 秒内所有状态帧都打出来，能看清「写入瞬间」和「稳定后」的差异。