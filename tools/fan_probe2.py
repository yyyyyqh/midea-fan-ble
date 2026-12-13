import asyncio, sys, time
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

def frame(func_type, data_type, func_id, payload=b""):
    f = [0xA5, 0x5A, 0x01, 0x01, 0x06, 0x01, ((func_type << 4) | data_type) & 0xFF, func_id,
         (len(payload) >> 8) & 0xFF, len(payload) & 0xFF] + list(payload)
    crc = crc16(f)
    return crypt(f + [crc >> 8, crc & 0xFF])

def on_notify(s, d):
    dec = crypt(bytes(d))
    if dec[0] == 0xA5 and dec[1] == 0x5A and dec[2] == 0x03:
        print("   %6.2f  %s" % (time.time() - T0, " ".join("%02x" % b for b in dec[3:-2])), flush=True)

async def run(func_id, payload):
    global T0
    c = BleakClient(ADDR, timeout=25)
    await c.connect()
    await c.start_notify(AE3C, on_notify)
    await c.start_notify(AE3D, on_notify)
    await asyncio.sleep(0.5)
    T0 = time.time()
    await c.write_gatt_char(AE3B, frame(0x1, 0x1, func_id, bytes(payload)), response=True)
    await asyncio.sleep(4.5)
    await c.disconnect()

async def main():
    func_id = int(sys.argv[1], 16)
    payload = bytes.fromhex(sys.argv[2]) if len(sys.argv) > 2 else b""
    print("SET func 0x%02x payload %s" % (func_id, payload.hex(" ")), flush=True)
    await run(func_id, payload)

asyncio.run(main())