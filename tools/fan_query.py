import asyncio, sys
from bleak import BleakClient

ADDR = "0A:63:99:93:E9:D9"
AE3B = "0000ae3b-0000-1000-8000-00805f9b34fb"
AE3C = "0000ae3c-0000-1000-8000-00805f9b34fb"
AE3D = "0000ae3d-0000-1000-8000-00805f9b34fb"
CRC = eval(open(r"C:\Users\YING2\Doubao\chats\2026-12-13\new-chat\crc_table.txt").read())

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

def frame(dev_type, dev_no, func_type, data_type, func_id, payload=b""):
    f = [0xA5, 0x5A, 0x01, 0x01, dev_type, dev_no, ((func_type << 4) | data_type) & 0xFF, func_id,
         (len(payload) >> 8) & 0xFF, len(payload) & 0xFF] + list(payload)
    crc = crc16(f)
    return crypt(f + [crc >> 8, crc & 0xFF])

def on_notify(s, d):
    raw = bytes(d)
    dec = crypt(raw)
    print("  <-", raw.hex(" "), "| dec:", dec.hex(" "), flush=True)

async def main():
    dev_type = int(sys.argv[1], 16) if len(sys.argv) > 1 else 0x06
    c = BleakClient(ADDR, timeout=25)
    await c.connect()
    print("connected:", c.is_connected)
    await c.start_notify(AE3C, on_notify)
    await c.start_notify(AE3D, on_notify)
    pkt = frame(dev_type, 0x01, 0x3, 0x1, 0x00, b"\x00")
    print("tx query:", pkt.hex(" "), flush=True)
    await c.write_gatt_char(AE3B, pkt, response=True)
    await asyncio.sleep(5)
    await c.disconnect()

asyncio.run(main())