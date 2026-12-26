#!/usr/bin/env bash
# Capturas de la app instalada, sin el marco de la ventana: v-dia-*.png y v-noche-*.png.
set -uo pipefail
export DISPLAY=:78 LIBGL_ALWAYS_SOFTWARE=1
Xvfb :78 -screen 0 1440x900x24 >/dev/null 2>&1 & sleep 1.5
{ command -v openbox >/dev/null && openbox || icewm; } >/dev/null 2>&1 & sleep 1
P="$CODICE_DATOS/preferencias.json"
foto() { sleep "${2:-1.6}"; import -window "$v" "$CAPTURAS/v-$modo-$1.png"; }
ir() { codice "--ir=$1"; }
tecla() { xdotool key --clearmodifiers "$1"; sleep 0.4; }
abrir() {
  python3 - "$P" "$1" <<'PY'
import json,sys
p=json.load(open(sys.argv[1])); p.update(tema=sys.argv[2], bienvenidaVista=True, cifrado=False); json.dump(p,open(sys.argv[1],'w'),ensure_ascii=False)
PY
  codice > "$CAPTURAS/ver-$modo.log" 2>&1 & pid=$!
  v=""; for i in $(seq 60); do v=$(xdotool search --onlyvisible --name 'Códice' 2>/dev/null | tail -1); [ -n "$v" ] && break; sleep 0.5; done
  [ -n "$v" ] || { echo "MAL: no abre"; exit 1; }
  sleep 3; xdotool windowsize "$v" 1400 850; xdotool windowmove "$v" 10 20; sleep 2; xdotool mousemove 1439 899
}
modo=dia; abrir veladia; foto portada 3
for s in inicio manuscrito mundo ficha:kaelen relaciones arbol cronologia musa leer ajustes apariencia exportar progreso proyectos escribir; do ir $s; foto "${s%%:*}" 2.2; done
tecla ctrl+shift+f; foto foco; tecla ctrl+shift+f
tecla F1; foto atajos; tecla Escape
xdotool windowsize "$v" 900 850; foto mediana 2; xdotool windowsize "$v" 520 850; foto angosta 2
xdotool windowsize "$v" 1400 850; sleep 2
# Subir archivos: se le pasan a la ventana abierta, como al soltarlos encima. (ImageMagick ya está: usa import.)
t=$(mktemp -d)
printf '# Mi mundo\n\n## Personajes\n### Neria\nEdad: 30\nCartógrafa del norte.\n\n## Lugares\n- Puerto Ceniza: donde nació Neria\n' > "$t/contexto del mundo.md"
printf 'Nombre: Orel\nRol: guardia\n' > "$t/ficha orel.txt"
convert -size 300x300 xc:'#a86' "$t/kaelen retrato.png"
ir inicio; sleep 1; codice "$t/contexto del mundo.md" "$t/ficha orel.txt" "$t/kaelen retrato.png"; foto subir 3
xdotool mousemove --window "$v" 926 675 click 1; xdotool mousemove 1439 899; foto subido 6
tecla Escape; ir mundo; foto subido-mundo 3
kill $pid; wait $pid 2>/dev/null
modo=noche; abrir velanoche
for s in inicio manuscrito mundo ficha:kaelen relaciones musa leer ajustes escribir; do ir $s; foto "${s%%:*}" 2.2; done
kill $pid
