#!/usr/bin/env bash
set -uo pipefail
fallos=0
ok() { echo "OK: $1"; }
mal() { echo "MAL: $1"; fallos=$((fallos+1)); }
si() { local que="$1"; shift; if "$@" >/dev/null 2>&1; then ok "$que"; else mal "$que"; fi; }
foto() { sleep "${2:-1.2}"; import -window root "$CAPTURAS/$1.png"; }
tecla() { for k in "$@"; do xdotool key --clearmodifiers "$k"; sleep 0.4; done; }
clic() { xdotool mousemove "$1" "$2"; sleep 0.2; xdotool click 1; sleep 0.6; }
export DISPLAY=:77 LIBGL_ALWAYS_SOFTWARE=1
tilde() { xdotool key --delay 40 dead_acute "$1"; sleep 0.1; }
abrir() { # espera la ventana
  codice "$@" > "$CAPTURAS/app-$RANDOM.log" 2>&1 & pid=$!
  v=""; for i in $(seq 60); do v=$(xdotool search --onlyvisible --name 'Códice' 2>/dev/null | tail -1); [ -n "$v" ] && break; sleep 0.5; done
  [ -n "$v" ] || { mal "no abre"; tail -60 "$CAPTURAS"/app-*.log; foto 00-fallo; exit 1; }
  sleep 4; echo "foco: $(xdotool getwindowfocus getwindowname 2>&1)"
}
cerrar() { echo "foco al cerrar: $(xdotool getwindowfocus getwindowname 2>&1) (ventana $v, foco $(xdotool getwindowfocus 2>&1))"; tecla ctrl+q; for i in $(seq 30); do kill -0 $pid 2>/dev/null || { ok "se cierra con Ctrl+Q"; return; }; sleep 0.5; done; mal "no se cierra"; foto "error-cerrar-$RANDOM" 0; xdotool search --onlyvisible --name "" 2>/dev/null | while read -r w; do echo "ventana $w: $(xdotool getwindowname $w 2>/dev/null)"; done; pkill -QUIT -x codice; sleep 1; grep -h -A25 -E '"(main|AWT|DestroyJavaVM|cierre|SIGTERM)' "$CAPTURAS"/app-*.log | head -120; xdotool windowactivate --sync "$v" 2>/dev/null; tecla ctrl+q; sleep 3; kill -0 $pid 2>/dev/null && echo "sigue abierta aun con foco" || echo "con foco sí cierra"; kill -9 $pid 2>/dev/null; }

Xvfb :77 -screen 0 1440x900x24 >/dev/null 2>&1 & sleep 1.5
{ command -v openbox >/dev/null && openbox || icewm; } >/dev/null 2>&1 & sleep 1
echo -n "clave" | gnome-keyring-daemon --unlock --components=secrets >/dev/null 2>&1; sleep 1

echo "== 1. Primera vez, con cifrado =="
D="$HOME/.local/share/codice"
abrir
xprop -id "$v" WM_CLASS _NET_WM_NAME
foto 01-bienvenida
si "la clave quedó en el llavero" grep -q llavero "$D/clave.donde"
si "los textos quedan cifrados" bash -c "head -c4 \$(ls $D/proyectos/*/proyecto.json | head -1) | grep -q CDX1"
cerrar

echo "== 1b. Abrir y cerrar varias veces: el proceso no puede quedarse colgado =="
for n in 1 2 3 4 5 6 7 8; do abrir; cerrar; done
# El vigilante lo cierra igual, pero aquí queda dicho en qué paso se quedó.
grep -h -A90 "no terminó de cerrarse" "$CAPTURAS"/app-*.log | head -200

