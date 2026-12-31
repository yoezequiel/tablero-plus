# Protocolo BLE: TVS Apache RTR 200 4V SmartXonnect

Obtenido observando el tráfico entre la moto y el teléfono, para interoperar con ella.

- Nombre BLE `TVS`. Emparejamiento con passkey de 6 dígitos que muestra la moto (30 s).
- MTU 23: máximo 20 bytes por mensaje. La moto admite un solo emparejamiento.
- Servicio serie `00005500-d102-11e1-9b23-000240198212`
  - `5501` notify: moto → teléfono
  - `5502` write without response: teléfono → moto
- **No escribir** en el servicio `00001016-d102-11e1-9b23-00025b00a5a5`: parece ser el de actualización de firmware.

## Teléfono → moto

| Mensaje | Uso | Estado |
|---|---|---|
| `C<nombre>$` (máx. 18) | llamada entrante, repetir cada 400 ms | probado |
| `I<remitente>$` (máx. 18) | mensaje | probado |
| `X señal batería perdidas 00 tipoRed` | estado del teléfono | probado |
| `N…` + `O…$` | navegación | probado |
| `VRTR 200$` | modelo, primer mensaje | capturado |
| `V<apodo>$`, `M<nombre>$` | moto y conductor | capturado |
| `H hora minuto ampm` | reloj | capturado |
| `L[` | keepalive | probado |
| `W 01` | confirma la marca de ubicación | probado |
| `W 11` / `W FF` | inicio / desconexión | de la app oficial |
| `J 00 <texto>$` | aviso | sin probar |

## Moto → teléfono

Cada paquete es una o varias etiquetas de una letra seguidas de su valor. Ver `Protocol.kt` y sus pruebas.

| Señal | Significado |
|---|---|
| `O` | odómetro, en décimas de km |
| `A` `R` `P` `F` | velocidad, RPM, marcha, gasolina |
| `V 1/2/3` | modo de manejo (botón Mode) |
| `Y 01` | botón I corto con llamada entrante |
| `B 01` | botón I largo; se repite hasta responder `W 01` |
