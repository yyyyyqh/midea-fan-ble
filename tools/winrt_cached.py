import asyncio
from winrt.windows.devices.bluetooth import BluetoothLEDevice, BluetoothCacheMode

ADDR = 0x0A639993E9D9

async def main():
    dev = await BluetoothLEDevice.from_bluetooth_address_async(ADDR)
    print("dev:", dev.name, "conn:", dev.connection_status)
    for mode, label in ((BluetoothCacheMode.CACHED, "CACHED"), (BluetoothCacheMode.UNCACHED, "UNCACHED")):
        res = await dev.get_gatt_services_async(mode)
        svcs = list(res.services)
        print(label, "status", res.status, "count", len(svcs))
        for s in svcs:
            print(" SERVICE", s.uuid, "handle", s.attribute_handle)
            cres = await s.get_characteristics_async(mode)
            print("  chars status", cres.status, len(list(cres.characteristics)))
            for c in cres.characteristics:
                print("   CHAR", c.uuid, "handle", c.attribute_handle, "props", c.characteristic_properties)
    print("final conn:", dev.connection_status)

asyncio.run(main())