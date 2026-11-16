# tv-home

Launcher propio y protector de pantalla para la TCL (Android TV 11, 1280x720).

- **Home** (`MainActivity`): fondo de ondas, fila de apps estilo PS4, barra de funciones (Entradas, Wi-Fi, Ajustes, Protector), clima de Chihuahua (Open-Meteo), tarjeta "continuar viendo" y sugerencias.
- **Protector** (`ClockDream`): reloj de paletas (flip clock) en 12 horas, fondo negro.
- Java plano, sin AndroidX ni librerías. `minSdk 30`, paquete `com.darian.tvhome`.

## Compilar e instalar

```
./build-install.sh            # TV_HOST=192.168.3.8 por defecto
```

Instala el APK debug con `adb install -r`. No cambia el Home ni ajustes. El APK debug incluye `ClockPreviewActivity` (solo debug) para capturar el reloj:
`adb shell am start -n com.darian.tvhome/.ClockPreviewActivity --ez demo true`.

## Ponerlo como Home

```
adb shell cmd package set-home-activity --user 0 com.darian.tvhome/.MainActivity
```

## Volver al launcher anterior

```
adb shell cmd package set-home-activity --user 0 com.gathin.tvhome/.MainActivity
```

## Protector de pantalla

```
adb shell settings put secure screensaver_components com.darian.tvhome/.ClockDream
# volver al anterior:
adb shell settings put secure screensaver_components com.android.dreams.basic/.Colors
```

## Permisos

```
adb shell appops set com.darian.tvhome GET_USAGE_STATS allow      # "Hace 2 h" y "Lo que usas a esta hora"
```

Sin este permiso el launcher funciona igual: solo oculta esos datos. Log: `adb logcat -s TvHome`.

## Orden y apps ocultas (`files/config.json`)

Por defecto va YouTube, Netflix, Prime Video, Disney+, Crunchyroll, Twitch, AirPlay, Música y Clima; el resto en orden alfabético y al final "Biblioteca". Para cambiarlo:

```
cat > config.json <<'JSON'
{"order": ["com.netflix.ninja", "com.google.android.youtube.tv"],
 "hidden": ["com.android.tv.settings", "com.tcl.suspension"]}
JSON
adb push config.json /data/local/tmp/config.json
adb shell run-as com.darian.tvhome cp /data/local/tmp/config.json files/config.json
```

(`run-as` funciona porque el APK es debug.) Reabre el Home para aplicarlo. Si omites `order` o `hidden`, se usa el valor por defecto de esa lista.

## Controles

Flechas navegan; OK abre; OK largo sobre una app abre sus detalles; Atrás vuelve a la fila (en la fila no hace nada).
