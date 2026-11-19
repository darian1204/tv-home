<div align="center">

# tv-home

**Un launcher y protector de pantalla propios para Android TV: ligeros, rápidos y hechos en Java puro.**

![Android TV](https://img.shields.io/badge/Android%20TV-11-3DDC84?logo=android&logoColor=white)
![Java](https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white)
![minSdk](https://img.shields.io/badge/minSdk-30-blue)
![Dependencias](https://img.shields.io/badge/librer%C3%ADas-0-38b764)
![APK](https://img.shields.io/badge/APK-~76%20KB-555)

<img src="docs/ps4-b.png" width="720" alt="Home del launcher: fila de apps, tarjeta de uso y fondo de ondas">

</div>

## Qué es

Un reemplazo del Home de una TCL con Android TV 11 (1280x720). Es un diseño propio, inspirado en las interfaces de consolas: fila de apps, tile enfocado que crece, fondo de ondas animadas y navegación solo con el control remoto.

Está dibujado con vistas custom en Java, sin AndroidX ni librerías. El APK pesa unos 76 KB y el launcher usa cerca de 50 MB de RAM al frente.

## Funcionalidades

- **Fila de apps** ordenada por uso reciente, con Biblioteca al final. El tile enfocado se ancla a la izquierda y muestra su nombre y cuándo la usaste.
- **Barra de funciones:** Entradas (AV, HDMI 1, HDMI 2), Wi-Fi, Ajustes y Protector.
- **Tarjeta "Lo que usas a esta hora":** sugerencias a partir de tu historial de uso (`UsageStats`).
- **Clima** en la barra superior (Open-Meteo, con caché de 30 min).
- **Fondo de ondas** con partículas, animado con `Choreographer`.
- **Protector de pantalla:** reloj de paletas (flip clock) en 12 horas con AM/PM, fondo negro.
- **Libera RAM:** al abrir una app, el launcher cierra su proceso. Mientras ves algo consume 0 MB y el Home vuelve en ~1.3 s.
- **Configurable:** orden y apps ocultas desde `config.json`.
- **Opciones por app:** OK largo abre sus detalles.

## Capturas

| Home | Biblioteca |
|---|---|
| <img src="docs/ps4-b.png" width="400" alt="Home"> | <img src="docs/ps4-library.png" width="400" alt="Biblioteca de apps"> |

## Arquitectura

```mermaid
flowchart TD
    subgraph TV["Android TV (com.darian.tvhome)"]
        MA["MainActivity<br/>Home: HOME + LEANBACK_LAUNCHER"]
        CD["ClockDream<br/>DreamService"]
        AR["AppRepository<br/>apps, orden, ocultas"]
        HB["Habits<br/>uso por hora del día"]
        WX["Weather<br/>clima + caché"]
        UI["Widgets · WaveView · Icons · Colors<br/>vistas custom 2D"]
        CV["ClockView<br/>flip clock"]
    end
    PM[("PackageManager<br/>apps leanback")]
    US[("UsageStatsManager")]
    TIF[("TvInputManager<br/>entradas")]
    API(("Open-Meteo"))
    CFG[("files/config.json")]

    MA --> AR
    MA --> HB
    MA --> WX
    MA --> UI
    MA --> TIF
    CD --> CV
    AR --> PM
    AR --> US
    AR --> CFG
    HB --> US
    WX --> API
```

| Archivo | Rol |
|---|---|
| `MainActivity.java` | Pantalla Home: navegación con el control, foco, fila, barra de funciones, paneles de Entradas, Wi-Fi y Protector. |
| `AppRepository.java` | Lista las apps leanback, ordena por uso reciente y aplica `config.json` (orden y ocultas). |
| `Habits.java` | Calcula "Lo que usas a esta hora" con `UsageStatsManager`. |
| `Weather.java` | Consulta Open-Meteo y guarda caché de 30 min. |
| `Widgets.java` | Vistas custom: tiles, botones, chips, barra de acciones, foco y tarjeta. |
| `WaveView.java` | Fondo de ondas y partículas. |
| `Icons.java` · `Colors.java` · `Ui.java` | Íconos vectoriales, paleta y utilidades de dibujo. |
| `ClockDream.java` · `ClockView.java` | Protector de pantalla: `DreamService` y reloj de paletas. |
| `AppEntry.java` | Modelo de una app (paquete, nombre, ícono). |
| `debug/ClockPreviewActivity.java` | Solo en debug: muestra el reloj para capturarlo. |

### Flujo principal

1. Android lanza `MainActivity` como Home (`HOME` y `LEANBACK_LAUNCHER`).
2. `AppRepository` lee las apps instaladas, el uso reciente y `config.json`.
3. La actividad dibuja la fila, el fondo, el clima y las sugerencias con vistas custom.
4. El control remoto mueve el foco; OK abre la app.
5. Al abrir una app, el launcher cierra su proceso para liberar RAM.
6. Al volver al Home, la lista se reordena por uso.

## Stack y requisitos

| Pieza | Detalle |
|---|---|
| Lenguaje | Java 17, sin AndroidX ni librerías |
| Plataforma | Android TV 11, `minSdk 30`, `targetSdk 34` |
| Paquete | `com.darian.tvhome` |
| Build | Gradle (wrapper incluido), Android SDK 34 |
| Instalación | `adb` por red, sin Play Store |
| Permisos | `INTERNET`, `PACKAGE_USAGE_STATS`, `REQUEST_DELETE_PACKAGES` |

## Compilar e instalar

```sh
TV_HOST=<ip-de-la-tv> ./build-install.sh
```

Compila el APK release, lo instala con `adb install -r` y lo compila AOT (`cmd package compile -m speed`). No cambia el Home ni ningún ajuste.

### Ponerlo como Home

```sh
adb shell cmd package set-home-activity --user 0 com.darian.tvhome/.MainActivity
```

Para volver al launcher anterior, usa el mismo comando con el paquete de ese launcher.

### Activar el protector de pantalla

```sh
adb shell settings put secure screensaver_components com.darian.tvhome/.ClockDream
```

### Permiso de uso (opcional)

```sh
adb shell appops set com.darian.tvhome GET_USAGE_STATS allow
```

Habilita "Hace 2 h" y "Lo que usas a esta hora". Sin él, el launcher funciona igual y oculta esos datos.

### Orden y apps ocultas

Por defecto van primero YouTube, Netflix, Prime Video, Disney+, Crunchyroll, Twitch, AirPlay, Música y Clima; el resto va en orden alfabético y al final Biblioteca. Para cambiarlo, crea `files/config.json`:

```json
{"order": ["com.netflix.ninja", "com.google.android.youtube.tv"],
 "hidden": ["com.android.tv.settings"]}
```

```sh
adb push config.json /data/local/tmp/config.json
adb shell run-as com.darian.tvhome cp /data/local/tmp/config.json files/config.json
```

Reabre el Home para aplicarlo. Si omites `order` o `hidden`, se usa el valor por defecto de esa lista. Logs: `adb logcat -s TvHome`.

## Controles

| Botón | Acción |
|---|---|
| Flechas | Navegar |
| OK | Abrir |
| OK largo (sobre una app) | Detalles de la app |
| Atrás | Volver a la fila |

## Estructura

```
.
├── app/
│   ├── build.gradle
│   └── src/
│       ├── main/java/com/darian/tvhome/   # launcher y protector
│       ├── main/res/                      # banner, ícono, estilos
│       └── debug/                         # ClockPreviewActivity
├── docs/                                  # capturas
├── build-install.sh
├── build.gradle · settings.gradle · gradle.properties
└── gradlew · gradle/wrapper/
```

## Limitaciones conocidas

- **"Continuar viendo" de Netflix o YouTube no es posible:** ese permiso solo lo tienen apps del sistema. Las sugerencias salen del historial de uso.
- La interfaz de la TV es 1280x720 fija, así que el launcher se dibuja con tamaños exactos a 720p.
- El APK release se firma con la llave debug: está pensado para instalar por `adb`, no para publicar.

## Estado

Piloto en uso diario como Home de mi TV: navegación, Entradas, Biblioteca, abrir apps y volver, protector y arranque tras reinicio verificados.

## Autor

**Darian Maynez** · [github.com/darian1204](https://github.com/darian1204)
