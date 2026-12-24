#!/usr/bin/env bash
# Uso: paquete/hacer-rpm.sh <versión>   (después de «gradle createDistributable»)
set -euo pipefail
aqui="$(cd "$(dirname "$0")" && pwd)"
app="$aqui/../build/compose/binaries/main/app/codice"
rpmbuild -bb "$aqui/codice.spec" --define "version_codice $1" --define "carpeta_app $app" --define "carpeta_paquete $aqui" --define "_topdir $aqui/../build/rpm"
mkdir -p "$aqui/../build/salida"
cp "$aqui"/../build/rpm/RPMS/x86_64/codice-"$1"-1.x86_64.rpm "$aqui/../build/salida/codice-$1.x86_64.rpm"
ls -lh "$aqui/../build/salida"
