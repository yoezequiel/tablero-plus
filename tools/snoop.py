"""Uso: snoop.py btsnoop_hci.log  -> muestra solo el tráfico con la moto."""
import struct, sys, datetime
import config
BIKE = bytes.fromhex(config.bike_address().replace(":", ""))[::-1]
def records(path):
    d = open(path, "rb").read()
    assert d[:8] == b"btsnoop\0"
    i = 16
    while i + 24 <= len(d):
        _, inc, flags, _, ts = struct.unpack(">IIIIq", d[i:i+24]); i += 24
        yield ts, flags, d[i:i+inc]; i += inc
def t(ts):
    return datetime.datetime.fromtimestamp((ts - 0x00dcddb30f2f8000) / 1e6).strftime("%H:%M:%S.%f")[:-3]
handles, buf = set(), {}
for ts, flags, p in records(sys.argv[1]):
    if not p: continue
    d = "moto->cel" if flags & 1 else "cel->moto"
    if p[0] == 4 and len(p) > 3 and p[1] == 0x3e and p[3] in (1, 10) and p[9:15] == BIKE:
        h = struct.unpack("<H", p[5:7])[0] & 0xfff; handles.add(h); print(t(ts), "CONEXION handle", h)
    elif p[0] == 4 and p[1] == 5 and (struct.unpack("<H", p[4:6])[0] & 0xfff) in handles:
        print(t(ts), "DESCONEXION motivo", hex(p[6]))
    elif p[0] == 2:
        hf, ln = struct.unpack("<HH", p[1:5]); h = hf & 0xfff
        if h not in handles: continue
        k, body = (h, d), p[5:]
        if (hf >> 12) & 3 == 1: buf[k] = buf.get(k, b"") + body
        else: buf[k] = body
        b = buf[k]
        if len(b) < 4: continue
        l, cid = struct.unpack("<HH", b[:4])
        if len(b) - 4 < l: continue
        b = b[4:4+l]
        if cid == 4 and b:
            op = b[0]
            if op in (0x52, 0x12, 0x1b, 0x1d):
                ah = struct.unpack("<H", b[1:3])[0]; v = b[3:]
                print(t(ts), d, f"op={op:02x} h={ah} {v.hex()} {v!r}")
        elif cid == 6: print(t(ts), d, "SMP", b[:1].hex())
