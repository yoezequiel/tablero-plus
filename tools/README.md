# Herramientas de ingeniería inversa

Los scripts usados para descifrar el [protocolo](../docs/protocolo.md), ordenados y sin datos personales. Sirven como punto de partida para estudiar otra moto.

## Preparación

```sh
cp .env.example .env    # y completa la dirección Bluetooth de TU moto
```

Necesitas [uv](https://docs.astral.sh/uv/). Para emparejar y conectar, Linux con BlueZ.

## El proceso

1. **Encontrar la moto:** `bluetoothctl scan le` (se llama `TVS`). Anota la dirección en `.env`.
2. **Emparejar:** `uv run tools/pair_agent.py` y escribe el código del tablero.
3. **Ver qué expone:** `uv run tools/gatt_dump.py`.
4. **Escuchar a la app oficial:** activa en Android el *registro de búsqueda HCI Bluetooth*, usa la app, saca el archivo con `adb bugreport` y ejecútalo: `python3 tools/snoop.py btsnoop_hci.log > captura.txt`.
5. **Decodificar:** `python3 tools/decode.py captura.txt`.
6. **Probar mensajes:** `uv run tools/send.py 'CPRUEBA$'`.

## Cuidado

- Prueba solo en **tu propia moto**, quieta y mirando el tablero.
- **No escribas** en el servicio `00001016-…`: parece ser el de firmware y podrías inutilizar el módulo.
- Una captura HCI incluye el tráfico de **todos** tus dispositivos Bluetooth: no la subas.
- `decode.py` y `snoop.py` asumen el formato observado en la RTR 200 4V.
