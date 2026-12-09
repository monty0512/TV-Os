#!/usr/bin/env bash
# TV-Os Kalley (Google TV) · Instala el APK de la variante kalley y lo deja como Inicio.
# No desactiva el launcher de Google TV: se guarda el Inicio anterior para volver con restore-home.sh.
# Uso: ./install.sh [IP-de-la-TV] [ruta-al-apk]
set -u
DIR="$(cd "$(dirname "$0")" && pwd)"
TVOS_PKG="com.jhonatan.tvos.kalley"
. "$DIR/../common.sh"
REPORTS="$DIR/../reports"
PREV_FILE="$REPORTS/kalley-inicio-anterior.txt"

APK="${2:-}"
if [ -z "$APK" ]; then
  for c in "$DIR/../../../app/build/outputs/apk/kalley/release/app-kalley-release.apk" \
           "$DIR/../../../app/build/outputs/apk/kalley/debug/app-kalley-debug.apk"; do
    [ -f "$c" ] && { APK="$c"; break; }
  done
fi
if [ -z "$APK" ] || [ ! -f "$APK" ]; then
  echo "ERROR: no se encontró el APK. Compila la variante kalleyRelease en Android Studio (Build > Build APK(s))"
  echo "       o indica la ruta: ./install.sh 192.168.1.50 ruta/al/app.apk"
  exit 1
fi

connect_tv "${1:-}"
PREV="$(current_home)"

echo "Se va a hacer en la TV:"
echo "  1. Instalar/actualizar TV-Os Kalley: $APK"
echo "     (APK compilado el $(date -r "$APK" "+%Y-%m-%d %H:%M"))"
echo "  2. Poner TV-Os como Inicio (antes: $PREV). El launcher de Google TV NO se desactiva."
echo "  3. Activar el servicio de accesibilidad de TV-Os (Inicio corto abre TV-Os; mantener Inicio o SET abre el Centro de control)"
echo "  4. Permitir leer el contenido que publican las apps (Top Shelf y Continuar viendo)"
echo "  (Sin limpieza: la lista de apps del Kalley se arma después del diagnóstico.)"
read -r -p "¿Continuar? (s/N) " ok
case "$ok" in s|S|si|SI|sí|Sí) ;; *) echo "Cancelado. No se cambió nada."; exit 0 ;; esac

# Guarda el Inicio de fábrica una sola vez (no se sobrescribe con TV-Os en reinstalaciones).
mkdir -p "$REPORTS"
if [ ! -s "$PREV_FILE" ] && ! is_tvos_home "$PREV" && [ -n "$PREV" ]; then
  echo "$PREV" > "$PREV_FILE"
  echo "Inicio anterior guardado en reports/kalley-inicio-anterior.txt: $PREV"
fi

echo "Instalando…"
OUT="$("${ADB_DEV[@]}" install -r "$APK" 2>&1)"; echo "$OUT"
if echo "$OUT" | grep -q INSTALL_FAILED_UPDATE_INCOMPATIBLE; then
  echo
  echo "El APK está firmado con otra clave que la versión instalada."
  echo "Para continuar hay que desinstalar TV-Os Kalley: se borran los perfiles, fondos y fotos."
  read -r -p "¿Desinstalar y volver a instalar? (s/N) " ok
  case "$ok" in s|S|si|SI|sí|Sí) ;; *) echo "Cancelado. TV-Os sigue como estaba."; exit 0 ;; esac
  [ -s "$PREV_FILE" ] && sh_ cmd package set-home-activity "$(cat "$PREV_FILE")" >/dev/null
  "${ADB_DEV[@]}" uninstall "$TVOS_PKG" >/dev/null
  OUT="$("${ADB_DEV[@]}" install "$APK" 2>&1)"; echo "$OUT"
fi
echo "$OUT" | grep -q Success || { echo "ERROR: falló la instalación."; exit 1; }

echo "Versión instalada: $(sh_ dumpsys package "$TVOS_PKG" | grep -m1 versionName= | sed 's/.*versionName=//')"
echo "Poniendo TV-Os como Inicio…"
sh_ cmd package set-home-activity "$TVOS_HOME"
NOW="$(current_home)"
if is_tvos_home "$NOW"; then
  echo "OK: Inicio = $NOW"
else
  echo "AVISO: el Inicio sigue siendo '$NOW'. Google TV puede no aceptar otro Inicio; el botón Inicio"
  echo "       igual abrirá TV-Os gracias al servicio de accesibilidad (verificar en la TV)."
fi
echo "Activando el servicio de accesibilidad de TV-Os…"
CUR="$(sh_ settings get secure enabled_accessibility_services)"
case "$CUR" in
  *"$TVOS_A11Y"*) NEW="$CUR" ;;
  ""|null) NEW="$TVOS_A11Y" ;;
  *) NEW="$CUR:$TVOS_A11Y" ;;   # conserva otros servicios ya activos
esac
sh_ settings put secure enabled_accessibility_services "$NEW" >/dev/null
sh_ settings put secure accessibility_enabled 1 >/dev/null
sleep 2
if sh_ dumpsys accessibility | grep -q "TvOsAccessibilityService"; then
  echo "OK: accesibilidad activada"
else
  echo "AVISO: el sistema no cargó el servicio de accesibilidad."
fi
echo "Permitiendo leer el contenido de las apps…"
sh_ pm grant "$TVOS_PKG" android.permission.READ_TV_LISTINGS >/dev/null
if sh_ dumpsys package "$TVOS_PKG" | grep -q "READ_TV_LISTINGS: granted=true"; then
  echo "OK: permiso de contenido concedido"
else
  echo "AVISO: no se pudo conceder READ_TV_LISTINGS; el Top Shelf mostrará solo colores"
fi
sh_ input keyevent KEYCODE_HOME >/dev/null
echo
echo "Listo. Pulsa Inicio en el mando: debe abrir TV-Os."
echo "Para volver al Inicio de Google TV: ./restore-home.sh ${1:-}"
