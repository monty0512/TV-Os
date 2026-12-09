#!/usr/bin/env bash
# TV-Os Kalley · Vuelve al Inicio de fábrica (Google TV) y apaga el servicio de accesibilidad de TV-Os.
# No desinstala TV-Os. Uso: ./restore-home.sh [IP-de-la-TV]
set -u
DIR="$(cd "$(dirname "$0")" && pwd)"
TVOS_PKG="com.jhonatan.tvos.kalley"
. "$DIR/../common.sh"
PREV_FILE="$DIR/../reports/kalley-inicio-anterior.txt"
connect_tv "${1:-}"

# Sin el servicio, el botón Inicio deja de abrir TV-Os.
CUR="$(sh_ settings get secure enabled_accessibility_services)"
NEW="$(tr ':' '\n' <<<"$CUR" | grep -vx "$TVOS_A11Y" | grep -v '^$' | paste -sd: -)"
if [ -n "$NEW" ]; then
  sh_ settings put secure enabled_accessibility_services "$NEW" >/dev/null
else
  sh_ settings delete secure enabled_accessibility_services >/dev/null
fi
echo "Accesibilidad de TV-Os desactivada."

if [ -s "$PREV_FILE" ]; then
  sh_ cmd package set-home-activity "$(cat "$PREV_FILE")"
else
  echo "AVISO: no hay Inicio anterior guardado (reports/kalley-inicio-anterior.txt)."
  echo "       Pulsa Inicio en el mando y elige el launcher de Google TV con 'Siempre'."
fi
sh_ input keyevent KEYCODE_HOME >/dev/null
echo "Inicio actual: $(current_home)"