echo "== 2. Recorrido (datos aparte, sin cifrar, para poder mirarlos) =="
export CODICE_DATOS=/tmp/d2; mkdir -p $CODICE_DATOS
echo '{"bienvenidaVista":true,"cifrado":false}' > $CODICE_DATOS/preferencias.json
abrir
foto 02-inicio
tecla ctrl+2; foto 03-manuscrito
tecla ctrl+3; foto 04-mundo
tecla ctrl+5; foto 05-musa
tecla ctrl+4; foto 05b-relaciones
tecla ctrl+k; foto 05c-saltar; tecla Escape
tecla ctrl+comma; foto 06-ajustes
tecla Escape F1; foto 07-atajos
tecla Escape ctrl+e; foto 08-editor 2
P=$(ls -d $CODICE_DATOS/proyectos/* | head -1)
clic 700 420; tecla ctrl+115
# Como en un teclado latinoamericano: la tilde es una tecla muerta y luego la vocal.
setxkbmap latam; sleep 0.5
xdotool type --delay 40 ' La kasa ard'; tilde i; xdotool type --delay 40 'a. Prueba con tildes: '; for l in a e i o u; do tilde $l; done
xdotool type --delay 40 ' ñ ¿? hola '
tecla ctrl+b; xdotool type --delay 25 'fuerte'; sleep 0.3
echo '<p>Pegado con <b>negrita</b> y <i>cursiva</i>, eñes y corazón</p>' | xclip -selection clipboard -t text/html -i
sleep 0.5; tecla ctrl+s; foto 09-escribiendo 3
E=$(grep -l 'kasa' "$P"/escenas/*.md 2>/dev/null | head -1)
si "lo escrito está en el disco con tildes" grep -q 'áéíóú ñ ¿? hola' "${E:-/nada}"
si "Ctrl+B pone negrita" grep -q '\*\*fuerte' "${E:-/nada}"
si "el corrector está corriendo" pgrep hunspell
tecla F11; foto 10-pantalla-completa 2; tecla F11; sleep 1
tecla ctrl+plus ctrl+plus; foto 11-zoom; tecla ctrl+0 ctrl+s
mas() { ! grep -q 'fuerte.*+' "${E:-/nada}"; }; si "Ctrl con + no escribe un + en la hoja" mas
tecla Escape ctrl+l; foto 12-leer 2
tecla Escape ctrl+shift+e; foto 13-exportar 2
tecla Escape ctrl+1

echo "== 3. Abrir un proyecto del celular con doble clic (segunda instancia) =="
python3 - "$P" <<'PY'
import json,sys,zipfile,pathlib
p=pathlib.Path(sys.argv[1]); d=json.loads((p/'proyecto.json').read_text())
z=zipfile.ZipFile('/tmp/Novela del celular.codice','w'); z.writestr('codice.txt','Respaldo de Códice · formato 2\n')
d['id']='celular1'; d['titulo']='Novela del celular'
z.writestr('proyecto.json',json.dumps(d,ensure_ascii=False))
for f in (p/'escenas').glob('*.md'): z.write(f,'escenas/'+f.name)
z.close()
PY
antes=$(pgrep -fc PrincipalKt); codice '/tmp/Novela del celular.codice'; sleep 4
si "el proyecto del celular se abre" test -f "$CODICE_DATOS/proyectos/celular1/proyecto.json"
foto 14-proyecto-del-celular
xprop -id "$v" _NET_WM_NAME
for t in 560x800 1000x700; do xdotool windowsize "$v" ${t%x*} ${t#*x}; foto "15-ventana-$t" 2; done
cerrar

echo "== 4. Vuelve a abrir y todo sigue ahí =="
if command -v ibus-daemon >/dev/null; then ibus-daemon -drx >/dev/null 2>&1; sleep 2; export XMODIFIERS=@im=ibus GTK_IM_MODULE=ibus; echo "con ibus, como en GNOME"; fi
abrir; codice --ir=escribir; sleep 6; tecla ctrl+115; xdotool type --delay 40 ' Con ibus: '; tilde o; xdotool type --delay 40 'ptimo'; tecla ctrl+s; foto 16-reabierto 3
N=$(grep -l 'ibus' $CODICE_DATOS/proyectos/*/escenas/*.md | head -1); si "tildes con el método de entrada de GNOME" grep -q 'óptimo' "${N:-/nada}"
si "Ctrl+Fin lleva al final" bash -c "tail -c 40 '${N:-/nada}' | grep -q ibus"
cerrar
unset CODICE_DATOS
abrir; foto 17-cifrado-reabierto; cerrar
si "no se creó una copia dañada" bash -c "! ls $D/proyectos/*/ | grep -q dañado"
pdftoppm -r 70 -png -f 1 -l 3 "$CAPTURAS/muestra-literata.pdf" "$CAPTURAS/18-pdf" 2>/dev/null
grep -hE 'Exception|Error|SEVERE' "$CAPTURAS"/app-*.log | sort | uniq -c | head -20
echo "Fallos: $fallos"; exit $fallos
