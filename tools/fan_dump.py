import asyncio, sys
from bleak import BleakClient

ADDR = "0A:63:99:93:E9:D9"
AE3B = "0000ae3b-0000-1000-8000-00805f9b34fb"
AE3C = "0000ae3c-0000-1000-8000-00805f9b34fb"
AE3D = "0000ae3d-0000-1000-8000-00805f9b34fb"
CRC = eval(open(r"C:\Users\YING2\Doubao\chats\2026-12-13\new-chat\crc_table.txt").read())
STATE = []

def crc16(data):
    n = 0
    for b in data:
        n = ((n << 8) ^ CRC[(n >> 8 ^ b) & 0xFF]) & 0xFFFF
    return n

def crypt(data):
    a = bytearray(data)
    seed = a[-1]
    for i in range(len(a) - 1):
        a[i] ^= (172 ^ seed) >> 1 if i % 2 == 0 else (172 ^ seed) >> 2
    return bytes(a)

def frame(func_type, data_type, func_id, payload=b""):
    f = [0xA5, 0x5A, 0x01, 0x01, 0x06, 0x01, ((func_type << 4) | data_type) & 0xFF, func_id,
         (len(payload) >> 8) & 0xFF, len(payload) & 0xFF] + list(payload)
    crc = crc16(f)
    return crypt(f + [crc >> 8, crc & 0xFF])

def on_notify(s, d):
    dec = crypt(bytes(d))
    if dec[0] == 0xA5 and dec[1] == 0x5A and dec[2] == 0x03:
        STATE.clear()
        STATE.extend(dec[3:-2])

async def main():
    c = BleakClient(ADDR, timeout=25)
    await c.connect()
    await c.start_notify(AE3C, on_notify)
    await c.start_notify(AE3D, on_notify)

    async def query(tag):
        STATE.clear()
        await c.write_gatt_char(AE3B, frame(0x3, 0x1, 0x00, b"\x00"), response=True)
        await asyncio.sleep(1.5)
        print("%-14s %s" % (tag, " ".join("%02x" % b for b in STATE)), flush=True)

    async def setf(func_id, payload, tag):
        await c.write_gatt_char(AE3B, frame(0x1, 0x1, func_id, bytes(payload)), response=True)
        await asyncio.sleep(1.8)
        await query(tag)

    await setf(0x01, [0x02], "开机")
    await setf(0x03, [0x12], "风向=12左右开")
    await setf(0x03, [0x02], "风向=02开")
    await setf(0x03, [0x22], "风向=22上下开")
    await setf(0x05, [0x5A], "左角=90")
    await setf(0x06, [0x78], "上角=120")
    await setf(0x01, [0x01], "关机")
    await c.disconnect()

asyncio.run(main())