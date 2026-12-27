# Códice — arquitectura

## Decisiones base

| Tema | v0.1 (lo que está en el código) | Después |
|---|---|---|
| Plataforma | Android (teléfono y tablet), Kotlin + Jetpack Compose | Escritorio Linux con Compose Multiplatform |
| Compilación | AGP 9.2.1 con Kotlin integrado (2.3.10), Gradle 9.4.1, JDK 17, GitHub Actions | — |
| Modelo | Gemma 4 E4B (PC) o E2B (celular), `.litertlm` descargado o importado (`ia/Catalogo.kt`); o la Musa entrenada | Repetir la comparación cuando salgan modelos nuevos: commit con `[comparar]` |
| Motor | LiteRT-LM 0.20.1 (`litertlm-android`); GPU con vuelta a CPU | NPU |
| Búsqueda | BM25 por palabras (`RecuperadorPalabras`) | EmbeddingGemma detrás de la misma interfaz `Recuperador` |
| Datos | `proyecto.json` + una escena por `.md`, en la carpeta privada de la app | Room/FTS5 si el proyecto crece mucho |
| JSON | Lector/escritor propio (`util/Json.kt`), sin dependencias | — |
| Privacidad | Todo local. Solo sale a internet la descarga del modelo y, si la activas, Wikipedia | Modo nube opcional |

## Tres capas de inteligencia

```
CAPA 1 · Reglas (sin IA, en vivo)           estilo/AnalizadorEstilo.kt
  muletillas (editables) · adverbios -mente · repeticiones cercanas ·
  frases largas · % de diálogo
CAPA 2 · Recuperación (al preguntar)        ia/Recuperador.kt
  trocea el manuscrito en párrafos [E3.2 ¶4] y trae los más relevantes
CAPA 3 · Modelo (bajo demanda o cargando)   ia/Musa.kt + ia/MotorLocal.kt
  analizar escena · hechos · continuidad · lector beta · lógica y ciencia ·
  preguntar al mundo (con herramientas)
```

Lo instantáneo nunca usa el modelo; el modelo solo entra cuando aporta comprensión.

## Cuándo corre cada cosa

| Momento | Qué | Dónde |
|---|---|---|
| Al escribir (250 ms de pausa) | Marcas de estilo | `PantallaEditor` |
| Al escribir (900 ms de pausa) | Guardar y contar palabras del día | `Repositorio.guardarTexto` |
| Cuando lo pides | Revisar escena, lector beta, lógica y ciencia, chat | menú del orbe en el editor, pantalla Musa |
| Cargando, cada ~6 h | Revisar escenas cambiadas (máx. 5) | `TrabajoMusa` (WorkManager) |

## Continuidad: hechos canónicos

```
Hecho(entidad, texto, cita, escena, estado = PROPUESTO | CONFIRMADO | DESCARTADO | INTENCIONAL)
```

1. `analizar_escena` propone sinopsis, POV, eventos y **entidades nuevas** (quedan como propuestas en Mundo).
2. `extraer_hechos` saca hechos con su **cita literal**. Los de escenas en estado *Final* se confirman solos.
3. `continuidad` recibe la escena y, numerados, el **canon** (hechos confirmados o intencionales de otras escenas y los campos de las fichas) y las **reglas** de los sistemas de magia. Dice de cada línea si choca (`si`, `quiza` con una pregunta, `no`), y aparte los huecos. La app descarta los avisos cuya frase no está en la escena.
4. En el editor: «Sí, es intencional» pasa el hecho a INTENCIONAL y no vuelve a avisar; la cita se pinta en rojo mientras el aviso esté abierto.

## Herramientas (lógica, ciencia e internet)

La Musa pide una herramienta respondiendo solo con una línea JSON; la app la ejecuta y le devuelve el resultado:

```
{"herramienta":"viaje","km":300,"dias":2,"medio":"caballo"}
{"herramienta":"calcular","expresion":"sqrt(2*45/9.81)"}
{"herramienta":"wikipedia","consulta":"temperatura de fusión del hierro"}
→ <llamada>…</llamada><resultado>…</resultado>  (hasta 3 rondas)
```

Es un protocolo propio, no el *tool calling* del motor, por dos razones: funciona con cualquier `.litertlm` y es **idéntico** al formato con el que se entrena (el pipeline replica al carácter la salida de `Realismo.kt` y `Calculadora.kt`; está comprobado con una prueba cruzada).

## Prompts

`app-android/app/src/main/assets/prompts/*.txt`, con huecos `{{nombre}}`. Son la única fuente: la app los usa y el pipeline de entrenamiento los lee del mismo sitio.

| Archivo | Salida |
|---|---|
| `sistema.txt` | Reglas generales y protocolo de herramientas |
| `analizar_escena.txt` | `{tarjeta, resumen, pov, personajes, lugar, eventos[], nuevas[]}` |
| `extraer_hechos.txt` | `{hechos: [{entidad, texto, cita}]}` |
| `continuidad.txt` | `{lineas, reglas: [{n, antes, dice, choca, mensaje, pregunta}], huecos: [{dice, mensaje}]}` |
| `lector_beta.txt` | `{observaciones: [{tipo, texto}], pregunta_del_lector}` |
| `realismo.txt` | `{observaciones: [{gravedad, texto, fuente}]}` |
| `preguntar.txt` | `{respuesta, citas, solo_en_fichas}` |

