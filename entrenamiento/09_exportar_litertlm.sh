#!/usr/bin/env bash
# Paso 9 · Convertir la Musa entrenada a .litertlm para el celular.
# Sigue el procedimiento oficial de LiteRT-LM para Gemma 4 ("Deploy from Safetensors").
#
#   bash 09_exportar_litertlm.sh                 # usa salida/musa-merged
#   bash 09_exportar_litertlm.sh ruta/al/modelo  # otro modelo en safetensors
#
# Luego copia salida/litertlm/musa-e2b.litertlm al celular y en Códice:
#   Musa › Modelo › Importar mi modelo (.litertlm)
set -euo pipefail

MODELO="${1:-salida/musa-merged}"
DESTINO="salida/litertlm"
mkdir -p "$DESTINO"

if ! command -v litert-torch >/dev/null 2>&1; then
  if command -v uv >/dev/null 2>&1; then
    uv tool install litert-torch-nightly
  else
    pip install -q uv && uv tool install litert-torch-nightly
  fi
  export PATH="$HOME/.local/bin:$PATH"
fi

# La plantilla de chat de la comunidad LiteRT es la que espera el motor en el celular.
litert-torch export_hf \
  --model="$MODELO" \
  --output_dir="$DESTINO" \
  --externalize_embedder \
  --jinja_chat_template_override=litert-community/gemma-4-E2B-it-litert-lm

if [ -f "$DESTINO/model.litertlm" ]; then
  mv "$DESTINO/model.litertlm" "$DESTINO/musa-e2b.litertlm"
fi
ls -lh "$DESTINO"

# Prueba rápida en la PC (opcional):
if command -v litert-lm >/dev/null 2>&1; then
  litert-lm run "$DESTINO/musa-e2b.litertlm" --prompt="¿Es creíble viajar 300 km a caballo en dos días?"
fi
