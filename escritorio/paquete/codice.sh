#!/bin/sh
# Java e IBus se comen las tildes de tecla muerta (´ + a): sin IBus las arma el propio sistema. Los idiomas que
# escriben con IBus (chino, japonés, coreano…) lo conservan. CODICE_IBUS=1 lo deja siempre.
case "${CODICE_IBUS:-}${LC_ALL:-${LC_CTYPE:-${LANG:-}}}" in
  1*|zh*|ja*|ko*|vi*|th*|hi*|bn*|ta*|te*|km*|lo*|my*) ;;
  *) export XMODIFIERS=@im=none ;;
esac
exec /opt/codice/bin/codice "$@"
