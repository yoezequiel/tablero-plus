<p align="center"><img src="docs/img/banner.svg" alt="Tablero+" width="100%"></p>

<p align="center">
  <a href="../../actions/workflows/tests.yml"><img alt="Pruebas" src="../../actions/workflows/tests.yml/badge.svg"></a>
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white">
  <img alt="Android 8+" src="https://img.shields.io/badge/Android-8%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Bluetooth LE" src="https://img.shields.io/badge/Bluetooth-LE-0082FC?logo=bluetooth&logoColor=white">
  <img alt="Sin internet" src="https://img.shields.io/badge/permiso%20de%20internet-ninguno-D2372F">
  <a href="LICENSE"><img alt="Licencia MIT" src="https://img.shields.io/badge/licencia-MIT-555"></a>
</p>

<p align="center">
  <a href="../../releases/latest"><b>⬇ Descargar la última versión</b></a> ·
  <a href="docs/como-se-hizo.md">Cómo se hizo</a> ·
  <a href="docs/protocolo.md">Protocolo</a>
</p>

App Android para la **TVS Apache RTR 200 4V SmartXonnect**. Habla con el tablero por Bluetooth, funciona en segundo plano y guarda todo **solo en tu teléfono**: no pide permiso de internet.

> Proyecto personal, **no oficial**. No tiene relación con TVS Motor Company. Las marcas son de sus dueños. Úsalo bajo tu responsabilidad y no manipules el teléfono mientras conduces.

<p align="center">
  <img src="docs/img/inicio.png" width="24%" alt="Pantalla de inicio">
  <img src="docs/img/tablero.png" width="24%" alt="Tablero en vivo">
  <img src="docs/img/mensajes.png" width="24%" alt="Mensajes a la moto">
  <img src="docs/img/registro.png" width="24%" alt="Registro de nafta">
</p>
<p align="center"><sub>Capturas sin la moto conectada.</sub></p>

## Qué hace

| | |
|---|---|
| 📞 **Llamadas** | Muestra quién llama. Botón **I**: una pulsación corta rechaza, dos contestan |
| 💬 **Mensajes** | Avisa de WhatsApp, SMS, Telegram y otros |
| 🧭 **Navegación** | Lleva Google Maps al tablero: calle, distancia y lo que falta |
| 🏍 **Tablero en vivo** | Velocidad, RPM, marcha, gasolina, odómetro, modo de manejo y récords |
| ⛽ **Nafta** | Autonomía estimada, cargas, consumo y gasto |
| 🗺 **Viajes** | Bitácora, última ubicación y aviso de cambio de aceite |
| 😄 **Chistes** | Escribe lo que quieras en el tablero |
| 💾 **Tus datos** | Exportar e importar a un archivo |

Prioridad en el tablero: **llamada** → aviso nuevo → navegación.

## Cómo funciona

```mermaid
flowchart LR
    subgraph tel [📱 Teléfono]
      N[Notificaciones<br>WhatsApp · llamadas · Maps] --> S[Tablero+<br>servicio en segundo plano]
      S <--> D[(Datos locales)]
    end
    S -- "5502: textos y flechas" --> M[🏍 Tablero de la moto]
    M -- "5501: velocidad, RPM, botones" --> S
```

El botón **I** durante una llamada:

```mermaid
sequenceDiagram
    participant A as Tablero+
    participant M as Moto
    loop cada 400 ms mientras suena
        A->>M: C<nombre>$
    end
    M->>A: Y 01 (botón I)
    alt llega otro Y 01 antes de 2 s
        A->>A: contesta
    else no llega
        A->>A: rechaza
    end
```

## Cómo se hizo

Sin documentación del fabricante: **escaneo BLE → análisis de GATT → captura HCI snoop de la app oficial → prueba y error mirando el tablero**. Los primeros formatos no mostraron nada; la captura reveló la secuencia de arranque y que los textos terminan en `$`. El relato completo, con los fallos, está en [docs/como-se-hizo.md](docs/como-se-hizo.md) y los scripts en [tools/](tools/).

## Instalación

1. Descarga el `.apk` de [Releases](../../releases/latest) en tu teléfono y ábrelo. Android pedirá permitir la instalación desde esa app.
2. Cierra o desinstala la app oficial: la moto admite **una sola conexión**.
3. Con la moto en contacto, empareja `TVS` en los ajustes de Bluetooth y escribe el código que muestra el tablero.
4. Abre Tablero+, toca **Conectar** y completa todo lo que aparezca en **Falta configurar**.
5. Si tu teléfono cierra apps en segundo plano, activa el **inicio automático** de Tablero+.

Requiere Android 8 o superior.

### Si Android bloquea la instalación

Pasa porque la app no viene de Play Store y pide acceso a notificaciones.

- **Aviso de Play Protect:** toca **Más detalles → Instalar de todas formas**.
- **Si no aparece esa opción:** instálala desde un PC con `adb install tablero-plus-1.0.0.apk`, o pausa el análisis en **Play Store → Play Protect** y **vuelve a activarlo** al terminar.
- **"Acceso a notificaciones" sale bloqueado:** **Ajustes → Apps → Tablero+ → ⋮ → Permitir ajustes restringidos**.

Descarga el APK solo desde las [Releases](../../releases/latest) de este repositorio.

## Qué está probado y qué no

Probado en una RTR 200 4V con un teléfono con Android 14. Otros modelos pueden usar otro protocolo.

- Las flechas de Maps: se adivinan por el texto. Si Maps solo lo muestra en el dibujo, aparece **flecha recta**. Guíate por la calle y la distancia.
- No se puede colgar con el botón una llamada ya contestada.
- La autonomía y el consumo son estimaciones.

## Actualizar

Instala el APK nuevo **encima**, sin desinstalar: tus datos se conservan. Para cambiar de teléfono, usa **Ajustes → Exportar datos** y luego **Importar datos**. El archivo incluye tu historial y tu última ubicación: no lo compartas.

## Compilar

Necesitas JDK 17 y el SDK de Android (plataforma 35).

```sh
cd app
./gradlew testDebugUnitTest assembleRelease
```

Para firmar, crea `~/.android-keys/tableroplus/signing.properties` con `storeFile`, `password` y `alias`. Sin ese archivo se genera un APK sin firmar.

Para publicar una versión nueva, sube `versionCode` y `versionName` en `app/app/build.gradle.kts`.

## Arquitectura

Kotlin, Jetpack Compose, ViewModel y coroutines. El servicio Bluetooth, el lector de notificaciones y las pantallas no se conocen entre sí: se comunican por un `BikeStore` que publica un estado inmutable (`StateFlow`) y mensajes (`SharedFlow`). El ViewModel recibe sus dependencias, así que se prueba en la JVM sin teléfono.

## Protocolo

Lo que se descifró está en [docs/protocolo.md](docs/protocolo.md), y los scripts para descifrarlo en [tools/](tools/).

## Licencia

[MIT](LICENSE)
