#!/usr/bin/env bash
# Instala el .rpm en este Fedora y usa la app como una persona: ratón, teclado, diálogos, portapapeles.
# Deja capturas en build/capturas. Pensado para el contenedor de GitHub Actions.
set -uo pipefail
cd "$(dirname "$0")/.."
export CAPTURAS="$PWD/build/capturas" PRUEBAS="$PWD/pruebas"
echo "== Instalar el paquete =="
dnf install -y ./build/salida/codice-*.x86_64.rpm 2>&1 | tail -25
rpm -q codice || exit 1
dnf install -y -q --setopt=install_weak_deps=False --skip-unavailable xorg-x11-server-Xvfb xdotool xclip ImageMagick xprop wmctrl openbox icewm gnome-keyring dbus-daemon poppler-utils desktop-file-utils shared-mime-info google-noto-sans-fonts adwaita-icon-theme mesa-dri-drivers glibc-langpack-es 2>&1 | tail -5
desktop-file-validate /usr/share/applications/codice.desktop && echo "OK: .desktop válido"
export LANG=es_CO.UTF-8 LC_ALL=es_CO.UTF-8
export HOME=/tmp/casa XDG_RUNTIME_DIR=/tmp/run; mkdir -p "$HOME/Documentos" "$XDG_RUNTIME_DIR"; chmod 700 "$XDG_RUNTIME_DIR"
dbus-run-session -- bash "$PRUEBAS/recorrido.sh"
