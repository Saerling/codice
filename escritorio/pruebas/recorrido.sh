#!/usr/bin/env bash
set -uo pipefail
fallos=0
ok() { echo "OK: $1"; }
mal() { echo "MAL: $1"; fallos=$((fallos+1)); }
foto() { sleep "${2:-1}"; import -window root "$CAPTURAS/$1.png"; }
tecla() { xdotool key --clearmodifiers "$@"; sleep 0.5; }
datos="$HOME/.local/share/codice"

export DISPLAY=:77
Xvfb :77 -screen 0 1440x900x24 >/dev/null 2>&1 & sleep 2
(command -v openbox >/dev/null && openbox || icewm) >/dev/null 2>&1 & sleep 1
echo -n "clave" | gnome-keyring-daemon --unlock --components=secrets >/dev/null 2>&1; sleep 1

LIBGL_ALWAYS_SOFTWARE=1 codice > "$CAPTURAS/app.log" 2>&1 &
for i in $(seq 40); do v=$(xdotool search --name 'Códice' 2>/dev/null | tail -1); [ -n "$v" ] && break; sleep 1; done
[ -n "$v" ] && ok "la ventana abre a los ${i}s" || { mal "no abre"; tail -60 "$CAPTURAS/app.log"; foto 00-fallo; exit 1; }
xprop -id "$v" WM_CLASS
foto 01-bienvenida 4
exit $fallos
