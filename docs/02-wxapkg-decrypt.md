# 小程序包解密过程

这一篇记录协议是从哪里来的、包是怎么解开的。虽然最终协议是拿官方文档核对的，但逆向过程决定了我们能不能确认哪些字段是自定义的。

## 一、小程序基本信息

| 项目 | 值 |
| --- | --- |
| appid | `wx4982a7d286de8662` |
| 版本目录 | `37` |
| 主包大小 | 1594050 字节 |
| 本地路径 | `%APPDATA%\Tencent\xwechat\radium\users\<uid>\applet\packages\wx4982a7d286de8662\37\__APP__.wxapkg` |

PC 微信下载的小程序包是 `__APP__.wxapkg`，分包是 `packages_xxx.wxapkg`，两者用同一套加密。

## 二、V1MMWX 加密

PC 微信的 wxapkg 不是明文，文件开头是 `V1MMWX` 六个字节。解密规则：

1. 跳过前 6 字节，接下来 **1024 字节**用 AES-128-CBC 解密；
2. AES 密钥是 `PBKDF2-SHA1(password=appid, salt=b"saltiest", iterations=1000, dklen=32)` 取前 16 字节；
3. IV 是硬编码的字符串 `b"the iv: 16 bytes"`（正好 16 字节）；
4. 从第 1024 字节开始，按 `appid[-2]` 这个字节做异或。

appid 是 `wx4982a7d286de8662`，倒数第二个字符是 `6`，所以后半段异或 `ord('6') = 0x36`。

```python
import hashlib
from Crypto.Cipher import AES

key = hashlib.pbkdf2_hmac("sha1", appid.encode(), b"saltiest", 1000, 32)[:16]
head = AES.new(key, AES.MODE_CBC, b"the iv: 16 bytes").decrypt(raw[6:6 + 1024])
tail = bytes(b ^ ord(appid[-2]) for b in raw[6 + 1024:])
open("out.wxapkg", "wb").write(head + tail)
```

完整脚本见 `tools/decrypt_pc_wxapkg.py`。

## 三、解包

解密后的 wxapkg 才能按标准结构拆。注意这份文件不是网上常见格式：头部 14 字节是 `magic(0xBE) + info1 + idx_len(4) + body_len(4) + mark(0xED)`，索引区第一个 4 字节是**文件数**，不是常见实现里的偏移。所以现成的开源解包器会报错，得自己适配，见 `tools/unwxapkg.py`。

拆出来 74 个文件，其中关键的是 `app-service.js`——所有逻辑打在一起，需要按模块切分。

## 四、代码定位

切分后有三个文件最有价值：

| 文件 | 内容 |
| --- | --- |
| `app.js` | `ble_send_data`，负责组帧和 BLE 收发 |
| `utils/util.js` | `qytl_bledata_encryption_decryption`（异或加密）和 CRC16 查表 |
| `pages/device/device.js` | 广播包解析、设备类型判断、连接流程 |

从 `app.js` 里能直接读出组帧顺序：

```text
[0xA5, 0x5A, version, company, n, i, (a << 4) + o, c, len_hi, len_lo, ...payload, crc_hi, crc_lo]
```

`(a << 4) + o` 就是「功能类型左移 4 位或上数据类型」，和官方文档里的描述一字不差。CRC 表也是从这里原样抠出来的 256 项。

`util.js` 里那个自反异或函数原文：

```js
// 末字节作为种子，偶数位异或 (172^s)>>1，奇数位异或 (172^s)>>2
```

`pages/device/device.js` 里能看到广播包解析规则：byte0 蓝牙版本、byte1 配置类型、byte2~3 设备类型码、byte4~9 是倒序的 SN。风扇对应的类型码是 `0x61`、`0x67`、`0x69`、`0x6A`、`0x6B`（不同风扇面板），和我们设备的广播完全对上。

## 五、为什么最终没靠这条线做完

风扇具体命令的 payload 不在主包里，而在分包 `/control/Fan/electricFan/`。要让微信把分包下下来，必须在真机上进到设备控制页。

问题是 PC 微信小程序**不支持 BLE**，`wx.openBluetoothAdapter` 直接返回 10001，点「添加设备」只会弹「请开启蓝牙」，设备列表永远是空的，也就永远导航不到控制页，分包拿不到。

后来搜索时发现启英泰伦把整套协议公开在文档中心，直接对上了：

<https://document.chipintelli.com/软件.../CI23LC系列小程序交互协议与功能说明/>

于是省掉了继续啃分包的工作，用官方文档 + 实机验证把功能 ID 全表补齐。

## 六、走过的弯路

| 方向 | 结果 |
| --- | --- |
| `wxd45c635d754dbf59` | 腾讯文档，无关 |
| `wx41f6784ad4052201` | 登录/验证码类插件，无关 |
| `wxa16657d57059e0f0` | 同上，无关 |
| 发 `A5 5B 02`（小程序获取词条信息） | 格式正确但设备无回包，说明这台固件没配词条表 |
| PC 微信小程序导航到控制页 | 不支持 BLE，走不通 |

有了官方文档之后回头看，这些弯路其实都能避免：只要先确认芯片型号（`CI_BLE_` 前缀 + `qytl` 函数名就是启英泰伦），直接查厂商文档比逆向快一个数量级。