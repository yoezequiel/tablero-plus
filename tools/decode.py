"""Uso: decode.py salida_de_snoop.txt  -> decodifica lo que mandó la moto."""
import collections, sys

# letra: (longitud total, nombre, función sobre los bytes que siguen a la letra)
u = lambda b: int.from_bytes(b, "big")
FIELDS = {
    "A": (3, "velocidad_kmh", lambda b: b[0]),
    "R": (3, "rpm", u),
    "P": (2, "marcha", lambda b: b[0]),
    "F": (2, "barras_combustible", lambda b: b[0]),
    "O": (5, "odometro_km", lambda b: u(b[:3]) / 10),
    "Z": (3, "velocidad_media_kmh", lambda b: b[0]),
    "I": (3, "velocidad_maxima_kmh", lambda b: b[0]),
    "Q": (3, "mejor_tiempo_s", lambda b: b[0] / 10),
    "C": (3, "autonomia", u),
    "D": (3, "recordatorio_servicio", u),
    "S": (2, "servicio_pendiente", lambda b: b[0]),
    "E": (2, "testigo_motor", lambda b: b[0]),
    "T": (2, "tl_tr", lambda b: b[0]),
    "W": (2, "info", lambda b: hex(b[0])),
    "Y": (2, "cortar_llamada", lambda b: b[0]),
    "L": (2, "L", lambda b: b[0]),
    "B": (2, "marca_ubicacion", lambda b: b[0]),
    "U": (9, "id_moto", lambda b: b.hex()),
    "V": (2, "modo_de_manejo", lambda b: b[0]),
}

def decode(p):
    i, out = 0, {}
    while i < len(p):
        f = FIELDS.get(chr(p[i]))
        if not f or i + f[0] > len(p):
            out.setdefault("sin_decodificar", p[i:].hex())
            break
        out[f[1]] = f[2](p[i + 1:i + f[0]])
        i += f[0]
    return out

if __name__ == "__main__":
    state, bad = {}, collections.Counter()
    for line in open(sys.argv[1]):
        if "moto->cel op=1b h=29" in line:
            d = decode(bytes.fromhex(line.split("h=29 ")[1].split()[0]))
            if "sin_decodificar" in d: bad[d["sin_decodificar"]] += 1
            state.update(d)
    for k, v in state.items(): print(f"{k:24} {v}")
    print("paquetes con restos:", sum(bad.values()), dict(bad.most_common(5)))
