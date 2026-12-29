# TV-Os

Launcher inmersivo al estilo Apple TV para televisores Android TV (objetivo inicial: Xiaomi MiTV-MOOQ0, Android 10), con un kit ADB para quitar software innecesario y mejorar la velocidad **sin root**.

## Variantes
| Variante | Televisor | Paquete | Instalación |
|---|---|---|---|
| `mitv` | Xiaomi MiTV-MOOQ0 (v1.0.0 verificada) | `com.jhonatan.tvos` | [`tools/adb-kit/`](tools/adb-kit/README.md) |
| `kalley` | Kalley con Google TV (sin verificar) | `com.jhonatan.tvos.kalley` | [`tools/adb-kit/kalley/`](tools/adb-kit/kalley/README.md) |

- Decisiones y arquitectura: [`docs/decisiones.md`](docs/decisiones.md)
- Kit ADB (diagnóstico, instalación, memoria): [`tools/adb-kit/`](tools/adb-kit/README.md)

## Estado
**v1.6.2:** desinstalar una app al moverla (Android pregunta antes; las que vienen con la TV solo se ocultan), panel sin el botón Inicio y, con el permiso `READ_LOGS` dado por ADB, volumen que corre desde la primera pulsación.

**v1.6.1:** tras un toque de volumen, mantener el botón lo sigue cambiando; el panel dice bien qué app está abierta.

**v1.6.0:** el mismo panel en el Inicio y encima de las apps, con escenas, secciones, apps, memoria que sigue en uso y HDMI; una sola caja de apps que crece con ▼, sin filas repetidas; las ocultas, solo en Ajustes.

**v1.5.1:** la imagen de los sugeridos se acerca despacio y pasa a la siguiente fundiéndose; se apaga sola si la TV no puede.

**v1.5.0:** la TV completa por sí sola, sin la app del móvil. Personas y 19 temas con editor en la TV, fotos por QR o USB, organizar las apps manteniendo OK, Ajustes en una pantalla y panel encima de cualquier app sin salir de ella.

**v1.3.0 (sin probar aún en una TV):** Inicio a pantalla completa con menú lateral, Buscar, Control y Ajustes nuevos. El TV ya no tiene perfiles propios: usa el nombre, la foto, las favoritas y el tema de la última persona que abrió TV Deck en su móvil.

**v1.2.0:** puntero que se mueve desde el móvil, cerrar una app desde el móvil, sin apps técnicas del fabricante e iconos antiguos sin marco blanco.

**v1.1.0:** diseño de Phone Deck (Inicio, Apps, Escenas y Ajustes con las secciones abajo), iconos cuadrados, escenas Día/Tarde/Noche y enlace con la app TV Deck del móvil.

**v1.0.0:** Inicio con carrusel por app y cajón de apps, ordenar/ocultar, apariencia, perfiles con fondo y foto desde el móvil, bienvenida, Centro de control (mantener ≡ o SET), clima con ciudad automática o manual, y kit ADB de instalación y limpieza reversible.

## Compilar (Android Studio)
1. **File › Open…** y elige la carpeta del repositorio. Espera a que termine la sincronización de Gradle.
2. Selecciona la variante: **Build › Select Build Variant…** › `app` = `mitvRelease` (MiTV) o `kalleyRelease` (Kalley).
   (Release usa R8: arranca más rápido y usa menos memoria.)
3. Clave propia (una sola vez, recomendado para la v1.0):
   - **Build › Generate Signed App Bundle / APK… › APK › Create new…** y guarda `tvos-release.jks` en la raíz del repositorio. Cancela el asistente después de crear la clave.
   - Copia `keystore.properties.example` como `keystore.properties` y rellena las contraseñas.
   - Guarda una copia de seguridad del `.jks` y de las contraseñas: sin ellas no se puede actualizar TV-Os sin desinstalarlo.
   - Sin `keystore.properties` se firma con la clave de depuración, como antes.
4. **Build › Build App Bundle(s) / APK(s) › Build APK(s)**.
   El APK queda en `app/build/outputs/apk/mitv/release/app-mitv-release.apk` (o `kalley/release/app-kalley-release.apk`).
5. Instálalo con el kit ADB: `tools/adb-kit/install.ps1` (Windows) o `install.sh` (Linux/macOS); para el Kalley, los de `tools/adb-kit/kalley/`.

## Estructura
```text
app/src/main/java/com/jhonatan/tvos/
├── MainActivity.kt          # Actividad HOME (botón Inicio del mando)
├── data/                    # Apps instaladas y ajustes (DataStore)
├── perf/                    # Modo adaptativo (low-RAM → efectos reducidos)
├── system/                  # Accesibilidad, panel encima de otras apps, página para fotos, volumen, temporizador
└── ui/
    ├── TvOsRoot.kt          # Navegación, fondo y tema
    ├── deck/                # Marco, menú lateral, paneles y fondos
    ├── home/  apps/  scenes/  settings/  controlcenter/
    ├── people/  themes/     # Ventana de persona, fotos, galería y editor de temas
    ├── components/          # Tiles, barras y botones para el mando
    └── theme/               # Colores: los del tema de cada persona
```
