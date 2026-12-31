"""Lee los datos propios desde .env (raíz del repo) o desde variables de entorno."""
import os, re, sys

_ENV = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".env")

def get(key, default=None):
    if key in os.environ:
        return os.environ[key]
    if os.path.exists(_ENV):
        for line in open(_ENV, encoding="utf-8"):
            name, sep, value = line.strip().partition("=")
            if sep and name == key:
                return value.strip().strip('"')
    return default

def bike_address():
    addr = (get("BIKE_ADDR") or "").upper()
    if not re.fullmatch(r"([0-9A-F]{2}:){5}[0-9A-F]{2}", addr) or addr == "00:00:00:00:00:00":
        sys.exit("Falta BIKE_ADDR: copia .env.example a .env y pon la dirección de tu moto")
    return addr