## Estructura del código

```
app-android/app/src/main/java/com/saerling/codice/
  CodiceApp.kt          une repositorio, motor, Musa, sprints y trabajo en segundo plano
  MainActivity.kt
  datos/                Modelos.kt (proyecto, escenas, entidades, hechos, avisos),
                        Repositorio.kt (archivos), Demo.kt (proyecto de ejemplo)
  estilo/               AnalizadorEstilo.kt (capa 1)
  ia/                   Musa.kt (tareas), MotorLocal.kt (LiteRT-LM), GestorModelo.kt
                        (descarga/importa), Herramientas.kt, Calculadora.kt,
                        Realismo.kt, Recuperador.kt
  trabajo/              TrabajoMusa.kt (WorkManager)
  ui/                   Tema, Luz (el fondo y el signo), Plataforma (lo propio de Android), Iconos, Componentes, Portada, Navegacion
                        (dock), y una Pantalla*.kt por sección
  util/                 Json.kt, Texto.kt
app-android/app/src/test/   16 pruebas (JSON, estilo, herramientas, repositorio, Musa con modelo simulado)
```

## Escritorio (`escritorio/`)

Compilación aparte de Gradle (Compose Multiplatform para Linux, JDK 25) que usa **los mismos archivos** de `app-android/app/src/main/java`. No hay copia del código: un cambio en una pantalla llega a los dos lados.

- `src/main/kotlin/compat/`: lo justo de `android.*` para que el código compartido compile (Context, Uri, Bitmap, WorkManager…).
- `src/main/kotlin/reemplazos/`: la versión de Linux de lo que en Android depende del sistema. `build.gradle.kts` excluye el archivo original: `CifradorKeystore` → llavero de GNOME, `formato/Pdf` → PDFBox, `MotorLocal` y `GestorModelo` → LiteRT-LM para la JVM, `Corrector` → Hunspell, `Actualizador` → `.rpm` con `dnf`, lápiz → lectura con la Musa, `ui/Plataforma.kt` → `PlataformaPc.kt`.
- `ui/Pc.kt` (en `app-android`, solo actúa con `ES_PC` y la ventana desde 1064 dp): menú lateral, Mundo en columnas, panel «Margen» del editor, libro a dos páginas y «Buscar…» (Ctrl + K).
- `src/main/kotlin/escritorio/`: la ventana, los atajos, los diálogos de archivos, los avisos y la regla de un solo Códice abierto a la vez.
- `src/main/resources/escritorio/{es,en,pt}.tsv`: textos que cambian en el PC («toca» → «haz clic»).
- `paquete/`: el `.rpm`. `pruebas/`: instala el paquete en un Fedora limpio y lo usa con teclado y ratón; las capturas quedan en la rama `capturas-escritorio`.

Las fuentes se piden con `fuente(…)` (en `Plataforma.kt`), nunca con `Font(recurso, …)`: en el PC esa función de Compose no carga nada y no avisa.

El motor y el modelo van de la mano: LiteRT-LM 0.18.1 no abre el Gemma 4 E2B que Hugging Face publica desde el 14 de diciembre de 2026 (busca los pesos aparte); 0.20.1 abre ese y el anterior. Por eso la descarga apunta a una revisión fija. Antes de cambiar cualquiera de los dos, correr la prueba en Android emulado con `[musa-android]` en el mensaje del commit.

Reutilizar el corrector en Android: `CorrectorHunspell.kt` llama al programa `hunspell` de Fedora, que en Android no existe. Lo que sí sirve tal cual es el orden fonético de las sugerencias (b/v, c/s/z, ll/y, h muda, tildes), que es Kotlin puro. El diccionario es el paquete `hunspell-es` (`es_*.dic` y `es_*.aff`, del proyecto RLA-ES; revisar su licencia antes de incluirlo en el APK) y haría falta Hunspell compilado para ARM o un lector propio de esos archivos.

Un archivo nuevo en `app-android` que use APIs de Android que no estén en `compat/` rompe la compilación del PC (no la del APK): se agrega el imitador o se excluye el archivo y se escribe su versión en `reemplazos/`.

Marcas en el mensaje del commit: `[sin publicar]` no crea Release, `[escritorio]` corre la prueba en Fedora, `[solo pruebas]` se salta el paquete y el recorrido, `[musa]` prueba con el modelo real.

**Cerrar.** `Cierre.kt` pone plazo a cada paso del cierre (ventana, sincronizar, apagar la Musa). Si uno se cuelga, guarda lo
pendiente, escribe en la salida de errores dónde se quedó cada hilo y termina el proceso. Lo prueba `PruebasPc.cierreColgado`.
