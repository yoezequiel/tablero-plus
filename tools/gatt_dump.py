# /// script
# requires-python = ">=3.10"
# dependencies = ["bleak"]
# ///
"""Muestra los servicios de la moto y escucha 15 s. No escribe nada."""
import asyncio, sys
from bleak import BleakClient, BleakScanner
import config
ADDR = config.bike_address()
async def main():
    dev = await BleakScanner.find_device_by_address(ADDR, timeout=15)
    print("found:", dev)
    if not dev: return
    async with BleakClient(dev, timeout=20) as c:
        print("connected:", c.is_connected, "mtu:", c.mtu_size)
        for s in c.services:
            print(f"[S] {s.uuid} {s.description}")
            for ch in s.characteristics:
                val = ""
                if "read" in ch.properties:
                    try:
                        v = await c.read_gatt_char(ch)
                        val = f" = {v.hex()} {v!r}"
                    except Exception as e:
                        val = f" (read err: {e})"
                print(f"   [C] {ch.uuid} h={ch.handle} {ch.properties} {ch.description}{val}")
                for d in ch.descriptors:
                    print(f"      [D] {d.uuid} h={d.handle}")
        # listen to notifications for 15s
        got = []
        def cb(ch, data): print(f"NOTIFY {ch.uuid}: {data.hex()}")
        for s in c.services:
            for ch in s.characteristics:
                if "notify" in ch.properties or "indicate" in ch.properties:
                    try: await c.start_notify(ch, cb); print("subscribed", ch.uuid)
                    except Exception as e: print("sub err", ch.uuid, e)
        await asyncio.sleep(15)
asyncio.run(main())
