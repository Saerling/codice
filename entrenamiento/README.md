# Entrenar la Musa

Pipeline para convertir **Gemma 4 E2B** en la Musa de Códice: un modelo que lee tu novela, detecta contradicciones, razona con lógica y ciencia, y usa herramientas (viajes, cálculos, Wikipedia) con el mismo protocolo que la app.

Se entrena con **LoRA** (solo se ajusta una parte pequeña del modelo), así que cabe en una GPU gratuita de Kaggle o Colab. El resultado se exporta a `.litertlm` y se importa en la app.

## Pasos

| Paso | Script | Dónde | Qué hace |
|---|---|---|---|
| 1 | `01_corpus.py` | cualquier PC | Baja libros en español de dominio público y trocea en escenas (también tus textos) |
| 2 | `02_etiquetar.py` | GPU o servidor | El modelo maestro etiqueta: sinopsis, entidades, hechos, continuidad, lector beta |
| 3 | `03_continuidad.py` | cualquier PC | Fabrica contradicciones, dudas, huecos de reglas de magia y casos correctos |
| 3b | `03b_organizar.py` | cualquier PC | Apuntes de worldbuilding y cómo quedan ordenados en fichas |
| 4 | `04_herramientas.py` | cualquier PC (+ internet para Wikipedia) | Lógica y ciencia: viajes, cálculos, física; cuándo pedir herramientas |
| 5 | `05_repaso.py` | GPU | El modelo base responde preguntas generales para no olvidarlas |
| 6 | `06_mezclar.py` | cualquier PC | 70 % tareas de la Musa, 15 % herramientas, 15 % repaso; separa validación |
| 7 | `07_entrenar.py` | GPU | LoRA con Unsloth; guarda el adaptador y el modelo fusionado |
| 8 | `08_evaluar.py` | GPU | JSON válido, aciertos de continuidad, herramientas y entidades: base contra entrenado |
| 9 | `09_exportar_litertlm.sh` | GPU/PC con RAM | Convierte a `.litertlm` con `litert-torch` (procedimiento oficial) |

Lo más fácil: abre `kaggle_musa.ipynb` en Kaggle y córrelo de arriba abajo.

## Probar sin GPU

```bash
python 01_corpus.py --propios datos/muestra
python 02_etiquetar.py --simular
python 03_continuidad.py
python 03b_organizar.py
python 04_herramientas.py
python 05_repaso.py --simular
python 06_mezclar.py
```

Con `--simular` el maestro devuelve respuestas falsas: sirve para comprobar que todo corre, no para entrenar.

## Decisiones importantes

- **Los prompts salen de la app** (`app-android/app/src/main/assets/prompts/`). Si cambias uno, vuelve a generar los datos: el modelo debe entrenarse con lo mismo que verá en el celular.
- **Las herramientas están replicadas al carácter**: `comun.py` produce exactamente el mismo texto que `Realismo.kt` y `Calculadora.kt` (está comprobado).
- **E2B frente a E4B**: Unsloth recomienda E4B en 4 bits porque rinde más. En el A57 corren los dos; E2B es más rápido y gasta menos batería. Empieza con E2B y prueba E4B si la calidad no alcanza.
- **El maestro**: con Gemma 4 como maestro todo queda bajo Apache 2.0. Si usas un modelo de pago, revisa si sus términos permiten entrenar con sus respuestas.
- **Datos**: ver `FUENTES.md`. No se usan Wattpad, Inkitt ni AO3.

## Tiempos aproximados (T4 de Kaggle)

- Etiquetar 300 escenas con E4B: 3–5 h (es el paso lento; se puede repartir en varias sesiones).
- Entrenar E2B con unos 3 000 ejemplos, 2 épocas: 1–2 h.
- Exportar: 10–30 min.
