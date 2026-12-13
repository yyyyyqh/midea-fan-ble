# Windows 端 BLE 接入

这一篇记录 Windows 上连这类设备会遇到的坑。用其他平台的话可以跳过。

## 一、GATT 结构

设备只有一个主服务，三个特征：

| UUID | Handle | 属性 | 用途 |
| --- | --- | --- | --- |
| `0000ae3a-0000-1000-8000-00805f9b34fb` | 1 | PRIMARY Service | - |
| `0000ae3b-...` | 2 | **write** | 下发指令 |
| `0000ae3c-...` | 4 | **notify** | 状态回报 |
| `0000ae3d-...` | 7 | **notify** | 事件回报 |

三个特征**都没有 READ 属性**。这就是为什么 nRF Connect、BLE Explorer 里全部显示 `Value: Unreachable`——不是连接有问题，是设计上就读不到。

## 二、坑一：未配对也能用

`pair_async()` 返回 19（Failed），`unpair_async()` 返回 0（成功）。nRF Connect 里显示 `CONNECTED / NOT BONDED`。

但未配对状态下照样能连接、能订阅通知、能写指令。所以不用为了「必须配对成功」去折腾系统蓝牙设置，那是死路。

## 三、坑二：GATT 缓存为空导致枚举失败

直接用 bleak 连接，`client.services` 是空的，`start_notify` 报 `BleakCharacteristicNotFoundError`。写指令也会报特征找不到。

原因是 Windows 的 GATT 缓存里没有这台设备的服务表（常见于设备第一次被这台电脑看到、或者之前从来没人读过它的服务）。

解法：先用 WinRT 以 CACHED 模式主动拉一遍服务表，把缓存写进去，之后 bleak 就正常了。

```python
from winrt.windows.devices.bluetooth import BluetoothLEDevice, BluetoothCacheMode

dev = await BluetoothLEDevice.from_bluetooth_address_async(0x0A639993E9D9)
services = await dev.get_gatt_services_async(BluetoothCacheMode.CACHED)
for s in services:
    await s.get_characteristics_async(BluetoothCacheMode.CACHED)
```

实测返回 status 0、1 个服务、3 个特征（handle 2/4/7）。执行完后同一个进程里再上 bleak，`notify ok`、`write ok`。见 `tools/winrt_cached.py`。

两个小注意点：

- `BluetoothCacheMode` 在 `winrt.windows.devices.bluetooth` 里，不在 `genericattributeprofile` 里；
- 缓存刷一次之后是持久的，后续单独跑 bleak 也能直接枚举出来，所以桌面程序里把这段放在 try 里，装不上 winrt 就跳过。

## 四、坑三：保持连接

只想读一次的话直接连就行。要长时间挂着（比如 UI 里每 3 秒轮询），建议用 `GattSession.maintain_connection = True`，否则空闲一段时间后系统会自动断开，再发指令就 timeout。

改用 bleak 常驻连接也够，重连逻辑放在异常分支里就行。

## 五、坑四：Python 环境

豆包沙箱自带的 Python 能 `import tkinter`，但缺 Tcl 运行时，一开窗口就报：

```
_tkinter.TclError: Can't find a usable init.tcl in the following directories: ...
```

这种 Python 只能跑命令行脚本，做 GUI 必须换装完整版 Python。本机用的是 `C:\Users\YING2\AppData\Local\Programs\Python\Python311\python.exe`，自带 Tk 8.6，装个 `bleak` 就能跑。

## 六、验证顺序

排查这类设备时照这个顺序走，能少绕很多路：

1. `bluetoothctl` 式扫描或者 bleak `BleakScanner`，确认能看到广播名和 MAC；
2. 用系统蓝牙面板或 nRF Connect 连一次，确认服务/特征/属性，特别是**有没有 READ**；
3. 跑 `tools/winrt_cached.py` 刷缓存；
4. 跑 `tools/fan_query.py`，看能不能收到回包；
5. 有回包再跑 `tools/fan_probe2.py` 逐条试控制指令。

前两步没确认就去调代码，很容易把「特征本来就没有 READ」误判成「连不上」。