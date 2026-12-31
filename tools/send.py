# /// script
# requires-python = ">=3.10"
# dependencies = ["bleak"]
# ///
"""Manda mensajes al tablero, como hace la app.

Uso: send.py 'CPRUEBA$' 'IHOLA$'
Con la moto quieta y mirando el tablero. Solo escribe en la característica 5502.
"""
import asyncio, sys, time
from bleak import BleakClient, BleakScanner
import config

BASE = "-d102-11e1-9b23-000240198212"

def log(*a): print(time.strftime("%H:%M:%S"), *a, flush=True)

def startup():
    now = time.localtime()
    rider = config.get("RIDER_NAME", "Piloto")[:16]
    vehicle = config.get("VEHICLE_NAME", "Moto")[:16]
    return [
        b"VRTR 200$",
        f"V{vehicle}$".encode("ascii", "ignore"),
        bytes([ord("X"), 4, 4, 0, 0, 3]),
        bytes([ord("W"), 0x11]),
        bytes([ord("H"), now.tm_hour % 12, now.tm_min, int(now.tm_hour >= 12)]),
        f"M{rider}$".encode("ascii", "ignore"),
        b"L[",
    ]

async def main(messages):
    dev = await BleakScanner.find_device_by_address(config.bike_address(), timeout=20)
    if not dev:
        return log("no encontré la moto")
    async with BleakClient(dev, timeout=20) as client:
        log("conectado")
        await client.start_notify("00005501" + BASE, lambda _, d: log("RECIBIDO", d.hex()))

        async def send(data):
            await client.write_gatt_char("00005502" + BASE, data, response=False)

        for data in startup():
            await send(data)
            await asyncio.sleep(0.3)
        for message in messages:
            log("enviado", message)
            end = time.monotonic() + 10
            while time.monotonic() < end:
                await send(message.encode("ascii", "ignore")[:20])
                # la llamada hay que repetirla cada 400 ms; el resto basta una vez
                if not message.startswith("C"):
                    break
                await asyncio.sleep(0.4)
            while time.monotonic() < end:
                await send(b"L[")
                await asyncio.sleep(1)
    log("desconectado")

if __name__ == "__main__":
    if not sys.argv[1:]:
        sys.exit(__doc__)
    asyncio.run(main(sys.argv[1:]))
