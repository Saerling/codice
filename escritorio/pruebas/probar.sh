#!/usr/bin/env bash
# Instala el .rpm en este Fedora y usa la app como una persona: ratón, teclado, diálogos, portapapeles.
# Deja capturas en build/capturas. Pensado para el contenedor de GitHub Actions.
set -uo pipefail
cd "$(dirname "$0")/.."
export CAPTURAS="$PWD/build/capturas" PRUEBAS="$PWD/pruebas"
echo "== Instalar el paquete =="
dnf install -y ./build/salida/codice-*.x86_64.rpm 2>&1 | tail -25
rpm -q codice || exit 1
dnf install -y -q --setopt=install_weak_deps=False --skip-unavailable xorg-x11-server-Xvfb xdotool xclip ImageMagick xprop wmctrl zenity openbox icewm gnome-keyring dbus-daemon poppler-utils desktop-file-utils shared-mime-info google-noto-sans-fonts adwaita-icon-theme mesa-dri-drivers glibc-langpack-es setxkbmap ibus libX11-common 2>&1 | tail -5
desktop-file-validate /usr/share/applications/codice.desktop && echo "OK: .desktop válido"
# Como una persona normal, no como root: el llavero de GNOME lo exige.
useradd -m juan 2>/dev/null; mkdir -p /tmp/run-juan /home/juan/Documentos; chown -R juan /tmp/run-juan /home/juan; chmod 700 /tmp/run-juan
chmod -R a+rX "$PRUEBAS" ; chmod a+rwx "$CAPTURAS"
d="$PWD"; while [ "$d" != / ]; do chmod a+x "$d"; d="$(dirname "$d")"; done
runuser -u juan -- env HOME=/home/juan LANG=es_CO.UTF-8 LC_ALL=es_CO.UTF-8 XDG_RUNTIME_DIR=/tmp/run-juan CAPTURAS="$CAPTURAS" PATH=/usr/bin:/usr/sbin dbus-run-session -- bash "$PRUEBAS/recorrido.sh"; r=$?
# Las capturas para mirar el diseño: el mismo proyecto inventado de las capturas del teléfono, de día y de noche.
if [ -d build/muestra/proyectos ]; then
  cp -r build/muestra /tmp/muestra; chown -R juan /tmp/muestra
  runuser -u juan -- env HOME=/home/juan LANG=es_CO.UTF-8 LC_ALL=es_CO.UTF-8 XDG_RUNTIME_DIR=/tmp/run-juan CAPTURAS="$CAPTURAS" CODICE_DATOS=/tmp/muestra PATH=/usr/bin:/usr/sbin dbus-run-session -- bash "$PRUEBAS/capturas.sh"
fi
exit $r
