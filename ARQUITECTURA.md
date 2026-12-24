# Códice — arquitectura

## Decisiones base

| Tema | v0.1 (lo que está en el código) | Después |
|---|---|---|
| Plataforma | Android (teléfono y tablet), Kotlin + Jetpack Compose | Escritorio Linux con Compose Multiplatform |
| Compilación | AGP 9.2.1 con Kotlin integrado (2.3.10), Gradle 9.4.1, JDK 17, GitHub Actions | — |
| Modelo | Gemma 4 E2B (`.litertlm`), descargado o importado; o la Musa entrenada | E4B para análisis nocturnos |
| Motor | LiteRT-LM 0.18.1 (`litertlm-android`); GPU con vuelta a CPU | NPU |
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
3. `continuidad` compara los hechos nuevos con el **canon** (confirmados o intencionales de otras escenas) y con las **reglas** de los sistemas de magia. Devuelve `contradiccion`, `duda` (con una pregunta) o `hueco`.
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
| `continuidad.txt` | `{avisos: [{veredicto, mensaje, pregunta, hecho, citas}]}` |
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
