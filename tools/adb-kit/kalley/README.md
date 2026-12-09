# TV-Os Kalley (Google TV)

Variante de TV-Os para televisores Kalley con Google TV. Es un APK aparte (`com.jhonatan.tvos.kalley`) que no reemplaza ni afecta a la variante del MiTV.

> **Estado:** sin verificar en la TV. El modelo, la RAM, las teclas del mando y las acciones del fabricante se confirman con el diagnóstico (paso 1).

## 1. Diagnóstico (solo lectura)
Usa el mismo script del kit desde la carpeta superior:
```bash
../diagnose.sh 192.168.1.50
```
```powershell
powershell -ExecutionPolicy Bypass -File ..\diagnose.ps1 192.168.1.50
```
Comparte el informe de `reports/` para ajustar la variante (modelo, Android, RAM, launcher, paquetes del fabricante).

## 2. Compilar
En Android Studio: **Build › Select Build Variant…** › `app` = **`kalleyRelease`**, y luego **Build › Build APK(s)**.
APK: `app/build/outputs/apk/kalley/release/app-kalley-release.apk`.

## 3. Instalar
```bash
./install.sh 192.168.1.50
```
```powershell
powershell -ExecutionPolicy Bypass -File .\install.ps1 192.168.1.50
```
Qué hace:
1. Guarda el Inicio actual (Google TV) en `../reports/kalley-inicio-anterior.txt` (solo la primera vez).
2. Instala el APK y lo pone como Inicio con `cmd package set-home-activity`.
3. Activa el servicio de accesibilidad de TV-Os: en esta variante la pulsación corta de Inicio **abre TV-Os directamente**, porque Google TV tiende a devolver el botón Inicio a su propio launcher.
4. Concede `READ_TV_LISTINGS` (Top Shelf y Continuar viendo).

**No desactiva** el launcher de Google TV (`com.google.android.apps.tv.launcherx`) ni la limpieza: eso se decide después de verificar que TV-Os controla el botón Inicio en este televisor.

## 4. Volver al Inicio de Google TV
```bash
./restore-home.sh 192.168.1.50
```
```powershell
powershell -ExecutionPolicy Bypass -File .\restore-home.ps1 192.168.1.50
```
Quita el servicio de accesibilidad de TV-Os y restablece el Inicio guardado. No desinstala TV-Os.

## Diferencias con la variante MiTV
| Tema | MiTV | Kalley |
|---|---|---|
| Paquete | `com.jhonatan.tvos` | `com.jhonatan.tvos.kalley` |
| Inicio corto (≡/Inicio) | Acción global de Inicio | Abre TV-Os directamente |
| Ajustes de imagen | `com.mitv.settings.PICTURE_SETTINGS` | Ajustes generales (sin acción conocida) |
| Inicio de respaldo | MiLauncher | El de fábrica guardado al instalar |
| Limpieza | `cleanup` con `debloat-list.txt` | Pendiente del diagnóstico |

## Por verificar en la TV
- Que el servicio de accesibilidad reciba la tecla Inicio (en Google TV puede llegar antes al sistema).
- Teclas del mando Kalley para el Centro de control (`../logs.sh` registra las teclas).
- Entradas HDMI desde el Centro de control.
- Memoria con `../memory.sh` (variante MiTV por defecto: usar `TVOS_PKG=com.jhonatan.tvos.kalley ../memory.sh`).
