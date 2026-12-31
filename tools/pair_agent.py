# /// script
# requires-python = ">=3.10"
# dependencies = ["dbus-fast"]
# ///
"""Empareja la moto desde Linux (BlueZ) escribiendo el código del tablero."""
import asyncio, os, sys, time
from dbus_fast.aio import MessageBus
from dbus_fast.service import ServiceInterface, method
from dbus_fast import BusType, Variant, DBusError
import config

ADDR = config.bike_address()
DEV_PATH = "/org/bluez/hci0/dev_" + ADDR.replace(":", "_")
AGENT_PATH = "/moto/agent"
DIR = os.path.dirname(os.path.abspath(__file__))
CODE_FILE = os.path.join(DIR, "passkey.txt")

def log(*a):
    print(time.strftime("%H:%M:%S"), *a, flush=True)

class Agent(ServiceInterface):
    def __init__(self):
        super().__init__("org.bluez.Agent1")

    @method()
    def Release(self): log("agent release")

    @method()
    async def RequestPasskey(self, device: "o") -> "u":
        log("PIDE_CODIGO: la moto está esperando el código de 6 dígitos")
        if sys.stdin.isatty():
            code = await asyncio.get_running_loop().run_in_executor(None, input, ">>> Escribe el código del tablero y Enter: ")
            log("usando código", code.strip())
            return int(code.strip())
        for _ in range(600):
            if os.path.exists(CODE_FILE):
                code = open(CODE_FILE).read().strip()
                if code.isdigit():
                    log("usando código", code)
                    return int(code)
            await asyncio.sleep(0.1)
        raise DBusError("org.bluez.Error.Canceled", "timeout")

    @method()
    async def RequestPinCode(self, device: "o") -> "s":
        log("PIDE_PIN (legacy)")
        for _ in range(600):
            if os.path.exists(CODE_FILE):
                return open(CODE_FILE).read().strip()
            await asyncio.sleep(0.1)
        raise DBusError("org.bluez.Error.Canceled", "timeout")

    @method()
    def DisplayPasskey(self, device: "o", passkey: "u", entered: "q"):
        log("DisplayPasskey", passkey, entered)

    @method()
    def DisplayPinCode(self, device: "o", pincode: "s"):
        log("DisplayPinCode", pincode)

    @method()
    def RequestConfirmation(self, device: "o", passkey: "u"):
        log("RequestConfirmation (aceptado)", f"{passkey:06d}")

    @method()
    def RequestAuthorization(self, device: "o"): log("RequestAuthorization ok")

    @method()
    def AuthorizeService(self, device: "o", uuid: "s"): log("AuthorizeService", uuid)

    @method()
    def Cancel(self): log("Cancel (la moto/bluez canceló)")

async def main():
    if os.path.exists(CODE_FILE): os.remove(CODE_FILE)
    bus = await MessageBus(bus_type=BusType.SYSTEM).connect()
    bus.export(AGENT_PATH, Agent())
    intro = await bus.introspect("org.bluez", "/org/bluez")
    mgr = bus.get_proxy_object("org.bluez", "/org/bluez", intro).get_interface("org.bluez.AgentManager1")
    await mgr.call_register_agent(AGENT_PATH, "KeyboardOnly")
    await mgr.call_request_default_agent(AGENT_PATH)
    log("agente registrado")

    ai = await bus.introspect("org.bluez", "/org/bluez/hci0")
    adapter = bus.get_proxy_object("org.bluez", "/org/bluez/hci0", ai).get_interface("org.bluez.Adapter1")
    await adapter.call_set_discovery_filter({"Transport": Variant("s", "le")})
    await adapter.call_start_discovery()
    log("buscando la moto...")
    dev = None
    for _ in range(30):
        try:
            di = await bus.introspect("org.bluez", DEV_PATH)
            dev = bus.get_proxy_object("org.bluez", DEV_PATH, di).get_interface("org.bluez.Device1")
            break
        except Exception:
            await asyncio.sleep(1)
    await adapter.call_stop_discovery()
    if not dev:
        log("ERROR: no encontré la moto"); return
    log("moto encontrada, emparejando...")
    try:
        await dev.call_pair()
        log("EMPAREJADO_OK")
        await dev.set_trusted(True)
    except DBusError as e:
        log("ERROR_PAIR", e.type, e.text)
    log("paired =", await dev.get_paired(), "bonded =", await dev.get_bonded())

asyncio.run(main())
