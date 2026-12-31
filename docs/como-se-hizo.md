# Cómo se hizo

La moto no publica ninguna documentación de su Bluetooth. Esto es lo que costó que el tablero hiciera caso, incluyendo lo que **no** funcionó.

```mermaid
flowchart LR
    A[Escaneo BLE] --> B[Emparejar] --> C[Análisis GATT] --> D[Probar a ciegas ✗]
    D --> E[Captura HCI] --> F[Comparar con la app oficial] --> G[Probar en el tablero ✓]
```

## 1. Encontrar la moto
Un escaneo desde Linux mostró un dispositivo `TVS`. Al conectarse sin emparejar, cortaba enseguida.

## 2. Emparejar
La moto muestra un código de 6 dígitos y da unos 30 segundos para escribirlo. Con un agente de BlueZ ([`pair_agent.py`](../tools/pair_agent.py)) se emparejó desde el PC.

## 3. Análisis de GATT
El volcado de servicios ([`gatt_dump.py`](../tools/gatt_dump.py)) reveló un servicio propio `00005500-…` con pinta de puerto serie: una característica para escribir y otra que notifica. Escuchando sin más, la moto no decía nada.

## 4. Primer intento: fallido
Con formatos de texto deducidos de la app oficial (terminados en `#`, o bloques de 20 bytes) **el tablero no mostró nada**: eran de otros modelos.

## 5. Captura HCI: el punto de inflexión
En Android se activó el *registro de búsqueda HCI Bluetooth*, se usó la app oficial y se sacó el archivo con `adb bugreport`. [`snoop.py`](../tools/snoop.py) filtra el tráfico de la moto. Ahí apareció la clave: en esta moto los textos terminan en `$`, y hay una secuencia de arranque.

## 6. Prueba y error
Enviando mensajes desde el PC y mirando el tablero:

| Intento | Resultado |
|---|---|
| Secuencia de arranque | aparecieron señal y batería |
| `C<nombre>$` e `I<nombre>$` | llamada y SMS en pantalla |
| Decodificar `O` + 3 bytes | el odómetro coincidió con el del tablero |
| Botón I con el nombre enviado cada 2 s | no hacía nada |
| Nombre repetido **cada 400 ms** | la moto respondió `Y 01` |
| Contestar WhatsApp desde segundo plano | Android lo bloqueaba: hizo falta "Mostrar sobre otras apps" |

El resultado está en [protocolo.md](protocolo.md).

## Lo que aprendimos
- Capturar lo que hace la app oficial ahorra muchísimo más que adivinar.
- El ritmo de los mensajes importa tanto como su contenido.
- Probar en el dispositivo real encuentra fallos que las pruebas unitarias no ven.
