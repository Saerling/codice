"""Ajustes del pipeline. Cámbialos aquí o con variables de entorno."""
import os
from pathlib import Path

RAIZ = Path(__file__).resolve().parent
DATOS = RAIZ / "datos"
SALIDA = RAIZ / "salida"

# Las plantillas de la app son la única fuente de verdad: el modelo se entrena
# exactamente con los prompts que luego usa Códice en el celular.
PROMPTS_APP = RAIZ.parent / "app-android" / "app" / "src" / "main" / "assets" / "prompts"

# ---------------- Modelo maestro (genera las etiquetas) ----------------
# "openai": cualquier servidor compatible (Ollama, llama.cpp server, vLLM, LM Studio…)
# "local":  carga el modelo en la GPU con Unsloth (Kaggle/Colab)
MAESTRO_BACKEND = os.getenv("MAESTRO_BACKEND", "openai")
MAESTRO_URL = os.getenv("MAESTRO_URL", "http://localhost:11434/v1")      # Ollama por defecto
MAESTRO_MODELO = os.getenv("MAESTRO_MODELO", "gemma4:26b")               # ajusta al nombre que uses
MAESTRO_CLAVE = os.getenv("MAESTRO_CLAVE", "no-hace-falta")
MAESTRO_LOCAL = os.getenv("MAESTRO_LOCAL", "unsloth/gemma-4-26B-A4B-it")  # para backend "local"

# ---------------- Modelo que se entrena (la Musa) ----------------
BASE = os.getenv("BASE", "unsloth/gemma-4-E2B-it")   # o unsloth/gemma-4-E4B-it
MAX_SEQ = int(os.getenv("MAX_SEQ", "6144"))
LORA_R = int(os.getenv("LORA_R", "16"))
EPOCAS = float(os.getenv("EPOCAS", "2"))
LR = float(os.getenv("LR", "1e-4"))

# Tamaño de las escenas al trocear libros (en palabras).
ESCENA_MIN, ESCENA_MAX = 350, 1100
MAX_CARACTERES_ESCENA = 9000   # igual que Texto.recortar(…, 9000) en la app

# Mezcla final del conjunto de entrenamiento.
PROPORCION = {"musa": 0.70, "herramientas": 0.15, "repaso": 0.15}
SEMILLA = 3407
